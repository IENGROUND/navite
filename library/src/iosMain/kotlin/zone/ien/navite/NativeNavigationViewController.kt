@file:Suppress("DEPRECATION")

package zone.ien.navite

import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.LocalSystemTheme
import androidx.compose.ui.SystemTheme
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.uikit.LocalUIViewController
import androidx.compose.ui.unit.Density
import androidx.navigation3.runtime.NavEntry
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.WeakReference
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGRect
import platform.Foundation.NSData
import platform.Foundation.NSLog
import platform.Foundation.NSRunLoop
import platform.Foundation.NSRunLoopCommonModes
import platform.Foundation.NSTimer
import platform.Foundation.create
import platform.QuartzCore.CACurrentMediaTime
import platform.posix.memcpy
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.UIColor
import platform.UIKit.UIImage
import platform.UIKit.UITraitCollection
import platform.UIKit.UIScreen
import platform.UIKit.UINavigationController
import platform.UIKit.UITabBarController
import platform.UIKit.UITabBarControllerDelegateProtocol
import platform.UIKit.UISearchTab
import platform.UIKit.UITab
import platform.UIKit.UITabPlacementPinned
import platform.UIKit.UIView
import platform.UIKit.UIViewControllerTransitionCoordinatorProtocol
import platform.UIKit.UIViewController
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.systemBackgroundColor
import platform.UIKit.tabBarItem
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * Root view controller of a Navigation 3 app on iOS, using the native navigation controllers.
 *
 * [content] runs in a composition without UI that owns the navigation state. It creates the back
 * stacks (e.g. `rememberNavBackStack`) and declares the navigation with one [NativeStack]
 * (a single `UINavigationController`) or [NativeTabs] (`UITabBarController` with one
 * `UINavigationController` per tab) at a time. Each entry becomes a native screen; its content is
 * the entry's composable, and its navigation bar comes from [nativeScreen] metadata and
 * [NativeBarItems].
 *
 * [NativeStack] and [NativeTabs] are common code, so the app's root composable is usually the
 * same one Android uses: there it calls their `otherPlatforms` UI (`NavDisplay` in the app's
 * Material chrome), here it declares the native controllers and emits no UI.
 * ```
 * // commonMain
 * @Composable
 * fun App() {
 *     val backStack = rememberNavBackStack(config, Home)
 *     NativeStack(backStack, entryProvider = appEntryProvider(backStack)) { AppChrome() }
 * }
 *
 * // iosMain                                         // Android: setContent { App() }
 * fun MainViewController() = NativeNavigationViewController { App() }
 * ```
 *
 * **Theme**: every screen is its own composition, so composition locals provided around the
 * navigation here (e.g. `MaterialTheme`) do not reach the screens. Apply them per entry with a
 * `NavEntryDecorator` (`NavEntryDecorator { entry -> AppTheme { entry.Content() } }` in
 * `entryDecorators`): it runs inside each screen on iOS and inside `NavDisplay` elsewhere.
 *
 * **Switching the root**: which [NativeStack] or [NativeTabs] is declared may change, e.g. from a
 * sign-in flow to the main tabs:
 * ```
 * if (signedIn) NativeTabs(tabs, ...) else NativeStack(signInBackStack, ...)
 * ```
 * Like replacing a window's root view controller, the switch cross-dissolves to the new
 * hierarchy and removes every screen of the previous one: their entries' content leaves
 * composition, as when a `NavDisplay` leaves composition. Tabs inside a pushed screen (nested tab
 * bars) are not supported.
 *
 * [content] must not emit UI itself: UI belongs in the screens (entries) and, for the other
 * platforms, in the `otherPlatforms` block of [NativeStack] / [NativeTabs], which iOS never calls.
 *
 * **State restoration**: pass the data from [saveNativeNavigationState] back as [restoredState]
 * to restore the back stacks, the selected tab and every entry's `rememberSaveable` state (scroll
 * positions included). Where to keep it is the app's choice; the native way is scene-scoped
 * storage (SwiftUI `@SceneStorage`, or `UIScene.stateRestorationActivity`), which iOS discards
 * when the user force-quits the app. Data that cannot be read (other format, corrupted) is ignored.
 *
 * [stateVersion] is saved with the state: bump it when saved routes or saveable state change
 * shape in an app update, so state written by the previous version is dropped instead of failing
 * to decode (e.g. inside `rememberNavBackStack`).
 */
public fun NativeNavigationViewController(
    restoredState: NSData? = null,
    stateVersion: Int = 0,
    content: @Composable () -> Unit,
): UIViewController = NativeNavigationRootController(
    content = content,
    restoredState = restoredState?.let { decodeState(it, stateVersion) },
    stateVersion = stateVersion,
)

