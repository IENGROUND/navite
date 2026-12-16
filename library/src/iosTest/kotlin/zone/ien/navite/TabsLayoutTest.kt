package zone.ien.navite

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.navigation3.runtime.NavEntry
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.Foundation.NSDate
import platform.Foundation.NSRunLoop
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.runUntilDate
import platform.UIKit.UIColor
import platform.UIKit.UIEdgeInsetsMake
import platform.UIKit.UINavigationController
import platform.UIKit.UIScreen
import platform.UIKit.UISearchTab
import platform.UIKit.UITab
import platform.UIKit.UITabBarController
import platform.UIKit.UITabBarControllerDelegateProtocol
import platform.UIKit.UITabPlacementPinned
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.additionalSafeAreaInsets
import platform.UIKit.childViewControllers
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * [NativeTabs] on `UITabBarController.tabs` (UITab, UISearchTab), in a window. UIKit objects are
 * compared with `assertEquals` (`isEqual:`): Kotlin/Native's `===` can tell two references to one
 * Objective-C object apart.
 */
@OptIn(ExperimentalForeignApi::class)
class TabsLayoutTest {
    private val windows = mutableListOf<UIWindow>()

    @AfterTest
    fun hideWindows() {
        windows.forEach { it.hidden = true }
        windows.clear()
    }

    private fun spin(times: Int = 20) = repeat(times) {
        NSRunLoop.mainRunLoop.runUntilDate(NSDate.dateWithTimeIntervalSinceNow(0.02))
    }

    private fun apply() {
        Snapshot.sendApplyNotifications()
        spin()
    }

    private fun window(root: UIViewController) = UIWindow(frame = UIScreen.mainScreen.bounds).apply {
        rootViewController = root
        makeKeyAndVisible()
        windows += this
    }

    private fun show(content: @Composable () -> Unit): UITabBarController {
        val controller = NativeNavigationViewController(content = content)
        window(controller)
        spin()
        return assertIs<UITabBarController>(controller.childViewControllers.single())
    }

    private fun UITabBarController.tab(index: Int) = assertIs<UITab>(tabs[index])

    private fun UITabBarController.navigation(index: Int) = assertIs<UINavigationController>(tab(index).viewController)

    private val entryProvider: (String) -> NavEntry<String> = { NavEntry(it, metadata = nativeScreen(title = it, largeTitle = true)) {} }

    @Test
    fun unselectedTabsLoadNoViewBeforeTheyAreShown() {
        val tabs = show {
            NativeNavigationTint(Color.Red) {
                NativeTabs(
                    tabs = listOf(NativeTab("Home", "house", listOf("home")), NativeTab("Settings", "gearshape", listOf("settings"))),
                    selectedTab = 0,
                    onTabSelected = {},
                    entryProvider = entryProvider,
                ) {}
            }
        }
        // A view loaded off screen lays its navigation bar out inline on iOS 18: the large title starts collapsed.
        assertFalse(tabs.navigation(1).isViewLoaded())
        val red = UIColor(red = 1.0, green = 0.0, blue = 0.0, alpha = 1.0)
        assertEquals(red, tabs.navigation(0).view.tintColor)
        assertEquals(red, tabs.navigation(1).navigationBar.tintColor)
    }

    @Test
    fun theAppsOwnSelectionIsNotReportedBack() {
        val selected = mutableIntStateOf(0)
        val reported = mutableListOf<Int>()
        val tabs = show {
            NativeTabs(
                tabs = listOf(
                    NativeTab("Home", "house", listOf("home")),
                    NativeTab("Settings", "gearshape", listOf("settings")),
                    NativeSearchTab(listOf("search")),
                ),
                selectedTab = selected.intValue,
                onTabSelected = { reported += it },
                entryProvider = entryProvider,
            ) {}
        }
        selected.intValue = 1
        apply()
        selected.intValue = 2
        apply()
        assertEquals(emptyList(), reported)
        assertEquals(tabs.tab(2), tabs.selectedTab)
        // The user selects a tab (or UIKit returns from search): reported once.
        val delegate = assertIs<UITabBarControllerDelegateProtocol>(tabs.delegate)
        delegate.tabBarController(tabs, didSelectTab = tabs.tab(0), previousTab = tabs.tab(2))
        assertEquals(listOf(0), reported)
    }

