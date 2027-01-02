package zone.ien.navite.example

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import zone.ien.navite.NativeBottomBar
import zone.ien.navite.NativeProminentTabPlacement
import zone.ien.navite.NativeTabBarMinimizeBehavior
import zone.ien.navite.NativeTabSidebar
import zone.ien.navite.isNativeBottomBarAvailable
import zone.ien.navite.rememberNativeScroll

/** 강조할 탭(`prominentTab`). [Home]이면 검색 탭을 뺀다. */
enum class ProminentTab(val label: String) {
    None("null"),
    Search("검색 탭"),
    Home("Home 탭"),
}

/** 탭 바 실험 화면에서 바꾸는 `NativeTabs`의 값. */
data class TabBarOptions(
    val minimizeBehavior: NativeTabBarMinimizeBehavior,
    val prominentTab: ProminentTab,
    val prominentTabPlacement: NativeProminentTabPlacement,
    /** 앱 사이드바를 쓰는 동안은 무시되므로 null이다. */
    val tabSidebar: NativeTabSidebar?,
    val showsMiniPlayer: Boolean,
)

private const val messageCount = 60

private val cornerRadii: List<Pair<String, Dp>> = listOf(
    "Unspecified" to Dp.Unspecified,
    "12.dp" to 12.dp,
    "28.dp" to 28.dp,
)

/**
 * `NativeTabs`와 `NativeBottomBar`의 값을 바꾸면서, 탭 바가 보이는 채로 목록을 스크롤해 보는 화면.
 *
 * 목록은 채팅처럼 맨 아래에서 시작하는 역방향(`reverseLayout`)과 일반 방향을 오간다. 설정은 목록이 시작하는
 * 쪽 끝에 있다(역방향은 맨 아래, 일반 방향은 맨 위).
 */
@Composable
fun TabBarPlaygroundScreen(options: TabBarOptions, onOptionsChange: (TabBarOptions) -> Unit) {
    var reversed by rememberSaveable { mutableStateOf(true) }
    var showsComposer by rememberSaveable { mutableStateOf(false) }
    var showsStatus by rememberSaveable { mutableStateOf(false) }
    var cornerRadius by rememberSaveable { mutableIntStateOf(cornerRadii.lastIndex) }
    var draft by rememberSaveable { mutableStateOf("") }
    val layoutDirection = LocalLayoutDirection.current

    // 방향마다 목록을 새로 만들어 시작 위치에서 보여준다.
    key(reversed) {
        val state = rememberLazyListState()
        val scroll = rememberNativeScroll(state, background = MaterialTheme.colorScheme.surface)
        val padding = scroll.contentPadding
        LazyColumn(
            state = state,
            reverseLayout = reversed,
            userScrollEnabled = scroll.userScrollEnabled,
            contentPadding = PaddingValues(
                start = padding.calculateStartPadding(layoutDirection) + 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                end = padding.calculateEndPadding(layoutDirection) + 16.dp,
                bottom = padding.calculateBottomPadding() + 8.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "options") {
                OptionsCard {
                    OptionRow("목록 방향", listOf(true, false), reversed, { if (it) "역방향" else "일반" }) { reversed = it }
                    OptionRow("탭 바 최소화", NativeTabBarMinimizeBehavior.entries, options.minimizeBehavior, { it.name }) {
                        onOptionsChange(options.copy(minimizeBehavior = it))
                    }
                    OptionRow("강조 탭", ProminentTab.entries, options.prominentTab, { it.label }) {
                        onOptionsChange(options.copy(prominentTab = it))
                    }
                    OptionRow("강조 위치", NativeProminentTabPlacement.entries, options.prominentTabPlacement, { it.name }) {
                        onOptionsChange(
                            if (it == NativeProminentTabPlacement.Leading) {
                                // 강조 탭이 없거나 탭 사이드바가 있으면 무시되므로 적용되는 조합으로 함께 바꾼다.
                                options.copy(
                                    prominentTabPlacement = it,
                                    prominentTab = options.prominentTab.takeUnless { tab -> tab == ProminentTab.None }
                                        ?: ProminentTab.Search,
                                    tabSidebar = NativeTabSidebar.None,
                                )
                            } else {
                                options.copy(prominentTabPlacement = it)
                            },
                        )
                    }
                    OptionRow("탭 사이드바", NativeTabSidebar.entries, options.tabSidebar, { it.name }) {
                        onOptionsChange(options.copy(tabSidebar = it))
                    }
                    Text(
                        text = "Leading은 탭 사이드바가 None일 때만 적용되므로 함께 바꿉니다(iOS 27 이상 iPhone 전용). 검색은 시스템 검색 탭 대신 일반 탭으로 넣습니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ToggleRow("하단 요소") {
                        Toggle("미니 플레이어", options.showsMiniPlayer) {
                            onOptionsChange(options.copy(showsMiniPlayer = it))
                        }
                        if (isNativeBottomBarAvailable) {
                            Toggle("입력창", showsComposer) { showsComposer = it }
                            if (showsComposer) Toggle("상태 줄", showsStatus) { showsStatus = it }
                        }
                    }
                    if (showsComposer) {
                        OptionRow("모서리", cornerRadii.indices.toList(), cornerRadius, { cornerRadii[it].first }) {
                            cornerRadius = it
                        }
                    }
                }
            }
            items(messageCount, key = { it }) { index ->
                val number = if (reversed) messageCount - index else index + 1
                ChatBubble(text = "메시지 $number", mine = number % 3 == 0)
            }
        }
    }
    if (showsComposer) {
        val status: @Composable () -> Unit = {
            Text(text = "상대방이 입력하고 있습니다", modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp))
        }
        NativeBottomBar(
            cornerRadius = cornerRadii[cornerRadius].second,
            accessory = status.takeIf { showsStatus },
        ) {
            ChatComposer(
                value = draft,
                onValueChange = { draft = it },
                onSend = { draft = "" },
                modifier = Modifier.padding(start = 4.dp, end = SendInset),
            )
        }
    }
}

@Composable
private fun OptionsCard(content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) { content() }
    }
}

@Composable
private fun <T> OptionRow(label: String, values: List<T>, selected: T?, name: (T) -> String, onSelect: (T) -> Unit) {
    ToggleRow(label) {
        values.forEach { value -> Toggle(name(value), value == selected) { onSelect(value) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToggleRow(label: String, chips: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(76.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) { chips() }
    }
}

@Composable
private fun Toggle(label: String, selected: Boolean, onChange: (Boolean) -> Unit) {
    FilterChip(selected = selected, onClick = { onChange(!selected) }, label = { Text(text = label) })
}
