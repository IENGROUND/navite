package zone.ien.navite

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeUIView
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectZero
import platform.UIKit.UINavigationController
import platform.UIKit.UITabAccessory
import platform.UIKit.UITabBarController
import platform.UIKit.UITraitCollection
import platform.UIKit.UIView
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth

/**
 * [NativeTabs]' `bottomAccessory` as declared in the host composition: the app's content, the
 * [NativeNavigationFrame] providers it runs in, and the host's holder of its saveable state.
 */
internal data class BottomAccessoryContent(
    val content: @Composable (NativeAccessoryPlacement) -> Unit,
    val frame: NativeScreenFrame?,
    val stateHolder: SaveableStateHolder,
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
 */
internal class BottomAccessory {
    /** The last content declared: kept while the accessory is hidden, so it comes back unchanged. */
    private val declared = mutableStateOf<BottomAccessoryContent?>(null)
    private val placement = mutableStateOf(NativeAccessoryPlacement.Expanded)

    /** Whether the app's latest declaration has an accessory (not `null`). */
    private var isDeclared = false

    /** The view UIKit lays out in the accessory. */
    val contentView: UIView = AccessoryContentView(placement, accessoryComposeView(declared, placement))

    private val accessory: UITabAccessory? = tabAccessoryIfAvailable(contentView)

    fun update(tabs: NativeTabBarController, content: BottomAccessoryContent?, animated: Boolean) {
        if (content != null) declared.value = content
        isDeclared = content != null
        apply(tabs, animated)
    }

    /** Attaches or takes off the accessory as the declaration and the shown screen ask. */
    fun apply(tabs: NativeTabBarController, animated: Boolean) {
        val shown = tabs.hasBottomAccessory
        tabs.setBottomAccessoryIfAvailable(accessory.takeIf { isDeclared && !tabs.screenHidesAccessory }, animated)
        if (shown != tabs.hasBottomAccessory) tabs.bottomAccessoryChanged()
    }

    /** Takes the accessory off the tab bar, which disposes its composition. */
    fun remove(tabs: NativeTabBarController) = tabs.setBottomAccessoryIfAvailable(null, animated = false)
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
): UIView = ComposeUIView(configure = { opaque = false }) {
    val accessory = declared.value
    if (accessory != null) {
        val content: @Composable () -> Unit = {
            accessory.stateHolder.SaveableStateProvider(AccessoryStateKey) { accessory.content(placement.value) }
        }
        accessory.frame?.Provide(content) ?: content()
    }
}

/** The view UIKit sizes and places as the accessory. Its traits tell where UIKit shows it. */
@OptIn(ExperimentalForeignApi::class)
private class AccessoryContentView(
    private val placement: MutableState<NativeAccessoryPlacement>,
    content: UIView,
) : UIView(frame = CGRectZero.readValue()) {
    init {
        content.setFrame(bounds)
        content.autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
        addSubview(content)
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
@OptIn(ExperimentalForeignApi::class)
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

    fun setScreenHidesAccessory(hides: Boolean, animated: Boolean) {
        if (screenHidesAccessory == hides) return
        screenHidesAccessory = hides
        accessory?.apply(this, animated)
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
