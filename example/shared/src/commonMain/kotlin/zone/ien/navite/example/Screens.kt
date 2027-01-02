package zone.ien.navite.example

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import zone.ien.navite.LocalNativeNavigationBarHidden
import zone.ien.navite.LocalNativeScreen
import zone.ien.navite.NativeBarButton
import zone.ien.navite.NativeBarItems
import zone.ien.navite.NativeBarLeadingLabel
import zone.ien.navite.NativeBarSubtitle
import zone.ien.navite.NativeBarText
import zone.ien.navite.NativeFloatingActionButton
import zone.ien.navite.NativePullToRefresh
import zone.ien.navite.NativeSearchBar
import zone.ien.navite.isNativeBottomAccessoryAvailable
import zone.ien.navite.isNativeFloatingActionButtonAvailable
import zone.ien.navite.nativeContentPadding
import zone.ien.navite.rememberNativeScroll

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenDetail: (Int) -> Unit,
    onRefreshCompleted: () -> Unit,
    showsMiniPlayer: Boolean = true,
    onToggleMiniPlayer: () -> Unit = {},
    separatesSearchTab: Boolean = true,
    onToggleSearchTab: () -> Unit = {},
) {
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var isRefreshing by remember { mutableStateOf(false) }
    val onRefresh: () -> Unit = {
        if (!isRefreshing) {
            isRefreshing = true
            scope.launch {
                delay(750)
                onRefreshCompleted()
                isRefreshing = false
            }
        }
    }

    NativeBarSubtitle(if (isRefreshing) "새로고침 중" else "당겨서 새로고침")
    // 탭 바 모양 비교용. 미니 플레이어(탭 바 액세서리)를 끄면 탭 묶음이 탭 내용 폭으로 줄어든다.
    // 검색 탭 분리·연결은 iOS 27 이상에서만 모양이 바뀐다(prominentTab).
    NativeBarItems(
        trailing = listOf(
            NativeBarButton(
                title = if (separatesSearchTab) "검색 탭 연결" else "검색 탭 분리",
                systemImage = if (separatesSearchTab) "link" else "magnifyingglass.circle",
                onClick = onToggleSearchTab,
            ),
            NativeBarButton(
                title = if (showsMiniPlayer) "미니 플레이어 끄기" else "미니 플레이어 켜기",
                systemImage = if (showsMiniPlayer) "rectangle.bottomthird.inset.filled" else "rectangle",
                onClick = onToggleMiniPlayer,
            ),
        ),
    )
    val hasNativeRefresh = NativePullToRefresh(isRefreshing = isRefreshing, onRefresh = onRefresh)
    // 추가: 기존 LazyColumn의 스크롤을 iOS 네이티브 내비게이션 바에 연결한다.
    val scroll = rememberNativeScroll(state, background = MaterialTheme.colorScheme.surface)
    val rows: @Composable () -> Unit = {
        LazyColumn(
            state = state,
            userScrollEnabled = scroll.userScrollEnabled,
            contentPadding = scroll.contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            items(50) { id ->
                ListItem(onClick = { onOpenDetail(id) }) {
                    val title = when (id) {
                        tabBarHiddenDetailId -> "Row $id · iOS 하단 탭 바 숨김"
                        toolbarDetailId -> "Row $id · 하단 툴바"
                        else -> "Row $id"
                    }
                    Text(text = title)
                }
            }
        }
    }
    if (hasNativeRefresh) {
        rows()
    } else {
        PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = onRefresh) { rows() }
    }
}

@Composable
fun SettingsScreen(
    pendingUpdates: Int,
    onClearUpdates: () -> Unit,
    onOpenDetail: () -> Unit,
    onOpenPreview: () -> Unit,
    onOpenNote: () -> Unit,
    onOpenWelcome: () -> Unit,
    onOpenChat: () -> Unit = {},
    onOpenTabBarPlayground: () -> Unit = {},
    onOpenSignature: () -> Unit = {},
    miniPlayer: (@Composable () -> Unit)? = null,
) {
    NativeBarItems(
        leading = listOf(
            NativeBarText(
                key = "pending-updates",
                text = "${pendingUpdates}건",
                width = 56f,
                accessibilityLabel = "확인할 업데이트 ${pendingUpdates}건",
            ),
        ),
    )
    Column(
        // 추가: 스크롤이 없는 화면은 네이티브 바의 여백만 적용한다. 다른 플랫폼에서는 0이다.
        modifier = Modifier.fillMaxSize().padding(nativeContentPadding()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text = "Settings")
        Button(onClick = onOpenDetail) { Text(text = "Open detail") }
        Button(onClick = onOpenPreview) { Text(text = "미리보기 열기") }
        Button(onClick = onOpenNote) { Text(text = "메모 작성") }
        Button(onClick = onOpenWelcome) { Text(text = "소개 보기") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onOpenChat) { Text(text = "채팅 열기") }
            Button(onClick = onOpenTabBarPlayground) { Text(text = "탭 바 실험") }
            Button(onClick = onOpenSignature) { Text(text = "서명하기") }
        }
        Text(text = "새 업데이트 ${pendingUpdates}건")
        Button(onClick = onClearUpdates, enabled = pendingUpdates > 0) {
            Text(text = "업데이트 모두 확인")
        }
        // iOS 26 미만에는 탭 바 액세서리가 없다. 같은 미니 플레이어를 화면 안에 그린다.
        // 다른 플랫폼은 앱의 Scaffold가 탭 바 위에 그린다.
        if (miniPlayer != null && LocalNativeScreen.current && !isNativeBottomAccessoryAvailable) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) { miniPlayer() }
        }
    }
}

