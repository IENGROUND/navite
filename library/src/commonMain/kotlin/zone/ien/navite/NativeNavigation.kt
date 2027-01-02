package zone.ien.navite

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.painter.Painter
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator

/**
 * UIKit 내비게이션 계층에 강조색을 공급한다. 뒤로가기·툴바·주요 액션이 같은 색을 상속한다.
 * [Color.Unspecified]는 호스트의 기본 강조색을 복원한다. Android 등 다른 플랫폼의 UI는 바꾸지 않는다.
 */
@Composable
public fun NativeNavigationTint(color: Color, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalNativeNavigationTint provides color, content = content)
}

internal val LocalNativeNavigationTint = staticCompositionLocalOf { Color.Unspecified }

/**
 * Supplies the selected tab icon and label color to [NativeTabs].
 * [Color.Unspecified] restores the platform tint. Unselected tabs keep their platform colors.
 */
@Composable
public fun NativeTabBarTint(color: Color, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalNativeTabBarTint provides color, content = content)
}

internal val LocalNativeTabBarTint = staticCompositionLocalOf { Color.Unspecified }

/**
 * iOS에서 탭 선택이 바뀔 때 한 번 재생할 아이콘 애니메이션입니다.
 * 첫 표시와 동작 줄이기가 켜진 상태에서는 선택 이미지를 바로 표시합니다.
 *
 * @param frames 재생 순서대로 지정한 프레임. 한 장 이상 필요합니다.
 * @param frameDurationMillis 프레임 한 장의 표시 시간입니다. 0보다 커야 합니다.
 */
public class NativeTabIconAnimation(
    frames: List<Painter>,
    public val frameDurationMillis: Int = 32,
) {
    public val frames: List<Painter> = frames.toList()

    init {
        require(this.frames.isNotEmpty()) { "At least one animation frame is required." }
        require(frameDurationMillis > 0) { "Animation frame duration must be positive." }
    }
}

/**
 * One tab of [NativeTabs].
 *
 * @param title tab title (tab bar item on iOS, [NativeNavigationScope.tabs] elsewhere).
 * @param systemImage SF Symbol name used when [image] is absent.
 * @param image 사용자 지정 탭 아이콘. 기본적으로 UIKit의 탭 색상을 적용합니다.
 * @param selectedImage selected-state icon; omitted uses the default tab image.
 * @param preservesImageColors iOS에서 [image], [selectedImage], 애니메이션 프레임의 원본 색상을 유지합니다. 기본값은 false입니다.
 * @param selectionAnimation iOS에서 선택되는 탭의 아이콘 모션입니다. 완료하면 선택 상태의 기본 이미지로 돌아갑니다.
 * @param badgeCount 탭 배지에 표시할 개수. 0 이하는 배지를 숨기고, null이면 기존 배지를 유지합니다.
 * @param onBack called once per screen popped in this tab. It must remove the last entry of
 *   [backStack], as `NavDisplay`'s `onBack` does.
 */
