package zone.ien.navite

// The web targets draw the app's otherPlatforms UI.
internal actual val usesNativeNavigation: Boolean = false

// The app draws its own accessory from NativeNavigationScope.bottomAccessory.
internal actual val nativeBottomAccessoryAvailable: Boolean = false

// The library reads no fold here (Android apps read it with material3-adaptive).
internal actual val nativeFoldAvailable: Boolean = false
