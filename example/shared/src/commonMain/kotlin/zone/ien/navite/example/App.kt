package zone.ien.navite.example

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.scene.SinglePaneSceneStrategy
import androidx.navigation3.ui.NavDisplay
import zone.ien.navite.NativeAccessoryHeight
import zone.ien.navite.NativeAccessoryPlacement
import zone.ien.navite.NativeBarButton
import zone.ien.navite.NativeNavigationFrame
import zone.ien.navite.NativePresentation
import zone.ien.navite.NativeScrollContent
import zone.ien.navite.NativeProminentTabPlacement
import zone.ien.navite.NativeSearchTab
import zone.ien.navite.NativeSheetDetent
import zone.ien.navite.NativeSidebar
import zone.ien.navite.NativeTab
import zone.ien.navite.NativeTabBarMinimizeBehavior
import zone.ien.navite.NativeTabIconAnimation
import zone.ien.navite.NativeTabSidebar
import zone.ien.navite.NativeTabs
import zone.ien.navite.nativeBarTransitionPlaceholder
import zone.ien.navite.nativeFullScreenCover
import zone.ien.navite.nativePresentation
import zone.ien.navite.nativeScreen
import zone.ien.navite.nativeSheet
import zone.ien.navite.rememberNativeSidebarState
import zone.ien.navite.nativeTitle

