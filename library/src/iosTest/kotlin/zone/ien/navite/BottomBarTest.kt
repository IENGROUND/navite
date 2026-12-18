package zone.ien.navite

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.Foundation.NSDate
import platform.Foundation.NSRunLoop
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.runUntilDate
import platform.UIKit.UINavigationController
import platform.UIKit.UIScrollView
import platform.UIKit.UIScreen
import platform.UIKit.UIView
import platform.UIKit.UIVisualEffectView
import platform.UIKit.UIWindow
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

private val LocalProbe = staticCompositionLocalOf { "default" }

/** [NativeBottomBar] on a screen in a window. */
@OptIn(ExperimentalForeignApi::class)
class BottomBarTest {
    private var window: UIWindow? = null

    @AfterTest
    fun hideWindow() {
        window?.hidden = true
        window = null
    }

    private fun spin(times: Int = 30) = repeat(times) {
        NSRunLoop.mainRunLoop.runUntilDate(NSDate.dateWithTimeIntervalSinceNow(0.02))
    }

    private fun UIView.visualEffectViews(): List<UIVisualEffectView> =
        subviews.filterIsInstance<UIView>().flatMap { child ->
            listOfNotNull(child as? UIVisualEffectView) + child.visualEffectViews()
        }

    /**
     * A declared bar sits above the home indicator with its content's height, the screen's
     * content padding includes it, and its content gets the values provided around the declaration
     * but its own focus. Taken back, the bar hides and the padding loses it.
     */
    @Test
    fun aDeclaredBarRestsAboveTheBottomInsetAndPadsTheContent() {
        val declared = mutableStateOf(false)
        var bottomPadding = -1f
        var screenFocus: FocusManager? = null
        var barFocus: FocusManager? = null
        var barProbe: String? = null
        val screen = ComposeScreenViewController {
            bottomPadding = nativeContentPadding().calculateBottomPadding().value
            screenFocus = LocalFocusManager.current
            CompositionLocalProvider(LocalProbe provides "screen") {
                if (declared.value) {
                    NativeBottomBar {
                        barProbe = LocalProbe.current
                        barFocus = LocalFocusManager.current
                        Box(Modifier.fillMaxWidth().height(40.dp))
                    }
                }
            }
        }
        val window = UIWindow(frame = UIScreen.mainScreen.bounds).apply {
            rootViewController = UINavigationController(rootViewController = screen)
            makeKeyAndVisible()
        }
        this.window = window
        spin()
        val safeBottom = window.safeAreaInsets.useContents { bottom }
        val windowHeight = window.bounds.useContents { size.height }
        assertTrue(abs(bottomPadding - safeBottom) < 0.5, "padding $bottomPadding without a bar, safe area $safeBottom")

        declared.value = true
        Snapshot.sendApplyNotifications()
        spin()
        // The content (40) and the bar's margins above and below it (8 each).
        assertTrue(abs(bottomPadding - (safeBottom + 56.0)) < 0.5, "padding $bottomPadding with the bar, safe area $safeBottom")
        val background = assertNotNull(screen.view.visualEffectViews().singleOrNull(), "the bar's background")
        val frame = background.convertRect(background.bounds, toView = null)
        assertEquals(40.0, frame.useContents { size.height }, "background height")
        assertTrue(abs(frame.useContents { origin.y + size.height } - (windowHeight - safeBottom - 8.0)) < 0.5, "background above the home indicator")
        assertEquals("screen", barProbe, "values provided around the declaration")
        assertNotNull(barFocus)
        assertNotSame(screenFocus, barFocus, "the bar's own focus")

        declared.value = false
        Snapshot.sendApplyNotifications()
        spin()
        assertTrue(abs(bottomPadding - safeBottom) < 0.5, "padding $bottomPadding after the bar left")
        assertTrue(background.superview?.superview?.hidden == true, "the bar hides")
    }

    /**
     * The background's corners: half its height up to 24 pt by default, the declared radius
     * otherwise, never more than half its height, and changed with the declaration.
     */
    @Test
    fun theBarTakesTheDeclaredCornerRadius() {
        val radius = mutableStateOf(12.dp)
        val screen = ComposeScreenViewController {
            NativeBottomBar(cornerRadius = radius.value) {
                Box(Modifier.fillMaxWidth().height(40.dp))
            }
        }
        val window = UIWindow(frame = UIScreen.mainScreen.bounds).apply {
            rootViewController = UINavigationController(rootViewController = screen)
            makeKeyAndVisible()
        }
        this.window = window
        spin()
        val background = assertNotNull(screen.view.visualEffectViews().singleOrNull(), "the bar's background")
        assertEquals(12.0, background.layer.cornerRadius, "the declared radius")

        radius.value = 100.dp
        Snapshot.sendApplyNotifications()
        spin()
        assertEquals(20.0, background.layer.cornerRadius, "at most half the height (40)")

        radius.value = Dp.Unspecified
        Snapshot.sendApplyNotifications()
        spin()
        assertEquals(20.0, background.layer.cornerRadius, "the default: half the height below 24")
    }

    /**
     * The keyboard can be followed before the screen's view loads (the screen is created under a
     * modal, say): the bar applies it when it is installed instead of constraining views that are
     * not in one hierarchy yet, which UIKit refuses with an exception.
     */
    @Test
    fun followingTheKeyboardBeforeTheViewLoadsAppliesOnInstall() {
        val bar = ScreenBottomBar(ScrollProxy()) {}
        bar.followsKeyboard = true
        bar.followsKeyboard = false
        bar.followsKeyboard = true
        bar.install(UIScrollView())
        bar.followsKeyboard = false
        bar.followsKeyboard = true
    }
}
