@file:Suppress("DEPRECATION")

package zone.ien.navite

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.LocalSystemTheme
import androidx.compose.ui.SystemTheme
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalPlatformWindowInsets
import androidx.compose.ui.platform.PlatformInsets
import androidx.compose.ui.platform.PlatformWindowInsets
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import androidx.navigation3.runtime.NavEntry
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRect
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSize
import platform.UIKit.NSDirectionalRectEdgeAll
import platform.UIKit.NSDirectionalRectEdgeBottom
import platform.UIKit.UIEdgeInsetsMake
import platform.UIKit.UITabBar
import platform.UIKit.UITabBarController
import platform.UIKit.UITabBarItem
import platform.UIKit.UINavigationController
import platform.UIKit.UINavigationItemLargeTitleDisplayMode
import platform.UIKit.UITransitionContextFromViewControllerKey
import platform.UIKit.UITransitionContextToViewControllerKey
import platform.UIKit.UIUserInterfaceIdiomPad
import platform.UIKit.UIUserInterfaceSizeClassRegular
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.UIKit.UIViewControllerTransitionCoordinatorProtocol
import platform.UIKit.accessibilityElementsHidden
import platform.UIKit.addChildViewController
import platform.UIKit.additionalSafeAreaInsets
import platform.UIKit.didMoveToParentViewController
import platform.UIKit.hidesBottomBarWhenPushed
import platform.UIKit.navigationController
import platform.UIKit.navigationItem
import platform.UIKit.tabBarController
import platform.UIKit.transitionCoordinator
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.WeakReference

/**
 * A view controller that shows Compose [content] as one screen of a `UINavigationController`.
 *
 * The system navigation bar tracks the screen's content: connect the primary vertical scroll
 * container with [rememberNativeScroll] and the large title collapses with the scroll, the bar
 * switches to its scrolled appearance and (iOS 26+) applies the scroll edge effect. Screens that
 * do not scroll apply [nativeContentPadding] instead.
 *
 * Bar items declared with [NativeBarItems] inside [content] become this screen's native
 * navigation bar items and toolbar. The title can also be set on the returned controller's
 * `navigationItem`. Navigation 3 apps use [NativeNavigationViewController], which creates these
 * per entry.
 */
public fun ComposeScreenViewController(content: @Composable () -> Unit): UIViewController =
    ComposeScreenController(content)

