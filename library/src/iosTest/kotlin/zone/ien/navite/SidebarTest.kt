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
import platform.UIKit.UINavigationController
import platform.UIKit.UIScreen
import platform.UIKit.UISplitViewController
import platform.UIKit.UISplitViewControllerColumn
import platform.UIKit.UISplitViewControllerDisplayModeOneBesideSecondary
import platform.UIKit.UISplitViewControllerDisplayModeSecondaryOnly
import platform.UIKit.UITabBarController
import platform.UIKit.UITabBarControllerModeAutomatic
import platform.UIKit.UIUserInterfaceSizeClassCompact
import platform.UIKit.UIUserInterfaceSizeClassRegular
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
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
 * nothing in a compact one. The tests run on an iPhone simulator (compact) and make the root
 * regular with trait overrides.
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

    @Test
    fun aCompactRootShowsNoSidebar() {
        val state = NativeSidebarState(initiallyVisible = false)
        val root = show(regular = false, stack(state))
        assertIs<UINavigationController>(root.childViewControllers.single(), "the hierarchy in the root")
        assertNull(root.rootContent.splitController)
        assertFalse(state.isAvailable)
        assertFalse(state.isVisible)
        assertEquals(0, sidebarCompositions)

        state.show()
        apply()
        assertFalse(state.isVisible, "nothing to show in a compact root")
        assertTrue(state.isOpen, "the request is kept for a wide window")
        assertIs<UINavigationController>(root.childViewControllers.single())
        assertEquals(0, sidebarCompositions)
    }

    @Test
    fun aRegularRootShowsTheSidebarBesideTheHierarchy() {
        val state = NativeSidebarState(initiallyVisible = true)
        val root = show(regular = true, stack(state))
        val split = assertIs<UISplitViewController>(root.childViewControllers.single())
        assertEquals(split, root.rootContent.splitController)
        val navigation = assertNotNull(root.splitContent.childViewControllers.singleOrNull() as? UINavigationController)
        assertEquals(1, navigation.viewControllers.size)
        assertTrue(state.isAvailable)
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
        assertTrue(state.isAvailable)

        // Compact: the split leaves and the same stack goes back into the root.
        root.traitOverrides.horizontalSizeClass = UIUserInterfaceSizeClassCompact
        apply()
        assertNull(root.rootContent.splitController)
        assertEquals(navigation, root.childViewControllers.single(), "the same stack, moved")
        assertFalse(state.isAvailable)
        assertFalse(state.isVisible)
        assertTrue(state.isOpen, "the request is kept for a wide window")
        assertEquals(0, sidebarCompositions, "the column left the window")

        // Regular again: the column comes back as requested, beside the same stack.
        root.traitOverrides.horizontalSizeClass = UIUserInterfaceSizeClassRegular
        apply()
        assertNotNull(root.rootContent.splitController)
        assertEquals(navigation, root.splitContent.childViewControllers.single())
        assertTrue(state.isAvailable)
        assertTrue(state.isVisible)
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
        assertNull(state.presenter, "detached: the state no longer follows the root")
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
        val primary = assertNotNull(split.viewControllerForColumn(UISplitViewControllerColumn.UISplitViewControllerColumnPrimary))
        val sidebarView = (primary.navigationController ?: primary).view
        val sidebarEdge = sidebarView.convertRect(sidebarView.bounds, toView = null).useContents { origin.x + size.width }
        assertTrue(sidebarEdge > 0.0 && sidebarEdge < width)
        assertEquals(sidebarEdge, tabs.view.minXInWindow(), 0.5)
        assertEquals(width - sidebarEdge, tabs.tabBar.widthInWindow(), 0.5)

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
