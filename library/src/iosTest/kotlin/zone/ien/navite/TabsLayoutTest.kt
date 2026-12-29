package zone.ien.navite

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.navigation3.runtime.NavEntry
import kotlinx.cinterop.COpaque
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.interpretCPointer
import kotlinx.cinterop.objcPtr
import kotlinx.cinterop.useContents
import platform.CoreFoundation.CFGetRetainCount
import platform.Foundation.NSDate
import platform.Foundation.NSRunLoop
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.runUntilDate
import platform.UIKit.UIColor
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
}
