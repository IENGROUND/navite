package zone.ien.navite

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIBarButtonItem
import platform.UIKit.UIButtonConfiguration
import platform.UIKit.UIImage
import platform.UIKit.UINavigationItem
import platform.UIKit.UISearchTab
import platform.UIKit.UITab
import platform.UIKit.UITabBarController
import platform.UIKit.UIViewController
import platform.UIKit.tabBarItem

/*
 * UIKit API introduced after iOS 18.2 (the minimum supported version) is called only from this
 * file (docs/architecture.md 6.4).
 *
 * Kotlin/Native has no compile-time check like Swift's `#available`. The bindings come from the
 * iOS 26.4 SDK, so these APIs compile, but calling their selectors on an older iOS crashes with
 * `unrecognized selector`. The OS version checks and the calls live here; other files call the
 * functions below and never compare OS versions themselves.
 */

/** iOS 26 or later. */
internal val isIos26: Boolean by lazy { isIosAtLeast(26) }

@OptIn(ExperimentalForeignApi::class)
private fun isIosAtLeast(major: Long, minor: Long = 0): Boolean =
    NSProcessInfo.processInfo.operatingSystemVersion.useContents {
        majorVersion > major || (majorVersion == major && minorVersion >= minor)
    }

/** iOS 26.1 or later. */
internal val isIos26_1: Boolean by lazy { isIosAtLeast(26, 1) }

internal val isIos27: Boolean by lazy { isIosAtLeast(27) }

/**
 * iOS 27 and later (ignored below): the tab bar emphasizes [tab]; `null` leaves it to UIKit, which
 * emphasizes a `UISearchTab` whose `automaticallyActivatesSearch` is on.
 */
internal fun UITabBarController.setProminentTabIfAvailable(tab: UITab?, animated: Boolean) {
    if (!isIos27) return
    val identifier = tab?.identifier
    if (prominentTabIdentifier != identifier) setProminentTabIdentifier(identifier, animated = animated)
}

/**
 * The tab's selected-state image. `UITab.selectedImage` arrived in iOS 26.1. Below, UIKit keeps
 * the tab's bar item in sync with its view controller's `tabBarItem`, which takes the image
 * (observed on iOS 18.5 and 27.3, also after the tab's title, image or badge changes).
 */
internal fun UITab.setSelectedImage(image: UIImage?, viewController: UIViewController) {
    if (isIos26_1) selectedImage = image else viewController.tabBarItem.selectedImage = image
}

/** Activates the search field when the search tab is selected (iOS 26+). */
internal fun UISearchTab.setAutomaticallyActivatesSearchIfAvailable(activates: Boolean) {
    if (isIos26 && automaticallyActivatesSearch != activates) automaticallyActivatesSearch = activates
}

/** [UITab.setSelectedImage] with [source]'s selected image (`UITab.selectedImage` arrived in iOS 26.1). */
internal fun UITab.copySelectedImage(source: UITab, viewController: UIViewController) {
    val image = if (isIos26_1) source.selectedImage else source.viewController?.tabBarItem?.selectedImage
    setSelectedImage(image, viewController)
}

/** [UISearchTab.setAutomaticallyActivatesSearchIfAvailable] with [source]'s value. */
internal fun UISearchTab.copySearchActivation(source: UISearchTab) {
    if (isIos26) setAutomaticallyActivatesSearchIfAvailable(source.automaticallyActivatesSearch)
}

/** Whether the tab bar shows a tab apart from the others, as a round button (iOS 26 and later). */
internal val UITabBarController.showsTabApart: Boolean
    get() = when {
        !isIos26 -> false
        isIos27 && prominentTabIdentifier != null -> true
        else -> tabs.any { (it as? UISearchTab)?.automaticallyActivatesSearch == true }
    }

/** Emphasizes the same tab as [source] (iOS 27 and later). */
internal fun UITabBarController.copyProminentTab(source: UITabBarController) {
    if (isIos27) prominentTabIdentifier = source.prominentTabIdentifier
}

/** The prominent glass button style (iOS 26+), or `null` below iOS 26. */
internal fun prominentGlassButtonConfigurationIfAvailable(): UIButtonConfiguration? =
    if (isIos26) UIButtonConfiguration.prominentGlassButtonConfiguration() else null

/** The navigation bar subtitle on iOS 26+; below, the prompt line above the bar. */
internal fun UINavigationItem.setSubtitleOrPrompt(text: String?) {
    if (isIos26) subtitle = text else prompt = text
}

/** Takes the item out of the shared glass background of its bar group (iOS 26+). */
internal fun UIBarButtonItem.hideSharedBackgroundIfAvailable() {
    if (isIos26) hidesSharedBackground = true
}