public class NativeTab<T : Any> internal constructor(
    public val title: String,
    public val systemImage: String,
    public val backStack: List<T>,
    public val image: Painter?,
    public val selectedImage: Painter?,
    public val badgeCount: Int?,
    public val onBack: () -> Unit,
    /** [NativeTabRole.Search] for a tab made with [NativeSearchTab]. */
    public val role: NativeTabRole,
    /** [NativeSearchTab]'s `automaticallyActivatesSearch`; `false` for other tabs. */
    public val automaticallyActivatesSearch: Boolean,
    public val preservesImageColors: Boolean = false,
    public val selectionAnimation: NativeTabIconAnimation? = null,
) {
    public constructor(
        title: String,
        systemImage: String = "",
        backStack: List<T>,
        image: Painter? = null,
        selectedImage: Painter? = null,
        selectionAnimation: NativeTabIconAnimation,
        preservesImageColors: Boolean = false,
        badgeCount: Int? = null,
        onBack: () -> Unit = { (backStack as? MutableList<T>)?.removeLastOrNull() },
    ) : this(
        title, systemImage, backStack, image, selectedImage, badgeCount, onBack,
        role = NativeTabRole.Default,
        automaticallyActivatesSearch = false,
        preservesImageColors = preservesImageColors,
        selectionAnimation = selectionAnimation,
    )

    public constructor(
        title: String,
        systemImage: String = "",
        backStack: List<T>,
        image: Painter?,
        selectedImage: Painter? = null,
        preservesImageColors: Boolean,
        badgeCount: Int? = null,
        onBack: () -> Unit = { (backStack as? MutableList<T>)?.removeLastOrNull() },
    ) : this(
        title, systemImage, backStack, image, selectedImage, badgeCount, onBack,
        role = NativeTabRole.Default,
        automaticallyActivatesSearch = false,
        preservesImageColors = preservesImageColors,
    )

    public constructor(
        title: String,
        systemImage: String = "",
        backStack: List<T>,
        image: Painter?,
        selectedImage: Painter? = null,
        badgeCount: Int?,
        onBack: () -> Unit = { (backStack as? MutableList<T>)?.removeLastOrNull() },
    ) : this(
        title, systemImage, backStack, image, selectedImage, badgeCount, onBack,
        role = NativeTabRole.Default,
        automaticallyActivatesSearch = false,
    )

    public constructor(
        title: String,
        systemImage: String = "",
        backStack: List<T>,
        image: Painter?,
        selectedImage: Painter? = null,
        onBack: () -> Unit = { (backStack as? MutableList<T>)?.removeLastOrNull() },
    ) : this(title, systemImage, backStack, image, selectedImage, badgeCount = null, onBack = onBack)

    public constructor(
        title: String,
        systemImage: String,
        backStack: List<T>,
        onBack: () -> Unit = { (backStack as? MutableList<T>)?.removeLastOrNull() },
    ) : this(title, systemImage, backStack, image = null, selectedImage = null, onBack = onBack)
}

/** What a [NativeTab] is for. */
public enum class NativeTabRole {
    /** An ordinary tab. */
    Default,

    /** The search tab, made with [NativeSearchTab]. */
    Search,
}

/**
 * The search tab of [NativeTabs], with its own back stack like any other tab. Its root screen
 * declares the search field with [NativeSearchBar]. At most one tab of [NativeTabs] can be a
 * search tab; declare it last.
 *
 * - **iOS**: a `UISearchTab`, with the system's localized title and magnifying glass icon
 *   ([title] and [systemImage] are not used), at the trailing end of the tab bar. To show it
 *   apart from the other tabs as a round button, make it [NativeTabs]' `prominentTab` (iOS 27
 *   and later) or turn on [automaticallyActivatesSearch].
 * - **Other platforms**: one of [NativeNavigationScope.tabs] with [NativeTab.role]
 *   [NativeTabRole.Search]; the app draws it like its other tabs.
 *
 * @param title tab title on platforms other than iOS.
 * @param systemImage SF Symbol name on platforms other than iOS (e.g. for the app's own mapping).
 * @param automaticallyActivatesSearch iOS 26 and later only (ignored below): selecting the tab
 *   activates its search field, and cancelling the search returns to the previously selected tab
 *   (reported through [NativeTabs]' `onTabSelected`). On iOS 27 and later the tab bar then also
 *   shows the search tab apart, unless [NativeTabs]' `prominentTab` names another tab.
 * @param onBack called once per screen popped in this tab. It must remove the last entry of
 *   [backStack].
 */
public fun <T : Any> NativeSearchTab(
    backStack: List<T>,
    title: String = "Search",
    systemImage: String = "magnifyingglass",
    badgeCount: Int? = null,
    automaticallyActivatesSearch: Boolean = false,
    onBack: () -> Unit = { (backStack as? MutableList<T>)?.removeLastOrNull() },
): NativeTab<T> = NativeTab(
    title = title,
    systemImage = systemImage,
    backStack = backStack,
    image = null,
    selectedImage = null,
    badgeCount = badgeCount,
    onBack = onBack,
    role = NativeTabRole.Search,
    automaticallyActivatesSearch = automaticallyActivatesSearch,
)

