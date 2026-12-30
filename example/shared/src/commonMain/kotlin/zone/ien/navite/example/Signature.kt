package zone.ien.navite.example

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import zone.ien.navite.nativeScrollExclusion
import zone.ien.navite.rememberNativeScroll
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 스크롤되는 화면 안의 서명란. 서명란은 손가락 위치만 읽고 이벤트를 소비하지 않으므로, iOS에서는
 * `Modifier.nativeScrollExclusion()`이 있어야 세로로 그을 때 화면이 스크롤되지 않는다.
 */
@Composable
fun SignatureScreen() {
    var excludesScroll by remember { mutableStateOf(true) }
    var strokes by remember { mutableStateOf(emptyList<List<Offset>>()) }
    var drawing by remember { mutableStateOf(false) }
    val state = rememberLazyListState()
    val scroll = rememberNativeScroll(state, background = MaterialTheme.colorScheme.surface)
    val inkColor = MaterialTheme.colorScheme.onSurface
    LazyColumn(
        state = state,
        // 다른 플랫폼은 Compose가 스크롤하므로 긋는 동안 끈다. iOS에서는 늘 꺼져 있다.
        userScrollEnabled = scroll.userScrollEnabled && !(excludesScroll && drawing),
        contentPadding = scroll.contentPadding,
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "exclusion") {
            FilterChip(
                selected = excludesScroll,
                onClick = { excludesScroll = !excludesScroll },
                label = { Text(text = "스크롤 제외") },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        item(key = "pad") {
            Canvas(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .then(if (excludesScroll) Modifier.nativeScrollExclusion() else Modifier)
                    .fillMaxWidth()
                    .height(200.dp)
                    .clipToBounds()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .semantics { contentDescription = "서명란" }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            strokes = strokes + listOf(listOf(down.position))
                            drawing = true
                            try {
                                do {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    if (change.pressed) {
                                        strokes = strokes.dropLast(1) + listOf(strokes.last() + change.position)
                                    }
                                } while (change.pressed)
                            } finally {
                                drawing = false
                            }
                        }
                    },
            ) {
                strokes.forEach { points ->
                    points.zipWithNext { start, end -> drawLine(inkColor, start, end, strokeWidth = 3.dp.toPx()) }
                }
            }
        }
        item(key = "length") {
            val density = LocalDensity.current.density
            val height = strokes.lastOrNull()?.let { abs(it.last().y - it.first().y) / density } ?: 0f
            Text(text = "마지막 획 높이 ${height.roundToInt()}", modifier = Modifier.padding(16.dp))
        }
        items(30) { ListItem { Text(text = "약관 ${it + 1}조") } }
    }
}
