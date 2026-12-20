package zone.ien.navite

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.navigation3.runtime.NavEntry
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.Foundation.NSDate
import platform.Foundation.NSRunLoop
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.runUntilDate
import platform.UIKit.UIEdgeInsetsMake
import platform.UIKit.UINavigationController
import platform.UIKit.UIScreen
import platform.UIKit.UISplitViewController
import platform.UIKit.UISplitViewControllerDisplayModeOneBesideSecondary
import platform.UIKit.UISplitViewControllerDisplayModeSecondaryOnly
import platform.UIKit.UITabBarController
import platform.UIKit.UITabBarControllerModeAutomatic
import platform.UIKit.UIUserInterfaceSizeClassCompact
import platform.UIKit.UIUserInterfaceSizeClassRegular
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.accessibilityElementsHidden
import platform.UIKit.additionalSafeAreaInsets
import platform.UIKit.childViewControllers
import platform.UIKit.navigationController
import platform.UIKit.traitOverrides
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [NativeSidebar] on iOS: the primary column of a `UISplitViewController` in a regular-width root,
 * a drawer that slides the navigation aside in a compact one. The tests run on an iPhone simulator
 * (compact) and make the root regular with trait overrides.
 */
@OptIn(ExperimentalForeignApi::class)
class SidebarTest {
    private val windows = mutableListOf<UIWindow>()

    @AfterTest
    fun hideWindows() {
        windows.forEach {
            it.hidden = true
            it.rootViewController = null
        }
        windows.clear()
    }

    private fun spin(times: Int = 30) = repeat(times) {
        NSRunLoop.mainRunLoop.runUntilDate(NSDate.dateWithTimeIntervalSinceNow(0.02))
    }

    private fun apply() {
        Snapshot.sendApplyNotifications()
        spin()
    }

    /** How many sidebar compositions are alive. */
    private var sidebarCompositions = 0

    private val sidebarContent: @Composable () -> Unit = {
        DisposableEffect(Unit) {
            sidebarCompositions++
            onDispose { sidebarCompositions-- }
        }
        BasicText("Folders")
    }

    private val entryProvider: (String) -> NavEntry<String> = { NavEntry(it, metadata = nativeScreen(title = it)) {} }

    private fun show(regular: Boolean, content: @Composable () -> Unit): NativeNavigationRootController {
        val controller = NativeNavigationRootController(content, restoredState = null, stateVersion = 0)
        if (regular) controller.traitOverrides.horizontalSizeClass = UIUserInterfaceSizeClassRegular
        UIWindow(frame = UIScreen.mainScreen.bounds).apply {
            rootViewController = controller
            makeKeyAndVisible()
            windows += this
        }
        spin()
        return controller
    }

    private fun stack(
        state: NativeSidebarState,
        backStack: List<String> = listOf("Home"),
        sidebar: () -> Boolean = { true },
    ): @Composable () -> Unit = {
        NativeStack(
            backStack = backStack,
            sidebar = if (sidebar()) NativeSidebar(state, sidebarContent) else null,
            entryProvider = entryProvider,
        ) {}
    }

    /** Long enough for the drawer's spring to settle. */
    private fun settle() {
        Snapshot.sendApplyNotifications()
        spin(60)
    }

    @Test
    fun aCompactRootSlidesTheSidebarInAsADrawer() {
        val state = NativeSidebarState(initiallyVisible = true)
        val root = show(regular = false, stack(state))
        val drawer = assertNotNull(root.rootContent.drawerController)
        assertEquals(drawer, root.childViewControllers.single())
        assertNull(root.rootContent.splitController)
        val navigation = assertIs<UINavigationController>(drawer.content.childViewControllers.single())
        assertTrue(state.showsAsDrawer)
        assertFalse(state.isVisible, "the drawer starts closed")
        assertFalse(drawer.showsSidebar)
        assertEquals(0.0, drawer.contentOffset)
        assertEquals(1, sidebarCompositions, "composed while closed, for the swipe")
        val width = UIScreen.mainScreen.bounds.useContents { size.width }
        assertEquals(minOf(width - 72.0, 360.0), drawer.sidebarWidth)

        state.show()
        settle()
        assertTrue(state.isVisible)
        assertTrue(drawer.showsSidebar)
        assertEquals(drawer.sidebarWidth, drawer.contentOffset, "the navigation moves aside by the sidebar's width")
        assertEquals(drawer.sidebarWidth, drawer.drawnContentOffset, absoluteTolerance = 0.5, "drawn there once the spring settles")
        // Only the drawing moves: UIKit (and Compose's accessibility frames) see the views in place.
        assertEquals(0.0, navigation.view.minXInWindow())
        assertEquals(navigation, drawer.content.childViewControllers.single(), "the same stack, not moved")
        assertTrue(drawer.content.view.accessibilityElementsHidden, "VoiceOver skips the covered navigation")

        state.hide()
        settle()
        assertFalse(state.isVisible)
        assertFalse(state.isOpen)
        assertFalse(drawer.showsSidebar)
        assertEquals(0.0, drawer.contentOffset)
        assertEquals(0.0, drawer.drawnContentOffset, absoluteTolerance = 0.5)
        assertFalse(drawer.content.view.accessibilityElementsHidden)

        // The user taps the dimmed navigation: the drawer reports itself closed.
        state.show()
        settle()
        drawer.onTap()
        settle()
        assertFalse(state.isVisible)
        assertFalse(state.isOpen)
        assertEquals(0.0, drawer.contentOffset)
        assertEquals(1, sidebarCompositions)
    }