/**
 * A navigation stack for [backStack], declared once in common code. Parameters mirror
 * Navigation 3's `NavDisplay`.
 *
 * - **iOS**: inside `NativeNavigationViewController` it is a native `UINavigationController`;
 *   every entry is a native screen and [otherPlatforms] is not called.
 * - **Other platforms**: the library draws nothing. [otherPlatforms] draws the app's own UI with
 *   what [NativeNavigationScope] hands it, typically `NavDisplay(entries, onBack = onBack)` in a
 *   Material 3 `Scaffold` whose top app bar shows [NativeNavigationScope.title].
 *
 * ```
 * @Composable
 * fun App() {
 *     val backStack = rememberNavBackStack(config, Home)
 *     NativeStack(backStack, entryProvider = appEntryProvider(backStack)) {
 *         AppChrome()   // NativeNavigationScope<NavKey>.AppChrome(): Scaffold + NavDisplay(entries)
 *     }
 * }
 * ```
 *
 * @param onBack called once per popped screen (iOS: back button, edge swipe, long-press menu;
 *   elsewhere: [NativeNavigationScope.onBack]). It must remove the last entry of [backStack].
 * @param otherPlatforms the app's UI on platforms other than iOS.
 */
@Composable
public fun <T : Any> NativeStack(
    backStack: List<T>,
    onBack: () -> Unit = { (backStack as? MutableList<T>)?.removeLastOrNull() },
    entryDecorators: List<NavEntryDecorator<T>> = listOf(rememberSaveableStateHolderNavEntryDecorator()),
    entryProvider: (key: T) -> NavEntry<T>,
    otherPlatforms: @Composable NativeNavigationScope<T>.() -> Unit,
) {
    NativeStack(backStack, onBack, sidebar = null, entryDecorators, entryProvider, otherPlatforms)
}

/**
 * A [NativeStack] with an optional app sidebar.
 *
 * @param sidebar a sidebar of the app's own content beside the stack, or `null`: see
 *   [NativeSidebar]. Other platforms receive it as [NativeNavigationScope.sidebar].
 * @param otherPlatforms the app's UI on platforms other than iOS.
 */
@Composable
public fun <T : Any> NativeStack(
    backStack: List<T>,
    onBack: () -> Unit = { (backStack as? MutableList<T>)?.removeLastOrNull() },
    sidebar: NativeSidebar?,
    entryDecorators: List<NavEntryDecorator<T>> = listOf(rememberSaveableStateHolderNavEntryDecorator()),
    entryProvider: (key: T) -> NavEntry<T>,
    otherPlatforms: @Composable NativeNavigationScope<T>.() -> Unit,
) {
    val entries = rememberDecoratedNavEntries(backStack, rememberFramedDecorators(entryDecorators), entryProvider)
    val host = LocalNativeNavigationHost.current
    if (host != null) {
        host.Stack(entries, onBack, sidebar)
    } else {
        checkWithoutNativeNavigation("NativeStack")
        OtherPlatformNavigation(
            tabEntries = entries,
            sharedEntries = emptyList(),
            onBack = onBack,
            tabs = emptyList(),
            selectedTab = 0,
            onTabSelected = {},
            sidebar = sidebar,
            content = otherPlatforms,
        )
    }
}

