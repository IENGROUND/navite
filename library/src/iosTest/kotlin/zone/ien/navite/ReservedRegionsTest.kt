package zone.ien.navite

import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.snapshots.Snapshot
import androidx.navigation3.runtime.NavEntry
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.Foundation.NSDate
import platform.Foundation.NSRunLoop
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.runUntilDate
import platform.UIKit.UIScreen
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [currentNativeFold] and [currentNativeOcclusions] in the screens of [NativeNavigationViewController].
 * Folding the device is checked with the example's XCUITest on the iPhone Duo.
 */
@OptIn(ExperimentalForeignApi::class)
class ReservedRegionsTest {
    private val windows = mutableListOf<UIWindow>()

    @AfterTest
    fun hideWindows() {
        windows.forEach { it.hidden = true }
        windows.clear()
    }

    private fun spin(times: Int = 20) = repeat(times) {
        NSRunLoop.mainRunLoop.runUntilDate(NSDate.dateWithTimeIntervalSinceNow(0.02))
    }

    private fun show(root: UIViewController) {
        UIWindow(frame = UIScreen.mainScreen.bounds).apply {
            rootViewController = root
            makeKeyAndVisible()
            windows += this
        }
        Snapshot.sendApplyNotifications()
        spin()
    }

    private fun UIView.descendants(): List<UIView> =
        subviews.filterIsInstance<UIView>().flatMap { listOf(it) + it.descendants() }

    @Test
    fun eachScreenReadsTheRegionsOfItsComposeViewWhereUIKitReportsThem() {
        var fold: NativeFold? = null
        var occlusions: List<Rect>? = null
        var hostFold: NativeFold? = null
        var screenReads = 0
        val controller = NativeNavigationViewController {
            hostFold = currentNativeFold()
            NativeStack(
                backStack = listOf("home"),
                onBack = {},
                entryProvider = {
                    NavEntry(it) {
                        fold = currentNativeFold()
                        occlusions = currentNativeOcclusions()
                        screenReads++
                    }
                },
            ) {}
        }
        show(controller)
        assertTrue(screenReads > 0)
        assertEquals(reservedRegionsAvailable, isNativeFoldAvailable)
        val probes = controller.view.descendants().filterIsInstance<ReservedRegionsProbe>()
        if (!isNativeFoldAvailable) {
            // Below iOS 27.1 the screens add no view and read nothing.
            assertEquals(emptyList(), probes)
            assertEquals(emptyList(), occlusions)
            assertNull(fold)
        } else {
            val probe = probes.single()
            val composeView = assertNotNull(probe.superview)
            // Behind the Compose content, over all of it, and never in the way of a touch.
            assertEquals(probe, composeView.subviews.first())
            assertFalse(probe.userInteractionEnabled)
            assertEquals(
                composeView.bounds.useContents { size.width to size.height },
                probe.frame.useContents { size.width to size.height },
            )
            assertEquals(probe.regions.value.occlusions.count { it.isActive }, occlusions?.size)
            // An iPhone or iPad has no fold; the inner display of the iPhone Duo has one.
            assertEquals(probe.regions.value.divisions.isEmpty(), fold == null)
        }
        // The host composition is no screen.
        assertNull(hostFold)
    }
}