    @Test
    fun searchTabIsAPinnedUISearchTab() {
        val activates = mutableStateOf(false)
        val tabs = show {
            NativeTabs(
                tabs = listOf(
                    NativeTab("Home", "house", listOf("home")),
                    NativeSearchTab(listOf("search"), automaticallyActivatesSearch = activates.value),
                ),
                selectedTab = 0,
                onTabSelected = {},
                entryProvider = entryProvider,
            ) {}
        }
        val search = assertIs<UISearchTab>(tabs.tab(1))
        assertEquals(UITabPlacementPinned, search.preferredPlacement)
        assertFalse(tabs.showsTabApart)
        activates.value = true
        apply()
        // automaticallyActivatesSearch arrived in iOS 26; below it is ignored.
        assertEquals(isIos26, tabs.showsTabApart)
        assertEquals(search, tabs.tab(1))
    }

    @Test
    fun prominentTabFollowsTheDeclaration() {
        val prominent = mutableStateOf<Int?>(null)
        val tabs = show {
            NativeTabs(
                tabs = listOf(NativeTab("Home", "house", listOf("home")), NativeSearchTab(listOf("search"))),
                selectedTab = 0,
                onTabSelected = {},
                prominentTab = prominent.value,
                entryProvider = entryProvider,
            ) {}
        }
        assertFalse(tabs.showsTabApart)
        prominent.value = 1
        apply()
        // prominentTabIdentifier arrived in iOS 27; below it is ignored.
        assertEquals(isIos27, tabs.showsTabApart)
        prominent.value = 0
        apply()
        assertEquals(isIos27, tabs.showsTabApart)
        prominent.value = null
        apply()
        assertFalse(tabs.showsTabApart)
    }

    @Test
    fun tabsKeepTheirControllersUntilTheirRolesChange() {
        val title = mutableStateOf("Settings")
        val badge = mutableStateOf<Int?>(null)
        val search = mutableStateOf(false)
        val tabs = show {
            val second = if (search.value) {
                NativeSearchTab(listOf("search"))
            } else {
                NativeTab(title.value, "gearshape", listOf("settings"), image = null, badgeCount = badge.value)
            }
            NativeTabs(
                tabs = listOf(NativeTab("Home", "house", listOf("home")), second),
                selectedTab = 0,
                onTabSelected = {},
                entryProvider = entryProvider,
            ) {}
        }
        val settingsTab = tabs.tab(1)
        val settings = tabs.navigation(1)
        title.value = "Preferences"
        badge.value = 2
        apply()
        assertEquals(settingsTab, tabs.tab(1))
        assertEquals(settings, tabs.navigation(1))
        assertEquals("Preferences", settingsTab.title)
        assertEquals("2", settingsTab.badgeValue)
        search.value = true
        apply()
        assertIs<UISearchTab>(tabs.tab(1))
        assertNotEquals(settings, tabs.navigation(1))
        assertEquals(1, tabs.navigation(1).viewControllers.size)
    }

    @Test
    fun tabBarPreviewCopiesTheTabsAndLaysTheBarOutWithTheWindowSafeArea() {
        val tabs = show {
            NativeTabs(
                tabs = listOf(
                    NativeTab("Home", "house", listOf("home"), image = null, badgeCount = 3),
                    NativeTab("Settings", "gearshape", listOf("settings")),
                    NativeSearchTab(listOf("search"), automaticallyActivatesSearch = true),
                ),
                selectedTab = 1,
                onTabSelected = {},
                prominentTab = 2,
                entryProvider = entryProvider,
            ) {}
        }
        val frame = tabs.tabBar.convertRect(tabs.tabBar.bounds, toView = null)
        // The returning screen reserves the tab bar's height in its safe area during a pop.
        val screen = UIViewController()
        screen.additionalSafeAreaInsets = UIEdgeInsetsMake(0.0, 0.0, 49.0, 0.0)
        window(screen)
        val preview = assertIs<UITabBarController>(tabBarPreview(tabs, frame))
        screen.view.addSubview(preview.view)
        preview.view.layoutIfNeeded()
        spin()

        assertEquals(3, preview.tabs.size)
        assertEquals(listOf("Home", "Settings"), (0..1).map { preview.tab(it).title })
        assertEquals(listOf(tabs.tab(0).identifier, tabs.tab(1).identifier), (0..1).map { preview.tab(it).identifier })
        assertEquals("3", preview.tab(0).badgeValue)
        assertIs<UISearchTab>(preview.tab(2))
        assertEquals(preview.tab(1), preview.selectedTab)
        assertEquals(tabs.showsTabApart, preview.showsTabApart)
        assertFalse(preview.view.userInteractionEnabled)

        val expected = frame.useContents { listOf(origin.x, origin.y, size.width, size.height) }
        val actual = preview.tabBar.convertRect(preview.tabBar.bounds, toView = null)
            .useContents { listOf(origin.x, origin.y, size.width, size.height) }
        assertTrue(expected.zip(actual).all { (e, a) -> abs(e - a) < 0.5 }, "preview tab bar $actual, tab bar $expected")
    }
}
