package zone.ien.navite

/**
 * When [NativeTabs]' tab bar minimizes as the user scrolls. iOS 26 and later only: UIKit's
 * `tabBarMinimizeBehavior`. Below iOS 26 it is ignored, and other platforms receive it as
 * [NativeNavigationScope.tabBarMinimizeBehavior] (the library draws nothing there).
 */
public enum class NativeTabBarMinimizeBehavior {
    /** UIKit's default (`.automatic`). */
    Automatic,

    /**
     * The tab bar minimizes while the screen's content scrolls down and expands when it scrolls
     * back up (`.onScrollDown`). Only the scroll connected with [rememberNativeScroll] counts, as
     * for the collapsing large title.
     */
    OnScrollDown,
}

/** Where [NativeTabs]' `bottomAccessory` is laid out, so the app can draw a layout for each. */
public enum class NativeAccessoryPlacement {
    /** Full width above the tab bar (UIKit's `regular` environment). */
    Expanded,

    /**
     * Narrow, in line with the minimized tab bar (UIKit's `inline` environment). iOS also uses it
     * at the bottom of a screen that hides the tab bar.
     */
    Inline,
}

/**
 * Whether [NativeTabs]' `bottomAccessory` is shown natively: iOS 26 and later. Below iOS 26 and on
 * other platforms it is `false`, and the app draws a replacement where it wants one (the library
 * draws none). On other platforms [NativeNavigationScope.bottomAccessory] hands the declaration to
 * the app's UI.
 */
public val isNativeBottomAccessoryAvailable: Boolean get() = nativeBottomAccessoryAvailable

internal expect val nativeBottomAccessoryAvailable: Boolean