@OptIn(ExperimentalForeignApi::class, InternalComposeUiApi::class, ExperimentalNativeApi::class)
internal class ComposeScreenController(
    content: @Composable () -> Unit,
    private val onWillAppear: () -> Unit = {},
) : UIViewController(nibName = null, bundle = null) {

    private val proxy = ScrollProxy(
        tabBarExpandsAtBottom = { tabBarController?.minimizesOnScrollUp == true },
        setTabBarScrollView = { setContentScrollView(it, forEdge = NSDirectionalRectEdgeBottom) },
        onAdjustedInsetChange = ::movesWithSafeArea,
        screenBottomInset = ::screenBottomInset,
    )
    private val barState = NativeBarState()

    /** Reads UIKit's reserved regions of the Compose view (iOS 27.1+): [currentNativeFold]. */
    private val reservedRegions = if (reservedRegionsAvailable) ReservedRegionsProbe() else null
    val bar = NativeBarApplier(this)
    val backHandling = NativeBackHandling(this)
    private val bottomBar = WeakReference(this).let { screen ->
        ScreenBottomBar(proxy) { screen.get()?.bottomBarHeightChanged() }
    }
    private val keyboardInset = WeakReference(this).let { screen ->
        KeyboardInset(
            proxy = proxy,
            isCovered = { screen.get()?.isCoveredByModal == true },
            bottomBarHeight = { screen.get()?.bottomBar?.height ?: 0.0 },
            onFollowsChange = { follows -> screen.get()?.bottomBar?.followsKeyboard = follows },
        )
    }

    private fun bottomBarHeightChanged() {
        keyboardInset.applyInset()
    }

    /** 엔트리의 탭 바 숨김 요청. 제목 전환과 독립적으로 반영한다. */
    var hidesTabBar: Boolean = false

    /** The entry hides the tab bar's bottom accessory while this screen is shown (iOS 26+). */
    var hidesBottomAccessory: Boolean = false
    var hidesNavigationBar by mutableStateOf<Boolean?>(null)

    /**
     * The bottom inset of a screen that hides the tab bar (`null` otherwise): the home indicator,
     * or (iOS 26+) the space UIKit keeps for the tab bar's bottom accessory, which stays on screen.
     */
    internal var bottomInsetWithoutTabBar by mutableStateOf<Double?>(null)
        private set
    private var visibleTabBarLayout: VisibleTabBarLayout? = null

    /** The tab bar controller of this screen's stack. A modal's screens have none: it covers the tab bar. */
    private val ownTabBarController: UITabBarController?
        get() = if (navigationController is ModalNavigationController) null else tabBarController

    private fun tabBarHiddenForScreen(controllers: List<*>): Boolean {
        val index = controllers.indexOf(this)
        return index > 0 && controllers.subList(1, index + 1).any { controller ->
            val screen = controller as UIViewController
            (screen as? ComposeScreenController)?.hidesTabBar == true || screen.hidesBottomBarWhenPushed
        }
    }

    private fun updateBottomInset() {
        val controllers = navigationController?.viewControllers ?: return
        // UIKit removes the outgoing controller from the stack before an animated pop ends.
        if (this !in controllers) return
        val tabs = ownTabBarController
        val navigation = navigationController
        bottomInsetWithoutTabBar =
            if (tabs != null && navigation != null && tabBarHiddenForScreen(controllers)) {
                (tabs as? NativeTabBarController)?.bottomInsetWithHiddenTabBar(navigation) ?: run {
                    val window = viewIfLoaded?.window ?: tabs.viewIfLoaded?.window
                    window?.safeAreaInsets?.useContents { bottom }
                }
            } else {
                null
            }
    }

    /**
     * The keyboard's overlap with this screen in pt as Compose animates it with the keyboard (the
     * `ime` inset), read in the same frame as Compose's own focus offset reads it. Set by the
     * composition.
     */
    private var animatedKeyboardOverlap: () -> Double = { 0.0 }

    /**
     * The content's bottom padding. The scroll view's inset ([adjustedBottom]) takes the keyboard's
     * final frame at once (scroll range); the padding takes the keyboard as it moves instead, so a
     * bar at the bottom of the content rides on the keyboard (docs/architecture.md 6.5). A
     * [NativeBottomBar] on the keyboard adds its height.
     */
    private fun screenBottomInset(adjustedBottom: Double): Double {
        val keyboard = if (keyboardInset.usesAnimatedOverlap) animatedKeyboardOverlap() else 0.0
        return belowBottomBar(adjustedBottom, keyboard) + bottomBar.height
    }

    /** The bottom inset below a [NativeBottomBar]: the keyboard, or the bars and the home indicator. */
    private fun belowBottomBar(adjustedBottom: Double, keyboard: Double): Double {
        val withoutKeyboard = adjustedBottom - proxy.scrollView.contentInset.useContents { bottom }
        val homeIndicator = bottomInsetWithoutTabBar ?: return maxOf(withoutKeyboard, keyboard)
        val navigation = navigationController
        val toolbar = navigation?.toolbar?.takeIf { !navigation.toolbarHidden && it.window != null }
        val toolbarInset = when {
            // The floating toolbar (iOS 26+) is not in the window; this screen's safe area includes it.
            navigation?.showsFloatingToolbar == true -> withoutKeyboard
            toolbar == null -> 0.0
            else -> {
                val viewportBottom = view.convertRect(view.bounds, toView = null).useContents { origin.y + size.height }
                val toolbarTop = toolbar.convertRect(toolbar.bounds, toView = null).useContents { origin.y }
                viewportBottom - toolbarTop
            }
        }
        return maxOf(homeIndicator, keyboard, toolbarInset)
    }

    fun updateNavigationBarVisibility(animated: Boolean) {
        val hidden = hidesNavigationBar ?: return
        val navigation = navigationController ?: return
        if (navigation.navigationBarHidden != hidden) navigation.setNavigationBarHidden(hidden, animated)
    }

    fun updateTabBarVisibility(animated: Boolean, onlyIfSelected: Boolean = false) {
        val navigation = navigationController ?: return
        val tabs = ownTabBarController ?: return
        if (onlyIfSelected && tabs.selectedViewController != navigation) return
        val controllers = navigation.viewControllers
        if (this !in controllers) return
        // The screen UIKit shows decides whether the accessory is attached, before the tab bar: a pop
        // back to a screen that shows it starts with it, so the tab bar comes back laid out for it.
        (tabs as? NativeTabBarController)?.setScreenHidesAccessory(hidesBottomAccessory, animated)
        updateBottomInset()
        val hidden = tabBarHiddenForScreen(controllers)
        val usesTopTabBar = tabs.usesTopTabBar
        if (tabBarTransitionPending) return
        val transition = navigation.transitionCoordinator
        val outgoing = transition?.viewControllerForKey(UITransitionContextFromViewControllerKey)
            as? ComposeScreenController
        val returningFromHiddenTabBar = !usesTopTabBar && animated && !hidden &&
            outgoing?.let { it.hidesTabBar || it.hidesBottomBarWhenPushed || it.bottomInsetWithoutTabBar != null } == true
        if (tabs.tabBarHidden == hidden && !returningFromHiddenTabBar) return
        if ((animated || usesTopTabBar) && transition != null) {
            val destination = transition.viewControllerForKey(UITransitionContextToViewControllerKey)
            if (destination != null && destination != this) return

            tabBarTransitionPending = true
            if (usesTopTabBar) {
                val queued = transition.animateAlongsideTransition(
                    animation = if (hidden) {
                        { _ -> tabs.setTabBarHidden(true, animated = true) }
                    } else {
                        null
                    },
                    completion = { context ->
                        tabBarTransitionPending = false
                        val cancelled = context?.isCancelled() == true
                        if (tabs.selectedViewController == navigation && (cancelled || navigation.topViewController == this)) {
                            val finalHidden = if (cancelled) !hidden else hidden
                            if (tabs.tabBarHidden != finalHidden) {
                                tabs.setTabBarHidden(finalHidden, animated = !cancelled)
                            }
                        }
                    },
                )
                if (queued) return
                tabBarTransitionPending = false
                tabs.setTabBarHidden(hidden, animated = true)
                return
            }
            if (tabBarTransitionsInPlace) {
                transitionTabBarInPlace(tabs, navigation, transition, hidden)
            } else {
                transitionTabBarWithScreen(tabs, navigation, transition, hidden)
            }
            return
        }
        if (tabs.tabBarHidden != hidden) tabs.setTabBarHidden(hidden, animated && (usesTopTabBar || !hidden))
    }

    /**
     * iOS 26 and later: the tab bar stays in place and fades with the transition, and a bottom
     * accessory moves with it, as UIKit does for `hidesBottomBarWhenPushed` (27.3, plain UIKit
     * control). Both screens keep their safe areas meanwhile.
     *
     * The tab bar changes in the transition's animations, which this screen registers as it
     * appears ([viewWillAppear]). Registered on a later main queue turn, the tab bar and the
     * accessory change only once the transition ends (27.3).
     */
    private fun transitionTabBarInPlace(
        tabs: UITabBarController,
        navigation: UINavigationController,
        transition: UIViewControllerTransitionCoordinatorProtocol,
        hidden: Boolean,
    ) {
        val change = {
            if (tabs.tabBarHidden != hidden) tabs.setTabBarHidden(hidden, animated = true)
            if (hidden) {
                // With a bottom accessory, the stack's safe area now tells this screen's inset.
                UIView.performWithoutAnimation {
                    tabs.view.layoutIfNeeded()
                    updateBottomInset()
                }
            }
        }
        val queued = transition.animateAlongsideTransition(
            animation = { _ -> change() },
            completion = { context ->
                tabBarTransitionPending = false
                if (tabs.selectedViewController == navigation) {
                    val cancelled = context?.isCancelled() == true
                    val top = navigation.topViewController as? ComposeScreenController
                    // A cancelled pop leaves the outgoing screen on top: its choices again.
                    val finalHidden = top?.tabBarHiddenForScreen(navigation.viewControllers)
                        ?: if (cancelled) !hidden else hidden
                    if (cancelled && tabs.tabBarHidden != finalHidden) {
                        // UIKit ran the change back on screen, but the tab bar keeps it: set the screen's
                        // state at once, or the tab bar and the accessory flash in it and animate back
                        // (27.3 plain UIKit control, presentation layers).
                        UIView.performWithoutAnimation {
                            tabs.setTabBarHidden(finalHidden, animated = false)
                            tabs.view.layoutIfNeeded()
                            top?.updateBottomInset()
                        }
                    }
                    // After the tab bar: an accessory the screen hides leaves from where it is on screen
                    // (before, it rose over the screen as it left, 27.3 example Row 5).
                    if (top != null) {
                        (tabs as? NativeTabBarController)?.setScreenHidesAccessory(top.hidesBottomAccessory, animated = true)
                    }
                    if (tabs.tabBarHidden != finalHidden) tabs.setTabBarHidden(finalHidden, animated = true)
                }
            },
        )
        // The transition already ended: its final state.
        if (!queued) {
            tabBarTransitionPending = false
            change()
        }
    }

    /**
     * Below iOS 26: the tab bar moves with the screen that shows it, as UIKit does for
     * `hidesBottomBarWhenPushed` (18.5, plain UIKit control). On a push the outgoing screen carries
     * a copy of the tab bar, on a pop the returning screen does, and the real tab bar stays hidden
     * until the transition ends. The screen with the copy keeps the tab bar's space in its safe
     * area meanwhile, so its content does not move.
     */
    private fun transitionTabBarWithScreen(
        tabs: UITabBarController,
        navigation: UINavigationController,
        transition: UIViewControllerTransitionCoordinatorProtocol,
        hidden: Boolean,
    ) {
        val tabBarScreen = if (hidden) {
            transition.viewControllerForKey(UITransitionContextFromViewControllerKey) as? ComposeScreenController
        } else {
            this
        }
        val originalInsets = tabBarScreen?.additionalSafeAreaInsets
        var transitionTabBar: UIView? = null
        // The copy moves with the screen. It needs no alongside animation.
        UIView.performWithoutAnimation {
            val viewportSize = navigation.view.bounds.useContents { size.width to size.height }
            if (hidden && tabBarScreen != null) {
                tabBarScreen.visibleTabBarLayout = VisibleTabBarLayout(
                    viewportSize = viewportSize,
                    bottom = tabBarScreen.view.safeAreaInsets.useContents { bottom },
                    frame = tabs.tabBar.convertRect(tabs.tabBar.bounds, toView = navigation.view),
                )
            }
            val visibleLayout = tabBarScreen?.visibleTabBarLayout?.takeIf { it.viewportSize == viewportSize }
            val viewport = tabBarScreen?.proxy?.pinnedView
            if (viewport != null) {
                val bar = tabs.tabBar
                val frame = visibleLayout?.frame ?: bar.bounds.useContents {
                    val (width, height) = viewportSize
                    CGRectMake((width - size.width) / 2.0, height - size.height, size.width, size.height)
                }
                transitionTabBar = bar.transitionCopy(frame)?.also { copy ->
                    viewport.addSubview(copy)
                    copy.layoutIfNeeded()
                }
            }
            if ((hidden || transitionTabBar != null) && !tabs.tabBarHidden) {
                tabs.setTabBarHidden(true, animated = false)
                tabs.view.layoutIfNeeded()
            }
            if (hidden) updateBottomInset()
            if (visibleLayout != null && originalInsets != null) {
                val hiddenBottom = tabBarScreen.view.safeAreaInsets.useContents { bottom }
                val reserve = (visibleLayout.bottom - hiddenBottom).coerceAtLeast(0.0)
                tabBarScreen.additionalSafeAreaInsets = originalInsets.useContents {
                    UIEdgeInsetsMake(top, left, bottom + reserve, right)
                }
            }
        }
        val finish = { cancelled: Boolean ->
            tabBarTransitionPending = false
            val selected = tabs.selectedViewController == navigation
            val top = navigation.topViewController as? ComposeScreenController
            val finalHidden = if (cancelled) !hidden else top?.tabBarHiddenForScreen(navigation.viewControllers) ?: hidden
            UIView.performWithoutAnimation {
                if (selected) tabs.setTabBarHidden(finalHidden, animated = false)
                if (tabBarScreen != null && originalInsets != null) {
                    tabBarScreen.additionalSafeAreaInsets = originalInsets
                }
                transitionTabBar?.removeFromSuperview()
            }
            if (selected && !tabs.tabBarHidden) tabBarScreen?.visibleTabBarLayout = null
        }
        val queued = transition.animateAlongsideTransition(
            animation = null,
            completion = { context -> finish(context?.isCancelled() == true) },
        )
        // The transition already ended: its final state, at once.
        if (!queued) finish(false)
    }

    /** iPad's tab bar at the top (regular width): UIKit's own show and hide animations. */
    private val UITabBarController.usesTopTabBar: Boolean
        get() = traitCollection.userInterfaceIdiom == UIUserInterfaceIdiomPad &&
            traitCollection.horizontalSizeClass == UIUserInterfaceSizeClassRegular

    private var tabBarTransitionPending = false
    private var appearance = 0L

    private class VisibleTabBarLayout(
        val viewportSize: Pair<Double, Double>,
        val bottom: Double,
        val frame: CValue<CGRect>,
    )

    private fun UITabBar.transitionCopy(frame: CValue<CGRect>): UITabBar? {
        val originalItems = items.orEmpty().filterIsInstance<UITabBarItem>()
        if (originalItems.isEmpty()) return null
        val selectedIndex = originalItems.indexOf(selectedItem)
        val copiedItems = originalItems.map { item ->
            UITabBarItem(title = item.title, image = item.image, selectedImage = item.selectedImage).apply {
                badgeValue = item.badgeValue
                badgeColor = item.badgeColor
                enabled = item.enabled
                imageInsets = item.imageInsets
                titlePositionAdjustment = item.titlePositionAdjustment
            }
        }
        return UITabBar(frame).apply {
            userInteractionEnabled = false
            accessibilityElementsHidden = true
            tintColor = this@transitionCopy.tintColor
            unselectedItemTintColor = this@transitionCopy.unselectedItemTintColor
            standardAppearance = this@transitionCopy.standardAppearance
            scrollEdgeAppearance = this@transitionCopy.scrollEdgeAppearance
            itemPositioning = this@transitionCopy.itemPositioning
            itemWidth = this@transitionCopy.itemWidth
            itemSpacing = this@transitionCopy.itemSpacing
            setItems(copiedItems, animated = false)
            selectedItem = copiedItems.getOrNull(selectedIndex)
        }
    }

    private val composeController = ComposeUIViewController {
        val platformInsets = LocalPlatformWindowInsets.current
        val density = LocalDensity.current
        val bottom = bottomInsetWithoutTabBar
        val screenInsets = remember(platformInsets, density, bottom) {
            if (bottom == null) platformInsets
            else ScreenWindowInsets(platformInsets, with(density) { bottom.dp.roundToPx() })
        }
        SideEffect {
            val ime = platformInsets.ime
            animatedKeyboardOverlap = { ime.bottom / density.density.toDouble() }
        }
        CompositionLocalProvider(
            LocalPlatformWindowInsets provides screenInsets,
            LocalNativeScreenProvidable provides true,
            LocalNativeFloatingActionButtonHost provides UIKitFloatingActionButton,
            LocalNativeBottomBarHost provides bottomBar,
            LocalNativeNavigationBarHiddenProvidable provides (hidesNavigationBar == true),
            LocalNativeScrollHost provides proxy,
            LocalNativeBarState provides barState,
            LocalNativeReservedRegions provides reservedRegions?.regions,
            // Back handlers of the content register with this screen's dispatcher, which routes
            // native back to them (NativeBackHandling), instead of Compose Multiplatform's.
            LocalNavigationEventDispatcherOwner provides backHandling.dispatcherOwner,
        ) {
            bottomBar.ProvideScreenFocus(content)
            // Recorded after the content's effects, so NativeBarItems below registered first.
            SideEffect { bar.onComposed() }
        }
    }

    init {
        barState.listener = bar::apply
        barState.searchListener = bar::applySearch
        barState.subtitleListener = bar::applySubtitle
        barState.leadingLabelListener = bar::applyLeadingLabel
        bar.contentAtTop = { proxy.isAtTop }
        bar.layoutTopBarAtTop = proxy::layoutTopBarAtTop
    }

    override fun loadView() {
        view = proxy.scrollView
    }

    override fun viewDidLoad() {
        super.viewDidLoad()
        addChildViewController(composeController)
        proxy.scrollView.addSubview(composeController.view)
        composeController.didMoveToParentViewController(this)
        proxy.pinnedView = composeController.view
        reservedRegions?.install(composeController.view)
        bottomBar.install(proxy.scrollView)
        setContentScrollView(proxy.scrollView, forEdge = NSDirectionalRectEdgeAll)
    }

    /** A rotation or window resize is running. */
    private var changesSize = false

    override fun viewWillTransitionToSize(
        size: CValue<CGSize>,
        withTransitionCoordinator: UIViewControllerTransitionCoordinatorProtocol,
    ) {
        super.viewWillTransitionToSize(size, withTransitionCoordinator)
        changesSize = withTransitionCoordinator.animateAlongsideTransition(animation = null) { _ -> changesSize = false }
    }

    override fun viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        updateBottomInset()
        proxy.updateInsets()
        updateBottomBarInsets()
    }

    private fun updateBottomBarInsets(animated: Boolean = false) {
        proxy.scrollView.adjustedContentInset.useContents {
            bottomBar.setInsets(bottom = belowBottomBar(bottom, keyboard = 0.0), left = left, right = right, animated = animated)
        }
    }

    /**
     * As the tab bar minimizes or expands with a bottom accessory (iOS 26+), UIKit changes the safe
     * area inside its animation but lays this view out after it. Placed only then, a [NativeBottomBar]
     * jumps while the accessory still moves, as a view on the safe area guide does in plain UIKit
     * (27.3). Placed here, it moves in UIKit's animation, and the content's bottom padding follows it
     * (returns `true`). Push, pop and rotation place it as they lay out, and so do screens that hide
     * the tab bar: UIKit passes through another safe area in one frame as their pop is cancelled.
     */
    private fun movesWithSafeArea(): Boolean {
        if (UIView.inheritedAnimationDuration <= 0.0 || viewIfLoaded?.window == null) return false
        if (transitionCoordinator != null || bottomInsetWithoutTabBar != null || changesSize) return false
        updateBottomBarInsets(animated = true)
        return true
    }

    /** Runs [change], and the content follows the safe area it changes ([ScrollProxy.followInsets]). */
    fun followSafeArea(change: () -> Unit) = proxy.followInsets(change)

    override fun viewDidDisappear(animated: Boolean) {
        super.viewDidDisappear(animated)
        keyboardInset.stop()
    }

    override fun viewWillDisappear(animated: Boolean) {
        appearance++
        super.viewWillDisappear(animated)
    }

    override fun viewWillAppear(animated: Boolean) {
        super.viewWillAppear(animated)
        val currentAppearance = ++appearance
        updateBottomInset()
        updateNavigationBarVisibility(animated)
        if (animated) {
            val transition = navigationController?.transitionCoordinator
            val appearsInTransition = transition?.viewControllerForKey(UITransitionContextToViewControllerKey) == this
            if (tabBarTransitionsInPlace && appearsInTransition && ownTabBarController?.usesTopTabBar == false) {
                // iOS 26+: in the transition's animations, registered now (transitionTabBarInPlace).
                updateTabBarVisibility(animated = true)
            } else {
                // UIKit이 전환 코디네이터를 설치한 뒤 표시 상태를 동기화한다.
                dispatch_async(dispatch_get_main_queue()) {
                    if (appearance == currentAppearance) updateTabBarVisibility(animated = true)
                }
            }
        } else {
            updateTabBarVisibility(animated = false)
        }
        // The appearing screen decides whether the navigation controller's toolbar is shown
        // (also when an interactive pop is cancelled and this screen appears again).
        bar.updateToolbarVisibility(animated, onlyIfTop = false)
        navigationController?.let(NativeBackSwipe::install)
        backHandling.updateBackAction()
        keyboardInset.start()
        onWillAppear()
    }
}