/**
 * Tabs, each with its own navigation stack, declared once in common code. Every tab keeps its
 * back stack and its entries' state (saveable state, ViewModels) while another tab is selected.
 *
 * - **iOS**: inside `NativeNavigationViewController` it is a native `UITabBarController` with one
 *   `UINavigationController` per tab, and [otherPlatforms] is not called. Re-tapping the selected
 *   tab pops it to its root (native behavior), reported through that tab's `onBack` (and
 *   [onSharedBack] for the shared screens).
 * - **Other platforms**: the library draws nothing. [otherPlatforms] draws the app's own UI with
 *   what [NativeNavigationScope] hands it: the visible entries for `NavDisplay`, and the tabs for
 *   a Material 3 `NavigationBar`.
 *
 * **Shared screens**: [sharedBackStack] holds screens shown over the tabs, shared by every tab,
 * like a `NavDisplay` around the tabs whose first entry is the tabs themselves (e.g. a profile or
 * an editor that any tab opens). It may be empty. Its screens always hide the tab bar, so the
 * user cannot switch tabs while one is shown.
 * - iOS: they are pushed on the selected tab's `UINavigationController`, above that tab's own
 *   screens (native back button, edge swipe and transitions). If the app changes [selectedTab]
 *   while they are shown, they move to the newly selected tab.
 * - Other platforms: [NativeNavigationScope.entries] is the selected tab's entries followed by
 *   the shared ones; [NativeNavigationScope.tabEntries] and [NativeNavigationScope.sharedEntries]
 *   hand them apart, e.g. for an outer `NavDisplay` over the tabs.
 *
 * Tabs are only supported at the root: not inside a pushed screen.
 *
 * @param sharedBackStack screens shown over the selected tab, shared by every tab.
 * @param onSharedBack called once per popped shared screen. It must remove the last entry of
 *   [sharedBackStack].
 * @param prominentTab index in [tabs] of the tab the tab bar emphasizes, or `null`. iOS 27 and
 *   later only (ignored below): UIKit's `prominentTabIdentifier`. A [NativeSearchTab] is then
 *   shown apart from the other tabs as a round button. `null` leaves it to UIKit, which
 *   emphasizes a search tab whose `automaticallyActivatesSearch` is on. A change applies without
 *   animation. Other platforms receive it as [NativeNavigationScope.prominentTab].
 * @param tabBarMinimizeBehavior when the tab bar minimizes as the user scrolls. iOS 26 and later
 *   only (ignored below): UIKit's `tabBarMinimizeBehavior`. Other platforms receive it as
 *   [NativeNavigationScope.tabBarMinimizeBehavior].
 * @param bottomAccessory a view UIKit lays out above the tab bar, e.g. a mini player, or `null`.
 *   iOS 26 and later only (ignored below; [isNativeBottomAccessoryAvailable] tells the app when to
 *   draw a replacement): UIKit's `bottomAccessory`. It gets [NativeAccessoryPlacement.Inline]
 *   while the tab bar is minimized (and on screens that hide the tab bar, where UIKit keeps it at
 *   the bottom) and [NativeAccessoryPlacement.Expanded] otherwise, so it can draw a compact layout.
 *   UIKit sizes it (48 points high). The system glass shows behind it, so it draws no background
 *   of its own. It runs in its own composition inside [NativeNavigationFrame]'s `providers`, not
 *   its `frame`: wrap it in the app's theme if it needs one. That composition is created again
 *   when the accessory comes back on screen (after a full-screen cover, or after `null`):
 *   `rememberSaveable` values survive it, `remember` values do not, so keep its state in the app.
 *   A screen can hide it while it is on top with [nativeScreen] `hidesBottomAccessory`, e.g. a
 *   screen with a toolbar, which the accessory covers. Not for [NativeStack], which has no tab
 *   bar. Other platforms receive it as [NativeNavigationScope.bottomAccessory].
 * @param tabSidebar whether the tabs can show in a sidebar instead of the tab bar, e.g. on iPad in
 *   landscape: see [NativeTabSidebar]. A change applies to the tab bar controller on screen. Other
 *   platforms receive it as [NativeNavigationScope.tabSidebar]. Ignored while [sidebar] is set.
 * @param sidebar a sidebar of the app's own content beside the tabs, or `null`: see
 *   [NativeSidebar]. It replaces the tab sidebar ([tabSidebar] is ignored meanwhile). Other
 *   platforms receive it as [NativeNavigationScope.sidebar].
 * @param prominentTabPlacement which end of the tab bar [prominentTab] is shown at. iOS 27 and
 *   later only, on iPhone without a [tabSidebar] or a [NativeSearchTab] (ignored elsewhere): see
 *   [NativeProminentTabPlacement]. Other platforms receive it as
 *   [NativeNavigationScope.prominentTabPlacement].
 */
