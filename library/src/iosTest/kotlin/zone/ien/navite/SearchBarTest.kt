package zone.ien.navite

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.Foundation.NSDate
import platform.Foundation.NSRunLoop
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.runUntilDate
import platform.UIKit.UINavigationController
import platform.UIKit.UINavigationItemLargeTitleDisplayMode
import platform.UIKit.UINavigationItemSearchBarPlacement
import platform.UIKit.UIScreen
import platform.UIKit.UIScrollView
import platform.UIKit.UIWindow
import platform.UIKit.navigationItem
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** [NativeSearchBar] on a screen in a window. */
@OptIn(ExperimentalForeignApi::class)
class SearchBarTest {
    private var window: UIWindow? = null

    @AfterTest
    fun hideWindow() {
        window?.hidden = true
        window = null
    }

    private fun spin(times: Int = 20) = repeat(times) {
        NSRunLoop.mainRunLoop.runUntilDate(NSDate.dateWithTimeIntervalSinceNow(0.02))
    }

    /**
     * The root of a tab selected after launch composes once it is on screen, so its search bar is
     * attached then. Stacked below the large title (iOS 18), it starts shown, like one attached
     * before. Integrated elsewhere (iOS 26 and later), the screen just stays at its top.
     */
    @Test
    fun searchBarDeclaredOnScreenStartsShownBelowTheLargeTitle() {
        val declared = mutableStateOf(false)
        val screen = ComposeScreenViewController {
            if (declared.value) NativeSearchBar(query = "", onQueryChange = {}, placeholder = "Search")
        }
        screen.title = "Search"
        screen.navigationItem.largeTitleDisplayMode =
            UINavigationItemLargeTitleDisplayMode.UINavigationItemLargeTitleDisplayModeAlways
        val navigation = UINavigationController(rootViewController = screen)
        navigation.navigationBar.prefersLargeTitles = true
        window = UIWindow(frame = UIScreen.mainScreen.bounds).apply {
            rootViewController = navigation
            makeKeyAndVisible()
        }
        spin()
        val largeTitleOnly = navigation.navigationBar.frame.useContents { size.height }

        declared.value = true
        Snapshot.sendApplyNotifications()
        spin()

        assertNotNull(screen.navigationItem.searchController)
        if (screen.navigationItem.searchBarPlacement ==
            UINavigationItemSearchBarPlacement.UINavigationItemSearchBarPlacementStacked
        ) {
            val withSearchBar = navigation.navigationBar.frame.useContents { size.height }
            assertTrue(withSearchBar > largeTitleOnly + 30.0, "bar $largeTitleOnly -> $withSearchBar")
        }
        val scrollView = screen.view as UIScrollView
        val offset = scrollView.contentOffset.useContents { y }
        val top = scrollView.adjustedContentInset.useContents { top }
        assertTrue(abs(offset + top) < 0.5, "content at its top: offset $offset, inset $top")
    }
}
