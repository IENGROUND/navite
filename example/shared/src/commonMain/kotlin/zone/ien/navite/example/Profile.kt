package zone.ien.navite.example

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import zone.ien.navite.NativeFold
import zone.ien.navite.NativeBarButton
import zone.ien.navite.NativeBarItems
import zone.ien.navite.NativeFoldOrientation
import zone.ien.navite.NativeMenuAction
import zone.ien.navite.NativeSidebarState
import zone.ien.navite.NativeTabSidebar
import zone.ien.navite.currentNativeFold
import zone.ien.navite.currentNativeOcclusions
import zone.ien.navite.isNativeFoldAvailable
import zone.ien.navite.nativeContentPadding

/**
 * MY 탭 첫 화면. 탭 사이드바 설정을 바꾸거나 앱 사이드바를 켜고, 화면이 접힌 곳 정보를 보여준다.
 * 앱 사이드바를 켜면 사이드바를 둘 수 있는 넓은 화면에서 내비게이션 바 왼쪽 버튼으로 보이고 숨긴다. 사이드바가
 * 없는 좁은 화면(iPhone 세로 등)에서는 그 자리의 메뉴 버튼으로 같은 보관함을 고른다.
 *
 * iOS 27.1 이상의 폴더블 iPhone을 반쯤 접으면 접힌 곳을 기준으로 두 영역으로 나눈다. 내비게이션 바와
 * 사이드바를 뺀 콘텐츠 영역 안에 접힌 곳이 있을 때만 나눈다. 반쯤 접으면 UIKit이 사이드바를 접힌 곳
 * 한쪽에 두므로, 사이드바가 보이면 나누지 않는다.
 */
@Composable
fun ProfileScreen(
    profileImage: Painter,
    tabSidebar: NativeTabSidebar,
    onTabSidebarChange: (NativeTabSidebar) -> Unit,
    appSidebar: NativeSidebarState,
    usesAppSidebar: Boolean,
    onUsesAppSidebarChange: (Boolean) -> Unit,
    folder: Int,
    onFolderChange: (Int) -> Unit,
    placesProminentTabLeading: Boolean,
    onPlacesProminentTabLeadingChange: (Boolean) -> Unit,
) {
    if (usesAppSidebar && appSidebar.isAvailable) {
        NativeBarItems(
            leading = listOf(
                NativeBarButton(
                    title = if (appSidebar.isVisible) "사이드바 숨기기" else "사이드바 보기",
                    systemImage = "sidebar.left",
                    onClick = appSidebar::toggle,
                ),
            ),
        )
    } else if (usesAppSidebar) {
        // iOS의 좁은 화면에는 앱 사이드바가 없다. 같은 보관함 목록을 내비게이션 바 메뉴(UIMenu)로 고른다.
        NativeBarItems(
            leading = listOf(
                NativeBarButton(
                    title = "보관함 선택",
                    systemImage = "folder",
                    menu = sidebarFolders.mapIndexed { index, name ->
                        NativeMenuAction(
                            title = name,
                            systemImage = if (index == folder) "checkmark" else null,
                            onClick = { onFolderChange(index) },
                        )
                    },
                ),
            ),
        )
    }
    val fold = currentNativeFold()
    val occlusions = currentNativeOcclusions()
    // 접힌 곳과 같은 좌표계(화면 Compose 루트의 픽셀)로 콘텐츠 영역을 잰다.
    var area by remember { mutableStateOf<Rect?>(null) }
    val split = fold?.takeIf { it.isSeparating }?.splitIn(area)
    val profile = @Composable { Profile(profileImage) }
    val details = @Composable {
        FoldStatus(fold, occlusions.size)
        SidebarPicker(tabSidebar, onTabSidebarChange, appSidebar, usesAppSidebar, onUsesAppSidebarChange, sidebarFolders[folder])
        FilterChip(
            selected = placesProminentTabLeading,
            onClick = { onPlacesProminentTabLeadingChange(!placesProminentTabLeading) },
            label = { Text(text = "Home 탭을 왼쪽에 분리") },
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(nativeContentPadding())
            .onGloballyPositioned { area = it.boundsInRoot() },
    ) {
        val density = LocalDensity.current
        when {
            split == null -> Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                profile()
                details()
            }
            split.vertical -> Row(modifier = Modifier.fillMaxSize()) {
                Pane("왼쪽 영역", Modifier.width(with(density) { split.before.toDp() }).fillMaxHeight(), profile)
                Spacer(modifier = Modifier.width(with(density) { split.gap.toDp() }))
                Pane("오른쪽 영역", Modifier.weight(1f).fillMaxHeight(), details)
            }
            else -> Column(modifier = Modifier.fillMaxSize()) {
                Pane("위쪽 영역", Modifier.height(with(density) { split.before.toDp() }).fillMaxWidth(), profile)
                Spacer(modifier = Modifier.height(with(density) { split.gap.toDp() }))
                Pane("아래쪽 영역", Modifier.weight(1f).fillMaxWidth(), details)
            }
        }
    }
}

