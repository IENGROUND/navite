package zone.ien.navite.example

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.scene.OverlayScene
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import zone.ien.navite.NativeBarButton
import zone.ien.navite.NativeBarItems
import zone.ien.navite.NativeBarState
import zone.ien.navite.NativePresentation
import zone.ien.navite.NativeSheetDetent
import zone.ien.navite.ProvideNativeBarState
import zone.ien.navite.nativeContentPadding
import zone.ien.navite.nativePresentation
import zone.ien.navite.nativeTitle
import zone.ien.navite.rememberNativeScroll

/** 시트로 띄우는 메모 작성 화면. 작성 중에는 시트를 스와이프로 닫지 못하고 확인을 묻는다. */
@Composable
fun NoteScreen(recipient: String, onPickRecipient: () -> Unit, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var stamps by rememberSaveable { mutableIntStateOf(0) }
    var confirmingDiscard by rememberSaveable { mutableStateOf(false) }
    val requestClose = { if (text.isEmpty()) onClose() else confirmingDiscard = true }
    NativeBarItems(
        leading = listOf(NativeBarButton(title = "닫기", onClick = requestClose)),
        // iOS: 시트 안 UINavigationController의 하단 툴바. 이 화면이 시트의 맨 위일 때만 보인다.
        toolbar = listOf(
            NativeBarButton(
                title = "메모 지우기",
                systemImage = "trash",
                enabled = text.isNotEmpty(),
                onClick = {
                    text = ""
                    confirmingDiscard = false
                },
            ),
            NativeBarButton(title = "받는 사람 선택", systemImage = "person.crop.circle", onClick = onPickRecipient),
            NativeBarButton(title = "도장 빼기", systemImage = "minus.circle", enabled = stamps > 0, onClick = { stamps-- }),
        ),
    )
    // iOS: back이 활성화된 핸들러가 있으면 시트를 아래로 스와이프해도 닫지 않고 이 핸들러가 받는다.
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = text.isNotEmpty(),
        onBackCompleted = { confirmingDiscard = true },
    )

    val state = rememberLazyListState()
    val scroll = rememberNativeScroll(state, background = MaterialTheme.colorScheme.surface)
    LazyColumn(
        state = state,
        userScrollEnabled = scroll.userScrollEnabled,
        contentPadding = scroll.contentPadding,
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(text = "메모") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        if (confirmingDiscard) {
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(text = "작성 중인 메모를 버릴까요?")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onClose) { Text(text = "버리기") }
                        TextButton(onClick = { confirmingDiscard = false }) { Text(text = "계속 쓰기") }
                    }
                }
            }
        }
        item {
            ListItem(onClick = onPickRecipient) { Text(text = "받는 사람: $recipient") }
        }
        item {
            ListItem(
                trailingContent = { TextButton(onClick = { stamps++ }) { Text(text = "도장 찍기") } },
            ) {
                Text(text = "도장 ${stamps}개")
            }
        }
        items(30) { index ->
            ListItem { Text(text = "메모 줄 ${index + 1}") }
        }
    }
}

internal val recipients = listOf("민지", "서준", "하린")

/** 메모 시트 안에서 push하는 받는 사람 선택 화면. */
@Composable
fun RecipientScreen(onSelect: (String) -> Unit) {
    val state = rememberLazyListState()
    val scroll = rememberNativeScroll(state, background = MaterialTheme.colorScheme.surface)
    LazyColumn(
        state = state,
        userScrollEnabled = scroll.userScrollEnabled,
        contentPadding = scroll.contentPadding,
        modifier = Modifier.fillMaxSize(),
    ) {
        items(recipients.size) { index ->
            ListItem(onClick = { onSelect(recipients[index]) }) { Text(text = recipients[index]) }
        }
    }
}

