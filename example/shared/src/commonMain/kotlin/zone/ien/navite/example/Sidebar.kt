package zone.ien.navite.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.drop
import zone.ien.navite.NativeSidebar
import zone.ien.navite.NativeSidebarState

/** 앱 사이드바의 보관함 목록. */
val sidebarFolders = listOf("모든 항목", "즐겨찾기", "최근 항목", "공유됨", "휴지통")

/**
 * `NativeTabs(sidebar)`로 선언한 앱 사이드바의 내용. 탭과 상관없는 보관함 목록이다.
 *
 * iOS: 넓은 화면(iPad, 가로 Pro Max·Air, 폴더블 iPhone 안쪽 화면)에서는 내비게이션 옆 열에, 좁은
 * 화면에서는 화면 전체를 밀어내는 서랍에 그린다. 배경은 라이브러리가 그리므로 그리지 않고, 위쪽 바 여백은
 * `safeDrawing`으로 둔다. 서랍에서 항목을 고르면 서랍을 닫는다. 다른 플랫폼에서는 [SidebarDrawer]의 서랍 안에
 * 그리고, 고르면 닫는다.
 */
@Composable
fun ExampleSidebar(state: NativeSidebarState, folder: Int, onFolderChange: (Int) -> Unit) {
    // 사이드바는 자기 composition에서 그려지므로 앱 테마를 직접 씌운다.
    ExampleTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp),
        ) {
            Text(
                text = "보관함",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
            sidebarFolders.forEachIndexed { index, name ->
                NavigationDrawerItem(
                    label = { Text(text = name) },
                    selected = index == folder,
                    onClick = {
                        onFolderChange(index)
                        if (state.showsAsDrawer || getPlatform().closesSidebarOnSelect) state.hide()
                    },
                    colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                )
            }
        }
    }
}

/**
 * 다른 플랫폼: 라이브러리는 사이드바를 그리지 않으므로 Material 3 서랍으로 직접 그린다. 서랍은
 * [NativeSidebarState.isVisible]을 따르고, 사용자가 끌어 닫으면 상태에 알린다.
 */
@Composable
fun SidebarDrawer(sidebar: NativeSidebar?, content: @Composable () -> Unit) {
    if (sidebar == null) {
        content()
        return
    }
    val state = sidebar.state
    val drawer = rememberDrawerState(if (state.isVisible) DrawerValue.Open else DrawerValue.Closed)
    LaunchedEffect(state, state.isVisible) {
        if (state.isVisible) drawer.open() else drawer.close()
    }
    LaunchedEffect(state, drawer) {
        // 처음 값은 건너뛴다: 열리는 애니메이션 중의 Closed를 닫힘으로 알리지 않는다.
        snapshotFlow { drawer.currentValue }.drop(1).collect { value ->
            if (value == DrawerValue.Closed) state.hide() else state.show()
        }
    }
    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = { ModalDrawerSheet { sidebar.content() } },
        content = content,
    )
}