/** 접힌 곳 앞 영역의 크기와 접힌 곳 주변의 비워 둘 폭(픽셀). */
private class FoldSplit(val vertical: Boolean, val before: Float, val gap: Float)

/** 접힌 곳이 [area] 안을 지나면 나눌 크기를, 아니면 null을 돌려준다. */
private fun NativeFold.splitIn(area: Rect?): FoldSplit? {
    area ?: return null
    val clear = keepClearBounds
    return if (orientation == NativeFoldOrientation.Vertical) {
        if (clear.left <= area.left || clear.right >= area.right) null
        else FoldSplit(vertical = true, before = clear.left - area.left, gap = clear.width)
    } else {
        if (clear.top <= area.top || clear.bottom >= area.bottom) null
        else FoldSplit(vertical = false, before = clear.top - area.top, gap = clear.height)
    }
}

@Composable
private fun Pane(label: String, modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
        content()
    }
}

@Composable
private fun Profile(profileImage: Painter) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(profileImage, contentDescription = null, modifier = Modifier.size(48.dp))
        Text(text = "예제 프로필", style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun FoldStatus(fold: NativeFold?, occlusionCount: Int) {
    val text = when {
        // 다른 플랫폼과 iOS 27.1 미만. Android 앱은 material3-adaptive로 힌지를 읽는다.
        !isNativeFoldAvailable -> "접힌 곳 정보 없음"
        fold == null -> "접힌 곳 없음"
        fold.isSeparating -> "접힌 곳: 반쯤 접힘"
        else -> "접힌 곳: 펼침"
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = text)
        if (isNativeFoldAvailable) Text(text = "가림 영역 ${occlusionCount}개")
    }
}

@Composable
private fun SidebarPicker(
    tabSidebar: NativeTabSidebar,
    onTabSidebarChange: (NativeTabSidebar) -> Unit,
    appSidebar: NativeSidebarState,
    usesAppSidebar: Boolean,
    onUsesAppSidebarChange: (Boolean) -> Unit,
    folder: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = "탭 사이드바")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NativeTabSidebar.entries.forEach { option ->
                FilterChip(
                    // 앱 사이드바를 켜면 탭 사이드바 설정은 무시된다.
                    selected = !usesAppSidebar && option == tabSidebar,
                    onClick = { onTabSidebarChange(option) },
                    label = { Text(text = option.name) },
                )
            }
        }
        Text(text = "별도 사이드바")
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = usesAppSidebar,
                onClick = { onUsesAppSidebarChange(!usesAppSidebar) },
                label = { Text(text = "앱 사이드바") },
            )
            if (usesAppSidebar && appSidebar.isAvailable) {
                TextButton(onClick = appSidebar::toggle) {
                    Text(text = if (appSidebar.isVisible) "숨기기" else "보기")
                }
            }
        }
        if (usesAppSidebar) {
            // iOS: 넓은 화면에서만 내비게이션 옆 열로 보인다. 좁은 화면(일반 iPhone, 넓은 iPhone 세로)에는 없다.
            val status = when {
                !appSidebar.isAvailable -> "좁은 화면이라 없음"
                appSidebar.isVisible -> "보임"
                else -> "숨김"
            }
            Text(text = "사이드바: $status")
            Text(text = "보관함: $folder")
        }
    }
}