@Composable
public fun <T : Any> NativeTabs(
    tabs: List<NativeTab<T>>,
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    sharedBackStack: List<T> = emptyList(),
    onSharedBack: () -> Unit = { (sharedBackStack as? MutableList<T>)?.removeLastOrNull() },
    prominentTab: Int? = null,
    tabBarMinimizeBehavior: NativeTabBarMinimizeBehavior = NativeTabBarMinimizeBehavior.Automatic,
    bottomAccessory: (@Composable (placement: NativeAccessoryPlacement) -> Unit)? = null,
    tabSidebar: NativeTabSidebar = NativeTabSidebar.None,
    sidebar: NativeSidebar? = null,
    prominentTabPlacement: NativeProminentTabPlacement = NativeProminentTabPlacement.Trailing,
    entryDecorators: List<NavEntryDecorator<T>> = listOf(rememberSaveableStateHolderNavEntryDecorator()),
    entryProvider: (key: T) -> NavEntry<T>,
    otherPlatforms: @Composable NativeNavigationScope<T>.() -> Unit,
) {
    NativeTabs(
        tabs, selectedTab, onTabSelected, sharedBackStack, onSharedBack, prominentTab,
        tabBarMinimizeBehavior, bottomAccessory, tabSidebar, sidebar, prominentTabPlacement,
        NativeAccessoryHeight.System, entryDecorators, entryProvider, otherPlatforms,
    )
}

/**
 * Shows [NativeTabs] with an explicit height for its bottom accessory.
 *
 * @param bottomAccessoryHeight the system's height (48 points), the content's height
 *   ([NativeAccessoryHeight.Content], e.g. for one the app expands) or a fixed one. iOS 26
 *   and later only (ignored below). The accessory grows upwards from its place above the tab bar and
 *   lays its content out in the new height; a change animates together with the screens' safe area, or applies at once
 *   with Reduce Motion. It is never lower than the system's height nor higher than the safe area.
 *   While it is higher than the system's, the tab bar does not minimize: a minimized one expands
 *   first. On screens that hide the tab bar the accessory keeps the system's height, and it takes
 *   this one again on the way back. UIKit has no API for this: the library sizes the view it hands
 *   to UIKit, whose glass follows it (measured on iOS 27.3). Other platforms receive it as
 *   [NativeNavigationScope.bottomAccessoryHeight].
 */
@Composable
public fun <T : Any> NativeTabs(
    tabs: List<NativeTab<T>>,
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    sharedBackStack: List<T> = emptyList(),
    onSharedBack: () -> Unit = { (sharedBackStack as? MutableList<T>)?.removeLastOrNull() },
    prominentTab: Int? = null,
    tabBarMinimizeBehavior: NativeTabBarMinimizeBehavior = NativeTabBarMinimizeBehavior.Automatic,
    bottomAccessory: (@Composable (placement: NativeAccessoryPlacement) -> Unit)? = null,
    tabSidebar: NativeTabSidebar = NativeTabSidebar.None,
    sidebar: NativeSidebar? = null,
    prominentTabPlacement: NativeProminentTabPlacement = NativeProminentTabPlacement.Trailing,
    bottomAccessoryHeight: NativeAccessoryHeight,
    entryDecorators: List<NavEntryDecorator<T>> = listOf(rememberSaveableStateHolderNavEntryDecorator()),
    entryProvider: (key: T) -> NavEntry<T>,
    otherPlatforms: @Composable NativeNavigationScope<T>.() -> Unit,
) {
    requireValidTabs(tabs, prominentTab)
    // One rememberDecoratedNavEntries per back stack, as Navigation 3 requires for multiple
    // stacks: the entries of an unselected tab stay in their back stack, so their state is kept.
    val decorators = rememberFramedDecorators(entryDecorators)
    val entriesPerTab = tabs.mapIndexed { index, tab ->
        key(index) { rememberDecoratedNavEntries(tab.backStack, decorators, entryProvider) }
    }
    val sharedEntries = rememberDecoratedNavEntries(sharedBackStack, decorators, entryProvider)
    val host = LocalNativeNavigationHost.current
    if (host != null) {
        host.Tabs(
            tabs, entriesPerTab, selectedTab, onTabSelected, sharedEntries, onSharedBack, prominentTab,
            tabBarMinimizeBehavior, bottomAccessory, tabSidebar, sidebar, prominentTabPlacement, bottomAccessoryHeight,
        )
    } else {
        checkWithoutNativeNavigation("NativeTabs")
        val index = selectedTab.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
        OtherPlatformNavigation(
            tabEntries = entriesPerTab.getOrElse(index) { emptyList() },
            sharedEntries = sharedEntries,
            onBack = if (sharedEntries.isNotEmpty()) onSharedBack else tabs.getOrNull(index)?.onBack ?: {},
            tabs = tabs,
            selectedTab = index,
            onTabSelected = onTabSelected,
            prominentTab = prominentTab,
            tabBarMinimizeBehavior = tabBarMinimizeBehavior,
            bottomAccessory = bottomAccessory,
            tabSidebar = tabSidebar,
            sidebar = sidebar,
            prominentTabPlacement = prominentTabPlacement,
            bottomAccessoryHeight = bottomAccessoryHeight,
            content = otherPlatforms,
        )
    }
}

