package zone.ien.navite.example

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import zone.ien.navite.NativeBarButton
import zone.ien.navite.NativeBarItems
import zone.ien.navite.NativeBottomBar
import zone.ien.navite.NativeScrollContent
import zone.ien.navite.isNativeBottomBarAvailable
import zone.ien.navite.rememberNativeScroll

private val receivedMessages = List(30) { "받은 메시지 ${it + 1}" }

/**
 * 채팅 화면. 메시지 목록 아래에 입력창을 고정한다.
 *
 * - 목록은 `reverseLayout`으로 최신 메시지를 아래에 둔다. 네이티브 스크롤에 연결한다.
 * - iOS: 입력창은 `NativeBottomBar`로 선언한다. UIKit이 키보드 위에 붙이고(끌어내려 닫기 포함), iOS 26 이상에서는
 *   Liquid Glass 위에 그린다. 네이티브 콘텐츠 여백에 입력창 높이가 들어 있으므로 목록은 그 여백을 그대로 쓴다.
 *   오른쪽 위 「상태 줄」 버튼은 입력창 위에 배경이 분리된 액세서리를 보이거나 숨긴다.
 * - 다른 플랫폼: 목록 아래에 입력창을 직접 두고 시스템 바와 키보드 여백을 더한다.
 */
@Composable
fun ChatScreen() {
    val sent = rememberSaveable(
        saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() }),
    ) { mutableStateListOf<String>() }
    var draft by rememberSaveable { mutableStateOf("") }
    val messages = receivedMessages + sent
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val scroll = rememberNativeScroll(state, background = MaterialTheme.colorScheme.surface)
    val padding = scroll.contentPadding
    val layoutDirection = LocalLayoutDirection.current
    val native = isNativeBottomBarAvailable
    var showStatus by rememberSaveable { mutableStateOf(false) }
    val status: @Composable () -> Unit = {
        Text(text = "상대방이 입력하고 있습니다", modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp))
    }
    val send = {
        sent += draft.trim()
        draft = ""
        scope.launch { state.animateScrollToItem(0) }
        Unit
    }

    if (native) {
        NativeBarItems(
            trailing = listOf(NativeBarButton(title = "상태 줄", onClick = { showStatus = !showStatus })),
        )
    }
    Column(modifier = Modifier.fillMaxSize()) {
        // 목록만 바운스한다. 목록을 누르면 키보드를 내린다(iOS에서는 입력창이 따로 포커스를 가지므로 끌어내려 닫는다).
        NativeScrollContent(
            modifier = Modifier.weight(1f).pointerInput(focusManager) {
                detectTapGestures { focusManager.clearFocus() }
            },
        ) {
            LazyColumn(
                state = state,
                reverseLayout = true,
                userScrollEnabled = scroll.userScrollEnabled,
                contentPadding = PaddingValues(
                    start = padding.calculateStartPadding(layoutDirection) + 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    end = padding.calculateEndPadding(layoutDirection) + 16.dp,
                    bottom = (if (native) padding.calculateBottomPadding() else 0.dp) + 8.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(messages.size, key = { it }) { index ->
                    val position = messages.lastIndex - index
                    ChatBubble(text = messages[position], mine = position >= receivedMessages.size)
                }
            }
        }
        if (!native) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                ChatComposer(
                    value = draft,
                    onValueChange = { draft = it },
                    onSend = send,
                    modifier = Modifier.navigationBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
    // 한 줄일 때 바 높이(FieldHeight)의 절반: 캡슐 모양. 여러 줄이 되면 같은 반지름의 둥근 사각형이 된다.
    NativeBottomBar(cornerRadius = FieldHeight / 2, accessory = if (showStatus) status else null) {
        ChatComposer(
            value = draft,
            onValueChange = { draft = it },
            onSend = send,
            modifier = Modifier.padding(start = 4.dp, end = SendInset),
        )
    }
}

@Composable
internal fun ChatBubble(text: String, mine: Boolean) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface(
            color = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.widthIn(max = 280.dp),
        ) {
            Text(text = text, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
        }
    }
}

/** 보내기 버튼과 입력 줄 가장자리 사이 여백. */
internal val SendInset = 6.dp

/** 한 줄 텍스트 필드(Material 기본)의 높이. */
private val FieldHeight = 56.dp

/** 입력 줄. 배경은 그리지 않는다(iOS에서는 입력창 바의 배경 위에 그린다). */
@Composable
internal fun ChatComposer(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        TextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(text = "메시지") },
            maxLines = 5,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.weight(1f),
        )
        // 한 줄일 때 위·아래·오른쪽 여백이 모두 SendInset이 되는 높이. 버튼은 캡슐이라 바 모서리와 동심원이 된다.
        Button(
            onClick = onSend,
            enabled = value.isNotBlank(),
            modifier = Modifier.padding(bottom = SendInset).height(FieldHeight - SendInset * 2),
        ) {
            Text(text = "보내기")
        }
    }
}
