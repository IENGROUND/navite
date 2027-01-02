package zone.ien.navite

import androidx.compose.ui.unit.Dp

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

    /**
     * The other way around: the tab bar minimizes while the content scrolls up and expands when it
     * scrolls back down (`.onScrollUp`). For content that starts at its bottom, such as a chat's
     * messages in a `reverseLayout` list.
     */
    OnScrollUp,
}

/**
 * Which end of the tab bar [NativeTabs]' `prominentTab` is shown at, apart from the other tabs.
 * iOS 27 and later only, on iPhone. Elsewhere on iOS it is ignored, and other platforms receive it
 * as [NativeNavigationScope.prominentTabPlacement] (the library draws nothing there).
 */
public enum class NativeProminentTabPlacement {
    /** UIKit's place: after the other tabs (the right end in a left-to-right app). */
    Trailing,

    /**
     * Before the other tabs (the left end in a left-to-right app). UIKit has no API for this: the
     * library reverses the tab bar's layout direction and hands UIKit the tabs in reverse, so they
     * still read in the app's order. Only the tab bar is reversed, not the screens or its text.
     *
     * Ignored on iPad and while `tabSidebar` is not [NativeTabSidebar.None]: a sidebar and iPad's
     * top tab bar do not follow the tab bar's direction and would list the tabs in reverse. Also
     * ignored with a [NativeSearchTab], whose place in the tab bar UIKit decides, and while the
     * tab bar is vertical (iPhone Duo).
     *
     * UIKit's own list of the tabs is in reverse as well, which assistive technologies may follow.
     */
    Leading,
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

/** How high [NativeTabs]' `bottomAccessory` is (iOS 26 and later). */
public sealed interface NativeAccessoryHeight {
    /** The system's height (48 points), which the content fills. */
    public data object System : NativeAccessoryHeight

    /**
     * The content's own height, and at least the system's: the accessory grows and shrinks with its
     * content. The content is measured without a maximum height, so it must not fill the height or
     * scroll vertically without a height of its own.
     *
     * It is measured in [NativeAccessoryPlacement.Inline] too, where only its top is visible. Draw the
     * higher layout there as well while the app wants it: that is what expands a minimized tab bar.
     */
    public data object Content : NativeAccessoryHeight

    /** [height], which the content fills; at least the system's. */
    public data class Fixed(public val height: Dp) : NativeAccessoryHeight
}

/**
 * Whether [NativeTabs]' `bottomAccessory` is shown natively: iOS 26 and later. Below iOS 26 and on
 * other platforms it is `false`, and the app draws a replacement where it wants one (the library
 * draws none). On other platforms [NativeNavigationScope.bottomAccessory] hands the declaration to
 * the app's UI.
 */
public val isNativeBottomAccessoryAvailable: Boolean get() = nativeBottomAccessoryAvailable

internal expect val nativeBottomAccessoryAvailable: Boolean
