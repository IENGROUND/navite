package zone.ien.navite

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.window.ComposeUIView
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGPoint
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGRectZero
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.UIEdgeInsetsMake
import platform.UIKit.UIEvent
import platform.UIKit.UINavigationController
import platform.UIKit.UITabAccessory
import platform.UIKit.UITabBarController
import platform.UIKit.UITraitCollection
import platform.UIKit.UIView
import platform.UIKit.UIViewAnimationOptionAllowUserInteraction
import platform.UIKit.UIViewAnimationOptionBeginFromCurrentState
import platform.UIKit.UIViewAnimationOptionOverrideInheritedDuration
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth
import platform.UIKit.additionalSafeAreaInsets
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.WeakReference

/**
 * [NativeTabs]' `bottomAccessory` as declared in the host composition: the app's content, the
 * [NativeNavigationFrame] providers it runs in, and the host's holder of its saveable state.
 */
internal data class BottomAccessoryContent(
    val content: @Composable (NativeAccessoryPlacement) -> Unit,
    val frame: NativeScreenFrame?,
    val stateHolder: SaveableStateHolder,
    val height: NativeAccessoryHeight = NativeAccessoryHeight.System,
)

/**
 * The tab bar's bottom accessory (iOS 26+, docs/architecture.md 6.12): one `UITabAccessory` and one
 * content view for the lifetime of the tabs, shown again after the app hides it with `null`.
 *
 * The content view hosts the app's content in its own composition, which Compose creates when the
 * view enters a window and disposes when it leaves (a full-screen cover, or `null`). Its
 * `rememberSaveable` state lives in the host composition's [BottomAccessoryContent.stateHolder], so
 * it survives that. UIKit tells the placement through the content view's traits.
 *
 * The tab bar shows it while the app declares one and the screen UIKit shows does not hide it
 * ([NativeTabBarController.screenHidesAccessory]).
 *
 * UIKit gives the content view a slot of a fixed height, whatever the view asks for. For a declared
 * height above it, [place] makes the content view itself higher than its slot. UIKit's glass takes
 * the content view's frame and corners; that is observed, not documented (27.3). The slot stays as
 * it is, so the rest is up to us: the screens' safe area and the touches above the slot.
 */
@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
internal class BottomAccessory {
    /** The last content declared: kept while the accessory is hidden, so it comes back unchanged. */
    private val declared = mutableStateOf<BottomAccessoryContent?>(null)
    private val placement = mutableStateOf(NativeAccessoryPlacement.Expanded)

    /** Whether the app's latest declaration has an accessory (not `null`). */
    private var isDeclared = false

    private val composeView = WeakReference(this).let { accessory ->
        accessoryComposeView(declared, placement) { accessory.get()?.contentMeasured(it) }
    }
    private val accessoryView = AccessoryContentView(placement, composeView)

    /** The view UIKit lays out in the accessory. */
    val contentView: UIView get() = accessoryView

    private val accessory: UITabAccessory? = tabAccessoryIfAvailable(contentView)

    private val touches = AccessoryTouchView(WeakReference(contentView))

    /** Whether a height above the system's was ever declared: until then UIKit alone sizes the view. */
    private var sizesContentView = false

    /** UIKit lays the tab bar out for the new height before the content view takes it. */
    private var changingHeight = false

    private var owner: WeakReference<NativeTabBarController>? = null

    /** The content's own height in pt, with [NativeAccessoryHeight.Content] once it is laid out. */
    private var measuredHeight: Double? = null

    /** The height to show in pt, or `null` for the system's. */
    private var height: Double? = null

    /** Whether a height was shown: the first one of the content is not animated. */
    private var hasShownHeight = false

    /** Whether the app asks for more than the system's height. */
    val isTall: Boolean get() = isDeclared && (height ?: 0.0) > slotHeight

    private val slotHeight: Double
        get() = contentView.superview?.bounds?.useContents { size.height }?.takeIf { it > 0.0 } ?: SystemHeight

    fun update(tabs: NativeTabBarController, content: BottomAccessoryContent?, animated: Boolean) {
        accessoryView.onLayout = WeakReference(tabs).let { controller -> { controller.get()?.placeAccessory() } }
        owner = WeakReference(tabs)
        val previous = height
        if (content != null) declared.value = content
        isDeclared = content != null
        height = when (val declaration = declared.value?.height) {
            null, NativeAccessoryHeight.System -> null
            is NativeAccessoryHeight.Fixed -> declaration.height.takeIf { it.isSpecified }?.value?.toDouble()
            // The last height until the content is measured.
            NativeAccessoryHeight.Content -> measuredHeight ?: height
        }
        if (declared.value?.height != NativeAccessoryHeight.Content) {
            measuredHeight = null
            if (isDeclared) hasShownHeight = true
        }
        apply(tabs, animated)
        // An accessory that comes or goes takes its height at once, in UIKit's animation.
        if (height != previous) changeHeight(tabs, animated)
    }