internal fun requireValidTabs(tabs: List<NativeTab<*>>, prominentTab: Int?) {
    require(tabs.count { it.role == NativeTabRole.Search } <= 1) { "NativeTabs supports at most one NativeSearchTab" }
    require(prominentTab == null || prominentTab in tabs.indices) { "prominentTab $prominentTab is not an index of tabs" }
}

/**
 * What [NativeStack] and [NativeTabs] hand the app's UI on platforms other than iOS. The library
 * draws nothing there: these are the same declarations iOS shows natively ([nativeScreen]
 * metadata, [NativeBarItems], [NativeSearchBar], the tabs), ready for the app's own components:
 *
 * ```
 * @Composable
 * fun NativeNavigationScope<NavKey>.AppChrome() = Scaffold(
 *     topBar = {
 *         TopAppBar(
 *             title = { Text(title.orEmpty()) },
 *             navigationIcon = { if (canGoBack) BackButton(onClick = onBack) },
 *             actions = { trailing.forEach { BarButton(it) } },
 *         )
 *     },
 *     bottomBar = {
 *         if (tabBarVisible) NavigationBar {
 *             tabs.forEachIndexed { index, tab ->
 *                 NavigationBarItem(selected = index == selectedTab, onClick = { onTabSelected(index) }, ...)
 *             }
 *         }
 *     },
 * ) { padding -> NavDisplay(entries, Modifier.padding(padding), onBack = onBack) }
 * ```
 *
 * Bar items and the search field come from the screens composed below this scope (the
 * `NavDisplay`): the most recently composed screen wins, which is the top one also while
 * `NavDisplay` animates two screens.
 */
public interface NativeNavigationScope<T : Any> {
    /**
     * Decorated entries of the visible back stack, for `NavDisplay(entries, onBack = onBack)`:
     * [NativeStack]'s, or the selected tab's followed by [NativeTabs]' shared screens
     * ([tabEntries] + [sharedEntries]). Each tab has its own, so switching tabs keeps every tab's
     * state.
     */
    public val entries: List<NavEntry<T>>

    /** [entries] without [sharedEntries]: the selected tab's own back stack ([NativeStack]: all of it). */
    public val tabEntries: List<NavEntry<T>>

    /**
     * Decorated entries of [NativeTabs]' `sharedBackStack`, shown over the selected tab (the end
     * of [entries]). Empty for [NativeStack] and while no shared screen is shown.
     */
    public val sharedEntries: List<NavEntry<T>>

    /**
     * Pops the top of [entries]: [NativeStack]'s `onBack`, [NativeTabs]' `onSharedBack` while a
     * shared screen is shown, else the selected [NativeTab.onBack].
     */
    public val onBack: () -> Unit

    /** Whether the visible back stack has a screen below the top one (iOS shows a back button). */
    public val canGoBack: Boolean

    /** Title of the top screen: its [NativeBarItems] title if it declared one, else its [nativeScreen] title. */
    public val title: String?

    /** Whether the top screen asked for a large title ([nativeScreen] `largeTitle`). */
    public val largeTitle: Boolean

    /**
     * Image the top screen shows in place of its title text ([nativeScreen] `titleImage`), e.g.
     * `Image(it(), contentDescription = title)` in the top app bar's title slot.
     */
    public val titleImage: (@Composable () -> Painter)?

