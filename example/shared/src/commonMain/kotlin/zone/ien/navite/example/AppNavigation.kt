package zone.ien.navite.example

import androidx.navigation3.runtime.NavKey
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

@Serializable
data object HomeRoute : NavKey

@Serializable
data object SettingsRoute : NavKey

@Serializable
data object MyRoute : NavKey

@Serializable
data object SearchRoute : NavKey

@Serializable
data class DetailRoute(val id: Int, val preview: Boolean = false) : NavKey

/** 시트로 띄우는 메모 작성 화면. */
@Serializable
data object NoteRoute : NavKey

/** 메모 시트 안에서 push하는 받는 사람 선택 화면. */
@Serializable
data object RecipientRoute : NavKey

/** 전체 화면 커버로 띄우는 소개 화면. */
@Serializable
data object WelcomeRoute : NavKey

/** 하단 입력창을 고정한 채팅 화면. */
@Serializable
data object ChatRoute : NavKey

/** 탭 바와 하단 바 API의 값을 바꿔 보는 화면. */
@Serializable
data object TabBarPlaygroundRoute : NavKey

/** 스크롤되는 화면 안에 서명란을 둔 화면. */
@Serializable
data object SignatureRoute : NavKey

internal const val tabBarHiddenDetailId = 4

/** 하단 툴바를 선언하는 상세 화면. */
internal const val toolbarDetailId = 5

/** [route]와 그 위의 엔트리를 모두 뺀다. 모달을 닫을 때 그 안에서 push한 화면도 함께 닫는다. */
internal fun MutableList<NavKey>.removeFrom(route: NavKey) {
    val index = lastIndexOf(route)
    if (index >= 0) repeat(size - index) { removeAt(lastIndex) }
}

// Navigation 3의 KMP 백스택 저장 설정. 네이티브 내비게이션을 쓰지 않는 앱에도 필요하다.
val navigationConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(HomeRoute::class)
            subclass(SettingsRoute::class)
            subclass(MyRoute::class)
            subclass(SearchRoute::class)
            subclass(DetailRoute::class)
            subclass(NoteRoute::class)
            subclass(RecipientRoute::class)
            subclass(WelcomeRoute::class)
            subclass(ChatRoute::class)
            subclass(TabBarPlaygroundRoute::class)
            subclass(SignatureRoute::class)
        }
    }
}
