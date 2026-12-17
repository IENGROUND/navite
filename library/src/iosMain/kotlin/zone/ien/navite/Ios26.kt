package zone.ien.navite

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.COpaque
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.interpretCPointer
import kotlinx.cinterop.interpretObjCPointer
import kotlinx.cinterop.invoke
import kotlinx.cinterop.objcPtr
import kotlinx.cinterop.rawValue
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.useContents
import platform.Foundation.NSClassFromString
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIBarButtonItem
import platform.UIKit.UIButtonConfiguration
import platform.UIKit.UIImage
import platform.UIKit.UINavigationController
import platform.UIKit.UINavigationItem
import platform.UIKit.UISearchTab
import platform.UIKit.UITab
import platform.UIKit.UITabAccessory
import platform.UIKit.UITabAccessoryEnvironment
import platform.UIKit.UITabBarController
import platform.UIKit.UITabBarMinimizeBehaviorAutomatic
import platform.UIKit.UITabBarMinimizeBehaviorOnScrollDown
import platform.UIKit.UITraitCollection
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.UIKit.tabBarItem
import platform.objc.sel_registerName
import platform.posix.RTLD_DEFAULT
import platform.posix.dlsym

/*
 * UIKit API introduced after iOS 18.2 (the minimum supported version) is called only from this
 * file (docs/architecture.md 6.4).
 *
 * Kotlin/Native has no compile-time check like Swift's `#available`. The bindings come from the
 * iOS 26.4 SDK, so these APIs compile, but calling their selectors on an older iOS crashes with
 * `unrecognized selector`. The OS version checks and the calls live here; other files call the
 * functions below and never compare OS versions themselves.
 *
 * Classes introduced after iOS 18.2 are never referenced as classes from Kotlin: no constructor
 * call, `is`/`as` check, companion or class literal. Kotlin/Native links the class symbol of such
 * a reference strongly, so dyld stops the app at launch on an older iOS, even when the code never
 * runs (`Symbol not found: _OBJC_CLASS_$_UITabAccessory`, observed on iOS 18.5). Their methods and
 * properties are selector calls, which only need the version check. [tabAccessoryIfAvailable]
 * creates such an object through the Objective-C runtime instead.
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
 *
 * A tab bar on screen takes the change while it is hidden for the call, without animation. On
 * the iPhone Duo's cover display (27.3), where the tab bar shares an edge rail with the
 * navigation bar's buttons, UIKit threw "View has already been loaned out" when a shown tab bar
 * emphasized a tab again after an earlier change. A plain UIKit tab bar controller did the same,
 * also without animation; hidden, the change went through.
 */
internal fun UITabBarController.setProminentTabIfAvailable(tab: UITab?) {
    if (!isIos27) return
    val identifier = tab?.identifier
    if (prominentTabIdentifier == identifier) return
    val shown = !tabBarHidden && viewIfLoaded?.window != null
    if (shown) setTabBarHidden(true, animated = false)
    setProminentTabIdentifier(identifier, animated = false)
    if (shown) setTabBarHidden(false, animated = false)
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

/** iOS 26 and later (ignored below): when the tab bar minimizes as the content scrolls. */
internal fun UITabBarController.setMinimizeBehaviorIfAvailable(behavior: NativeTabBarMinimizeBehavior) {
    if (!isIos26) return
    val value = when (behavior) {
        NativeTabBarMinimizeBehavior.Automatic -> UITabBarMinimizeBehaviorAutomatic
        NativeTabBarMinimizeBehavior.OnScrollDown -> UITabBarMinimizeBehaviorOnScrollDown
    }
    if (tabBarMinimizeBehavior != value) tabBarMinimizeBehavior = value
}

/**
 * A `UITabAccessory` showing [contentView] (iOS 26+), or `null` below. Created through the
 * Objective-C runtime: `UITabAccessory(contentView)` in Kotlin would link the class strongly and
 * stop the app at launch on iOS 18 (see the top of this file).
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal fun tabAccessoryIfAvailable(contentView: UIView): UITabAccessory? {
    if (!isIos26) return null
    val accessoryClass = NSClassFromString("UITabAccessory") ?: return null
    val send = dlsym(RTLD_DEFAULT, "objc_msgSend")
        ?.reinterpret<CFunction<(COpaquePointer?, COpaquePointer?, COpaquePointer?) -> COpaquePointer?>>()
        ?: return null
    val allocated = send(interpretCPointer<COpaque>(accessoryClass.objcPtr()), sel_registerName("alloc"), null)
    val accessory = send(allocated, sel_registerName("initWithContentView:"), interpretCPointer(contentView.objcPtr()))
        ?: return null
    val reference = interpretObjCPointer<Any>(accessory.rawValue)
    // Balances alloc: the Kotlin reference above retains the object for as long as it lives.
    val _ = send(accessory, sel_registerName("release"), null)
    return uncheckedCast(reference)
}

/** A cast the compiler does not check, so it does not reference the class (see the top of this file). */
@Suppress("UNCHECKED_CAST")
private fun <T> uncheckedCast(value: Any): T = value as T

/** iOS 26 and later (ignored below): the view UIKit lays out above the tab bar, or none. */
internal fun UITabBarController.setBottomAccessoryIfAvailable(accessory: UITabAccessory?, animated: Boolean) {
    if (isIos26 && bottomAccessory != accessory) setBottomAccessory(accessory, animated = animated)
}

/** Whether the tab bar shows a bottom accessory (always `false` below iOS 26). */
internal val UITabBarController.hasBottomAccessory: Boolean
    get() = isIos26 && bottomAccessory != null

/**
 * Whether the navigation controller shows its toolbar as the floating toolbar of iOS 26 and later
 * (always `false` below). UIKit draws that toolbar outside `UINavigationController.toolbar`, which
 * stays out of the window, so the toolbar's frame says nothing about the space it takes. The safe
 * area of the screens includes it (27.3: 82pt with the tab bar hidden, the home indicator's 34pt
 * and 48pt).
 */
internal val UINavigationController.showsFloatingToolbar: Boolean
    get() = isIos26 && !toolbarHidden

/**
 * The placement a bottom accessory's content view gets from its traits: [NativeAccessoryPlacement.Inline]
 * while UIKit shows it in line with the minimized tab bar (or at the bottom of a screen that hides the
 * tab bar), [NativeAccessoryPlacement.Expanded] above the tab bar. `null` while the traits place it
 * in no tab bar (`none`, also while UIKit takes it off with an animation: 27.3, about 0.3s in the
 * window) or tell nothing (`unspecified`, and below iOS 26): the view keeps its last layout then.
 */
internal val UITraitCollection.accessoryPlacement: NativeAccessoryPlacement?
    get() = if (!isIos26) {
        null
    } else {
        when (tabAccessoryEnvironment) {
            UITabAccessoryEnvironment.UITabAccessoryEnvironmentInline -> NativeAccessoryPlacement.Inline
            UITabAccessoryEnvironment.UITabAccessoryEnvironmentRegular -> NativeAccessoryPlacement.Expanded
            else -> null
        }
    }