// 상세 화면은 전환 중에도 탭 바를 제외한 하단 여백을 사용한다.
@OptIn(InternalComposeUiApi::class)
private class ScreenWindowInsets(
    delegate: PlatformWindowInsets,
    bottom: Int,
) : PlatformWindowInsets by delegate {
    override val navigationBars = delegate.navigationBars.withBottom(bottom)
    override val systemBars = delegate.systemBars.withBottom(bottom)

    private fun PlatformInsets.withBottom(value: Int): PlatformInsets = object : PlatformInsets by this {
        override val bottom: Int = value
    }
}

/**
 * One Navigation 3 entry shown as a native screen ([controller]).
 *
 * The entry (already decorated by the host composition) is rendered here, so decorator state
 * (saveable state, ViewModel store) and its pop clean-up keep Navigation 3 semantics: the entry's
 * content leaves composition when the screen is removed, and Navigation 3 then runs `onPop`.
 */
internal class EntryScreen(
    entry: NavEntry<*>,
    leases: ContentLeases,
    private val titleImages: TitleImages = TitleImages(),
    systemTheme: State<SystemTheme>? = null,
) {

    private val state = EntryScreenState(entry, leases)

    @OptIn(InternalComposeUiApi::class)
    val controller = ComposeScreenController(
        content = {
            if (systemTheme == null) {
                state.Content()
            } else {
                CompositionLocalProvider(LocalSystemTheme provides systemTheme.value) {
                    state.Content()
                }
            }
        },
        onWillAppear = state::appear,
    )

    val contentKey: Any get() = state.contentKey

    var entry: NavEntry<*>
        get() = state.entry
        set(value) {
            state.entry = value
            applyChrome()
        }

    /** One of [NativeTabs]' shared screens: it hides the tab bar whatever its metadata says. */
    var shared: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            applyChrome()
        }

    init {
        applyChrome()
    }

    /** Removed from the native stack for good: drop the content so Navigation 3 can clean up. */
    fun markRemoved() {
        state.remove()
    }

    private fun applyChrome() {
        val entry = state.entry
        controller.bar.baseTitle = entry.nativeTitle
        controller.bar.initialTrailing = entry.nativeInitialTrailing
        controller.bar.titleImage = titleImages[state.contentKey]
        controller.navigationItem.largeTitleDisplayMode = if (entry.nativeLargeTitle) {
            UINavigationItemLargeTitleDisplayMode.UINavigationItemLargeTitleDisplayModeAlways
        } else {
            UINavigationItemLargeTitleDisplayMode.UINavigationItemLargeTitleDisplayModeNever
        }
        controller.hidesTabBar = shared || entry.nativeHidesTabBar
        controller.hidesBottomAccessory = entry.nativeHidesBottomAccessory
    }
}

private class EntryScreenState(initialEntry: NavEntry<*>, private val leases: ContentLeases) {
    val id: Long = nextScreenId++
    val contentKey: Any = initialEntry.contentKey
    var entry: NavEntry<*> by mutableStateOf(initialEntry)
    private var removed by mutableStateOf(false)

    fun appear() {
        if (!removed) leases.acquire(contentKey, id)
    }

    fun remove() {
        removed = true
        leases.forget(contentKey, id)
    }

    @Composable
    fun Content() {
        if (removed || !leases.canCompose(contentKey, id)) return
        val current = entry
        DisposableEffect(contentKey) {
            leases.hold(contentKey, id)
            onDispose { leases.release(contentKey, id) }
        }
        current.Content()
    }

    private companion object {
        var nextScreenId = 0L
    }
}
