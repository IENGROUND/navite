package zone.ien.navite

import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import kotlinx.cinterop.COpaque
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.interpretCPointer
import kotlinx.cinterop.objcPtr
import kotlinx.cinterop.useContents
import platform.CoreFoundation.CFGetRetainCount
import platform.CoreGraphics.CGPointMake
import platform.Foundation.NSDate
import platform.Foundation.NSRunLoop
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.runUntilDate
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.UIColor
import platform.UIKit.UIEdgeInsetsMake
import platform.QuartzCore.CALayer
import platform.UIKit.UINavigationController
import platform.UIKit.UIScreen
import platform.UIKit.UISearchTab
import platform.UIKit.UISemanticContentAttributeForceRightToLeft
import platform.UIKit.UISemanticContentAttributeUnspecified
import platform.UIKit.UITab
import platform.UIKit.UITabAccessoryEnvironment
import platform.UIKit.UITabBar
import platform.UIKit.UITabBarController
import platform.UIKit.UITabBarControllerDelegateProtocol
import platform.UIKit.UITabBarControllerModeAutomatic
import platform.UIKit.UITabBarControllerModeTabSidebar
import platform.UIKit.UITabBarControllerSidebarPlacementAutomatic
import platform.UIKit.UITabBarControllerSidebarPlacementSidebar
import platform.UIKit.UITabBarMinimizeBehaviorAutomatic
import platform.UIKit.UITabBarMinimizeBehaviorNever
import platform.UIKit.UITabBarMinimizeBehaviorOnScrollDown
import platform.UIKit.UITabBarMinimizeBehaviorOnScrollUp
import platform.UIKit.UITabPlacementPinned
import platform.UIKit.UITraitCollection
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.additionalSafeAreaInsets
import platform.UIKit.childViewControllers
import platform.UIKit.navigationItem
import platform.UIKit.toolbarItems
import platform.UIKit.transitionCoordinator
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
import kotlin.test.fail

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
    fun nativeTabsAcceptsTheOriginalPositionalArguments() {
        val tabs = show {
            NativeTabs(
                twoTabs, 0, {}, emptyList(), {}, null, NativeTabBarMinimizeBehavior.Automatic,
                null, NativeTabSidebar.None, null, NativeProminentTabPlacement.Trailing,
                emptyList(), entryProvider,
            ) {}
        }
        assertEquals(twoTabs.size, tabs.tabs.size)
    }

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
        // The change goes through while the tab bar is hidden for the call; it is shown again.
        assertFalse(tabs.tabBarHidden)
    }

    @Test
    fun aLeadingProminentTabReversesTheTabBarButNotTheAppsIndices() {
        val prominent = mutableStateOf<Int?>(0)
        val placement = mutableStateOf(NativeProminentTabPlacement.Leading)
        val sidebar = mutableStateOf(NativeTabSidebar.None)
        val selected = mutableIntStateOf(0)
        val reported = mutableListOf<Int>()
        val tabs = show {
            NativeTabs(
                tabs = listOf(
                    NativeTab("Chat", "bubble.left", listOf("chat")),
                    NativeTab("Home", "house", listOf("home")),
                    NativeTab("Settings", "gearshape", listOf("settings")),
                ),
                selectedTab = selected.intValue,
                onTabSelected = { reported += it },
                prominentTab = prominent.value,
                tabSidebar = sidebar.value,
                prominentTabPlacement = placement.value,
                entryProvider = entryProvider,
            ) {}
        }
        val inOrder = listOf("Chat", "Home", "Settings")
        // A prominent tab is shown apart from iOS 27; below, the tab bar stays as it is.
        val leading = if (isIos27) inOrder.reversed() else inOrder
        fun check(titles: List<String>, phase: String) {
            assertEquals(titles, tabs.tabs.map { assertIs<UITab>(it).title }, phase)
            val direction = if (titles == inOrder) UISemanticContentAttributeUnspecified else UISemanticContentAttributeForceRightToLeft
            assertEquals(direction, tabs.tabBar.semanticContentAttribute, phase)
            assertFalse(tabs.tabBarHidden, phase)
        }
        check(leading, "leading")
        assertEquals("Chat", tabs.selectedTab?.title)
        // Only the app's selected tab was shown at launch, not the first one UIKit has.
        assertFalse(tabs.navigation(leading.indexOf("Settings")).isViewLoaded())

        val settings = tabs.tab(leading.indexOf("Settings"))
        val delegate = assertIs<UITabBarControllerDelegateProtocol>(tabs.delegate)
        delegate.tabBarController(tabs, didSelectTab = settings, previousTab = null)
        assertEquals(listOf(2), reported, "the app's index")
        selected.intValue = 2
        apply()
        assertEquals("Settings", tabs.selectedTab?.title)

        placement.value = NativeProminentTabPlacement.Trailing
        apply()
        check(inOrder, "trailing")
        placement.value = NativeProminentTabPlacement.Leading
        apply()
        check(leading, "leading again")
        // A sidebar would list the tabs in reverse.
        sidebar.value = NativeTabSidebar.Adaptable
        apply()
        check(inOrder, "with a tab sidebar")
        sidebar.value = NativeTabSidebar.None
        prominent.value = null
        apply()
        check(inOrder, "without a prominent tab")
        assertEquals("Settings", tabs.selectedTab?.title, "the changes keep the selected tab")
        assertEquals(settings, tabs.selectedTab)
        assertEquals(listOf(2), reported, "and report no selection")
    }

    @Test
    fun aSearchTabKeepsTheTabBarsDirection() {
        val reported = mutableListOf<Int>()
        val tabs = show {
            NativeTabs(
                tabs = listOf(NativeTab("Home", "house", listOf("home")), NativeSearchTab(listOf("search"))),
                selectedTab = 0,
                onTabSelected = { reported += it },
                prominentTab = 0,
                prominentTabPlacement = NativeProminentTabPlacement.Leading,
                entryProvider = entryProvider,
            ) {}
        }
        assertIs<UISearchTab>(tabs.tab(1))
        assertEquals(UISemanticContentAttributeUnspecified, tabs.tabBar.semanticContentAttribute)
        assertEquals(tabs.tab(0), tabs.selectedTab)
        assertEquals(emptyList(), reported)
    }

    @Test
    fun aProminentTabChangeLeavesAHiddenTabBarHidden() {
        val prominent = mutableStateOf<Int?>(1)
        val tabs = show {
            NativeTabs(
                tabs = listOf(NativeTab("Home", "house", listOf("home", "detail")), NativeSearchTab(listOf("search"))),
                selectedTab = 0,
                onTabSelected = {},
                prominentTab = prominent.value,
                entryProvider = { key -> NavEntry(key, metadata = nativeScreen(title = key, hidesTabBar = key == "detail")) {} },
            ) {}
        }
        spin()
        assertTrue(tabs.tabBarHidden, "the detail on top hides the tab bar")
        prominent.value = null
        apply()
        assertFalse(tabs.showsTabApart)
        assertTrue(tabs.tabBarHidden)
        prominent.value = 1
        apply()
        assertEquals(isIos27, tabs.showsTabApart)
        assertTrue(tabs.tabBarHidden)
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
    fun addingAndRemovingSearchKeepsTheHomeTabScreenAndBadge() {
        val search = mutableStateOf(false)
        val badge = mutableStateOf<Int?>(2)
        val tabs = show {
            val home = NativeTab("Home", "house", listOf("home", "detail"), image = null, badgeCount = badge.value)
            NativeTabs(
                tabs = if (search.value) listOf(home, NativeSearchTab(listOf("search"))) else listOf(home),
                selectedTab = 0,
                onTabSelected = {},
                entryProvider = entryProvider,
            ) {}
        }
        val homeTab = tabs.tab(0)
        val homeNavigation = tabs.navigation(0)
        val detail = assertNotNull(homeNavigation.topViewController)

        badge.value = null
        search.value = true
        apply()
        assertIs<UISearchTab>(tabs.tab(1))
        assertEquals(homeTab, tabs.tab(0))
        assertEquals(homeNavigation, tabs.navigation(0))
        assertEquals(detail, tabs.navigation(0).topViewController)
        assertEquals("2", tabs.tab(0).badgeValue)

        search.value = false
        apply()
        assertEquals(1, tabs.tabs.size)
        assertEquals(homeTab, tabs.tab(0))
        assertEquals(detail, tabs.navigation(0).topViewController)
        assertEquals("2", tabs.tab(0).badgeValue)
    }

    private val twoTabs = listOf(NativeTab("Home", "house", listOf("home")), NativeTab("Settings", "gearshape", listOf("settings")))

    @Test
    fun sidebarFollowsTheDeclaration() {
        val sidebar = mutableStateOf(NativeTabSidebar.Preferred)
        val tabs = show {
            NativeTabs(
                tabs = twoTabs,
                selectedTab = 0,
                onTabSelected = {},
                tabSidebar = sidebar.value,
                entryProvider = entryProvider,
            ) {}
        }
        assertEquals(UITabBarControllerModeTabSidebar, tabs.mode)
        // The sidebar's preferredPlacement arrived in iOS 27; below it is not touched.
        if (isIos27) assertEquals(UITabBarControllerSidebarPlacementSidebar, tabs.sidebar.preferredPlacement)
        sidebar.value = NativeTabSidebar.Adaptable
        apply()
        assertEquals(UITabBarControllerModeTabSidebar, tabs.mode)
        if (isIos27) assertEquals(UITabBarControllerSidebarPlacementAutomatic, tabs.sidebar.preferredPlacement)
        sidebar.value = NativeTabSidebar.None
        apply()
        assertEquals(UITabBarControllerModeAutomatic, tabs.mode)
        if (isIos27) assertEquals(UITabBarControllerSidebarPlacementAutomatic, tabs.sidebar.preferredPlacement)
        // The tabs and their stacks are the same ones.
        assertEquals(2, tabs.tabs.size)
        assertEquals(listOf("home"), tabs.navigation(0).viewControllers.map { (it as UIViewController).navigationItem.title })
    }

    @Test
    fun minimizeBehaviorFollowsTheDeclaration() {
        val behavior = mutableStateOf(NativeTabBarMinimizeBehavior.OnScrollDown)
        val tabs = show {
            NativeTabs(
                tabs = twoTabs,
                selectedTab = 0,
                onTabSelected = {},
                tabBarMinimizeBehavior = behavior.value,
                entryProvider = entryProvider,
            ) {}
        }
        // tabBarMinimizeBehavior arrived in iOS 26; below it is ignored.
        if (!isIos26) return
        assertEquals(UITabBarMinimizeBehaviorOnScrollDown, tabs.tabBarMinimizeBehavior)
        behavior.value = NativeTabBarMinimizeBehavior.OnScrollUp
        apply()
        assertEquals(UITabBarMinimizeBehaviorOnScrollUp, tabs.tabBarMinimizeBehavior)
        behavior.value = NativeTabBarMinimizeBehavior.Automatic
        apply()
        assertEquals(UITabBarMinimizeBehaviorAutomatic, tabs.tabBarMinimizeBehavior)
    }

    @Test
    fun aLeadingProminentTabTurnsTheAccessorysContainerWithTheTabBar() {
        val placement = mutableStateOf(NativeProminentTabPlacement.Leading)
        val tabs = show {
            NativeTabs(
                tabs = twoTabs,
                selectedTab = 0,
                onTabSelected = {},
                prominentTab = 0,
                tabBarMinimizeBehavior = NativeTabBarMinimizeBehavior.OnScrollDown,
                bottomAccessory = { _ -> },
                prominentTabPlacement = placement.value,
                entryProvider = entryProvider,
            ) {}
        }
        if (!isIos26) return
        fun check(reversed: Boolean) {
            assertEquals(UITabBarMinimizeBehaviorOnScrollDown, tabs.tabBarMinimizeBehavior)
            val container = assertNotNull(tabs.tabBar.superview)
            assertEquals(reversed, tabs.tabBar.semanticContentAttribute != UISemanticContentAttributeUnspecified, "the tab bar")
            assertEquals(tabs.tabBar.semanticContentAttribute, container.semanticContentAttribute, "the view with both")
            assertEquals(UISemanticContentAttributeUnspecified, tabs.view.semanticContentAttribute, "the screens")
        }
        check(reversed = isIos27)
        placement.value = NativeProminentTabPlacement.Trailing
        apply()
        check(reversed = false)
        placement.value = NativeProminentTabPlacement.Leading
        apply()
        check(reversed = isIos27)
    }

    @Test
    fun bottomAccessoryKeepsOneAccessoryAndComesBackAfterNull() {
        val shown = mutableStateOf(true)
        val label = mutableStateOf("A")
        val tabs = show {
            val text = label.value
            NativeTabs(
                tabs = twoTabs,
                selectedTab = 0,
                onTabSelected = {},
                bottomAccessory = if (shown.value) { _ -> BasicText(text) } else null,
                entryProvider = entryProvider,
            ) {}
        }
        // bottomAccessory arrived in iOS 26; below it is ignored.
        assertEquals(isIos26, isNativeBottomAccessoryAvailable)
        assertEquals(isIos26, tabs.hasBottomAccessory)
        if (!isIos26) return
        val accessory = assertNotNull(tabs.bottomAccessory)
        assertEquals(NativeAccessoryPlacement.Expanded, accessory.contentView.traitCollection.accessoryPlacement)
        label.value = "B"
        apply()
        assertEquals(accessory, tabs.bottomAccessory)
        shown.value = false
        apply()
        assertNull(tabs.bottomAccessory)
        shown.value = true
        apply()
        assertEquals(accessory, tabs.bottomAccessory)
    }

    @Test
    fun tabAccessoryIsCreatedThroughTheRuntimeWithoutAnExtraReference() {
        val contentView = UIView()
        val accessory = tabAccessoryIfAvailable(contentView)
        if (!isIos26) {
            assertNull(accessory)
            return
        }
        assertNotNull(accessory)
        assertEquals(contentView, accessory.contentView)
        // Only the Kotlin reference: the one from alloc is balanced.
        assertEquals(1, CFGetRetainCount(interpretCPointer<COpaque>(accessory.objcPtr())))
    }

    @Test
    fun accessoryPlacementFollowsTheTabAccessoryEnvironment() {
        if (!isIos26) {
            assertNull(UITraitCollection().accessoryPlacement)
            return
        }
        val placements = listOf(
            UITabAccessoryEnvironment.UITabAccessoryEnvironmentUnspecified,
            UITabAccessoryEnvironment.UITabAccessoryEnvironmentNone,
            UITabAccessoryEnvironment.UITabAccessoryEnvironmentRegular,
            UITabAccessoryEnvironment.UITabAccessoryEnvironmentInline,
        ).map { UITraitCollection.traitCollectionWithTabAccessoryEnvironment(it).accessoryPlacement }
        // Out of a tab bar (none, also while UIKit takes it off) or untold: the view keeps its layout.
        assertEquals(listOf(null, null, NativeAccessoryPlacement.Expanded, NativeAccessoryPlacement.Inline), placements)
    }

    private fun showDetailTabs(accessory: () -> Boolean): Pair<UITabBarController, MutableList<String>> {
        val home = mutableStateListOf("home")
        val tabs = show {
            NativeTabs(
                tabs = listOf(NativeTab("Home", "house", home), NativeTab("Settings", "gearshape", listOf("settings"))),
                selectedTab = 0,
                onTabSelected = {},
                bottomAccessory = if (accessory()) { _ -> } else null,
                entryProvider = detailEntries,
            ) {}
        }
        return tabs to home
    }

    /** "detail" hides the tab bar; "toolbar" hides the tab bar and the bottom accessory. */
    private val detailEntries: (String) -> NavEntry<String> = { key ->
        val metadata = if (key == "toolbar") {
            nativeScreen(title = key, hidesTabBar = true, hidesBottomAccessory = true)
        } else {
            nativeScreen(title = key, hidesTabBar = key == "detail")
        }
        NavEntry(key, metadata = metadata) {}
    }

    @Test
    fun aScreenThatHidesTheAccessoryTakesItOffWhileItIsOnTop() {
        val home = mutableStateListOf("home")
        val selected = mutableIntStateOf(0)
        val tabs = show {
            NativeTabs(
                tabs = listOf(NativeTab("Home", "house", home), NativeTab("Settings", "gearshape", listOf("settings"))),
                selectedTab = selected.value,
                onTabSelected = { selected.value = it },
                bottomAccessory = { _ -> },
                entryProvider = detailEntries,
            ) {}
        }
        assertEquals(isIos26, tabs.hasBottomAccessory)
        home += "toolbar"
        apply()
        spin(30)
        assertTrue(tabs.tabBarHidden)
        assertFalse(tabs.hasBottomAccessory)
        // Without the accessory, the screen's inset is the window's (or its toolbar's).
        val toolbar = assertIs<ComposeScreenController>(tabs.navigation(0).topViewController)
        assertEquals(assertNotNull(tabs.view.window).bottomSafeArea, toolbar.bottomInsetWithoutTabBar)
        // A screen pushed above it shows the accessory again.
        home += "detail"
        apply()
        spin(30)
        assertEquals(isIos26, tabs.hasBottomAccessory)
        home.removeAt(2)
        apply()
        spin(30)
        assertFalse(tabs.hasBottomAccessory)
        // Another tab's screen decides while that tab is shown.
        selected.value = 1
        apply()
        spin(30)
        assertEquals(isIos26, tabs.hasBottomAccessory)
        selected.value = 0
        apply()
        spin(30)
        assertFalse(tabs.hasBottomAccessory)
        home.removeAt(1)
        apply()
        spin(30)
        assertFalse(tabs.tabBarHidden)
        assertEquals(isIos26, tabs.hasBottomAccessory)
    }

    @Test
    fun aUIKitPopBringsTheAccessoryBackAsItStarts() {
        val (tabs, home) = showDetailTabs { true }
        home += "toolbar"
        apply()
        spin(30)
        assertFalse(tabs.hasBottomAccessory)
        val navigation = tabs.navigation(0)
        // A back button pop: UIKit starts it, the app's back stack changes once it ends.
        navigation.popViewControllerAnimated(true)
        spin(3)
        assertNotNull(navigation.transitionCoordinator, "the pop is still running")
        assertEquals(listOf("home", "toolbar"), home.toList())
        assertEquals(isIos26, tabs.hasBottomAccessory)
        if (isIos26) {
            // The tab bar comes back with the pop, in place and already laid out for the accessory.
            val homeScreen = assertIs<ComposeScreenController>(navigation.viewControllers.single())
            assertFalse(tabs.tabBarHidden)
            assertFalse(homeScreen.view.containsTabBar())
        }
        spin(30)
        assertEquals(listOf("home"), home.toList())
        assertFalse(tabs.tabBarHidden)
        assertEquals(isIos26, tabs.hasBottomAccessory)
    }

    private val UIView.bottomSafeArea: Double get() = safeAreaInsets.useContents { bottom }

    @Test
    fun screensThatHideTheTabBarKeepTheAccessorysSpace() {
        val accessory = mutableStateOf(true)
        val (tabs, home) = showDetailTabs { accessory.value }
        home += "detail"
        apply()
        spin(30)
        val detail = assertIs<ComposeScreenController>(tabs.navigation(0).topViewController)
        val windowBottom = assertNotNull(tabs.view.window).bottomSafeArea
        assertTrue(tabs.tabBarHidden)
        if (!isIos26) {
            assertEquals(windowBottom, detail.bottomInsetWithoutTabBar)
            return
        }
        // UIKit keeps the accessory above the home indicator: the stack's safe area includes it.
        val stackBottom = tabs.navigation(0).view.bottomSafeArea
        assertTrue(stackBottom > windowBottom, "stack $stackBottom, window $windowBottom")
        assertEquals(stackBottom, detail.bottomInsetWithoutTabBar)
        accessory.value = false
        apply()
        assertEquals(windowBottom, detail.bottomInsetWithoutTabBar)
    }

    @Test
    fun aScreenThatHidesTheTabBarKeepsItsContentAboveItsToolbar() {
        val home = mutableStateListOf("home")
        var padding: PaddingValues? = null
        val tabs = show {
            NativeTabs(
                tabs = listOf(NativeTab("Home", "house", home), NativeTab("Settings", "gearshape", listOf("settings"))),
                selectedTab = 0,
                onTabSelected = {},
                entryProvider = { key ->
                    NavEntry(key, metadata = nativeScreen(title = key, hidesTabBar = key == "detail")) {
                        if (key == "detail") {
                            NativeBarItems(toolbar = listOf(NativeBarButton(title = "Delete", onClick = {})))
                            val values = nativeContentPadding()
                            SideEffect { padding = values }
                        }
                    }
                },
            ) {}
        }
        home += "detail"
        apply()
        spin(30)
        val navigation = tabs.navigation(0)
        val detail = assertIs<ComposeScreenController>(navigation.topViewController)
        assertTrue(tabs.tabBarHidden)
        assertFalse(navigation.toolbarHidden)
        val windowBottom = assertNotNull(tabs.view.window).bottomSafeArea
        // UIKit's safe area of the screen includes the toolbar. On iOS 26+ the floating toolbar is not
        // in the window, so its frame cannot tell the space it takes (27.3: 82pt; the window's 34pt).
        val screenBottom = detail.view.bottomSafeArea
        assertTrue(screenBottom > windowBottom, "screen $screenBottom, window $windowBottom")
        val bottomPadding = assertNotNull(padding).calculateBottomPadding().value.toDouble()
        assertTrue(bottomPadding >= screenBottom - 0.5, "padding $bottomPadding, screen $screenBottom")
    }

    @Test
    fun aPushedScreenShowsItsToolbarAsThePushStartsWhileItsBarItemsWait() {
        val home = mutableStateListOf("home")
        val tabs = show {
            NativeTabs(
                tabs = listOf(NativeTab("Home", "house", home), NativeTab("Settings", "gearshape", listOf("settings"))),
                selectedTab = 0,
                onTabSelected = {},
                entryProvider = { key ->
                    NavEntry(key, metadata = nativeScreen(title = key, hidesTabBar = key == "detail")) {
                        if (key == "detail") {
                            // A trailing button waits for the push to end (navigation items in a transition).
                            NativeBarItems(
                                trailing = listOf(NativeBarButton(title = "Star", onClick = {})),
                                toolbar = listOf(NativeBarButton(title = "Delete", onClick = {})),
                            )
                        }
                    }
                },
            ) {}
        }
        val navigation = tabs.navigation(0)
        home += "detail"
        Snapshot.sendApplyNotifications()
        spin(3)
        val detail = assertIs<ComposeScreenController>(navigation.topViewController)
        assertNotNull(navigation.transitionCoordinator, "the push is still running")
        assertTrue(detail.navigationItem.rightBarButtonItems.isNullOrEmpty(), "the trailing button waits")
        // The toolbar does not: the screen's safe area has it while the screen moves in.
        assertFalse(navigation.toolbarHidden)
        assertTrue(detail.toolbarItems.orEmpty().isNotEmpty())
        val windowBottom = assertNotNull(tabs.view.window).bottomSafeArea
        assertTrue(detail.view.bottomSafeArea > windowBottom, "screen ${detail.view.bottomSafeArea}, window $windowBottom")
        spin(30)
        assertFalse(detail.navigationItem.rightBarButtonItems.isNullOrEmpty())
        assertFalse(navigation.toolbarHidden)
    }

    private fun UIView.containsTabBar(): Boolean =
        subviews.any { it is UITabBar || (it as UIView).containsTabBar() }

    /** Where the view is on screen now, during an animation too. */
    private fun UIView.presentedMinY(): Double {
        val presented: CALayer = layer.presentationLayer() ?: layer
        return presented.convertRect(presented.bounds, toLayer = null).useContents { origin.y }
    }

    private fun awaitTransitionStart(navigation: UINavigationController, hasUpdatedTabBar: () -> Boolean) {
        repeat(100) {
            if (navigation.transitionCoordinator != null && hasUpdatedTabBar()) return
            NSRunLoop.mainRunLoop.runUntilDate(NSDate.dateWithTimeIntervalSinceNow(0.01))
        }
        fail("the tab bar must update during the navigation transition")
    }

    private fun sampleUntilTransitionEnds(view: UIView?, navigation: UINavigationController): List<Double> {
        val positions = mutableListOf<Double>()
        repeat(200) {
            if (navigation.transitionCoordinator == null) return positions
            view?.let { positions += it.presentedMinY() }
            NSRunLoop.mainRunLoop.runUntilDate(NSDate.dateWithTimeIntervalSinceNow(0.01))
        }
        assertNull(navigation.transitionCoordinator, "the navigation transition must finish")
        return positions
    }

    /**
     * iOS 26+: the tab bar stays in place and the accessory moves with the push and the pop, as
     * UIKit's `hidesBottomBarWhenPushed` does. Below iOS 26 the screen that shows the tab bar
     * carries a copy of it. The screen with the tab bar keeps its layout during both.
     */
    @Test
    fun theTabBarAndTheAccessoryFollowThePushAndThePop() {
        val (tabs, home) = showDetailTabs { true }
        val navigation = tabs.navigation(0)
        val homeScreen = assertIs<ComposeScreenController>(navigation.viewControllers.single())
        val accessory = assertIs<NativeTabBarController>(tabs).accessory?.contentView
        assertEquals(isIos26, accessory != null)
        val homeBottom = homeScreen.view.bottomSafeArea
        val aboveTabBar = accessory?.presentedMinY()

        home += "detail"
        Snapshot.sendApplyNotifications()
        awaitTransitionStart(navigation) {
            tabs.tabBarHidden && homeScreen.view.containsTabBar() == !isIos26
        }
        assertEquals(homeBottom, homeScreen.view.bottomSafeArea, 0.5)
        val pushPositions = sampleUntilTransitionEnds(accessory, navigation)
        assertNull(navigation.transitionCoordinator)
        assertFalse(homeScreen.view.containsTabBar())
        val atBottom = accessory?.presentedMinY()

        home.removeAt(1)
        Snapshot.sendApplyNotifications()
        awaitTransitionStart(navigation) {
            tabs.tabBarHidden == !isIos26 && homeScreen.view.containsTabBar() == !isIos26
        }
        assertEquals(homeBottom, homeScreen.view.bottomSafeArea, 0.5)
        val popPositions = sampleUntilTransitionEnds(accessory, navigation)
        assertFalse(tabs.tabBarHidden)
        assertFalse(homeScreen.view.containsTabBar())
        assertEquals(0.0, homeScreen.additionalSafeAreaInsets.useContents { bottom })
        assertNull(homeScreen.bottomInsetWithoutTabBar)
        if (accessory == null) return
        val positions = "accessory $aboveTabBar, push $pushPositions, bottom $atBottom, pop $popPositions"
        val top = assertNotNull(aboveTabBar)
        val bottom = assertNotNull(atBottom)
        assertTrue(pushPositions.any { it > top + 1 && it < bottom - 1 }, positions)
        assertTrue(popPositions.any { it > top + 1 && it < bottom - 1 }, positions)
        assertEquals(aboveTabBar, accessory.presentedMinY(), 0.5)
    }

    private fun showTallAccessory(
        height: () -> NativeAccessoryHeight,
        content: @Composable (NativeAccessoryPlacement) -> Unit = {},
        accessory: () -> Boolean = { true },
    ): Pair<NativeTabBarController, MutableList<String>> {
        val home = mutableStateListOf("home")
        val tabs = show {
            NativeTabs(
                tabs = listOf(NativeTab("Home", "house", home), NativeTab("Settings", "gearshape", listOf("settings"))),
                selectedTab = 0,
                onTabSelected = {},
                tabBarMinimizeBehavior = NativeTabBarMinimizeBehavior.OnScrollDown,
                bottomAccessory = content.takeIf { accessory() },
                bottomAccessoryHeight = height(),
                entryProvider = detailEntries,
            ) {}
        }
        return assertIs<NativeTabBarController>(tabs) to home
    }

    private val UIViewController.addedBottomInset: Double get() = additionalSafeAreaInsets.useContents { bottom }

    /** The accessory's height above its slot, whose bottom it always shares. */
    private fun NativeTabBarController.heightAboveSlot(): Double {
        val view = assertNotNull(accessory).contentView
        val slot = assertNotNull(view.superview).bounds.useContents { size.height }
        return view.frame.useContents {
            assertEquals(slot, origin.y + size.height, 0.5, "the bottom stays in the slot")
            size.height - slot
        }
    }

    private fun NativeTabBarController.slotHeight(): Double =
        assertNotNull(accessory?.contentView?.superview).bounds.useContents { size.height }

    @Test
    fun aSystemSizedInlineAccessoryDoesNotFadeTheTabBarWhenItsHeightChanges() {
        val height = mutableStateOf<NativeAccessoryHeight>(NativeAccessoryHeight.System)
        val (tabs, _) = showTallAccessory({ height.value })
        if (!isIos26 || UIAccessibilityIsReduceMotionEnabled()) return
        val accessoryView = assertNotNull(tabs.accessory).contentView
        accessoryView.traitOverrides.tabAccessoryEnvironment = UITabAccessoryEnvironment.UITabAccessoryEnvironmentInline
        spin()
        assertEquals(NativeAccessoryPlacement.Inline, accessoryView.traitCollection.accessoryPlacement)
        val restingAlpha = tabs.tabBar.alpha
        height.value = NativeAccessoryHeight.Fixed(40.dp)
        Snapshot.sendApplyNotifications()
        repeat(20) {
            spin(times = 1)
            val presentedAlpha = tabs.tabBar.layer.presentationLayer()?.opacity ?: tabs.tabBar.layer.opacity
            assertEquals(restingAlpha, presentedAlpha.toDouble(), 0.01)
        }
        assertEquals(UITabBarMinimizeBehaviorOnScrollDown, tabs.tabBarMinimizeBehavior)
        assertEquals(0.0, tabs.heightAboveSlot(), 0.5)
    }

    @Test
    fun theAccessorysHeightGrowsUpwardsWithTheScreensSafeArea() {
        val height = mutableStateOf<NativeAccessoryHeight>(NativeAccessoryHeight.System)
        val (tabs, _) = showTallAccessory({ height.value })
        val screen = tabs.navigation(0).viewControllers.single() as UIViewController
        val safeArea = screen.view.bottomSafeArea
        val tabBarY = tabs.tabBar.presentedMinY()
        height.value = NativeAccessoryHeight.Fixed(160.dp)
        apply()
        spin(40)
        if (!isIos26) {
            assertFalse(tabs.hasTallAccessory)
            assertEquals(0.0, screen.addedBottomInset)
            return
        }
        val extra = 160.0 - tabs.slotHeight()
        assertTrue(extra > 0.0)
        assertEquals(extra, tabs.heightAboveSlot(), 0.5)
        assertEquals(safeArea + extra, screen.view.bottomSafeArea, 0.5)
        assertEquals(tabBarY, tabs.tabBar.presentedMinY(), 0.5)
        // The tab bar stays expanded for it, then minimizes as declared again.
        assertEquals(UITabBarMinimizeBehaviorNever, tabs.tabBarMinimizeBehavior)
        height.value = NativeAccessoryHeight.System
        apply()
        spin(40)
        assertEquals(0.0, tabs.heightAboveSlot(), 0.5)
        assertEquals(safeArea, screen.view.bottomSafeArea, 0.5)
        assertEquals(UITabBarMinimizeBehaviorOnScrollDown, tabs.tabBarMinimizeBehavior)
    }

    @Test
    fun theAccessoryFollowsItsContentsHeight() {
        val mode = mutableStateOf<NativeAccessoryHeight>(NativeAccessoryHeight.Content)
        val content = mutableStateOf(120.dp)
        val (tabs, _) = showTallAccessory({ mode.value }, content = { Box(Modifier.height(content.value)) })
        if (!isIos26) return
        val screen = tabs.navigation(0).viewControllers.single() as UIViewController
        fun check(height: Double, phase: String) {
            spin(40)
            val extra = height - tabs.slotHeight()
            assertEquals(extra, tabs.heightAboveSlot(), 0.5, phase)
            assertEquals(extra, screen.addedBottomInset, 0.5, phase)
            assertEquals(extra > 0.0, tabs.tabBarMinimizeBehavior == UITabBarMinimizeBehaviorNever, phase)
        }
        check(120.0, "first")
        content.value = 200.dp
        apply()
        check(200.0, "higher")
        content.value = 20.dp
        apply()
        check(tabs.slotHeight(), "lower than the system's")
        content.value = 200.dp
        mode.value = NativeAccessoryHeight.System
        apply()
        check(tabs.slotHeight(), "the system's")
        mode.value = NativeAccessoryHeight.Content
        apply()
        check(200.0, "the content's again")
    }

    @Test
    fun theAccessorysHeightStaysBetweenTheSystemsAndTheSafeArea() {
        val height = mutableStateOf(NativeAccessoryHeight.Fixed(20.dp))
        val (tabs, _) = showTallAccessory({ height.value })
        if (!isIos26) return
        val screen = tabs.navigation(0).viewControllers.single() as UIViewController
        assertEquals(0.0, tabs.heightAboveSlot(), 0.5)
        assertEquals(0.0, screen.addedBottomInset)
        assertEquals(UITabBarMinimizeBehaviorOnScrollDown, tabs.tabBarMinimizeBehavior)
        height.value = NativeAccessoryHeight.Fixed(5000.dp)
        apply()
        spin(40)
        assertTrue(tabs.heightAboveSlot() > 0.0)
        assertEquals(tabs.view.safeAreaInsets.useContents { top }, assertNotNull(tabs.accessory).contentView.presentedMinY(), 0.5)
    }

    @Test
    fun aChangeOfMindTurnsTheAccessorysHeightAround() {
        val height = mutableStateOf<NativeAccessoryHeight>(NativeAccessoryHeight.System)
        val (tabs, _) = showTallAccessory({ height.value })
        if (!isIos26) return
        val view = assertNotNull(tabs.accessory).contentView
        val collapsed = view.presentedMinY()
        fun sample(count: Int) = List(count) {
            NSRunLoop.mainRunLoop.runUntilDate(NSDate.dateWithTimeIntervalSinceNow(0.01))
            view.presentedMinY()
        }
        height.value = NativeAccessoryHeight.Fixed(160.dp)
        Snapshot.sendApplyNotifications()
        val up = mutableListOf(collapsed)
        repeat(100) { if (up.last() > collapsed - 40) up += sample(1) }
        height.value = NativeAccessoryHeight.System
        Snapshot.sendApplyNotifications()
        val back = sample(80)
        val positions = "from $collapsed, up $up, back $back"
        assertTrue(up.last() in (collapsed - 105)..(collapsed - 40), positions)
        // It goes on from where it was: no frame jumps to either end.
        val all = up + back
        all.zipWithNext().forEach { (a, b) -> assertTrue(kotlin.math.abs(a - b) < 40, positions) }
        assertEquals(collapsed, all.last(), 0.5, positions)
    }

    /**
     * A minimized tab bar expands for the height, and UIKit changes the safe area for that without
     * animation. The test makes that change itself: only a pan minimizes the tab bar.
     */
    @Test
    fun thePaddingFollowsTheHeightAsTheTabBarExpandsForIt() {
        val height = mutableStateOf<NativeAccessoryHeight>(NativeAccessoryHeight.System)
        var padding = -1f
        val tabs = assertIs<NativeTabBarController>(
            show {
                NativeTabs(
                    tabs = twoTabs,
                    selectedTab = 0,
                    onTabSelected = {},
                    bottomAccessory = { _ -> },
                    bottomAccessoryHeight = height.value,
                    entryProvider = { key ->
                        NavEntry(key) {
                            val current = nativeContentPadding().calculateBottomPadding().value
                            SideEffect { if (key == "home") padding = current }
                        }
                    },
                ) {}
            },
        )
        if (!isIos26 || UIAccessibilityIsReduceMotionEnabled()) return
        val expandTabBar = tabs.onAccessoryChanged
        tabs.onAccessoryChanged = {
            UIView.performWithoutAnimation {
                tabs.navigation(0).additionalSafeAreaInsets = UIEdgeInsetsMake(0.0, 0.0, 56.0, 0.0)
                tabs.view.layoutIfNeeded()
            }
            expandTabBar?.invoke()
        }
        val start = padding
        height.value = NativeAccessoryHeight.Fixed(160.dp)
        Snapshot.sendApplyNotifications()
        val paddings = mutableListOf(start)
        repeat(80) {
            NSRunLoop.mainRunLoop.runUntilDate(NSDate.dateWithTimeIntervalSinceNow(0.01))
            paddings += padding
        }
        val change = (56.0 + 160.0 - tabs.slotHeight()).toFloat()
        assertEquals(start + change, paddings.last(), 0.5f, "$paddings")
        assertTrue(paddings.first { it != start } < start + 50, "the first step: $paddings")
        paddings.zipWithNext().forEach { (a, b) -> assertTrue(b > a - 0.5f, "back and forth: $paddings") }
    }

    @Test
    fun screensWithoutTheTabBarShowTheAccessoryAtTheSystemsHeight() {
        val shown = mutableStateOf(true)
        val (tabs, home) = showTallAccessory({ NativeAccessoryHeight.Fixed(160.dp) }, accessory = { shown.value })
        if (!isIos26) return
        spin(30)
        val navigation = tabs.navigation(0)
        val homeScreen = navigation.viewControllers.single() as UIViewController
        val extra = tabs.heightAboveSlot()
        assertTrue(extra > 0.0)
        assertEquals(extra, homeScreen.addedBottomInset, 0.5)
        fun checkHome(phase: String) {
            assertEquals(extra, tabs.heightAboveSlot(), 0.5, phase)
            assertEquals(extra, homeScreen.addedBottomInset, 0.5, phase)
        }
        home += "detail"
        apply()
        spin(40)
        assertEquals(0.0, tabs.heightAboveSlot(), 0.5)
        assertEquals(0.0, assertNotNull(navigation.topViewController).addedBottomInset)
        home.removeAt(1)
        apply()
        spin(40)
        checkHome("after the tab bar was hidden")
        home += "toolbar"
        apply()
        spin(40)
        assertFalse(tabs.hasBottomAccessory)
        assertEquals(0.0, assertNotNull(navigation.topViewController).addedBottomInset)
        home.removeAt(1)
        apply()
        spin(40)
        checkHome("after the accessory was hidden")
        shown.value = false
        apply()
        spin(40)
        assertEquals(0.0, homeScreen.addedBottomInset)
        assertEquals(UITabBarMinimizeBehaviorOnScrollDown, tabs.tabBarMinimizeBehavior)
        shown.value = true
        apply()
        spin(40)
        checkHome("after null")
    }

    @Test
    fun touchesAboveTheSlotReachTheAccessoryAndTheRestTheScreen() {
        val (tabs, _) = showTallAccessory({ NativeAccessoryHeight.Fixed(160.dp) })
        if (!isIos26) return
        spin(30)
        val view = assertNotNull(tabs.accessory).contentView
        val window = assertNotNull(tabs.view.window)
        val (x, top) = view.convertRect(view.bounds, toView = null).useContents { origin.x + size.width / 2 to origin.y }
        fun hit(y: Double) = window.hitTest(CGPointMake(x, y), withEvent = null)
        assertTrue(assertNotNull(hit(top + 10)).isDescendantOfView(view))
        assertFalse(assertNotNull(hit(top - 10)).isDescendantOfView(view))
        assertTrue(assertNotNull(hit(top - 10)).isDescendantOfView(tabs.navigation(0).view))
    }
}
