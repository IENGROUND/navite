package zone.ien.navite

// iOS shows NativeStack and NativeTabs with UIKit controllers.
internal actual val usesNativeNavigation: Boolean = true

// UITabBarController.bottomAccessory arrived in iOS 26.
internal actual val nativeBottomAccessoryAvailable: Boolean get() = isIos26

// UIKit reports reserved regions from iOS 27.1.
internal actual val nativeFoldAvailable: Boolean get() = reservedRegionsAvailable