    /** After Compose's layout, which the change of height would run again. */
    private fun contentMeasured(measured: Double) = dispatch_async(dispatch_get_main_queue()) {
        if (declared.value?.height != NativeAccessoryHeight.Content) return@dispatch_async
        val animated = hasShownHeight
        hasShownHeight = true
        measuredHeight = measured
        if (height == measured) return@dispatch_async
        height = measured
        // Taken off the tab bar, it takes the height as it comes back.
        owner?.get()?.takeIf { it.hasBottomAccessory }?.let { changeHeight(it, animated) }
    }

    /** Attaches or takes off the accessory as the declaration and the shown screen ask. */
    fun apply(tabs: NativeTabBarController, animated: Boolean) {
        val shown = tabs.hasBottomAccessory
        tabs.setBottomAccessoryIfAvailable(accessory.takeIf { isDeclared && !tabs.screenHidesAccessory }, animated)
        if (shown == tabs.hasBottomAccessory) return
        tabs.bottomAccessoryChanged()
        tabs.onAccessoryChanged?.invoke()
        if (animated) animate { place(tabs) } else place(tabs)
    }

    /**
     * Moves to the declared height. A minimized tab bar expands first
     * ([NativeTabBarController.onAccessoryChanged]): UIKit then puts the slot in its new place
     * without animation, so the content view starts again from where it was on screen. That is
     * where the tabs appear, so they fade in once it has left. The safe area changes without
     * animation too, and the shown screen's content follows it in this one.
     */
    private fun changeHeight(tabs: NativeTabBarController, animated: Boolean) {
        val animates = animated && !UIAccessibilityIsReduceMotionEnabled()
        val change = {
            val wasInline = contentView.traitCollection.accessoryPlacement == NativeAccessoryPlacement.Inline
            val previous = contentView.convertRect(contentView.bounds, toView = tabs.view)
            changingHeight = true
            tabs.followSafeArea {
                tabs.onAccessoryChanged?.invoke()
                tabs.view.layoutIfNeeded()
            }
            changingHeight = false
            val slot = contentView.superview
            val expandsTabBar = animates && wasInline && tabs.hasTallAccessory && !tabs.tabBarHidden && slot != null
            val tabBarAlpha = tabs.tabBar.alpha
            if (expandsTabBar) {
                UIView.performWithoutAnimation {
                    contentView.setFrame(slot.convertRect(previous, fromView = tabs.view))
                    tabs.tabBar.alpha = 0.0
                }
            }
            place(tabs)
            if (expandsTabBar) {
                UIView.animateWithDuration(
                    duration = 0.2,
                    delay = 0.15,
                    options = UIViewAnimationOptionAllowUserInteraction or UIViewAnimationOptionOverrideInheritedDuration,
                    animations = { tabs.tabBar.alpha = tabBarAlpha },
                    completion = null,
                )
            }
            tabs.view.layoutIfNeeded()
        }
        if (animates) animate(change) else change()
    }

    /**
     * Gives the content view its height, upwards from its slot, and the screens the same space.
     * Called again whenever UIKit lays the accessory or the tab bar controller out, in the animation
     * it runs then, if any.
     */
    fun place(tabs: NativeTabBarController) {
        if (isTall) sizesContentView = true
        if (!sizesContentView || changingHeight) return
        val slot = contentView.superview
        val attached = tabs.hasBottomAccessory && slot != null
        // The content view's part above the slot, and the screens' (which UIKit also keeps in a push).
        var extra = 0.0
        var inset = 0.0
        if (attached) {
            val (width, slotHeight) = slot.bounds.useContents { size.width to size.height }
            if (width <= 0.0 || slotHeight <= 0.0) return
            if (isTall) {
                val bottom = slot.convertRect(slot.bounds, toView = tabs.view).useContents { origin.y + size.height }
                val available = bottom - tabs.view.safeAreaInsets.useContents { top }
                inset = (minOf(height ?: 0.0, available) - slotHeight).coerceAtLeast(0.0)
                // A screen that hides the tab bar shows the accessory inline: at the system's height.
                if (!tabs.tabBarHidden) extra = inset
            }
            accessoryView.fillSlot(width, slotHeight, extra)
        }
        touches.update(tabs.view, isNeeded = extra > 0.0)
        tabs.setAccessoryInset(inset)
    }

    /** Takes the accessory off the tab bar, which disposes its composition. */
    fun remove(tabs: NativeTabBarController) {
        isDeclared = false
        tabs.setBottomAccessoryIfAvailable(null, animated = false)
        place(tabs)
    }

