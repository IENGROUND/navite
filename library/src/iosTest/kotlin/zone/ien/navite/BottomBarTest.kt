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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSDate
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSRunLoop
import platform.Foundation.NSValue
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.runUntilDate
import platform.UIKit.UIKeyboardFrameEndUserInfoKey
import platform.UIKit.UIKeyboardWillChangeFrameNotification
import platform.UIKit.UINavigationController
import platform.UIKit.UIScrollView
import platform.UIKit.UIScreen
import platform.UIKit.UIView
import platform.UIKit.UIVisualEffectView
import platform.UIKit.UIWindow
import platform.UIKit.valueWithCGRect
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
        val direction = mutableStateOf(LayoutDirection.Rtl)
        var bottomPadding = -1f
        var screenFocus: FocusManager? = null
        var barFocus: FocusManager? = null
        var barProbe: String? = null
        var barDirection: LayoutDirection? = null
        val screen = ComposeScreenViewController {
            bottomPadding = nativeContentPadding().calculateBottomPadding().value
            screenFocus = LocalFocusManager.current
            CompositionLocalProvider(
                LocalProbe provides "screen",
                LocalLayoutDirection provides direction.value,
            ) {
                if (declared.value) {
                    NativeBottomBar {
                        barProbe = LocalProbe.current
                        barDirection = LocalLayoutDirection.current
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
        assertEquals(LayoutDirection.Rtl, barDirection, "layout direction at the declaration")
        assertNotNull(barFocus)
        assertNotSame(screenFocus, barFocus, "the bar's own focus")

        direction.value = LayoutDirection.Ltr
        Snapshot.sendApplyNotifications()
        spin()
        assertEquals(LayoutDirection.Ltr, barDirection, "layout direction after the declaration changes")

        declared.value = false
        Snapshot.sendApplyNotifications()
        spin()
        assertTrue(abs(bottomPadding - safeBottom) < 0.5, "padding $bottomPadding after the bar left")
        assertTrue(background.superview?.superview?.hidden == true, "the bar hides")
    }

    @Test
    fun floatingKeyboardKeepsTheBottomBarAndContentAtTheirRestingInsets() {
        var bottomPadding = -1f
        val controller = ComposeScreenViewController {
            bottomPadding = nativeContentPadding().calculateBottomPadding().value
            NativeBottomBar { Box(Modifier.fillMaxWidth().height(40.dp)) }
        }
        val display = UIScreen.mainScreen
        val window = UIWindow(frame = display.bounds).apply {
            rootViewController = UINavigationController(rootViewController = controller)
            makeKeyAndVisible()
        }
        this.window = window
        spin()

        val scroll = controller.view as UIScrollView
        val restingPadding = bottomPadding
        val restingInset = scroll.contentInset.useContents { bottom }
        val background = assertNotNull(controller.view.visualEffectViews().singleOrNull())
        val restingBarY = background.convertRect(background.bounds, toView = null).useContents { origin.y }
        val (left, bottom, width) = display.bounds.useContents {
            Triple(origin.x, origin.y + size.height, size.width)
        }
        fun reportKeyboard(top: Double, keyboardWidth: Double) {
            NSNotificationCenter.defaultCenter.postNotificationName(
                UIKeyboardWillChangeFrameNotification,
                `object` = display,
                userInfo = mapOf(
                    UIKeyboardFrameEndUserInfoKey to NSValue.valueWithCGRect(CGRectMake(left, top, keyboardWidth, 220.0)),
                ),
            )
            spin()
        }

        try {
            reportKeyboard(bottom - 220.0, width)
            assertTrue(scroll.contentInset.useContents { this.bottom } > restingInset, "docked scroll inset")
            assertTrue(bottomPadding > restingPadding, "docked Compose padding")

            reportKeyboard(bottom - 380.0, width / 2)
            assertEquals(restingInset, scroll.contentInset.useContents { this.bottom }, "floating scroll inset")
            assertEquals(restingPadding, bottomPadding, "floating Compose padding")
            assertEquals(restingBarY, background.convertRect(background.bounds, toView = null).useContents { origin.y })

            reportKeyboard(bottom - 220.0, width / 2)
            assertEquals(restingInset, scroll.contentInset.useContents { this.bottom }, "floating at the bottom edge")
            assertEquals(restingPadding, bottomPadding, "floating padding at the bottom edge")

            reportKeyboard(bottom - 220.0, width)
            assertTrue(scroll.contentInset.useContents { this.bottom } > restingInset, "redocked scroll inset")
            assertTrue(bottomPadding > restingPadding, "redocked Compose padding")
        } finally {
            reportKeyboard(bottom, width)
        }
        assertEquals(restingInset, scroll.contentInset.useContents { this.bottom }, "hidden scroll inset")
        assertEquals(restingPadding, bottomPadding, "hidden Compose padding")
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
     * The accessory has a background of its own, 8 above the bar's, and the content padding
     * includes both. Taken back, the bar keeps its place and the padding loses the accessory.
     */
    @Test
    fun anAccessorySitsApartAboveTheBar() {
        val accessory = mutableStateOf(false)
        val accessoryHeight = mutableStateOf(48.dp)
        var bottomPadding = -1f
        var accessoryProbe: String? = null
        val screen = ComposeScreenViewController {
            bottomPadding = nativeContentPadding().calculateBottomPadding().value
            CompositionLocalProvider(LocalProbe provides "screen") {
                NativeBottomBar(
                    cornerRadius = 12.dp,
                    accessory = if (accessory.value) {
                        {
                            accessoryProbe = LocalProbe.current
                            Box(Modifier.fillMaxWidth().height(accessoryHeight.value))
                        }
                    } else {
                        null
                    },
                ) {
                    Box(Modifier.fillMaxWidth().height(40.dp))
                }
            }
        }
        val window = UIWindow(frame = UIScreen.mainScreen.bounds).apply {
            rootViewController = UINavigationController(rootViewController = screen)
            makeKeyAndVisible()
        }
        this.window = window
        spin()
        val bar = assertNotNull(screen.view.visualEffectViews().singleOrNull(), "one background without an accessory")
        fun UIView.top() = convertRect(bounds, toView = null).useContents { origin.y }
        fun UIView.height() = bounds.useContents { size.height }
        val barTop = bar.top()
        val paddingBefore = bottomPadding

        accessory.value = true
        Snapshot.sendApplyNotifications()
        spin()
        val above = assertNotNull(screen.view.visualEffectViews().singleOrNull { it != bar }, "the accessory's background")
        assertEquals(48.0, above.height(), "accessory height")
        assertEquals(24.0, above.layer.cornerRadius, "the accessory's default corners")
        assertEquals(12.0, bar.layer.cornerRadius, "the bar's declared corners")
        assertTrue(abs(barTop - (above.top() + 48.0 + 8.0)) < 0.5, "8 between the accessory and the bar")
        assertTrue(abs(bar.top() - barTop) < 0.5, "the bar keeps its place")
        assertEquals(40.0, bar.height(), "the bar keeps its height")
        assertTrue(abs(bottomPadding - (paddingBefore + 56f)) < 0.5, "padding $bottomPadding with the accessory, $paddingBefore without")
        assertEquals("screen", accessoryProbe, "values provided around the declaration")

        accessoryHeight.value = 60.dp
        Snapshot.sendApplyNotifications()
        spin()
        assertEquals(60.0, above.height(), "accessory height after it grew")
        assertTrue(abs(bar.top() - barTop) < 0.5, "the bar keeps its place when the accessory grows")
        assertTrue(abs(bottomPadding - (paddingBefore + 68f)) < 0.5, "padding $bottomPadding after the accessory grew")

        accessory.value = false
        Snapshot.sendApplyNotifications()
        spin()
        assertTrue(above.hidden, "the accessory hides")
        assertTrue(abs(bar.top() - barTop) < 0.5, "the bar keeps its place without the accessory")
        assertTrue(abs(bottomPadding - paddingBefore) < 0.5, "padding $bottomPadding after the accessory left")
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
