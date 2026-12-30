package zone.ien.navite

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.IntState
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.uikit.OnFocusBehavior
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.window.ComposeUIView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGPoint
import platform.CoreGraphics.CGRectZero
import platform.QuartzCore.kCACornerCurveContinuous
import platform.UIKit.NSLayoutConstraint
import platform.UIKit.UIBlurEffect
import platform.UIKit.UIBlurEffectStyle
import platform.UIKit.UIEvent
import platform.UIKit.UILayoutPriorityDefaultLow
import platform.UIKit.UIScrollView
import platform.UIKit.UIScrollViewKeyboardDismissMode
import platform.UIKit.UIView
import platform.UIKit.UIVisualEffectView
import platform.UIKit.endEditing
import platform.UIKit.keyboardLayoutGuide
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.WeakReference

/**
 * The screen's [NativeBottomBar] (docs/architecture.md 6.5): a UIKit bar over the screen's
 * content, kept on the keyboard (or the bottom of the safe area) by `keyboardLayoutGuide`, so UIKit
 * moves it with the keyboard, also while the user drags the keyboard down.
 *
 * The app's content is drawn on the bar's background (Liquid Glass on iOS 26+, the system bar
 * material below) in a transparent Compose view with its own composition, which Compose creates
 * when the view enters a window. A Compose view cannot draw over a UIKit view that samples its
 * own content: the glass has to be a UIKit view between the screen's Compose view and the bar's.
 *
 * The declaration's accessory is a second such background with its own Compose view, above the
 * first in the same bar view, so both move as one. It is created when an accessory is first declared.
 */