    /** [NativeBarItems] `leading` buttons of the top screen. */
    public val leading: List<NativeBarButton>

    /** [NativeBarItems] `trailing` buttons of the top screen. */
    public val trailing: List<NativeBarButton>

    /** [NativeBarItems] `toolbar` buttons of the top screen (iOS: the bottom toolbar). */
    public val toolbar: List<NativeBarButton>

    /** [NativeSearchBar] of the top screen, if it declared one. */
    public val search: NativeSearch?

    /** The tabs of [NativeTabs]; empty for [NativeStack]. */
    public val tabs: List<NativeTab<T>>

    /** Index of the selected tab in [tabs] (0 for [NativeStack]). */
    public val selectedTab: Int

    /** Selects a tab: [NativeTabs]' `onTabSelected`. */
    public val onTabSelected: (Int) -> Unit

    /**
     * [NativeTabs]' `prominentTab`: index in [tabs] of the tab to emphasize, or `null`. Defaults to
     * `null` so that implementations written before it keep compiling.
     */
    public val prominentTab: Int? get() = null

    /**
     * [NativeTabs]' `tabBarMinimizeBehavior` ([NativeTabBarMinimizeBehavior.Automatic] for
     * [NativeStack]). Defaults so that implementations written before it keep compiling.
     */
    public val tabBarMinimizeBehavior: NativeTabBarMinimizeBehavior get() = NativeTabBarMinimizeBehavior.Automatic

    /**
     * [NativeTabs]' `bottomAccessory`, for the app to draw where it wants (e.g. above its
     * `NavigationBar` with [NativeAccessoryPlacement.Expanded]), or `null`. Also `null` while the
     * last entry hides it ([nativeScreen] `hidesBottomAccessory`). Defaults to `null` so that
     * implementations written before it keep compiling.
     */
    public val bottomAccessory: (@Composable (placement: NativeAccessoryPlacement) -> Unit)? get() = null

    /**
     * [NativeTabs]' `tabSidebar` ([NativeTabSidebar.None] for [NativeStack]), e.g. to show the tabs in
     * a `NavigationRail` in a wide window. Defaults so that implementations written before it keep
     * compiling.
     */
    public val tabSidebar: NativeTabSidebar get() = NativeTabSidebar.None

    /**
     * [NativeStack]'s or [NativeTabs]' `sidebar`, for the app to draw (e.g. a `ModalNavigationDrawer`
     * that follows [NativeSidebarState.isVisible]), or `null`. Defaults to `null` so that
     * implementations written before it keep compiling.
     */
    public val sidebar: NativeSidebar? get() = null

    /**
     * [NativeTabs]' `prominentTabPlacement`: the end of the tab bar to show [prominentTab] at.
     * Defaults so that implementations written before it keep compiling.
     */
    public val prominentTabPlacement: NativeProminentTabPlacement get() = NativeProminentTabPlacement.Trailing

    /**
     * [NativeTabs]' `bottomAccessoryHeight`: how high to draw [bottomAccessory]
     * ([NativeAccessoryHeight.System] is the app's own choice). Defaults so that implementations
     * written before it keep compiling.
     */
    public val bottomAccessoryHeight: NativeAccessoryHeight get() = NativeAccessoryHeight.System

    /**
     * Whether to show the tab bar: there are [tabs], no shared screen is shown, and no screen
     * pushed on the selected tab has [nativeScreen] `hidesTabBar` (UIKit's
     * `hidesBottomBarWhenPushed` rule: once a screen hides the tab bar, the screens pushed above
     * it keep it hidden).
     */
    public val tabBarVisible: Boolean
}

