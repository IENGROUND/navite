package zone.ien.navite

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Shows [content] in a native bar at the bottom of the current screen, above the keyboard while it
 * is shown: a chat's message field, for example.
 *
 * On iOS the bar is a UIKit view over the screen's content. UIKit moves it with the keyboard, also
 * while the user drags the keyboard down from the screen's scroll (it dismisses interactively). Its
 * background is Liquid Glass on iOS 26 and later and the system bar material below. [content] is
 * drawn on it in a transparent Compose view: leave out its own background. The screen's content
 * padding ([rememberNativeScroll], [nativeContentPadding]) includes the bar, so the content can
 * scroll above it and shows through its background.
 *
 * [content] runs in its own composition. It keeps the screen's theme and other values provided
 * around this call, the entry's ViewModels, lifecycle and saveable state, and its back handlers.
 * Focus is its own: tapping the screen does not take the focus from a text field in the bar;
 * dragging the keyboard down or [androidx.compose.ui.focus.FocusManager.clearFocus] inside the
 * bar does.
 *
 * Declare it once per screen; the last one declared is shown. Elsewhere ([isNativeBottomBarAvailable]
 * is `false`) nothing is drawn: the app places its own bar.
 */
@Composable
public fun NativeBottomBar(content: @Composable () -> Unit) {
    LocalNativeBottomBarHost.current?.Bar(content)
}

/** Whether [NativeBottomBar] shows a native bar on the current screen (iOS screens). */
public val isNativeBottomBarAvailable: Boolean
    @Composable get() = LocalNativeBottomBarHost.current != null

internal val LocalNativeBottomBarHost = staticCompositionLocalOf<NativeBottomBarHost?> { null }

internal interface NativeBottomBarHost {
    @Composable
    fun Bar(content: @Composable () -> Unit)
}