    /** Sliding the navigation aside keeps its safe area: its bars do not lay out again. */
    @Test
    fun theDrawerKeepsTheNavigationsSafeArea() {
        val state = NativeSidebarState()
        val root = show(regular = false, stack(state))
        // As the sensor housing of a landscape iPhone does.
        root.additionalSafeAreaInsets = UIEdgeInsetsMake(0.0, 62.0, 0.0, 62.0)
        spin()
        val drawer = assertNotNull(root.rootContent.drawerController)
        val navigation = assertIs<UINavigationController>(drawer.content.childViewControllers.single())
        val screen = assertNotNull(navigation.topViewController)
        val before = screen.view.safeAreaInsets.useContents { listOf(top, left, bottom, right) }
        assertEquals(62.0, before[1])

        state.show()
        settle()
        assertEquals(drawer.sidebarWidth, drawer.contentOffset)
        // UIKit updates safe areas when it lays the views out, e.g. when the screen's content
        // changes. Moving the navigation by its frame or transform would leave it 0pt on the left.
        listOfNotNull(drawer.view, drawer.content.view.superview, drawer.content.view, navigation.view, screen.view)
            .forEach { it.setNeedsLayout() }
        spin()
        assertEquals(before, screen.view.safeAreaInsets.useContents { listOf(top, left, bottom, right) })
    }

    /** The edge swipe opens the drawer on a stack's first screen; elsewhere it goes back. */
    @Test
    fun theEdgeSwipeOpensTheDrawerOnlyOnTheFirstScreen() {
        val backStack = mutableStateListOf("Home")
        val root = show(regular = false, stack(NativeSidebarState(), backStack))
        val drawer = assertNotNull(root.rootContent.drawerController)
        assertTrue(drawer.stackIsOnItsFirstScreen())
        backStack += "Detail"
        settle()
        assertFalse(drawer.stackIsOnItsFirstScreen())
        backStack.removeLast()
        settle()
        assertTrue(drawer.stackIsOnItsFirstScreen())
    }

    @Test
    fun aRegularRootShowsTheSidebarBesideTheHierarchy() {
        val state = NativeSidebarState(initiallyVisible = true)
        val root = show(regular = true, stack(state))
        val split = assertIs<UISplitViewController>(root.childViewControllers.single())
        assertEquals(split, root.rootContent.splitController)
        val navigation = assertNotNull(root.splitContent.childViewControllers.singleOrNull() as? UINavigationController)
        assertEquals(1, navigation.viewControllers.size)
        assertFalse(state.showsAsDrawer)
        assertTrue(state.isVisible)
        assertEquals(1, sidebarCompositions)
        // UIKit wraps the secondary column in a navigation controller on iOS 26 (not on 18.5): its
        // bar stays hidden, since the hierarchy has its own.
        assertNotEquals(false, root.splitContent.navigationController?.navigationBarHidden)

        state.hide()
        apply()
        assertFalse(state.isVisible)
        assertEquals(UISplitViewControllerDisplayModeSecondaryOnly, split.preferredDisplayMode)
        state.show()
        apply()
        assertTrue(state.isVisible)
        assertEquals(UISplitViewControllerDisplayModeOneBesideSecondary, split.preferredDisplayMode)
        assertEquals(1, sidebarCompositions)
    }