@Composable
private fun <T : Any> OtherPlatformNavigation(
    tabEntries: List<NavEntry<T>>,
    sharedEntries: List<NavEntry<T>>,
    onBack: () -> Unit,
    tabs: List<NativeTab<T>>,
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    prominentTab: Int? = null,
    tabBarMinimizeBehavior: NativeTabBarMinimizeBehavior = NativeTabBarMinimizeBehavior.Automatic,
    bottomAccessory: (@Composable (NativeAccessoryPlacement) -> Unit)? = null,
    tabSidebar: NativeTabSidebar = NativeTabSidebar.None,
    sidebar: NativeSidebar? = null,
    prominentTabPlacement: NativeProminentTabPlacement = NativeProminentTabPlacement.Trailing,
    bottomAccessoryHeight: NativeAccessoryHeight = NativeAccessoryHeight.System,
    content: @Composable NativeNavigationScope<T>.() -> Unit,
) {
    val bar = remember { NativeBarState() }
    val scope = OtherPlatformScope(
        tabEntries, sharedEntries, onBack, tabs, selectedTab, onTabSelected, bar, prominentTab,
        tabBarMinimizeBehavior, bottomAccessory, tabSidebar, sidebar, prominentTabPlacement, bottomAccessoryHeight,
    )
    ProvideNativeBarState(bar) { scope.content() }
}

/** Reads the bar declarations when the app reads them, so only the chrome recomposes. */
internal class OtherPlatformScope<T : Any>(
    override val tabEntries: List<NavEntry<T>>,
    override val sharedEntries: List<NavEntry<T>>,
    override val onBack: () -> Unit,
    override val tabs: List<NativeTab<T>>,
    override val selectedTab: Int,
    override val onTabSelected: (Int) -> Unit,
    private val bar: NativeBarState,
    override val prominentTab: Int? = null,
    override val tabBarMinimizeBehavior: NativeTabBarMinimizeBehavior = NativeTabBarMinimizeBehavior.Automatic,
    private val declaredBottomAccessory: (@Composable (NativeAccessoryPlacement) -> Unit)? = null,
    override val tabSidebar: NativeTabSidebar = NativeTabSidebar.None,
    override val sidebar: NativeSidebar? = null,
    override val prominentTabPlacement: NativeProminentTabPlacement = NativeProminentTabPlacement.Trailing,
    override val bottomAccessoryHeight: NativeAccessoryHeight = NativeAccessoryHeight.System,
) : NativeNavigationScope<T> {
    override val entries: List<NavEntry<T>> = if (sharedEntries.isEmpty()) tabEntries else tabEntries + sharedEntries
    override val canGoBack: Boolean get() = entries.size > 1
    override val title: String? get() = bar.title ?: entries.lastOrNull()?.nativeTitle
    override val largeTitle: Boolean get() = entries.lastOrNull()?.nativeLargeTitle ?: false
    override val titleImage: (@Composable () -> Painter)? get() = entries.lastOrNull()?.nativeTitleImage
    override val leading: List<NativeBarButton> get() = bar.leading
    override val trailing: List<NativeBarButton> get() = bar.trailing
    override val toolbar: List<NativeBarButton> get() = bar.toolbar
    override val search: NativeSearch? get() = bar.search
    override val tabBarVisible: Boolean
        get() = tabs.isNotEmpty() && sharedEntries.isEmpty() && tabEntries.drop(1).none { it.nativeHidesTabBar }
    override val bottomAccessory: (@Composable (NativeAccessoryPlacement) -> Unit)?
        get() = declaredBottomAccessory.takeUnless { entries.lastOrNull()?.nativeHidesBottomAccessory == true }
}

/**
 * The platform's native navigation, provided by the iOS root controller to its host composition.
 * `null` elsewhere, where [NativeStack] and [NativeTabs] call the app's `otherPlatforms` UI.
 */
internal interface NativeNavigationHost {
    @Composable
    fun Stack(entries: List<NavEntry<*>>, onBack: () -> Unit, sidebar: NativeSidebar?)

    @Composable
    fun Tabs(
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
    )
}

internal val LocalNativeNavigationHost = staticCompositionLocalOf<NativeNavigationHost?> { null }

/**
 * Whether this platform shows [NativeStack] and [NativeTabs] with native controllers (iOS). There
 * they need `NativeNavigationViewController`: no Compose fallback is drawn on iOS.
 */
internal expect val usesNativeNavigation: Boolean

private fun checkWithoutNativeNavigation(name: String) = check(!usesNativeNavigation) {
    "$name must be called in the content of NativeNavigationViewController { ... } (not inside a screen)"
}
