package zone.ien.navite.example

interface Platform {
    val name: String
    val supportsToolbarBackgroundSharing: Boolean get() = false
}

expect fun getPlatform(): Platform