/** 전체 화면 커버로 띄우는 소개 화면. 스와이프로 닫히지 않으므로 닫기 버튼으로 백스택에서 뺀다. */
@Composable
fun WelcomeScreen(onOpenDetail: () -> Unit, onClose: () -> Unit) {
    NativeBarItems(trailing = listOf(NativeBarButton(title = "닫기", onClick = onClose)))
    Column(
        modifier = Modifier.fillMaxSize().padding(nativeContentPadding()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text = "Navite 예제에 오신 것을 환영합니다", style = MaterialTheme.typography.titleLarge)
        Text(text = "전체 화면 커버는 스와이프로 닫히지 않습니다. 닫기 버튼이 백스택에서 이 화면을 뺍니다.")
        Button(onClick = onOpenDetail) { Text(text = "커버 안에서 상세 열기") }
    }
}

/**
 * Android·Desktop: [zone.ien.navite.nativeSheet]로 선언한 엔트리를 Material 3 바텀시트로 띄운다.
 * iOS는 `otherPlatforms`를 실행하지 않으므로 이 전략 대신 UIKit 시트를 사용한다.
 *
 * 이 예제 전략은 맨 위 엔트리만 시트로 띄운다. 시트 뒤에 push한 엔트리는 전체 화면으로 표시된다.
 */
class NativeSheetSceneStrategy<T : Any> : SceneStrategy<T> {
    override fun SceneStrategyScope<T>.calculateScene(entries: List<NavEntry<T>>): Scene<T>? {
        val entry = entries.lastOrNull() ?: return null
        val sheet = entry.nativePresentation as? NativePresentation.Sheet ?: return null
        // 스택의 첫 엔트리에 선언한 presentation은 iOS처럼 무시한다.
        if (entries.size < 2) return null
        return SheetScene(entry, entries.dropLast(1), sheet, onBack)
    }
}

private class SheetScene<T : Any>(
    private val entry: NavEntry<T>,
    override val previousEntries: List<NavEntry<T>>,
    private val sheet: NativePresentation.Sheet,
    private val onBack: () -> Unit,
) : OverlayScene<T> {
    override val key: Any = entry.contentKey
    override val entries: List<NavEntry<T>> = listOf(entry)
    override val overlaidEntries: List<NavEntry<T>> = previousEntries

    @OptIn(ExperimentalMaterial3Api::class)
    override val content: @Composable () -> Unit = {
        val sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = if (NativeSheetDetent.Medium in sheet.detents) {
                setOf(SheetValue.Hidden, SheetValue.PartiallyExpanded, SheetValue.Expanded)
            } else {
                setOf(SheetValue.Hidden, SheetValue.Expanded)
            },
        )
        // 시트의 바 선언은 앱의 상단 바 대신 시트 머리글에 그린다.
        val bar = remember { NativeBarState() }
        ModalBottomSheet(
            onDismissRequest = onBack,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            ProvideNativeBarState(bar) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                ) {
                    bar.leading.forEach { button ->
                        TextButton(onClick = button.onClick, enabled = button.enabled) { Text(text = button.title) }
                    }
                    Text(
                        text = bar.title ?: entry.nativeTitle.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    bar.trailing.forEach { button ->
                        TextButton(onClick = button.onClick, enabled = button.enabled) { Text(text = button.title) }
                    }
                }
                Box(modifier = Modifier.weight(1f)) { entry.Content() }
                // 시트의 툴바 선언은 시트 아래쪽에 그린다.
                if (bar.toolbar.isNotEmpty()) ToolbarRow(bar.toolbar)
            }
        }
    }

    // NavDisplay는 overlay scene 객체를 키로 쓰므로, 같은 시트는 같은 값이어야 다시 만들지 않는다.
    override fun equals(other: Any?): Boolean =
        other is SheetScene<*> && entry == other.entry && previousEntries == other.previousEntries && sheet == other.sheet

    override fun hashCode(): Int = (entry.hashCode() * 31 + previousEntries.hashCode()) * 31 + sheet.hashCode()
}