/**
 * Serializes the navigation state of a controller created by [NativeNavigationViewController]
 * (call it when the scene goes to the background). Returns `null` for other controllers or when
 * nothing could be encoded.
 *
 * Values a `rememberSaveable` holds that cannot be persisted (e.g. enums, arbitrary objects; see
 * the supported types in AGENTS.md 6.8) are left out: after restoration only those start from
 * their initial value. ViewModels are not saved.
 */
public fun saveNativeNavigationState(controller: UIViewController): NSData? =
    (controller as? NativeNavigationRootController)?.saveState()

private const val STATE_VERSION = "version"
private const val STATE = "state"

private fun decodeState(data: NSData, expectedVersion: Int): Map<String, Any?>? = try {
    val saved = SavedStateCodec.decode(data.toByteArray().decodeToString()) as? Map<*, *>
    when (val version = saved?.get(STATE_VERSION)) {
        expectedVersion -> {
            @Suppress("UNCHECKED_CAST")
            saved[STATE] as? Map<String, Any?>
        }
        else -> {
            NSLog("zone.ien.navite: ignoring navigation state of version $version (expected $expectedVersion)")
            null
        }
    }
} catch (error: IllegalArgumentException) {
    NSLog("zone.ien.navite: ignoring unreadable navigation state (${error.message})")
    null
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    val result = ByteArray(size)
    if (size > 0) result.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return result
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

/**
 * What [NativeStack] and [NativeTabs] (common code) do on iOS: hand their decorated entries to
 * [root], which shows them with UIKit controllers. The app's `otherPlatforms` UI is not used.
 */
private class RootNavigationHost(private val root: NativeNavigationRootController) : NativeNavigationHost {
    @Composable
    override fun Stack(entries: List<NavEntry<*>>, onBack: () -> Unit, sidebar: NativeSidebar?) {
        val declaration = rememberRootDeclaration(root)
        val currentOnBack by rememberUpdatedState(onBack)
        val titleImages = rememberTitleImages(entries)
        val tint = LocalNativeNavigationTint.current
        val sidebarContent = rememberSidebarContent(sidebar)
        SideEffect {
            root.titleImages.update(titleImages)
            root.updateStack(declaration, entries) { currentOnBack() }
            root.updateSidebar(sidebarContent)
            root.updateTint(tint)
        }
    }

    @Composable
    override fun Tabs(
        tabs: List<NativeTab<*>>,
        entriesPerTab: List<List<NavEntry<*>>>,
        selectedTab: Int,
        onTabSelected: (Int) -> Unit,
        sharedEntries: List<NavEntry<*>>,
        onSharedBack: () -> Unit,
        prominentTab: Int?,
        tabBarMinimizeBehavior: NativeTabBarMinimizeBehavior,
        bottomAccessory: (@Composable (NativeAccessoryPlacement) -> Unit)?,
        tabSidebar: NativeTabSidebar,
        sidebar: NativeSidebar?,
        prominentTabPlacement: NativeProminentTabPlacement,
        bottomAccessoryHeight: NativeAccessoryHeight,
    ) {
        val declaration = rememberRootDeclaration(root)
        val currentOnTabSelected by rememberUpdatedState(onTabSelected)
        val currentOnSharedBack by rememberUpdatedState(onSharedBack)
        val titleImages = rememberTitleImages(entriesPerTab.flatten() + sharedEntries)
        val tint = LocalNativeTabBarTint.current
        val navigationTint = LocalNativeNavigationTint.current
        val screenFrame = LocalNativeScreenFrame.current
        // In the host composition, which saves and restores its state: the accessory's own
        // composition comes and goes with its view.
        val accessoryStates = rememberSaveableStateHolder()
        val accessory = bottomAccessory?.let {
            BottomAccessoryContent(
                content = it,
                frame = screenFrame,
                stateHolder = accessoryStates,
                height = bottomAccessoryHeight,
            )
        }
        val sidebarContent = rememberSidebarContent(sidebar)
        val states = tabs.mapIndexed { index, tab ->
            key(index) {
                TabState(
                    tab.title, tab.systemImage, entriesPerTab[index], tab.onBack,
                    rememberNativeTabImage(tab.image, tab.preservesImageColors),
                    rememberNativeTabImage(tab.selectedImage, tab.preservesImageColors),
                    tab.badgeCount,
                    tab.role, tab.automaticallyActivatesSearch,
                    rememberNativeTabAnimation(tab.selectionAnimation, tab.preservesImageColors),
                )
            }
        }
        SideEffect {
            root.titleImages.update(titleImages)
            root.updateTabs(
                declaration = declaration,
                tabs = states,
                selectedTab = selectedTab,
                onTabSelected = { currentOnTabSelected(it) },
                shared = SharedState(sharedEntries) { currentOnSharedBack() },
                tint = tint,
                prominentTab = prominentTab,
                minimizeBehavior = tabBarMinimizeBehavior,
                bottomAccessory = accessory,
                // One sidebar at a time: the app's replaces the tab sidebar.
                tabSidebar = if (sidebar != null) NativeTabSidebar.None else tabSidebar,
                prominentTabPlacement = prominentTabPlacement,
            )
            root.updateSidebar(sidebarContent)
            root.updateTint(navigationTint)
        }
    }
}

/**
 * [sidebar] with what its composition needs from the host composition: the app's frame providers
 * and a holder for its saveable state, which outlives the composition (it goes when the split's
 * column leaves the screen).
 */
@Composable
private fun rememberSidebarContent(sidebar: NativeSidebar?): SidebarContent? {
    val screenFrame = LocalNativeScreenFrame.current
    val states = rememberSaveableStateHolder()
    return sidebar?.let { SidebarContent(it.state, it.content, screenFrame, states) }
}

/**
 * Identifies one [NativeStack] or [NativeTabs] call while it is in the host composition. The root
 * shows the hierarchy of the declaration in composition and replaces it when another one takes
 * its place.
 */
@Composable
private fun rememberRootDeclaration(root: NativeNavigationRootController): Any {
    val declaration = remember(root) { Any() }
    // Remember observers run before side effects, and a leaving call's onDispose before an
    // entering call's effect, so an if/else switch retracts first and declares second.
    DisposableEffect(root, declaration) {
        root.declare(declaration)
        onDispose { root.retract(declaration) }
    }
    return declaration
}

internal class TabState(
    val title: String,
    val systemImage: String,
    val entries: List<NavEntry<*>>,
    val onBack: () -> Unit,
    val image: UIImage? = null,
    val selectedImage: UIImage? = null,
    val badgeCount: Int? = null,
    val role: NativeTabRole = NativeTabRole.Default,
    val automaticallyActivatesSearch: Boolean = false,
    val selectionAnimation: TabIconAnimation? = null,
)

internal data class TabIconAnimation(
    val frames: List<UIImage>,
    val frameDuration: Double,
)

private data class TabAppearance(
    val title: String,
    val systemImage: String,
    val image: UIImage?,
    val selectedImage: UIImage?,
    val selectionAnimation: TabIconAnimation?,
)

/** [NativeTabs]' shared screens: pushed on the selected tab, above its own screens. */
internal class SharedState(
    val entries: List<NavEntry<*>>,
    val onBack: () -> Unit,
)

@OptIn(InternalComposeUiApi::class)
internal class NativeNavigationRootController(
    content: @Composable () -> Unit,
    restoredState: Map<String, Any?>?,
    private val stateVersion: Int,
    /** How the layouts present modals (a fake in tests). */
    private val modalPresenter: ModalPresenter = UIKitModalPresenter,
) : UIViewController(nibName = null, bundle = null) {

    private val leases = ContentLeases()
    private val systemTheme = mutableStateOf(SystemTheme.Unknown)
    val titleImages = TitleImages()
    private val navigationHost = RootNavigationHost(this)
    private val hostContent: @Composable () -> Unit = {
        CompositionLocalProvider(
            LocalNativeNavigationHost provides navigationHost,
            // The composition has no screen. Alerts it shows (e.g. adaptive dialogs presenting a
            // UIAlertController) present from the root controller, and resources read the
            // density (string and image resource qualifiers).
            LocalUIViewController provides this,
            LocalDensity provides Density(mainScreenScale()),
            LocalSystemTheme provides systemTheme.value,
        ) { content() }
    }
    private val restoring = restoredState != null
    private var host = HostComposition(hostContent, restoredState)

    /** The [NativeStack] or [NativeTabs] call in the host composition, if any. */
    private var declared: Any? = null

    /** The hierarchy on screen; it belongs to [RootLayout.declaration]. */
    private var layout: RootLayout? = null

    /** Where the hierarchy shows: in this root, or beside the app's sidebar. */
    val rootContent = RootContent(this)
    private var clearScheduled = false

    private val defaultTint by lazy { view.tintColor }

    /** The navigation tint last applied; modals presented later take it too. */
    private var navigationTint: UIColor? = null

    /** 호스트 루트의 강조색을 바꾸면 현재 화면과 이후 화면의 UIKit 컨트롤이 함께 상속한다. */
    fun updateTint(color: Color) {
        val platformDefault = defaultTint
        val tint = if (color == Color.Unspecified) platformDefault else color.toUIColor()
        navigationTint = tint
        if (view.tintColor != tint) view.tintColor = tint
        layout?.navigationControllers.orEmpty().forEach(::tintNavigation)
    }

    /** Called for every modal navigation controller when it is created. */
    val tintModal: (ModalNavigationController) -> Unit = { tintNavigation(it) }

    private fun tintNavigation(navigation: UINavigationController) {
        val tint = navigationTint ?: return
        // A presented controller does not inherit this root's tint: it carries its own.
        if (navigation is ModalNavigationController) {
            navigation.navigationTint = tint
            return
        }
        // Only a loaded view: loading an unselected tab's view before it is on screen makes
        // iOS 18 lay its navigation bar out inline, so its large title starts collapsed. The
        // view inherits this root's tint once the tab shows it. The bars load no view.
        navigation.viewIfLoaded?.let { if (it.tintColor != tint) it.tintColor = tint }
        if (navigation.navigationBar.tintColor != tint) navigation.navigationBar.tintColor = tint
        if (navigation.toolbar.tintColor != tint) navigation.toolbar.tintColor = tint
    }

    fun saveState(): NSData? {
        val dropped = mutableListOf<String>()
        val state = mapOf(STATE_VERSION to stateVersion, STATE to SavedStateCodec.prune(host.saveState(), dropped))
        if (dropped.isNotEmpty()) {
            NSLog("zone.ien.navite: not saving rememberSaveable values that cannot be persisted: $dropped")
        }
        return try {
            SavedStateCodec.encode(state).encodeToByteArray().toNSData()
        } catch (error: IllegalArgumentException) {
            NSLog("zone.ien.navite: navigation state not saved (${error.message})")
            null
        }
    }

    override fun viewDidLoad() {
        super.viewDidLoad()
        updateSystemTheme()
        view.backgroundColor = UIColor.systemBackgroundColor
        startHost()
    }

    override fun viewWillAppear(animated: Boolean) {
        super.viewWillAppear(animated)
        updateSystemTheme()
    }

    override fun viewDidAppear(animated: Boolean) {
        super.viewDidAppear(animated)
        // Modals in the back stacks (e.g. restored ones) are presented once on screen.
        layout?.reapply()
    }

    /**
     * Presents over the topmost presented controller: the host composition presents from this
     * root (`LocalUIViewController`, e.g. an alert), which cannot present while a modal is shown.
     */
    override fun presentViewController(
        viewControllerToPresent: UIViewController,
        animated: Boolean,
        completion: (() -> Unit)?,
    ) {
        var top: UIViewController? = null
        var next = presentedViewController
        while (next != null && !next.isBeingDismissed()) {
            top = next
            next = next.presentedViewController
        }
        if (top == null) {
            super.presentViewController(viewControllerToPresent, animated, completion)
        } else {
            top.presentViewController(viewControllerToPresent, animated, completion)
        }
    }

    override fun traitCollectionDidChange(previousTraitCollection: UITraitCollection?) {
        super.traitCollectionDidChange(previousTraitCollection)
        updateSystemTheme()
        rootContent.update()
    }

    override fun willTransitionToTraitCollection(
        newCollection: UITraitCollection,
        withTransitionCoordinator: UIViewControllerTransitionCoordinatorProtocol,
    ) {
        // Before UIKit hands the compact traits to the split, which would collapse it.
        if (becomesCompact(newCollection)) rootContent.willBecomeCompact()
        super.willTransitionToTraitCollection(newCollection, withTransitionCoordinator)
    }

    fun updateSidebar(sidebar: SidebarContent?) = rootContent.setSidebar(sidebar)

    private fun updateSystemTheme() {
        val theme = when (traitCollection.userInterfaceStyle) {
            UIUserInterfaceStyle.UIUserInterfaceStyleDark -> SystemTheme.Dark
            UIUserInterfaceStyle.UIUserInterfaceStyleLight -> SystemTheme.Light
            else -> SystemTheme.Unknown
        }
        if (systemTheme.value == theme) return
        systemTheme.value = theme
        Snapshot.sendApplyNotifications()
    }

    /**
     * Starts the host composition. Restored `rememberSaveable` values are matched by call
     * position, so state saved by an app version whose navigation code had another shape can fail
     * the first composition (e.g. a ClassCastException inside `rememberNavBackStack`). iOS hands
     * the same scene data to every launch, so that would crash every launch: drop the state and
     * start fresh instead. Without restored state the error is the app's own and is rethrown.
     */
    private fun startHost() {
        try {
            host.start()
        } catch (error: Exception) {
            if (!restoring) throw error
            NSLog(
                "zone.ien.navite: restored navigation state does not fit this app version, starting fresh ($error)"
                    .replace("%", "%%"),
            )
            runCatching { host.dispose() }
            host = HostComposition(hostContent, restoredState = null)
            host.start()
        }
    }

    fun declare(declaration: Any) {
        check(declared == null || declared === declaration) {
            "Declare one NativeStack or NativeTabs at a time inside NativeNavigationViewController"
        }
        declared = declaration
    }

    fun retract(declaration: Any) {
        if (declared !== declaration) return
        declared = null
        // The replacement of an if/else switch declares in the same frame. When none follows,
        // the previous hierarchy goes away (its back stacks no longer reach it).
        if (clearScheduled) return
        clearScheduled = true
        dispatch_async(dispatch_get_main_queue()) {
            clearScheduled = false
            if (declared == null) {
                show(null)
                rootContent.setSidebar(null)
            }
        }
    }

    fun updateStack(declaration: Any, entries: List<NavEntry<*>>, onBack: () -> Unit) {
        val current = layout as? StackLayout
        if (current != null && current.declaration === declaration) {
            current.update(entries, onBack)
        } else {
            show(StackLayout(declaration, leases, titleImages, systemTheme, tintModal, modalPresenter).also { it.update(entries, onBack) })
        }
    }

    fun updateTabs(
        declaration: Any,
        tabs: List<TabState>,
        selectedTab: Int,
        onTabSelected: (Int) -> Unit,
        shared: SharedState,
        tint: Color = Color.Unspecified,
        prominentTab: Int? = null,
        minimizeBehavior: NativeTabBarMinimizeBehavior = NativeTabBarMinimizeBehavior.Automatic,
        bottomAccessory: BottomAccessoryContent? = null,
        tabSidebar: NativeTabSidebar = NativeTabSidebar.None,
        prominentTabPlacement: NativeProminentTabPlacement = NativeProminentTabPlacement.Trailing,
    ) {
        val current = layout as? TabsLayout
        val update = { tabsLayout: TabsLayout ->
            tabsLayout.update(
                tabs, selectedTab, onTabSelected, shared, tint, prominentTab, minimizeBehavior, bottomAccessory, tabSidebar,
                prominentTabPlacement,
            )
        }
        if (current != null && current.declaration === declaration) {
            update(current)
        } else {
            show(TabsLayout(declaration, leases, titleImages, systemTheme, tintModal, modalPresenter).also(update))
        }
    }

    /**
     * Replaces the hierarchy on screen. Like replacing a window's root view controller with a
     * cross-dissolve: a snapshot of the previous hierarchy fades out over the new one, which is
     * live (and touchable) right away. The previous screens are removed immediately.
     */
    @OptIn(ExperimentalForeignApi::class)
    private fun show(next: RootLayout?) {
        val previous = layout
        if (previous === next) return
        layout = next
        val previousView = previous?.takeIf { view.window != null }?.controller?.view
        val snapshot = previousView?.snapshotViewAfterScreenUpdates(false)
        // The snapshot goes where the hierarchy was: in this view, or the split's secondary column
        // beside a sidebar.
        val snapshotParent = previousView?.superview
        val snapshotFrame = previousView?.frame
        rootContent.setHierarchy(next?.controller)
        previous?.dispose()
        if (snapshot != null && snapshotParent != null && snapshotFrame != null) {
            fadeOut(snapshot, snapshotFrame, snapshotParent)
        }
        // Its modals need the new hierarchy on screen to be presented.
        if (next != null && view.window != null) {
            dispatch_async(dispatch_get_main_queue()) { if (layout === next) next.reapply() }
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun fadeOut(snapshot: UIView, frame: CValue<CGRect>, parent: UIView) {
        snapshot.userInteractionEnabled = false
        snapshot.setFrame(frame)
        parent.addSubview(snapshot)
        UIView.animateWithDuration(
            duration = ROOT_TRANSITION_DURATION,
            animations = { snapshot.alpha = 0.0 },
            completion = { _ -> snapshot.removeFromSuperview() },
        )
    }

}

@OptIn(ExperimentalForeignApi::class)
private fun mainScreenScale(): Float = UIScreen.mainScreen.scale.toFloat()

/** Duration of the cross-dissolve when the root hierarchy is replaced (UIKit's default). */
private const val ROOT_TRANSITION_DURATION = 0.3

/** The native hierarchy of one [NativeStack] or [NativeTabs] call ([declaration]). */
private sealed interface RootLayout {
    val declaration: Any
    val controller: UIViewController

    /** The stacks of this hierarchy (one per tab). */
    val navigationControllers: List<UINavigationController>

    /** Off screen for good: removes every screen, so its entry content leaves composition. */
    fun dispose()

    /** Applies the back stacks again, e.g. to present modals once on screen. */
    fun reapply()
}

private class StackLayout(
    override val declaration: Any,
    leases: ContentLeases,
    titleImages: TitleImages,
    systemTheme: State<SystemTheme>,
    onModalCreated: (ModalNavigationController) -> Unit,
    presenter: ModalPresenter,
) : RootLayout {
    private val stack = ModalCoordinator(UINavigationController(), leases, titleImages, systemTheme, onModalCreated, presenter = presenter)
    override val controller: UIViewController get() = stack.base.navigationController
    override val navigationControllers: List<UINavigationController> get() = stack.navigationControllers

    fun update(entries: List<NavEntry<*>>, onBack: () -> Unit) = stack.update(entries, onBack)

    override fun dispose() = stack.dispose()

    override fun reapply() = stack.reapply()
}

@OptIn(ExperimentalNativeApi::class)
private class TabsLayout(
    override val declaration: Any,
    private val leases: ContentLeases,
    private val titleImages: TitleImages,
    private val systemTheme: State<SystemTheme>,
    private val onModalCreated: (ModalNavigationController) -> Unit,
    private val presenter: ModalPresenter,
) : RootLayout {
    private val tabBarController = NativeTabBarController()
    private val defaultTint = tabBarController.tabBar.tintColor
    override val controller: UIViewController get() = tabBarController
    override val navigationControllers: List<UINavigationController> get() = stacks.flatMap { it.navigationControllers }

    /** One per tab: the tab's stack and the modals its back stack presents. */
    private var stacks: List<ModalCoordinator> = emptyList()

    /** One `UITab` per stack (`UISearchTab` for [NativeTabRole.Search]), in the app's order. */
    private var uiTabs: List<UITab> = emptyList()
    private var roles: List<NativeTabRole> = emptyList()
    private var items: List<TabAppearance?> = emptyList()
    private var onTabSelected: (Int) -> Unit = {}

    /** The app's selected tab, as of the last [update]. */
    private var appSelectedTab = -1
    private var tabIconTimer: NSTimer? = null
    private var animatedTabIndex: Int? = null

    /** Whether the tab bar is laid out in reverse for [NativeProminentTabPlacement.Leading]. */
    private var tabBarReversed = false

    /** UIKit selects tabs of its own while it is handed new ones: not the user's selection. */
    private var settingTabs = false

    private var placesProminentTabLeading = false
    private var minimizeBehavior = NativeTabBarMinimizeBehavior.Automatic
    private var hasAccessory = false

    private var updated = false

    private val delegate = object : NSObject(), UITabBarControllerDelegateProtocol {
        override fun tabBarController(tabBarController: UITabBarController, shouldSelectTab: UITab): Boolean {
            val index = uiTabs.indexOf(shouldSelectTab)
            if (index != appSelectedTab && !UIAccessibilityIsReduceMotionEnabled()) {
                items.getOrNull(index)?.selectionAnimation?.let { animation ->
                    shouldSelectTab.setSelectedImage(animation.frames.first(), stacks[index].base.navigationController)
                }
            }
            return true
        }

        override fun tabBarController(
            tabBarController: UITabBarController,
            didSelectTab: UITab,
            previousTab: UITab?,
        ) {
            val index = uiTabs.indexOfFirst { it == didSelectTab }
            // UIKit also reports the tab it shows at launch and, on iOS 18, the tab the app
            // selects: the app already has that one.
            if (settingTabs || index < 0 || index == appSelectedTab) return
            stopTabIconAnimation()
            startTabIconAnimation(index)
            onTabSelected(index)
            Snapshot.sendApplyNotifications()
        }
    }

    init {
        // UITabBarController.delegate is weak: this layout keeps the strong reference.
        tabBarController.delegate = delegate
        val layout = WeakReference(this)
        tabBarController.onTraitsChanged = { layout.get()?.arrangeTabBar(rebuilt = false) }
        tabBarController.onAccessoryChanged = { layout.get()?.arrangeTabBar(rebuilt = false) }
        tabBarController.stacks = { layout.get()?.stacks.orEmpty().map { it.base.navigationController } }
    }

    fun update(
        tabs: List<TabState>,
        selectedTab: Int,
        onTabSelected: (Int) -> Unit,
        shared: SharedState,
        tint: Color,
        prominentTab: Int? = null,
        minimizeBehavior: NativeTabBarMinimizeBehavior = NativeTabBarMinimizeBehavior.Automatic,
        accessory: BottomAccessoryContent? = null,
        tabSidebar: NativeTabSidebar = NativeTabSidebar.None,
        prominentTabPlacement: NativeProminentTabPlacement = NativeProminentTabPlacement.Trailing,
    ) {
        tabBarController.tabBar.tintColor = if (tint == Color.Unspecified) defaultTint else tint.toUIColor()
        this.onTabSelected = onTabSelected
        val selectionChanged = appSelectedTab != selectedTab
        val newRoles = tabs.map { it.role }
        val rebuilt = roles != newRoles
        if (rebuilt || (selectionChanged && animatedTabIndex != selectedTab)) stopTabIconAnimation()
        appSelectedTab = selectedTab
        if (rebuilt) {
            val retained = newRoles.indices.map { roles.getOrNull(it) == newRoles[it] }
            stacks.forEachIndexed { index, stack ->
                if (retained.getOrNull(index) != true) stack.dispose()
            }
            stacks = newRoles.indices.map { index ->
                if (retained[index]) stacks[index]
                else ModalCoordinator(UINavigationController(), leases, titleImages, systemTheme, onModalCreated, presenter = presenter)
            }
            uiTabs = stacks.mapIndexed { index, stack ->
                if (retained[index]) uiTabs[index] else createTab(index, newRoles[index], stack.base.navigationController)
            }
            items = newRoles.indices.map { index -> if (retained[index]) items[index] else null }
            roles = newRoles
        }
        placesProminentTabLeading = prominentTab != null && prominentTabPlacement == NativeProminentTabPlacement.Leading &&
            tabSidebar == NativeTabSidebar.None && NativeTabRole.Search !in newRoles
        this.minimizeBehavior = minimizeBehavior
        arrangeTabBar(rebuilt)
        tabs.forEachIndexed { index, tab ->
            val uiTab = uiTabs[index]
            if (uiTab is UISearchTab) {
                // The system's localized title and icon.
                uiTab.setAutomaticallyActivatesSearchIfAvailable(tab.automaticallyActivatesSearch)
            } else {
                val appearance = TabAppearance(tab.title, tab.systemImage, tab.image, tab.selectedImage, tab.selectionAnimation)
                val previous = items[index]
                if (appearance != previous) {
                    val imageChanged = appearance.image != previous?.image ||
                        appearance.systemImage != previous?.systemImage
                    val selectedImageChanged = appearance.selectedImage != previous?.selectedImage
                    val animationChanged = appearance.selectionAnimation != previous?.selectionAnimation
                    if (index == animatedTabIndex && (imageChanged || selectedImageChanged || animationChanged)) {
                        stopTabIconAnimation()
                    }
                    if (appearance.title != previous?.title) uiTab.title = appearance.title
                    if (imageChanged) uiTab.image = appearance.image ?: UIImage.systemImageNamed(appearance.systemImage)
                    // Without one, UIKit derives the selected image (e.g. the .fill variant of an SF Symbol).
                    if (selectedImageChanged) {
                        uiTab.setSelectedImage(appearance.selectedImage, stacks[index].base.navigationController)
                    }
                    items = items.toMutableList().also { it[index] = appearance }
                }
            }
            tab.badgeCount?.let { count ->
                val badge = count.takeIf { it > 0 }?.toString()
                if (uiTab.badgeValue != badge) uiTab.badgeValue = badge
            }
        }
        tabBarController.setProminentTabIfAvailable(prominentTab?.let(uiTabs::getOrNull))
        tabBarController.setSidebar(tabSidebar)
        if (accessory != null && tabBarController.accessory == null && isNativeBottomAccessoryAvailable) {
            tabBarController.accessory = BottomAccessory()
        }
        // The first accessory is in place when the tabs appear; later changes animate.
        tabBarController.accessory?.update(tabBarController, accessory, animated = updated)
        updated = true
        // The shared screens sit on the selected tab. Only a tab that stays on screen animates:
        // when the app selects another tab while shared screens are shown, they leave the
        // previous tab and appear on the new one without a push or pop animation. Likewise only
        // the selected tab presents its modals: the previous tab's leave without animation, and
        // the new tab's are presented once it is on screen.
        val showing = uiTabs.indexOfFirst { it == tabBarController.selectedTab }
        val selected = if (selectedTab in tabs.indices) selectedTab else showing
        tabs.forEachIndexed { index, tab ->
            stacks[index].update(
                entries = tab.entries,
                onBack = tab.onBack,
                shared = if (index == selected) shared.entries else emptyList(),
                onSharedBack = shared.onBack,
                animated = index == selected && index == showing,
                visible = index == selected,
            )
        }
        if (selectedTab in tabs.indices && showing != selectedTab) {
            if (selectionChanged && !rebuilt) startTabIconAnimation(selectedTab)
            tabBarController.selectedTab = uiTabs[selectedTab]
            val stack = stacks[selectedTab]
            dispatch_async(dispatch_get_main_queue()) { stack.reapply() }
        }
    }

    /** Hands UIKit the tabs if they are [rebuilt] or the tab bar's direction changes, also with the traits. */
    private fun arrangeTabBar(rebuilt: Boolean) {
        val reversed = placesProminentTabLeading && tabBarController.canReverseTabBar
        if (rebuilt || reversed != tabBarReversed) {
            tabBarReversed = reversed
            settingTabs = true
            tabBarController.showTabs(uiTabs, uiTabs.getOrNull(appSelectedTab), reversed)
            settingTabs = false
        }
        val minimizedOnScrollUp = tabBarController.minimizesOnScrollUp
        tabBarController.setMinimizeBehaviorIfAvailable(minimizeBehavior, never = tabBarController.hasTallAccessory)
        if (tabBarController.minimizesOnScrollUp != minimizedOnScrollUp) {
            // Which scroll view the tab bar follows depends on it ([ScrollProxy]): each screen sets it on
            // layout. Set during the next pan instead, UIKit would ignore that pan.
            stacks.forEach { stack ->
                stack.base.navigationController.viewControllers.forEach { (it as? UIViewController)?.viewIfLoaded?.setNeedsLayout() }
            }
        }
    }

    private fun startTabIconAnimation(index: Int) {
        val animation = items.getOrNull(index)?.selectionAnimation ?: return
        val tab = uiTabs[index]
        val navigation = stacks[index].base.navigationController
        if (UIAccessibilityIsReduceMotionEnabled()) {
            tab.setSelectedImage(items[index]?.selectedImage, navigation)
            return
        }
        val startedAt = CACurrentMediaTime()
        var frameIndex = 0
        tab.setSelectedImage(animation.frames.first(), navigation)

        val layout = WeakReference(this)
        val timer = NSTimer.timerWithTimeInterval(animation.frameDuration, repeats = true) { timer ->
            val owner = layout.get()
            val nextFrame = ((CACurrentMediaTime() - startedAt) / animation.frameDuration).toInt()
            when {
                owner == null -> timer?.invalidate()
                nextFrame >= animation.frames.size || UIAccessibilityIsReduceMotionEnabled() -> owner.stopTabIconAnimation()
                frameIndex != nextFrame -> {
                    frameIndex = nextFrame
                    tab.setSelectedImage(animation.frames[frameIndex], navigation)
                }
            }
        }
        animatedTabIndex = index
        tabIconTimer = timer
        NSRunLoop.mainRunLoop.addTimer(timer, forMode = NSRunLoopCommonModes)
    }

    private fun stopTabIconAnimation() {
        val index = animatedTabIndex ?: return
        animatedTabIndex = null
        tabIconTimer?.invalidate()
        tabIconTimer = null
        uiTabs[index].setSelectedImage(items[index]?.selectedImage, stacks[index].base.navigationController)
    }

    override fun dispose() {
        stopTabIconAnimation()
        tabBarController.delegate = null
        tabBarController.onTraitsChanged = null
        tabBarController.onAccessoryChanged = null
        tabBarController.accessory?.remove(tabBarController)
        stacks.forEach { it.dispose() }
        stacks = emptyList()
    }

    override fun reapply() = stacks.forEach { it.reapply() }
}

/**
 * The tab of one stack. The provider only captures the navigation controller (`UIViewController.tab`
 * is weak), so the tab does not keep this layout alive.
 */
private fun createTab(index: Int, role: NativeTabRole, navigation: UINavigationController): UITab = when (role) {
    // Kept in the tab bar (pinned) rather than in a group or the sidebar.
    NativeTabRole.Search -> UISearchTab(viewControllerProvider = { navigation }).apply {
        preferredPlacement = UITabPlacementPinned
    }
    NativeTabRole.Default -> UITab(
        title = "",
        image = null,
        identifier = "zone.ien.navite.tab.$index",
        viewControllerProvider = { navigation },
    )
}
