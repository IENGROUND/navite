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

/**
 * Whether [NativeTabs] can show its tabs in a sidebar instead of the tab bar. iOS only: UIKit's
 * `UITabBarController` `mode` and, from iOS 27, its sidebar's `preferredPlacement`. Other platforms
 * receive it as [NativeNavigationScope.tabSidebar] (the library draws nothing there), e.g. for a
 * Material 3 `NavigationRail` or `NavigationSuiteScaffold` in a wide window.
 *
 * The sidebar lists the tabs with their titles, images and badges; selecting one selects the tab
 * like the tab bar does. UIKit lays the screens out under the sidebar and adds its width to their
 * safe area, which the content padding of [rememberNativeScroll] and [nativeContentPadding]
 * includes, so a screen needs no change for it.
 */
public enum class NativeTabSidebar {
    /** Only the tab bar (UIKit's `.automatic` mode). */
    None,

    /**
     * UIKit's `.tabSidebar` mode. On iPad UIKit shows the sidebar where the window is wide enough
     * (in landscape) and otherwise the tab bar with a button that opens the sidebar. iPhone keeps
     * the tab bar.
     */
    Adaptable,

    /**
     * [Adaptable], and from iOS 27 UIKit prefers the sidebar over the tab bar wherever the
     * sidebar is available (`sidebar.preferredPlacement = .sidebar`): also on an iPhone wide
     * enough, such as a Pro Max or an iPhone Air in landscape or the inner display of a foldable
     * iPhone, where [Adaptable] keeps the tab bar. Other iPhones, such as an iPhone 17, keep the tab
     * bar even in landscape. On iPad it shows like [Adaptable]. Below iOS 27 it is [Adaptable].
     */
    Preferred,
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
