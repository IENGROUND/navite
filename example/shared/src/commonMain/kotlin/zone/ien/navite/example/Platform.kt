package zone.ien.navite.example

interface Platform {
    val name: String
    val supportsToolbarBackgroundSharing: Boolean get() = false

    /** 앱 사이드바에서 항목을 고르면 닫는다: 다른 플랫폼의 모달 서랍. iOS는 좁은 화면의 서랍일 때만 닫는다. */
    val closesSidebarOnSelect: Boolean get() = true
}

expect fun getPlatform(): Platform
