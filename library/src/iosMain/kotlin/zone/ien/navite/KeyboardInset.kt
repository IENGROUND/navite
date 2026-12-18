package zone.ien.navite

import androidx.compose.runtime.mutableStateOf
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectGetMaxX
import platform.CoreGraphics.CGRectGetMaxY
import platform.CoreGraphics.CGRectGetMinX
import platform.CoreGraphics.CGRectGetMinY
import platform.CoreGraphics.CGRectIsEmpty
import platform.Foundation.NSNotification
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSValue
import platform.UIKit.CGRectValue
import platform.UIKit.UIScreen
import platform.UIKit.UIKeyboardFrameEndUserInfoKey
import platform.UIKit.UIKeyboardWillChangeFrameNotification
import platform.UIKit.UIKeyboardWillHideNotification
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.WeakReference

/**
 * Adds the part of the screen covered by the software keyboard to the scroll view's bottom
 * content inset, so the content can still be scrolled into view (what `UITableViewController`
 * does natively; a plain scroll view does not). The inset takes the keyboard's final frame at once,
 * which is what the scroll range needs. A [NativeBottomBar] sits on the keyboard: its height is
 * part of the inset too.
 *
 * The Compose content padding does not take this inset: it follows the keyboard as it moves
 * (Compose's `ime` inset) while [follows], so a bar at the bottom of the content rides on the
 * keyboard (docs/architecture.md 6.5).
 *
 * Only active between [start] and [stop] (while the screen is visible). A sheet leaves the screen
 * below it visible without making it disappear: the keyboard of the sheet is ignored while
 * [isCovered].
 */
@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
internal class KeyboardInset(
    private val proxy: ScrollProxy,
    private val isCovered: () -> Boolean = { false },
    private val bottomBarHeight: () -> Double = { 0.0 },
    private val onFollowsChange: (Boolean) -> Unit = {},
) {
    private val observers = mutableListOf<Any>()

    /** The keyboard's part of the bottom content inset: what it covers below the safe area. */
    private var keyboardInset = 0.0

    /**
     * Whether the screen's content makes room for the keyboard: between [start] and [stop], unless
     * the last keyboard change came while a modal covered the screen (the keyboard is the modal's).
     */
    var follows: Boolean
        get() = followsState.value
        private set(value) {
            if (followsState.value == value) return
            followsState.value = value
            onFollowsChange(value)
        }
    private val followsState = mutableStateOf(false)
    private val isUndocked = mutableStateOf(false)

    /** Compose's IME inset tracks the keyboard's top even when it floats above the screen bottom. */
    val usesAnimatedOverlap: Boolean get() = follows && !isUndocked.value

    fun start() {
        if (observers.isNotEmpty()) return
        follows = !isCovered()
        val center = NSNotificationCenter.defaultCenter
        val self = WeakReference(this)
        observers += center.addObserverForName(UIKeyboardWillChangeFrameNotification, null, NSOperationQueue.mainQueue) {
            self.get()?.onKeyboardFrame(it)
        }
        observers += center.addObserverForName(UIKeyboardWillHideNotification, null, NSOperationQueue.mainQueue) {
            self.get()?.setOverlap(0.0)
        }
    }

    fun stop() {
        observers.forEach { NSNotificationCenter.defaultCenter.removeObserver(it) }
        observers.clear()
        follows = false
        isUndocked.value = false
        setOverlap(0.0)
    }

    private fun onKeyboardFrame(notification: NSNotification?) {
        follows = !isCovered()
        if (!follows) return
        val view = proxy.scrollView
        val screen = view.window?.screen ?: return
        val keyboardScreen = notification?.`object` as? UIScreen
        if (keyboardScreen != null && keyboardScreen != screen) return
        val value = notification?.userInfo?.get(UIKeyboardFrameEndUserInfoKey) as? NSValue ?: return
        val keyboard = value.CGRectValue()
        val screenBottom = CGRectGetMaxY(screen.bounds)
        val keyboardTop = CGRectGetMinY(keyboard)
        // Keep the last docking state while hiding so Compose can finish a docked keyboard's
        // animation without briefly applying the last floating keyboard's IME inset.
        if (CGRectIsEmpty(keyboard) || keyboardTop >= screenBottom) {
            setOverlap(0.0)
            return
        }
        val visible = view.coordinateSpace.convertRect(view.bounds, toCoordinateSpace = screen.coordinateSpace)
        // A bottom inset only makes sense when the keyboard reaches the bottom of the screen
        // and covers the viewport's width. The bar's layout guide also ignores floating keyboards.
        isUndocked.value = CGRectGetMaxY(keyboard) < screenBottom ||
            CGRectGetMinX(keyboard) > CGRectGetMinX(visible) ||
            CGRectGetMaxX(keyboard) < CGRectGetMaxX(visible)
        val overlap = if (isUndocked.value) 0.0 else
            (CGRectGetMaxY(visible) - keyboardTop).coerceIn(0.0, visible.useContents { size.height })
        setOverlap(overlap)
    }

    private fun setOverlap(overlap: Double) {
        // The safe area (home indicator, tab bar) is already part of the adjusted inset.
        val safeBottom = proxy.scrollView.safeAreaInsets.useContents { bottom }
        keyboardInset = maxOf(0.0, overlap - safeBottom)
        applyInset()
    }

    /** Sets the bottom content inset: the keyboard's part and the [NativeBottomBar] above it. */
    fun applyInset() {
        proxy.setBottomContentInset(keyboardInset + bottomBarHeight())
    }
}
