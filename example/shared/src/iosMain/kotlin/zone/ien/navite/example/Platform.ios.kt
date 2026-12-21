package zone.ien.navite.example

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIDevice

@OptIn(ExperimentalForeignApi::class)
class IOSPlatform: Platform {
    override val name: String = UIDevice.currentDevice.systemName() + " " + UIDevice.currentDevice.systemVersion
    override val supportsToolbarBackgroundSharing: Boolean =
        NSProcessInfo.processInfo.operatingSystemVersion.useContents { majorVersion >= 26 }
    override val closesSidebarOnSelect: Boolean = false
}

actual fun getPlatform(): Platform = IOSPlatform()