@Composable
fun SearchScreen(onOpenDetail: (Int) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    // iOS: 검색 탭 루트의 UISearchController. 다른 플랫폼에서는 앱의 Material 바가 그린다.
    NativeSearchBar(query = query, onQueryChange = { query = it }, placeholder = "결과 검색")
    val results = remember(query) {
        val text = query.trim()
        (0 until 50).filter { text.isEmpty() || "Result $it".contains(text, ignoreCase = true) }
    }
    val state = rememberLazyListState()
    val scroll = rememberNativeScroll(state, background = MaterialTheme.colorScheme.surface)
    LazyColumn(
        state = state,
        userScrollEnabled = scroll.userScrollEnabled,
        contentPadding = scroll.contentPadding,
        modifier = Modifier.fillMaxSize(),
    ) {
        items(results.size, key = { results[it] }) { index ->
            val id = results[index]
            ListItem(onClick = { onOpenDetail(id) }) { Text(text = "Result $id") }
        }
    }
}

@Composable
fun DetailScreen(id: Int, showsToolbar: Boolean = false) {
    var isFavorite by rememberSaveable { mutableStateOf(false) }
    var noteCount by rememberSaveable { mutableIntStateOf(0) }
    var toolbarSharesBackground by rememberSaveable { mutableStateOf(true) }
    val showsToolbarLayoutOptions = showsToolbar && remember { getPlatform().supportsToolbarBackgroundSharing }
    val toggleFavorite: () -> Unit = { isFavorite = !isFavorite }
    val actionColor = MaterialTheme.colorScheme.primary
    val floatingActionColor = if (isSystemInDarkTheme()) MaterialTheme.colorScheme.primaryContainer else actionColor
    NativeBarItems(
        trailing = listOf(
            NativeBarButton(
                title = favoriteActionTitle,
                systemImage = if (isFavorite) "star.fill" else "star",
                tintColor = actionColor,
                onClick = toggleFavorite,
            ),
        ),
        // iOS: 탭의 UINavigationController 하단 툴바. 툴바가 없는 화면으로 돌아가면 숨겨진다.
        toolbar = if (showsToolbar) {
            listOf(
                NativeBarButton(
                    title = "메모 빼기",
                    systemImage = "minus.circle",
                    enabled = noteCount > 0,
                    onClick = { noteCount-- },
                ),
                NativeBarButton(
                    title = "메모 비우기",
                    systemImage = "trash",
                    enabled = noteCount > 0,
                    onClick = { noteCount = 0 },
                ),
            )
        } else {
            emptyList()
        },
        toolbarSharesBackground = toolbarSharesBackground,
    )
    NativeBarLeadingLabel(
        text = "메모 $noteCount",
        width = 64f,
        accessibilityLabel = "메모 ${noteCount}개",
    )

    Scaffold(
        modifier = Modifier.fillMaxSize().padding(nativeContentPadding()),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            val icon = rememberVectorPainter(AddIcon)
            if (isNativeFloatingActionButtonAvailable) {
                NativeFloatingActionButton(
                    label = "메모 추가",
                    icon = icon,
                    tint = floatingActionColor,
                    onClick = { noteCount++ },
                )
            } else {
                ExtendedFloatingActionButton(
                    text = { Text(text = "메모 추가") },
                    icon = { Icon(painter = icon, contentDescription = null) },
                    onClick = { noteCount++ },
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(text = "Selected item: $id")
            Text(text = if (isFavorite) "즐겨찾기에 추가됨" else "즐겨찾기 미등록")
            Text(text = "메모 수 ${noteCount}개")
            if (showsToolbarLayoutOptions) {
                Text(text = "하단 툴바 배경")
                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(
                        selected = toolbarSharesBackground,
                        onClick = { toolbarSharesBackground = true },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        label = { Text("붙이기") },
                    )
                    SegmentedButton(
                        selected = !toolbarSharesBackground,
                        onClick = { toolbarSharesBackground = false },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        label = { Text("분리하기") },
                    )
                }
            }
        }
    }
}

@Composable
fun PreviewScreen(id: Int, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(nativeContentPadding()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (LocalNativeNavigationBarHidden.current) {
            Text(text = "미리보기", style = MaterialTheme.typography.headlineSmall)
            Button(onClick = onBack) { Text(text = "미리보기 닫기") }
        }
        Text(text = "항목 $id 미리보기")
    }
}

internal const val favoriteActionTitle = "즐겨찾기 전환"

private val AddIcon = ImageVector.Builder("Add", 24.dp, 24.dp, 24f, 24f).apply {
    path(fill = SolidColor(Color.Black)) {
        moveTo(11f, 5f)
        horizontalLineTo(13f)
        verticalLineTo(11f)
        horizontalLineTo(19f)
        verticalLineTo(13f)
        horizontalLineTo(13f)
        verticalLineTo(19f)
        horizontalLineTo(11f)
        verticalLineTo(13f)
        horizontalLineTo(5f)
        verticalLineTo(11f)
        horizontalLineTo(11f)
        close()
    }
}.build()