    companion object {
        /** UIKit's height of the slot (27.3), until the view is in it. */
        const val SystemHeight = 48.0

        /** Half the system's height, as UIKit rounds the accessory at that height. */
        const val CornerRadius = SystemHeight / 2

        /** A spring that goes on from where the views are, so a change of mind turns around smoothly. */
        fun animate(changes: () -> Unit) = UIView.animateWithSpringDuration(
            duration = 0.4,
            bounce = 0.0,
            initialSpringVelocity = 0.0,
            delay = 0.0,
            options = UIViewAnimationOptionAllowUserInteraction or UIViewAnimationOptionBeginFromCurrentState,
            animations = changes,
            completion = null,
        )
    }
}

/**
 * Hands the touches above the accessory's slot to its content view: UIKit's views stop at the slot.
 * Over the tab bar controller's view; everything else goes through it.
 */
@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
private class AccessoryTouchView(private val target: WeakReference<UIView>) : UIView(frame = CGRectZero.readValue()) {
    init {
        autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
    }

    fun update(parent: UIView, isNeeded: Boolean) {
        if (!isNeeded) {
            removeFromSuperview()
        } else if (parent.subviews.lastOrNull() != this) {
            setFrame(parent.bounds)
            parent.addSubview(this)
        }
    }

    override fun hitTest(point: CValue<CGPoint>, withEvent: UIEvent?): UIView? {
        val view = target.get()?.takeIf { it.window != null } ?: return null
        return view.hitTest(convertPoint(point, toView = view), withEvent)
    }
}

private const val AccessoryStateKey = "zone.ien.navite.bottomAccessory"

/**
 * The content's composition. It captures the states only, not a view: the view retains its
 * composition, and a reference back would keep both alive.
 */
@OptIn(ExperimentalComposeUiApi::class)
private fun accessoryComposeView(
    declared: State<BottomAccessoryContent?>,
    placement: State<NativeAccessoryPlacement>,
    onContentHeight: (Double) -> Unit,
): UIView = ComposeUIView(configure = { opaque = false }) {
    val accessory = declared.value
    if (accessory != null) {
        val density = LocalDensity.current.density
        val modifier = if (accessory.height == NativeAccessoryHeight.Content) {
            Modifier
                .fillMaxSize()
                .wrapContentHeight(Alignment.Top, unbounded = true)
                .onSizeChanged { onContentHeight(it.height / density.toDouble()) }
                .heightIn(min = BottomAccessory.SystemHeight.dp)
        } else {
            Modifier
        }
        val content: @Composable () -> Unit = {
            Box(modifier, propagateMinConstraints = true) {
                accessory.stateHolder.SaveableStateProvider(AccessoryStateKey) { accessory.content(placement.value) }
            }
        }
        accessory.frame?.Provide(content) ?: content()
    }
}