@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
internal class ScreenBottomBar(
    private val proxy: ScrollProxy,
    private val onHeightChange: () -> Unit,
) : NativeBottomBarHost {

    /** A declaration: the content and what it keeps of the screen's composition. */
    private class Declaration(
        val owner: Any,
        /** In pt, or null for the default (half the height up to [MaxCornerRadius]). */
        val cornerRadius: Double?,
        val accessory: (@Composable () -> Unit)?,
        val content: @Composable () -> Unit,
        val locals: CompositionLocalContext,
        val screenValues: List<ProvidedValue<*>>,
    )

    private val declared = mutableStateOf<Declaration?>(null)

    /** The space the bar takes above the keyboard or the safe area, in pt (0 without a bar). */
    var height by mutableDoubleStateOf(0.0)
        private set

    private val hostView = PassThroughView(WeakReference(this))
    private val barView = BarView(WeakReference(this))

    /**
     * Changes when the bar moves in the window. Compose computes the accessibility frames of the
     * bar's content in window coordinates when its own layout or semantics change, and UIKit moves
     * the bar without either: the content reads this into its semantics, so they follow.
     */
    private val windowPosition = mutableIntStateOf(0)
    private var lastWindowY: Double? = null
    private val background = barBackground()
    private val composeView = barComposeView(
        declared = declared,
        windowPosition = windowPosition,
        bar = WeakReference(this),
        part = { it.content },
        onHeightChange = { contentHeightChanged(it) },
    )
    private var contentHeight = InitialContentHeight

    /** The accessory's background, from the first declaration that has one. */
    private var accessoryBackground: UIVisualEffectView? = null
    private var accessoryHeight: NSLayoutConstraint? = null
    private val barHeight = barView.heightAnchor.constraintEqualToConstant(InitialContentHeight + VerticalMargin * 2)

    // The scroll view takes the safe area into its content inset, so the views in it have none:
    // the screen tells the insets ([setInsets]) and the keyboard's guide ignores the safe area.
    private val restingBottom = barView.bottomAnchor.constraintLessThanOrEqualToAnchor(hostView.bottomAnchor)
    private val onKeyboard = barView.bottomAnchor.constraintLessThanOrEqualToAnchor(hostView.keyboardLayoutGuide.topAnchor)

    /** Whether [install] added the bar's views: the keyboard constraint needs them in one hierarchy. */
    private var installed = false

    /**
     * Whether the bar rides on the keyboard: while the screen is shown and no modal covers it (the
     * keyboard is then the modal's, [KeyboardInset.follows]). It can change before the screen's view
     * loads; [install] applies it then.
     */
    var followsKeyboard: Boolean = false
        set(value) {
            field = value
            if (installed) onKeyboard.active = value
        }
    private val leading = background.leadingAnchor.constraintEqualToAnchor(barView.leadingAnchor, constant = HorizontalMargin)
    /** Below the accessory, when there is one. */
    private val top = background.topAnchor.constraintEqualToAnchor(barView.topAnchor, constant = VerticalMargin)
    private val trailing = background.trailingAnchor.constraintEqualToAnchor(barView.trailingAnchor, constant = -HorizontalMargin)

    @Composable
    override fun Bar(cornerRadius: Dp, accessory: (@Composable () -> Unit)?, content: @Composable () -> Unit) {
        val owner = remember { Any() }
        val declaration = Declaration(
            owner = owner,
            cornerRadius = if (cornerRadius.isSpecified) cornerRadius.value.toDouble().coerceAtLeast(0.0) else null,
            accessory = accessory,
            content = content,
            locals = currentCompositionLocalContext,
            screenValues = listOfNotNull(
                LocalLayoutDirection provides LocalLayoutDirection.current,
                LocalViewModelStoreOwner.current?.let { LocalViewModelStoreOwner provides it },
                LocalLifecycleOwner provides LocalLifecycleOwner.current,
                LocalSaveableStateRegistry provides LocalSaveableStateRegistry.current,
                LocalNavigationEventDispatcherOwner.current?.let { LocalNavigationEventDispatcherOwner provides it },
            ),
        )
        SideEffect { declare(declaration) }
        DisposableEffect(owner) {
            onDispose { if (declared.value?.owner === owner) declare(null) }
        }
    }

    /**
     * Provides the screen's content with a focus manager whose `clearFocus` also ends editing in
     * the bar: the bar's focus is its own composition's, which the screen's does not reach.
     */
    @Composable
    fun ProvideScreenFocus(content: @Composable () -> Unit) {
        val screen = LocalFocusManager.current
        val manager = remember(screen) { ScreenFocusManager(screen, WeakReference(this)) }
        CompositionLocalProvider(LocalFocusManager provides manager, content = content)
    }

    /** Resigns the bar's text input, which takes the focus from its text field. */
    private fun endEditing() {
        barView.endEditing(true)
    }

    /** Adds the bar to the screen's view, over its Compose view, kept on the viewport by [proxy]. */
    fun install(scrollView: UIScrollView) {
        barView.translatesAutoresizingMaskIntoConstraints = false
        scrollView.addSubview(hostView)
        proxy.pinnedOverlay = hostView
        hostView.addSubview(barView)
        barView.addSubview(background)
        background.fillWith(composeView)
        hostView.keyboardLayoutGuide.usesBottomSafeArea = false
        NSLayoutConstraint.activateConstraints(
            listOf(
                barView.leadingAnchor.constraintEqualToAnchor(hostView.leadingAnchor),
                barView.trailingAnchor.constraintEqualToAnchor(hostView.trailingAnchor),
                // Above the screen's bottom inset without the keyboard and (while it follows the
                // keyboard) above the keyboard: as low as both allow.
                restingBottom,
                barView.bottomAnchor.constraintEqualToAnchor(hostView.bottomAnchor).apply {
                    priority = UILayoutPriorityDefaultLow
                },
                barHeight,
                leading,
                trailing,
                top,
                background.bottomAnchor.constraintEqualToAnchor(barView.bottomAnchor, constant = -VerticalMargin),
            ),
        )
        installed = true
        onKeyboard.active = followsKeyboard
        hostView.hidden = true
    }

    /**
     * The screen's insets without the keyboard and the bar, in pt: [bottom] is where the bar rests
     * without the keyboard (home indicator, tab bar, toolbar), [left] and [right] keep it out of
     * the sides' safe area. [animated] moves the bar to them now, in the animation this is called in,
     * instead of on the next layout.
     */
    fun setInsets(bottom: Double, left: Double, right: Double, animated: Boolean = false) {
        val moves = restingBottom.constant != -bottom
        if (restingBottom.constant != -bottom) restingBottom.constant = -bottom
        if (leading.constant != left + HorizontalMargin) leading.constant = left + HorizontalMargin
        if (trailing.constant != -(right + HorizontalMargin)) trailing.constant = -(right + HorizontalMargin)
        if (animated && moves) hostView.layoutIfNeeded()
    }

    private fun declare(declaration: Declaration?) {
        val wasDeclared = declared.value != null
        declared.value = declaration
        if (declaration?.accessory != null && accessoryBackground == null) addAccessory()
        accessoryBackground?.hidden = declaration?.accessory == null
        updateBarHeight()
        applyCornerRadius()
        if (wasDeclared == (declaration != null)) return
        hostView.hidden = declaration == null
        // The user drags the keyboard down from the content, as in Messages.
        proxy.scrollView.keyboardDismissMode = if (declaration != null) {
            UIScrollViewKeyboardDismissMode.UIScrollViewKeyboardDismissModeInteractive
        } else {
            UIScrollViewKeyboardDismissMode.UIScrollViewKeyboardDismissModeNone
        }
        if (declaration == null) proxy.setExclusion(this, null)
        updateHeight()
    }

    /** Adds the accessory's background and Compose view, before the bar's for accessibility's order. */
    private fun addAccessory() {
        val accessory = barBackground()
        val composeView = barComposeView(
            declared = declared,
            windowPosition = windowPosition,
            bar = WeakReference(this),
            part = { it.accessory },
            onHeightChange = { accessoryHeightChanged(it) },
        )
        val height = accessory.heightAnchor.constraintEqualToConstant(InitialContentHeight)
        barView.insertSubview(accessory, atIndex = 0)
        accessory.fillWith(composeView)
        NSLayoutConstraint.activateConstraints(
            listOf(
                accessory.leadingAnchor.constraintEqualToAnchor(background.leadingAnchor),
                accessory.trailingAnchor.constraintEqualToAnchor(background.trailingAnchor),
                accessory.topAnchor.constraintEqualToAnchor(barView.topAnchor, constant = VerticalMargin),
                height,
            ),
        )
        accessoryBackground = accessory
        accessoryHeight = height
    }

    private fun contentHeightChanged(height: Double) {
        contentHeight = height
        updateBarHeight()
    }

    private fun accessoryHeightChanged(height: Double) {
        accessoryHeight?.constant = height
        updateBarHeight()
    }

    private fun updateBarHeight() {
        val accessory = if (declared.value?.accessory != null) accessoryHeight?.constant else null
        val top = VerticalMargin + if (accessory != null) accessory + AccessorySpacing else 0.0
        if (this.top.constant != top) this.top.constant = top
        val barHeight = top + contentHeight + VerticalMargin
        if (this.barHeight.constant == barHeight) return
        this.barHeight.constant = barHeight
        updateHeight()
    }

    private fun updateHeight() {
        val height = if (declared.value != null) barHeight.constant else 0.0
        if (this.height == height) return
        this.height = height
        onHeightChange()
    }

    /** The declared radius, or the default (always for the accessory). */
    private fun applyCornerRadius() {
        background.roundCorners(declared.value?.cornerRadius ?: MaxCornerRadius)
        accessoryBackground?.roundCorners(MaxCornerRadius)
    }

    /** Laid out: the backgrounds' corners, and no scrolling from the bar. */
    private fun barLaidOut() {
        applyCornerRadius()
        val pinned = proxy.pinnedView ?: return
        if (declared.value == null) return
        val bounds = barView.convertRect(barView.bounds, toView = pinned).useContents {
            Rect(origin.x.toFloat(), origin.y.toFloat(), (origin.x + size.width).toFloat(), (origin.y + size.height).toFloat())
        }
        proxy.setExclusion(this, bounds)
    }

    private class ScreenFocusManager(
        private val screen: FocusManager,
        private val bar: WeakReference<ScreenBottomBar>,
    ) : FocusManager {
        override fun clearFocus(force: Boolean) {
            screen.clearFocus(force)
            bar.get()?.endEditing()
        }

        override fun moveFocus(focusDirection: FocusDirection): Boolean = screen.moveFocus(focusDirection)
    }

    /** Laid out by its keyboard guide or the bar's constraints: tells Compose when the bar moved. */
    private fun hostLaidOut() {
        val y = barView.convertRect(barView.bounds, toView = null).useContents { origin.y }
        if (y == lastWindowY) return
        lastWindowY = y
        // The bar is not laid out again when only its position changes.
        barLaidOut()
        windowPosition.intValue++
    }

    private class BarView(private val bar: WeakReference<ScreenBottomBar>) : UIView(frame = CGRectZero.readValue()) {
        override fun layoutSubviews() {
            super.layoutSubviews()
            bar.get()?.barLaidOut()
        }
    }

    /** Takes touches on the bar only, so the screen's content below gets the others. */
    private class PassThroughView(private val bar: WeakReference<ScreenBottomBar>) : UIView(frame = CGRectZero.readValue()) {
        override fun layoutSubviews() {
            super.layoutSubviews()
            bar.get()?.hostLaidOut()
        }

        override fun hitTest(point: CValue<CGPoint>, withEvent: UIEvent?): UIView? =
            super.hitTest(point, withEvent).takeUnless { it == this }
    }

    private companion object {
        /** Not read by any accessibility service: only changes the semantics (see [windowPosition]). */
        val BarWindowPosition = SemanticsPropertyKey<Int>("NaviteBottomBarWindowPosition")

        /** Until Compose measures the content: one line of a text field. */
        const val InitialContentHeight = 44.0
        const val HorizontalMargin = 16.0
        const val VerticalMargin = 8.0
        /** Between the accessory and the bar. */
        const val AccessorySpacing = 8.0
        /** The default corner radius's limit, in pt: bars up to twice as tall are capsules. */
        const val MaxCornerRadius = 24.0

        fun barBackground() = UIVisualEffectView(
            effect = glassEffectIfAvailable()
                ?: UIBlurEffect.effectWithStyle(UIBlurEffectStyle.UIBlurEffectStyleSystemChromeMaterial),
        ).apply {
            translatesAutoresizingMaskIntoConstraints = false
            layer.cornerCurve = kCACornerCurveContinuous
            // Below iOS 26 the blur needs the clip for its corners; the glass draws its own shape.
            clipsToBounds = !isIos26
        }

        fun UIVisualEffectView.fillWith(view: UIView) {
            view.translatesAutoresizingMaskIntoConstraints = false
            contentView.addSubview(view)
            NSLayoutConstraint.activateConstraints(
                listOf(
                    view.leadingAnchor.constraintEqualToAnchor(contentView.leadingAnchor),
                    view.trailingAnchor.constraintEqualToAnchor(contentView.trailingAnchor),
                    view.topAnchor.constraintEqualToAnchor(contentView.topAnchor),
                    view.bottomAnchor.constraintEqualToAnchor(contentView.bottomAnchor),
                ),
            )
        }

        /** [radius], never more than half the height. */
        fun UIView.roundCorners(radius: Double) {
            val limited = minOf(radius, bounds.useContents { size.height } / 2)
            if (layer.cornerRadius != limited) layer.cornerRadius = limited
        }

        /**
         * The composition of the declaration's [part]: the content or the accessory. It captures the declaration's state and a weak reference
         * only: the view retains its composition, and a strong reference back would keep both alive.
         *
         * The content gets the values provided around the declaration (theme and the like), then
         * this view's own platform values (focus, text input, window), then the declaration's layout
         * direction and the entry's ViewModel store, lifecycle, saveable state and back dispatcher.
         */
        @OptIn(ExperimentalComposeUiApi::class)
        fun barComposeView(
            declared: State<Declaration?>,
            windowPosition: IntState,
            bar: WeakReference<ScreenBottomBar>,
            part: (Declaration) -> (@Composable () -> Unit)?,
            onHeightChange: ScreenBottomBar.(Double) -> Unit,
        ): UIView =
            ComposeUIView(
                configure = {
                    opaque = false
                    // UIKit keeps the bar above the keyboard.
                    onFocusBehavior = OnFocusBehavior.DoNothing
                },
            ) {
                val declaration = declared.value ?: return@ComposeUIView
                val content = part(declaration) ?: return@ComposeUIView
                val position = windowPosition.intValue
                val own = currentCompositionLocalContext
                val density = LocalDensity.current.density
                CompositionLocalProvider(declaration.locals) {
                    CompositionLocalProvider(own) {
                        CompositionLocalProvider(
                            *declaration.screenValues.toTypedArray(),
                            LocalNativeBottomBarHost provides null,
                            LocalNativeScrollHost provides null,
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .wrapContentHeight(Alignment.Bottom, unbounded = true)
                                    .onSizeChanged { bar.get()?.onHeightChange(it.height / density.toDouble()) }
                                    .semantics { this[BarWindowPosition] = position },
                            ) {
                                content()
                            }
                        }
                    }
                }
            }
    }
}