    @Test
    fun theHierarchyMovesWhenTheSizeClassChanges() {
        val state = NativeSidebarState(initiallyVisible = true)
        val root = show(regular = true, stack(state))
        val navigation = assertIs<UINavigationController>(root.splitContent.childViewControllers.single())

        // Compact: the hierarchy moves into the drawer, which starts closed.
        root.traitOverrides.horizontalSizeClass = UIUserInterfaceSizeClassCompact
        apply()
        assertNull(root.rootContent.splitController)
        val drawer = assertNotNull(root.rootContent.drawerController)
        assertEquals(navigation, drawer.content.childViewControllers.single(), "the same stack, moved")
        assertFalse(state.isVisible)
        assertTrue(state.isOpen, "the request is kept for a wide window")
        assertEquals(1, sidebarCompositions)

        // The open drawer gives way to the column when the root becomes regular again.
        state.show()
        settle()
        root.traitOverrides.horizontalSizeClass = UIUserInterfaceSizeClassRegular
        apply()
        assertNotNull(root.rootContent.splitController)
        assertNull(root.rootContent.drawerController)
        assertEquals(navigation, root.splitContent.childViewControllers.single())
        assertTrue(state.isVisible)
        assertTrue(state.isOpen)
        assertEquals(1, sidebarCompositions)
    }

    @Test
    fun removingTheSidebarGivesTheRootBackToTheHierarchy() {
        val state = NativeSidebarState()
        val declared = mutableStateOf(true)
        val root = show(regular = true, stack(state) { declared.value })
        assertNotNull(root.rootContent.splitController)
        declared.value = false
        apply()
        assertNull(root.rootContent.splitController)
        assertIs<UINavigationController>(root.childViewControllers.single())
        assertEquals(0, sidebarCompositions)
        assertFalse(state.showsAsDrawer, "detached: the state no longer follows the root")
    }

    @Test
    fun removingTheSidebarTakesTheHierarchyOutOfTheDrawer() {
        val declared = mutableStateOf(true)
        val root = show(regular = false, stack(NativeSidebarState()) { declared.value })
        assertNotNull(root.rootContent.drawerController)
        declared.value = false
        apply()
        assertNull(root.rootContent.drawerController)
        assertIs<UINavigationController>(root.childViewControllers.single())
        assertEquals(0, sidebarCompositions)
    }

    private fun tabs(state: NativeSidebarState): @Composable () -> Unit = {
        val backStacks = remember { listOf(mutableStateListOf("Home"), mutableStateListOf("Settings")) }
        NativeTabs(
            tabs = listOf(
                NativeTab("Home", "house", backStacks[0]),
                NativeTab("Settings", "gearshape", backStacks[1]),
            ),
            selectedTab = 0,
            onTabSelected = {},
            tabSidebar = NativeTabSidebar.Preferred,
            sidebar = NativeSidebar(state, sidebarContent),
            entryProvider = entryProvider,
        ) {}
    }

    @Test
    fun theSidebarReplacesTheTabSidebar() {
        val root = show(regular = true, tabs(NativeSidebarState()))
        assertNotNull(root.rootContent.splitController)
        val tabs = assertIs<UITabBarController>(root.splitContent.childViewControllers.single())
        assertEquals(UITabBarControllerModeAutomatic, tabs.mode)
        assertEquals(root.splitContent, tabs.parentViewController)
    }

    /**
     * From iOS 26 the secondary column extends under the sidebar, and a tab bar controller lays
     * its tab bar and accessory across the column's whole width. The hierarchy starts where the
     * sidebar ends instead, on iOS 18 as well.
     */
    @Test
    fun theTabsStayBesideTheSidebar() {
        val state = NativeSidebarState(initiallyVisible = true)
        val root = show(regular = true, tabs(state))
        val split = assertNotNull(root.rootContent.splitController)
        val tabs = assertIs<UITabBarController>(root.splitContent.childViewControllers.single())
        val width = UIScreen.mainScreen.bounds.useContents { size.width }
        assertTrue(split.primaryColumnWidth > 0.0)
        assertEquals(split.primaryColumnWidth, tabs.view.minXInWindow())
        assertEquals(width - split.primaryColumnWidth, tabs.tabBar.widthInWindow())

        state.hide()
        apply()
        assertEquals(0.0, tabs.view.minXInWindow())
        assertEquals(width, tabs.tabBar.widthInWindow())
    }

    private fun UIView.minXInWindow(): Double = convertRect(bounds, toView = null).useContents { origin.x }

    private fun UIView.widthInWindow(): Double = convertRect(bounds, toView = null).useContents { size.width }

    private val NativeNavigationRootController.splitContent: UIViewController
        get() = assertNotNull(rootContent.splitContent)
}
