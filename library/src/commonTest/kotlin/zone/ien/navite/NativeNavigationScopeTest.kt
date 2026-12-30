package zone.ien.navite

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class NativeNavigationScopeTest {

    @Test
    fun tabImagesAndLegacyConstructorKeepTheirContracts() {
        val image = ColorPainter(Color.Black)
        val selected = ColorPainter(Color.White)
        val tab = NativeTab(title = "Home", backStack = listOf("home"), image = image, selectedImage = selected)
        assertSame(image, tab.image)
        assertSame(selected, tab.selectedImage)
        var pops = 0
        val legacy = NativeTab("Home", "house", listOf("home")) { pops++ }
        assertEquals("house", legacy.systemImage)
        assertNull(legacy.image)
        legacy.onBack()
        assertEquals(1, pops)
    }

    @Test
    fun searchTabHasTheSearchRoleAndItsDefaults() {
        val stack = mutableListOf("search", "result")
        val search = NativeSearchTab(stack)
        assertEquals(NativeTabRole.Search, search.role)
        assertEquals("Search", search.title)
        assertEquals("magnifyingglass", search.systemImage)
        assertNull(search.image)
        assertNull(search.badgeCount)
        assertFalse(search.automaticallyActivatesSearch)
        search.onBack()
        assertEquals(listOf("search"), stack)
        assertTrue(NativeSearchTab(stack, automaticallyActivatesSearch = true).automaticallyActivatesSearch)
        assertEquals(NativeTabRole.Default, NativeTab("Home", "house", listOf("home")).role)
        assertFalse(NativeTab("Home", "house", listOf("home")).automaticallyActivatesSearch)
    }

    @Test
    fun tabsAllowOneSearchTabAndAProminentTabAmongThem() {
        val home = NativeTab("Home", "house", listOf("home"))
        val search = NativeSearchTab(listOf("search"))
        requireValidTabs(listOf(home, search), prominentTab = null)
        requireValidTabs(listOf(home, search), prominentTab = 1)
        assertFailsWith<IllegalArgumentException> { requireValidTabs(listOf(search, home, search), null) }
        assertFailsWith<IllegalArgumentException> { requireValidTabs(listOf(home, search), prominentTab = 2) }
        assertFailsWith<IllegalArgumentException> { requireValidTabs(listOf(home, search), prominentTab = -1) }
    }

    @Test
    fun prominentTabReachesTheScope() {
        assertNull(scope(listOf(entry("home")), tabs).prominentTab)
        assertEquals(NativeProminentTabPlacement.Trailing, scope(listOf(entry("home")), tabs).prominentTabPlacement)
        val scope = OtherPlatformScope(
            tabEntries = listOf(entry("home")),
            sharedEntries = emptyList(),
            onBack = {},
            tabs = tabs,
            selectedTab = 0,
            onTabSelected = {},
            bar = NativeBarState(),
            prominentTab = 0,
            prominentTabPlacement = NativeProminentTabPlacement.Leading,
        )
        assertEquals(0, scope.prominentTab)
        assertEquals(NativeProminentTabPlacement.Leading, scope.prominentTabPlacement)
    }

    @Test
    fun tabBarMinimizeBehaviorAndBottomAccessoryReachTheScope() {
        val defaults = scope(listOf(entry("home")), tabs)
        assertEquals(NativeTabBarMinimizeBehavior.Automatic, defaults.tabBarMinimizeBehavior)
        assertNull(defaults.bottomAccessory)
        assertEquals(NativeAccessoryHeight.System, defaults.bottomAccessoryHeight)
        val accessory: @Composable (NativeAccessoryPlacement) -> Unit = {}
        val scope = OtherPlatformScope(
            tabEntries = listOf(entry("home")),
            sharedEntries = emptyList(),
            onBack = {},
            tabs = tabs,
            selectedTab = 0,
            onTabSelected = {},
            bar = NativeBarState(),
            tabBarMinimizeBehavior = NativeTabBarMinimizeBehavior.OnScrollDown,
            declaredBottomAccessory = accessory,
            bottomAccessoryHeight = NativeAccessoryHeight.Fixed(160.dp),
        )
        assertEquals(NativeTabBarMinimizeBehavior.OnScrollDown, scope.tabBarMinimizeBehavior)
        assertEquals(NativeAccessoryHeight.Fixed(160.dp), scope.bottomAccessoryHeight)
        assertSame(accessory, scope.bottomAccessory)
    }

    @Test
    fun tabSidebarReachesTheScope() {
        assertEquals(NativeTabSidebar.None, scope(listOf(entry("home")), tabs).tabSidebar)
        val scope = OtherPlatformScope(
            tabEntries = listOf(entry("home")),
            sharedEntries = emptyList(),
            onBack = {},
            tabs = tabs,
            selectedTab = 0,
            onTabSelected = {},
            bar = NativeBarState(),
            tabSidebar = NativeTabSidebar.Preferred,
        )
        assertEquals(NativeTabSidebar.Preferred, scope.tabSidebar)
    }

    @Test
    fun sidebarReachesTheScope() {
        assertNull(scope(listOf(entry("home")), tabs).sidebar)
        val sidebar = NativeSidebar(NativeSidebarState()) {}
        val scope = OtherPlatformScope(
            tabEntries = listOf(entry("home")),
            sharedEntries = emptyList(),
            onBack = {},
            tabs = tabs,
            selectedTab = 0,
            onTabSelected = {},
            bar = NativeBarState(),
            sidebar = sidebar,
        )
        assertSame(sidebar, scope.sidebar)
    }

    @Test
    fun theLastEntryCanHideTheBottomAccessory() {
        val accessory: @Composable (NativeAccessoryPlacement) -> Unit = {}
        val toolbar = NavEntry("toolbar", metadata = nativeScreen(title = "Toolbar", hidesTabBar = true, hidesBottomAccessory = true)) {}
        fun scope(tabEntries: List<NavEntry<String>>, shared: List<NavEntry<String>> = emptyList()) = OtherPlatformScope(
            tabEntries = tabEntries,
            sharedEntries = shared,
            onBack = {},
            tabs = tabs,
            selectedTab = 0,
            onTabSelected = {},
            bar = NativeBarState(),
            declaredBottomAccessory = accessory,
        )
        assertNull(scope(listOf(entry("home"), toolbar)).bottomAccessory)
        // Only while it is on top: the screens below and above show it.
        assertSame(accessory, scope(listOf(entry("home"))).bottomAccessory)
        assertSame(accessory, scope(listOf(entry("home"), toolbar, entry("detail"))).bottomAccessory)
        assertNull(scope(listOf(entry("home")), shared = listOf(toolbar)).bottomAccessory)
    }

    @Test
    fun hidesBottomAccessoryIsMetadataBesideTheOtherScreenValues() {
        val entry = NavEntry("toolbar", metadata = nativeScreen(title = "Toolbar", hidesTabBar = true, hidesBottomAccessory = true)) {}
        assertTrue(entry.nativeHidesBottomAccessory)
        assertTrue(entry.nativeHidesTabBar)
        assertEquals("Toolbar", entry.nativeTitle)
        // The overload declares the navigation bar only when asked.
        assertNull(entry.nativeHidesNavigationBar)
        val both = NavEntry("both", metadata = nativeScreen(hidesNavigationBar = true, hidesBottomAccessory = false)) {}
        assertEquals(true, both.nativeHidesNavigationBar)
        assertFalse(both.nativeHidesBottomAccessory)
        assertFalse(entry("plain").nativeHidesBottomAccessory)
    }

    @Test
    fun scopeImplementedAgainstOneZeroZeroStillCompiles() {
        val scope = OneZeroZeroScope()
        assertNull(scope.prominentTab)
        assertEquals(NativeTabBarMinimizeBehavior.Automatic, scope.tabBarMinimizeBehavior)
        assertNull(scope.bottomAccessory)
        assertEquals(NativeTabSidebar.None, scope.tabSidebar)
        assertNull(scope.sidebar)
        assertEquals(NativeProminentTabPlacement.Trailing, scope.prominentTabPlacement)
    }

    /** Implements only the members of 1.0.0, as an app's preview fake may. */
    private class OneZeroZeroScope : NativeNavigationScope<String> {
        override val entries: List<NavEntry<String>> = emptyList()
        override val tabEntries: List<NavEntry<String>> = emptyList()
        override val sharedEntries: List<NavEntry<String>> = emptyList()
        override val onBack: () -> Unit = {}
        override val canGoBack: Boolean = false
        override val title: String? = null
        override val largeTitle: Boolean = false
        override val titleImage: (@Composable () -> Painter)? = null
        override val leading: List<NativeBarButton> = emptyList()
        override val trailing: List<NativeBarButton> = emptyList()
        override val toolbar: List<NativeBarButton> = emptyList()
        override val search: NativeSearch? = null
        override val tabs: List<NativeTab<String>> = emptyList()
        override val selectedTab: Int = 0
        override val onTabSelected: (Int) -> Unit = {}
        override val tabBarVisible: Boolean = false
    }

    private fun entry(key: String, title: String? = null, hidesTabBar: Boolean = false) =
        NavEntry(key, metadata = nativeScreen(title = title, hidesTabBar = hidesTabBar)) {}

    private fun scope(
        entries: List<NavEntry<String>>,
        tabs: List<NativeTab<String>> = emptyList(),
        bar: NativeBarState = NativeBarState(),
        shared: List<NavEntry<String>> = emptyList(),
    ) = OtherPlatformScope(
        tabEntries = entries,
        sharedEntries = shared,
        onBack = {},
        tabs = tabs,
        selectedTab = 0,
        onTabSelected = {},
        bar = bar,
    )

    private val tabs = listOf(NativeTab("Home", "house", listOf("home")))

    /** The key the entry was made for (the default content key is the key plus its class). */
    private val NavEntry<String>.name: String get() = contentKey.toString().substringBefore(':')

    @Test
    fun titleComesFromTheTopEntryMetadata() {
        val scope = scope(listOf(entry("home", "Home"), entry("detail", "Detail")))
        assertEquals("Detail", scope.title)
    }

    @Test
    fun declaredTitleOverridesTheMetadata() {
        val bar = NativeBarState()
        val scope = scope(listOf(entry("home", "Home"), entry("detail", "Detail")), bar = bar)
        bar.register("detail", NativeBarContent("Detail (2)", emptyList(), emptyList(), emptyList()))
        assertEquals("Detail (2)", scope.title)
        bar.register("detail", NativeBarContent(null, emptyList(), emptyList(), emptyList()))
        assertEquals("Detail", scope.title)
    }

    @Test
    fun titleImageComesFromTheTopEntryMetadata() {
        val logo: @Composable () -> Painter = { ColorPainter(Color.Red) }
        val home = NavEntry("home", metadata = nativeScreen(title = "Home", titleImage = logo)) {}
        assertSame(logo, scope(listOf(home)).titleImage)
        assertNull(scope(listOf(home, entry("detail", "Detail"))).titleImage)
    }

    @Test
    fun canGoBackOnlyAboveTheRoot() {
        assertFalse(scope(listOf(entry("home"))).canGoBack)
        assertTrue(scope(listOf(entry("home"), entry("detail"))).canGoBack)
    }

    @Test
    fun aStackHasNoTabBar() {
        assertFalse(scope(listOf(entry("home"))).tabBarVisible)
    }

    @Test
    fun tabBarFollowsThePushedScreens() {
        assertTrue(scope(listOf(entry("home")), tabs).tabBarVisible)
        assertTrue(scope(listOf(entry("home"), entry("detail")), tabs).tabBarVisible)
        assertFalse(scope(listOf(entry("home"), entry("detail", hidesTabBar = true)), tabs).tabBarVisible)
    }

    @Test
    fun screensAboveAHidingScreenKeepTheTabBarHidden() {
        // UIKit's hidesBottomBarWhenPushed: the bar stays hidden above a screen that hid it.
        val entries = listOf(entry("home"), entry("hiding", hidesTabBar = true), entry("detail"))
        assertFalse(scope(entries, tabs).tabBarVisible)
    }

    @Test
    fun onlyPushedScreensHideTheTabBar() {
        // hidesTabBar means "while pushed": the root of a tab is never pushed.
        assertTrue(scope(listOf(entry("home", hidesTabBar = true)), tabs).tabBarVisible)
    }

    @Test
    fun barItemsComeFromTheTopScreen() {
        val bar = NativeBarState()
        val scope = scope(listOf(entry("home")), bar = bar)
        assertNull(scope.search)
        val add = NativeBarButton("Add")
        bar.register("home", NativeBarContent(null, emptyList(), listOf(add), emptyList()))
        assertEquals(listOf(add), scope.trailing)
    }

    @Test
    fun sharedScreensFollowTheSelectedTab() {
        val scope = scope(listOf(entry("home"), entry("detail")), tabs, shared = listOf(entry("profile", "Profile")))
        assertEquals(listOf("home", "detail", "profile"), scope.entries.map { it.name })
        assertEquals(listOf("home", "detail"), scope.tabEntries.map { it.name })
        assertEquals(listOf("profile"), scope.sharedEntries.map { it.name })
        assertEquals("Profile", scope.title)
        assertTrue(scope.canGoBack)
    }

    @Test
    fun sharedScreensHideTheTabBar() {
        // Whatever their metadata says: the user cannot switch tabs while a shared screen is shown.
        assertFalse(scope(listOf(entry("home")), tabs, shared = listOf(entry("profile"))).tabBarVisible)
        assertTrue(scope(listOf(entry("home")), tabs, shared = emptyList()).tabBarVisible)
    }

    @Test
    fun aSharedScreenAboveATabRootCanGoBack() {
        assertTrue(scope(listOf(entry("home")), tabs, shared = listOf(entry("profile"))).canGoBack)
    }
}
