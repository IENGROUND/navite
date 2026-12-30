package zone.ien.navite.example

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import zone.ien.navite.NativeAccessoryPlacement

val tracks = listOf("Morning Glass", "Ocean Drive", "Night Shift")

/** 예제 앱의 Material 3 색. 화면의 frame과 탭 바 액세서리가 함께 쓴다. */
@Composable
fun ExampleTheme(content: @Composable () -> Unit) {
    val colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = colorScheme, content = content)
}

/**
 * 탭 바 위의 미니 플레이어. iOS 26 이상에서는 `NativeTabs(bottomAccessory)`로 UIKit이 탭 바 위에
 * 배치하고, 탭 바가 줄어들면 [NativeAccessoryPlacement.Inline]으로 한 줄에 그린다.
 *
 * 곡 정보를 누르면 [onExpandedChange]로 확장을 요청한다. 확장하면([expanded]) 같은 줄 아래에 곡 목록을 더 보여주고,
 * 액세서리는 그 높이만큼 늘어난다(`NativeAccessoryHeight.Content`).
 *
 * 재생 상태는 앱([App])이 가진다. iOS에서 액세서리의 composition은 전체 화면 커버가 덮으면
 * 다시 만들어지므로, 액세서리 안에는 `rememberSaveable` 상태(좋아요)만 둔다.
 */
@Composable
fun MiniPlayer(
    placement: NativeAccessoryPlacement,
    track: Int,
    playing: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    onExpandedChange: ((Boolean) -> Unit)? = null,
) {
    // 한 줄 배치에서는 곡 목록이 잘려 보이지 않는다. 여기서 누르면 탭 바가 펼쳐진 뒤 확장된다.
    val showsTracks = expanded && placement == NativeAccessoryPlacement.Expanded
    var liked by rememberSaveable { mutableStateOf(false) }
    // iOS의 액세서리는 NativeNavigationFrame의 frame 밖에서 그려지므로 테마를 직접 적용한다.
    // 배경은 시스템 glass가 그린다.
    ExampleTheme {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(modifier = modifier.fillMaxWidth()) {
                // 높이가 바뀌는 동안에도 위쪽에 붙어 있도록 시스템 액세서리의 높이로 고정한다.
                Row(
                    modifier = Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .then(
                                if (onExpandedChange == null) {
                                    Modifier
                                } else {
                                    Modifier.clickable(
                                        interactionSource = null,
                                        indication = null,
                                        onClickLabel = if (showsTracks) "접기" else "펼치기",
                                    ) { onExpandedChange(!showsTracks) }
                                },
                            )
                            .padding(start = 4.dp),
                    ) {
                        Text(
                            text = tracks[track],
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (placement == NativeAccessoryPlacement.Expanded) {
                            Text(
                                text = "Navite Radio",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                    if (placement == NativeAccessoryPlacement.Expanded) {
                        PlayerButton(
                            icon = if (liked) LikedIcon else LikeIcon,
                            label = if (liked) "좋아요 취소" else "좋아요",
                            onClick = { liked = !liked },
                        )
                    }
                    PlayerButton(
                        icon = if (playing) PauseIcon else PlayIcon,
                        label = if (playing) "일시정지" else "재생",
                        onClick = onPlayPause,
                    )
                    if (placement == NativeAccessoryPlacement.Expanded) {
                        PlayerButton(icon = NextIcon, label = "다음 곡", onClick = onNext)
                    }
                }
                if (expanded) {
                    Column(
                        modifier = Modifier
                            .padding(bottom = 16.dp)
                            .then(if (showsTracks) Modifier else Modifier.clearAndSetSemantics {}),
                    ) {
                        tracks.forEachIndexed { index, title ->
                            Text(
                                text = "${index + 1}. $title",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (index == track) LocalContentColor.current else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.clearAndSetSemantics {
            contentDescription = label
            role = Role.Button
            onClick {
                onClick()
                true
            }
        },
    ) {
        Icon(painter = rememberVectorPainter(icon), contentDescription = null, modifier = Modifier.size(22.dp))
    }
}

// 글자 기호(⏭ 등)는 글꼴에 따라 컬러 이모지로 그려지므로 벡터로 그린다.
private fun playerIcon(name: String, pathData: String, filled: Boolean = true): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = addPathNodes(pathData),
        fill = if (filled) SolidColor(Color.Black) else null,
        stroke = if (filled) null else SolidColor(Color.Black),
        strokeLineWidth = 2f,
    ).build()

private const val HeartPath = "M12,21.35l-1.45,-1.32C5.4,15.36 2,12.28 2,8.5 2,5.42 4.42,3 7.5,3c1.74,0 3.41,0.81 " +
    "4.5,2.09C13.09,3.81 14.76,3 16.5,3 19.58,3 22,5.42 22,8.5c0,3.78 -3.4,6.86 -8.55,11.54L12,21.35z"
private val LikeIcon = playerIcon("Like", HeartPath, filled = false)
private val LikedIcon = playerIcon("Liked", HeartPath)
private val PlayIcon = playerIcon("Play", "M8,5v14l11,-7z")
private val PauseIcon = playerIcon("Pause", "M6,19h4V5H6v14zM14,5v14h4V5h-4z")
private val NextIcon = playerIcon("Next", "M6,18l8.5,-6L6,6v12zM16,6v12h2V6h-2z")

// 크기는 iPhone 17(iOS 27.3)에서 UIKit이 정한 액세서리 크기다.
@Preview(name = "펼쳐짐", widthDp = 360, heightDp = 48, showBackground = true)
@Composable
private fun MiniPlayerExpandedPreview() {
    MiniPlayer(
        placement = NativeAccessoryPlacement.Expanded,
        track = 0,
        playing = true,
        onPlayPause = {},
        onNext = {},
    )
}

@Preview(name = "접힘", widthDp = 222, heightDp = 48, showBackground = true)
@Composable
private fun MiniPlayerInlinePreview() {
    MiniPlayer(
        placement = NativeAccessoryPlacement.Inline,
        track = 0,
        playing = true,
        onPlayPause = {},
        onNext = {},
    )
}