/** Material 3 + Navigation 3 앱에서 네이티브 바, 스크롤, 화면 전환을 보여주는 예제. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    val home = rememberNavBackStack(navigationConfiguration, HomeRoute)
    val settings = rememberNavBackStack(navigationConfiguration, SettingsRoute)
    val my = rememberNavBackStack(navigationConfiguration, MyRoute)
    val profileImage = remember { ProfilePainter() }
    val selectedProfileImage = remember { ProfilePainter(selected = true) }
    val profileAnimation = remember {
        val bounce = listOf(
            1f to 0f,
            0.93f to -0.02f,
            0.83f to -0.04f,
            0.91f to 0.01f,
            0.97f to 0.03f,
            1.02f to 0.01f,
            1.035f to 0f,
            1.01f to 0f,
            0.99f to -0.007f,
            1f to 0f,
        )
        NativeTabIconAnimation(bounce.map { (scale, lift) ->
            ProfilePainter(selected = true, profileScale = scale, lift = lift)
        })
    }
    val searchStack = rememberNavBackStack(navigationConfiguration, SearchRoute)
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var pendingUpdates by rememberSaveable { mutableIntStateOf(0) }
    var recipient by rememberSaveable { mutableStateOf(recipients.first()) }
    // 미니 플레이어 상태. 액세서리 밖(앱)에 둔다.
    var track by rememberSaveable { mutableIntStateOf(0) }
    var playing by rememberSaveable { mutableStateOf(false) }
    // Home 내비게이션 바 오른쪽 버튼으로 미니 플레이어를 끄고 켠다.
    var showsMiniPlayer by rememberSaveable { mutableStateOf(true) }
    // 곡 정보를 누르면 바뀐다. 높이는 NativeTabs(bottomAccessoryHeight)가 내용에 맞춘다.
    var expandsMiniPlayer by rememberSaveable { mutableStateOf(false) }
    // Home 내비게이션 바 오른쪽 버튼으로 검색 탭을 원형 버튼으로 떼거나 다른 탭과 한 묶음으로 잇는다.
    var separatesSearchTab by rememberSaveable { mutableStateOf(true) }
    // MY 화면에서 고른다. iOS 27 이상의 가로 Pro Max와 폴더블 iPhone 안쪽 화면에도 사이드바를 띄우는 Preferred로 시작한다.
    var tabSidebar by rememberSaveable { mutableIntStateOf(NativeTabSidebar.Preferred.ordinal) }
    // MY와 탭 바 실험 화면에서 고른다. 검색 탭을 빼고 Home을 강조한다.
    var emphasizesHomeTab by rememberSaveable { mutableStateOf(false) }
    // Leading이면 강조한 탭을 탭 바 왼쪽의 원형 버튼으로 떼어 둔다(iOS 27 이상 iPhone, 탭 사이드바 None).
    var prominentTabPlacement by rememberSaveable { mutableStateOf(NativeProminentTabPlacement.Trailing) }
    // 탭 바 실험 화면에서 고른다.
    var minimizeBehavior by rememberSaveable { mutableStateOf(NativeTabBarMinimizeBehavior.OnScrollDown) }
    // MY 화면에서 켜는 앱 사이드바(탭과 상관없는 보관함 목록). 켜면 탭 사이드바 대신 쓴다.
    var usesAppSidebar by rememberSaveable { mutableStateOf(false) }
    val appSidebar = rememberNativeSidebarState()
    var folder by rememberSaveable { mutableIntStateOf(0) }
    val player: @Composable (NativeAccessoryPlacement, Boolean) -> Unit = { placement, expandable ->
        MiniPlayer(
            placement = placement,
            track = track,
            playing = playing,
            onPlayPause = { playing = !playing },
            onNext = { track = (track + 1) % tracks.size },
            expanded = expandable && expandsMiniPlayer,
            onExpandedChange = { it: Boolean -> expandsMiniPlayer = it }.takeIf { expandable },
        )
    }
    val miniPlayer: @Composable (NativeAccessoryPlacement) -> Unit = { placement -> player(placement, true) }
    val stacks = listOf(home, settings, my, searchStack)
    val openDetail: (Int) -> Unit = { id -> stacks[selectedTab].add(DetailRoute(id)) }

    // 추가: iOS의 각 화면에도 기존 앱 테마와 스크롤 바운스를 적용한다.
    NativeNavigationFrame(frame = { content ->
        ExampleTheme {
            Surface { NativeScrollContent { content() } }
        }
    }) {
        // 추가: iOS는 네이티브 탭·스택을 사용하고, 나머지 플랫폼은 아래 Material UI를 사용한다.
        NativeTabs(
            tabs = listOfNotNull(
                NativeTab("Home", "house", home),
                NativeTab("Settings", "gearshape", settings, image = null, badgeCount = pendingUpdates),
                NativeTab(
                    title = "MY",
                    backStack = my,
                    image = profileImage,
                    selectedImage = selectedProfileImage,
                    selectionAnimation = profileAnimation,
                    preservesImageColors = true,
                ),
                when {
                    emphasizesHomeTab -> null
                    // UISearchTab은 시스템이 끝에 고정하므로 왼쪽에 떼어 둘 때는 일반 탭으로 넣는다.
                    separatesSearchTab && prominentTabPlacement == NativeProminentTabPlacement.Leading ->
                        NativeTab("Search", "magnifyingglass", searchStack)
                    // iOS: UISearchTab. 탭 바 끝에 고정된다.
                    else -> NativeSearchTab(searchStack)
                },
            ),
            selectedTab = selectedTab,
            onTabSelected = { selectedTab = it },
            // iOS 27 이상: 검색 탭을 탭 묶음 밖의 원형 버튼으로 강조한다. null이면 다른 탭과 한 묶음에 들어간다.
            // 그 아래에서는 무시된다.
            prominentTab = when {
                emphasizesHomeTab -> 0
                separatesSearchTab -> stacks.lastIndex
                else -> null
            },
            prominentTabPlacement = prominentTabPlacement,
            // iOS 26 이상: 스크롤하면 탭 바가 줄어들고(기본값은 아래로 스크롤할 때), 미니 플레이어가 탭 바 위에 붙는다.
            // 그 아래에서는 무시된다(iOS 18은 Settings 화면에 대체 UI를 그린다).
            tabBarMinimizeBehavior = minimizeBehavior,
            // null이면 액세서리를 뗀다. 끄면 탭 바가 탭 내용 폭으로 줄어든다(검색 탭과 떨어진 모양).
            bottomAccessory = miniPlayer.takeIf { showsMiniPlayer },
            // iOS 26 이상: 미니 플레이어가 그리는 만큼 늘어난다. 시스템 높이(48pt)보다 높은 동안 탭 바는 줄어들지 않는다.
            bottomAccessoryHeight = NativeAccessoryHeight.Content,
            // iOS: 넓은 화면(iPad 가로, iOS 27 이상의 가로 Pro Max와 폴더블 iPhone 안쪽 화면)에서 탭을 사이드바로 보여준다.
            tabSidebar = NativeTabSidebar.entries[tabSidebar],
            // iOS: 넓은 화면에서만 내비게이션 옆 열로 보이는 앱 사이드바(좁은 화면에는 없음). 있으면 tabSidebar는 무시된다.
            sidebar = if (usesAppSidebar) {
                NativeSidebar(appSidebar) { ExampleSidebar(appSidebar, folder, onFolderChange = { folder = it }) }
            } else {
                null
            },
            entryProvider = entryProvider {
                // 추가: UIKit이 push 전에 제목을 알 수 있도록 엔트리에 metadata를 선언한다.
                entry<HomeRoute>(metadata = nativeScreen(title = "Home", largeTitle = true)) {
                    HomeScreen(
                        onOpenDetail = openDetail,
                        onRefreshCompleted = { pendingUpdates++ },
                        showsMiniPlayer = showsMiniPlayer,
                        onToggleMiniPlayer = { showsMiniPlayer = !showsMiniPlayer },
                        separatesSearchTab = separatesSearchTab,
                        onToggleSearchTab = { separatesSearchTab = !separatesSearchTab },
                    )
                }
                entry<SettingsRoute>(metadata = nativeScreen(title = "Settings", largeTitle = true)) {
                    SettingsScreen(
                        pendingUpdates = pendingUpdates,
                        onClearUpdates = { pendingUpdates = 0 },
                        onOpenDetail = { openDetail(42) },
                        onOpenPreview = { settings.add(DetailRoute(id = 42, preview = true)) },
                        onOpenNote = { settings.add(NoteRoute) },
                        onOpenWelcome = { settings.add(WelcomeRoute) },
                        onOpenChat = { settings.add(ChatRoute) },
                        onOpenTabBarPlayground = { settings.add(TabBarPlaygroundRoute) },
                        onOpenSignature = { settings.add(SignatureRoute) },
                        miniPlayer = if (showsMiniPlayer) {
                            { Box(Modifier.padding(vertical = 4.dp)) { player(NativeAccessoryPlacement.Expanded, false) } }
                        } else {
                            null
                        },
                    )
                }
                // 모달: 시트와 전체 화면 커버. 뒤에 push한 엔트리는 같은 모달 안에 쌓인다.
                entry<NoteRoute>(
                    metadata = nativeScreen(title = "새 메모") +
                        nativeSheet(listOf(NativeSheetDetent.Medium, NativeSheetDetent.Large)),
                ) {
                    NoteScreen(
                        recipient = recipient,
                        onPickRecipient = { settings.add(RecipientRoute) },
                        onClose = { settings.removeFrom(NoteRoute) },
                    )
                }
                entry<RecipientRoute>(metadata = nativeScreen(title = "받는 사람")) {
                    RecipientScreen(onSelect = {
                        recipient = it
                        settings.removeLastOrNull()
                    })
                }
                entry<WelcomeRoute>(metadata = nativeScreen(title = "소개") + nativeFullScreenCover()) {
                    WelcomeScreen(
                        onOpenDetail = { settings.add(DetailRoute(id = 7)) },
                        onClose = { settings.removeFrom(WelcomeRoute) },
                    )
                }
                // 입력창이 화면 아래에 붙도록 탭 바와 미니 플레이어를 숨긴다.
                entry<ChatRoute>(
                    metadata = nativeScreen(title = "채팅", hidesTabBar = true, hidesBottomAccessory = true),
                ) {
                    ChatScreen()
                }
                entry<SignatureRoute>(metadata = nativeScreen(title = "서명")) { SignatureScreen() }
                entry<TabBarPlaygroundRoute>(metadata = nativeScreen(title = "탭 바 실험")) {
                    TabBarPlaygroundScreen(
                        options = TabBarOptions(
                            minimizeBehavior = minimizeBehavior,
                            prominentTab = when {
                                emphasizesHomeTab -> ProminentTab.Home
                                separatesSearchTab -> ProminentTab.Search
                                else -> ProminentTab.None
                            },
                            prominentTabPlacement = prominentTabPlacement,
                            tabSidebar = NativeTabSidebar.entries[tabSidebar].takeUnless { usesAppSidebar },
                            showsMiniPlayer = showsMiniPlayer,
                        ),
                        onOptionsChange = { options ->
                            minimizeBehavior = options.minimizeBehavior
                            emphasizesHomeTab = options.prominentTab == ProminentTab.Home
                            if (!emphasizesHomeTab) separatesSearchTab = options.prominentTab == ProminentTab.Search
                            prominentTabPlacement = options.prominentTabPlacement
                            options.tabSidebar?.let {
                                tabSidebar = it.ordinal
                                usesAppSidebar = false
                            }
                            showsMiniPlayer = options.showsMiniPlayer
                        },
                    )
                }
                entry<MyRoute>(metadata = nativeScreen(title = "MY", largeTitle = true)) {
                    ProfileScreen(
                        profileImage = profileImage,
                        tabSidebar = NativeTabSidebar.entries[tabSidebar],
                        onTabSidebarChange = {
                            tabSidebar = it.ordinal
                            usesAppSidebar = false
                        },
                        appSidebar = appSidebar,
                        usesAppSidebar = usesAppSidebar,
                        onUsesAppSidebarChange = { usesAppSidebar = it },
                        folder = folder,
                        onFolderChange = { folder = it },
                        placesProminentTabLeading = emphasizesHomeTab &&
                            prominentTabPlacement == NativeProminentTabPlacement.Leading,
                        onPlacesProminentTabLeadingChange = { leading ->
                            emphasizesHomeTab = leading
                            prominentTabPlacement = if (leading) {
                                NativeProminentTabPlacement.Leading
                            } else {
                                NativeProminentTabPlacement.Trailing
                            }
                        },
                    )
                }
                entry<SearchRoute>(metadata = nativeScreen(title = "Search", largeTitle = true)) {
                    SearchScreen(onOpenDetail = openDetail)
                }
                entry<DetailRoute>(metadata = { route ->
                    if (route.preview) {
                        nativeScreen(title = "미리보기", hidesNavigationBar = true)
                    } else {
                        nativeScreen(
                            title = "Detail ${route.id}",
                            initialTrailing = listOf(
                                nativeBarTransitionPlaceholder(
                                    title = favoriteActionTitle,
                                    systemImage = "star",
                                ),
                            ),
                        ) + nativeScreen(
                            // 툴바가 있는 상세는 탭 바와 미니 플레이어를 숨긴다. iOS 26 이상에서는 둘 다 툴바를 덮는다.
                            // 미니 플레이어는 이 화면이 맨 위에 있는 동안만 빠지고, 뒤로 가기를 시작하면 돌아온다.
                            hidesTabBar = route.id == tabBarHiddenDetailId || route.id == toolbarDetailId,
                            hidesBottomAccessory = route.id == toolbarDetailId,
                        )
                    }
                }) { route ->
                    if (route.preview) {
                        PreviewScreen(id = route.id, onBack = { settings.removeLastOrNull() })
                    } else {
                        DetailScreen(id = route.id, showsToolbar = route.id == toolbarDetailId)
                    }
                }
            },
        ) {
            // 기존 Material 3 + NavDisplay 구성. iOS에서는 이 블록을 실행하지 않는다.
            // 앱 사이드바는 라이브러리가 그리지 않으므로 Material 3 서랍으로 그린다.
            SidebarDrawer(sidebar) { Scaffold(
                topBar = {
                    // 시트가 떠 있으면 상단 바는 시트 아래 화면을 나타낸다. 시트 머리글은 NativeSheetSceneStrategy가 그린다.
                    val sheetOnTop = entries.last().nativePresentation is NativePresentation.Sheet && entries.size > 1
                    Column {
                        TopAppBar(
                            title = {
                                Text(text = if (sheetOnTop) entries[entries.lastIndex - 1].nativeTitle.orEmpty() else title.orEmpty())
                            },
                            navigationIcon = {
                                if (canGoBack && !sheetOnTop) TextButton(onClick = onBack) { Text(text = "Back") }
                            },
                            // 화면이 선언한 오른쪽 버튼. iOS에서는 내비게이션 바의 버튼이 된다.
                            actions = {
                                trailing.forEach { button ->
                                    TextButton(onClick = button.onClick, enabled = button.enabled) { Text(text = button.title) }
                                }
                            },
                        )
                        search?.let { field ->
                            OutlinedTextField(
                                value = field.query,
                                onValueChange = field.onQueryChange,
                                placeholder = { Text(text = field.placeholder) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    }
                },
                bottomBar = {
                    Column {
                        // 화면이 선언한 툴바. iOS에서는 UIKit 툴바가 된다.
                        if (toolbar.isNotEmpty()) {
                            Surface(color = MaterialTheme.colorScheme.surfaceContainer) { ToolbarRow(toolbar) }
                        }
                        // 다른 플랫폼: 앱이 직접 탭 바 위에 그린다.
                        bottomAccessory?.let { accessory ->
                            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                                Box(modifier = Modifier.fillMaxWidth().animateContentSize().heightIn(min = 56.dp).padding(vertical = 4.dp)) {
                                    accessory(NativeAccessoryPlacement.Expanded)
                                }
                            }
                        }
                        NavigationBar {
                            tabs.forEachIndexed { index, tab ->
                                NavigationBarItem(
                                    selected = selectedTab == index,
                                    onClick = { onTabSelected(index) },
                                    icon = {
                                        BadgedBox(badge = {
                                            tab.badgeCount?.takeIf { it > 0 }?.let { count ->
                                                Badge { Text(text = count.toString()) }
                                            }
                                        }) {
                                            val icon = if (selectedTab == index) {
                                                tab.selectedImage ?: tab.image
                                            } else {
                                                tab.image
                                            }
                                            if (icon != null) {
                                                Image(icon, contentDescription = tab.title, modifier = Modifier.size(25.dp))
                                            } else {
                                                Text(text = tab.title)
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                },
            ) { padding ->
                NavDisplay(
                    entries = entries,
                    onBack = onBack,
                    // 화면 안의 imePadding()이 바 높이를 빼고 키보드 여백을 더하도록 Scaffold 여백을 소비한다.
                    modifier = Modifier.padding(padding).consumeWindowInsets(padding),
                    // 추가: nativeSheet로 선언한 엔트리를 Material 3 바텀시트로 띄운다.
                    sceneStrategies = remember { listOf(NativeSheetSceneStrategy(), SinglePaneSceneStrategy()) },
                )
            } }
        }
    }
}

/** 다른 플랫폼에서 툴바 선언을 텍스트 버튼 줄로 그린다. 아이콘(`systemImage`)은 iOS SF Symbol이라 쓰지 않는다. */
@Composable
internal fun ToolbarRow(buttons: List<NativeBarButton>) {
    Row(
        horizontalArrangement = Arrangement.SpaceEvenly,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
    ) {
        buttons.forEach { button ->
            TextButton(onClick = button.onClick, enabled = button.enabled) { Text(text = button.title) }
        }
    }
}

private class ProfilePainter(
    private val selected: Boolean = false,
    private val profileScale: Float = 1f,
    private val lift: Float = 0f,
) : Painter() {
    override val intrinsicSize = Size(25f, 25f)

    override fun DrawScope.onDraw() {
        val diameter = size.minDimension
        val profileDiameter = diameter * profileScale
        val profileCenter = Offset(center.x, center.y - diameter * lift)
        drawCircle(Color(0xFFE3D7FF), radius = profileDiameter * 0.4f, center = profileCenter)
        drawCircle(
            Color(0xFF563B85),
            radius = profileDiameter * 0.12f,
            center = Offset(profileCenter.x, profileCenter.y - profileDiameter * 0.12f),
        )
        drawOval(
            Color(0xFF563B85),
            topLeft = Offset(
                profileCenter.x - profileDiameter * 0.22f,
                profileCenter.y + profileDiameter * 0.02f,
            ),
            size = Size(profileDiameter * 0.44f, profileDiameter * 0.26f),
        )
        if (selected) {
            drawCircle(Color(0xFF007AFF), radius = diameter * 0.46f, style = Stroke(diameter * 0.08f))
        }
    }
}