/** The view UIKit sizes and places as the accessory. Its traits tell where UIKit shows it. */
@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
private class AccessoryContentView(
    private val placement: MutableState<NativeAccessoryPlacement>,
    content: UIView,
) : UIView(frame = CGRectZero.readValue()) {
    /** At the system's height only, UIKit's own shape stays. */
    private var hasOwnCorners = false

    /** Called when UIKit put the view into its slot or laid it out. */
    var onLayout: (() -> Unit)? = null

    init {
        content.setFrame(bounds)
        content.autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
        addSubview(content)
    }

    /** Fills the slot and [extra] points above it. The content follows with its autoresizing mask. */
    fun fillSlot(width: Double, slotHeight: Double, extra: Double) {
        if (extra > 0.0 && !hasOwnCorners) {
            hasOwnCorners = true
            clipsToBounds = true
            // Not animated: the corners would start square.
            UIView.performWithoutAnimation { setCornerRadiusIfAvailable(BottomAccessory.CornerRadius) }
        }
        val height = slotHeight + extra
        val current = frame.useContents { listOf(origin.x, origin.y, size.width, size.height) }
        if (current != listOf(0.0, -extra, width, height)) setFrame(CGRectMake(0.0, -extra, width, height))
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        onLayout?.invoke()
    }

    override fun didMoveToWindow() {
        super.didMoveToWindow()
        updatePlacement()
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun traitCollectionDidChange(previousTraitCollection: UITraitCollection?) {
        super.traitCollectionDidChange(previousTraitCollection)
        updatePlacement()
    }

    private fun updatePlacement() {
        // Out of the tab bar (e.g. while UIKit takes it off), it keeps its last layout rather than
        // switching to the expanded one in the space of the inline one.
        val current = traitCollection.accessoryPlacement ?: return
        if (placement.value != current) placement.value = current
    }
}

/**
 * [NativeTabs]' tab bar controller. With a bottom accessory (iOS 26+), UIKit keeps the accessory
 * above the home indicator on screens that hide the tab bar, so their bottom inset is the stack's
 * safe area rather than the window's. This controller remembers that inset, so a screen pushed
 * while the tab bar is still visible starts with it.
 */
@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
internal class NativeTabBarController : UITabBarController(nibName = null, bundle = null) {
    private var hiddenTabBarInset: Pair<Pair<Double, Double>, Double>? = null

    /** The app's accessory, created with its first declaration (iOS 26+). */
    var accessory: BottomAccessory? = null

    /**
     * Whether the screen UIKit shows on the selected tab hides the accessory ([nativeScreen]
     * `hidesBottomAccessory`). That screen sets it as it appears, so a pop shows the accessory
     * again as it starts, before the app's back stack changes.
     */
    var screenHidesAccessory: Boolean = false
        private set

    /** The tabs' own stacks, whose screens keep clear of the accessory. */
    var stacks: () -> List<UINavigationController> = { emptyList() }

    /** Called when the accessory comes, goes or changes its height: the tab bar depends on it. */
    var onAccessoryChanged: (() -> Unit)? = null

    /** Whether an accessory above the system's height is attached: the tab bar stays expanded for it. */
    val hasTallAccessory: Boolean get() = hasBottomAccessory && accessory?.isTall == true

    fun placeAccessory() {
        accessory?.place(this)
    }

    /**
     * The accessory's height above its slot, which UIKit's safe area leaves out. On the screens
     * that show the tab bar: on this controller it would move the tab bar too, and on a stack it
     * would move the screens that hide the tab bar during a push or a pop.
     */
    fun setAccessoryInset(extra: Double) = stacks().forEach { navigation ->
        var hidesTabBar = false
        navigation.viewControllers.forEachIndexed { index, controller ->
            val screen = controller as? ComposeScreenController ?: return@forEachIndexed
            if (index > 0 && screen.hidesTabBar) hidesTabBar = true
            val inset = if (hidesTabBar) 0.0 else extra
            if (screen.additionalSafeAreaInsets.useContents { bottom } != inset) {
                screen.additionalSafeAreaInsets = UIEdgeInsetsMake(0.0, 0.0, inset, 0.0)
            }
        }
    }

    /** Runs [change], and the content of the screen UIKit shows follows the safe area it changes. */
    fun followSafeArea(change: () -> Unit) {
        val screen = (selectedViewController as? UINavigationController)?.topViewController as? ComposeScreenController
        if (screen != null) screen.followSafeArea(change) else change()
    }

    /** The accessory changes its height with the tab bar: in the transition that hides or shows it. */
    override fun setTabBarHidden(hidden: Boolean, animated: Boolean) {
        super.setTabBarHidden(hidden, animated)
        if (animated && UIView.inheritedAnimationDuration <= 0.0) BottomAccessory.animate { placeAccessory() } else placeAccessory()
    }

    /** Called by a screen as it appears, before its first layout. */
    fun setScreenHidesAccessory(hides: Boolean, animated: Boolean) {
        if (screenHidesAccessory != hides) {
            screenHidesAccessory = hides
            accessory?.apply(this, animated)
        }
        placeAccessory()
    }

    /**
     * The bottom inset of [navigation]'s screens that hide the tab bar while a bottom accessory is
     * shown, or `null` without an accessory (the window's safe area then) or before it is known.
     */
    fun bottomInsetWithHiddenTabBar(navigation: UINavigationController): Double? {
        if (!hasBottomAccessory) return null
        val view = navigation.viewIfLoaded ?: return null
        val size = view.bounds.useContents { size.width to size.height }
        if (tabBarHidden && selectedViewController == navigation) {
            val bottom = view.safeAreaInsets.useContents { bottom }
            hiddenTabBarInset = size to bottom
            return bottom
        }
        return hiddenTabBarInset?.takeIf { it.first == size }?.second
    }

    /**
     * UIKit places the accessory between the ends of a minimized tab bar by the direction of the
     * view that holds both. It has to be the tab bar's, which [showTabs] can reverse: otherwise
     * the accessory gets a negative width and lands past the edge of the screen (27.3). The
     * accessory's own content keeps its direction.
     */
    override fun viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        placeAccessory()
        val container = tabBar.superview?.takeIf { it != view } ?: return
        val direction = tabBar.semanticContentAttribute
        if (container.semanticContentAttribute != direction) container.semanticContentAttribute = direction
    }

    /** Called when the traits change, e.g. as an iPhone Duo's bars become vertical. */
    var onTraitsChanged: (() -> Unit)? = null

    override fun traitCollectionDidChange(previousTraitCollection: UITraitCollection?) {
        super.traitCollectionDidChange(previousTraitCollection)
        onTraitsChanged?.invoke()
    }

    fun bottomAccessoryChanged() {
        hiddenTabBarInset = null
        viewIfLoaded?.setNeedsLayout()
    }
}
