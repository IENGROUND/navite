<p align="center">
  <img src="images/navite.png" width="128" height="128" alt="Navite 아이콘">
</p>

# Navite

**Navigate natively.**

Compose Multiplatform용 네이티브 내비게이션 라이브러리입니다.

[English](README.md) | **한국어**

Navite(나바이트)는 Navigation과 Native의 합성어입니다. Native의 철자 순서를 바꿔 Navigation의 첫 부분인 `Nav`로 시작하도록 만들었습니다.

Kotlin에서 하나의 **Navigation 3** 구조를 유지하면서 각 플랫폼의 내비게이션 UI를 사용합니다. iOS에서는 Kotlin/Native를 통해 Kotlin 백스택을 실제 UIKit `UITabBarController`와 `UINavigationController`에 직접 연결합니다. Android·Desktop·Web에서는 `otherPlatforms` 블록에서 앱의 `NavDisplay`와 내비게이션 UI를 실행합니다.

라우트, 백스택, 엔트리 제공자, 화면, ViewModel, 루트 `App()`은 공통 코드에 둡니다.

<a id="toc"></a>

## 목차

- [주요 기능](#features)
- [설치](#installation)
  - [Navite로 이전하기](#navite-migration)
- [빠른 시작](#quick-start)
- [기존 Navigation 3 앱에서 옮기기](#migration)
  - [기본 Material 3 앱에 적용하기](#material3-integration)
- [API](#api)
  - [탭 바 최소화와 액세서리](#tab-bar-accessory)
  - [사이드바와 접힌 곳](#sidebar-fold)
  - [내비게이션과 탭 강조색](#navigation-tint)
  - [모달: 시트와 전체 화면 커버](#modals)
  - [키보드 위에 붙는 입력창(채팅)](#bottom-input)
  - [메뉴 아이템과 바 버튼](#bars)
  - [메뉴 항목 속성](#menu-items)
- [호환성과 한계](#compatibility)
- [예제 앱](#examples)
- [빌드와 테스트](#testing)
- [프로젝트 구조](#structure)
- [기여와 참고 자료](#contributing)
- [라이선스](#license)

<a id="전체-구조"></a>
<a id="앱이-하지-않아도-되는-것"></a>
<a id="features"></a>

## 주요 기능

- 네이티브 push/pop 전환, 뒤로 버튼, 취소 가능한 가장자리 스와이프, 뒤로 버튼 길게 누르기 메뉴, 선택한 탭 다시 누르기
- 탭별 독립 백스택과 화면 상태 유지, 선택된 탭 위에 여는 공유 화면
- 내비게이션 바 제목, 접히는 큰 제목, 이미지 바 버튼, 배지·주요 액션, 활성 상태와 배지를 갖는 메뉴 항목, 하단 툴바, `UISearchController` 검색, 탭 바 검색 탭(`UISearchTab`)
- iOS 26 이상의 탭 바 최소화와 탭 바 위 액세서리(미니 플레이어 등, Compose로 선언)
- iPad와 폴더블 iPhone의 탭 사이드바, 넓은 화면에서 내비게이션 옆에 붙는 앱 사이드바, iOS 27.1 이상에서 화면이 접힌 곳 정보
- Compose 이미지 기반 탭 아이콘, 내비게이션 강조색과 선택 탭 색 지정
- UIKit 스크롤 물리, 바운스, 상태 바 탭으로 맨 위 이동, 키보드 여백
- Navigation 3 decorator를 통한 저장 가능 상태와 엔트리별 ViewModel 관리, 선택적인 iOS scene 상태 복원
- 엔트리 메타데이터로 선언하는 시트(medium·large)와 전체 화면 커버, 모달 안 push와 모달 위 모달
- 로그인·메인 흐름처럼 `NativeStack`과 `NativeTabs` 사이 루트 전환
- iOS 26 SDK 이상으로 빌드하면 iOS 26 이상에서 시스템 Liquid Glass 적용. 앱이 `UIDesignRequiresCompatibility`로 끄면 예외이며, 이전 지원 버전은 해당 시스템 디자인 사용

백스택의 주인은 Kotlin입니다. 네이티브 pop은 제거된 엔트리마다 앱의 뒤로가기 콜백을 한 번 호출하고, 취소된 제스처는 Kotlin 스택을 바꾸지 않습니다. 전환 중 새 Kotlin 백스택이 전달되면 이를 우선하며, 이전 네이티브 pop을 새 스택에 다시 반영하지 않습니다.

<a id="설치"></a>
<a id="installation"></a>

## 설치

기존 Compose Multiplatform 앱의 공유 모듈 `commonMain`에 의존성을 추가합니다. iOS 배포 대상은 18.2 이상으로 설정합니다. 첫 배포 이후에는 `<version>`에 공개된 Navite 버전을 지정합니다. 소스는 아래 방법으로 로컬 빌드할 수 있습니다.

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
```

```kotlin
// shared/build.gradle.kts
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("zone.ien.navite:navite:<version>")
            implementation("org.jetbrains.androidx.navigation3:navigation3-ui:1.2.0")
        }
    }
}
```

라이브러리는 `androidx.navigation3:navigation3-runtime:1.2.2`를 전이 의존성으로 제공합니다. 예제의 `navigation3-ui`는 iOS 외 플랫폼에서 `NavDisplay`를 그릴 때 사용합니다. 아래 예제를 실행하려면 앱의 Kotlin 버전과 같은 serialization 플러그인을 적용하고 Compose Material 3를 추가합니다. 엔트리별 ViewModel을 쓴다면 `org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-navigation3:2.11.0`도 추가합니다. [프로젝트 버전 카탈로그](gradle/libs.versions.toml)

수정 중인 소스로 검증하려면 저장소 루트에서 `./gradlew :library:publishToMavenLocal`을 실행하고, 앱의 저장소 목록에서 `mavenCentral()` 앞에 `mavenLocal()`을 둡니다. 로컬 빌드의 `<version>`에는 버전 카탈로그의 `lib-version-name` 값을 사용합니다. 같은 빌드에 라이브러리 모듈이 있다면 프로젝트 의존성으로 연결할 수 있습니다. [예제의 의존성 설정](example/shared/build.gradle.kts)


<a id="navite-migration"></a>

### Navite로 이전하기

`compose-swift-navigation3`의 새 이름은 Navite입니다. Gradle 의존성 또는 버전 카탈로그에서 `zone.ien.navigation:navigation`을 `zone.ien.navite:navite`로 바꾸고, Kotlin의 `zone.ien.navigation` import를 `zone.ien.navite`로 갱신합니다. 공개 클래스와 함수 이름은 그대로 사용할 수 있습니다. 라이브러리에 의존하는 모듈을 모두 다시 빌드합니다.

`1.0.0-alpha04`를 포함한 이전 릴리스는 기존 좌표에서 받을 수 있습니다. Maven Central에서 전환할 때는 새 좌표로 배포된 버전을 사용합니다. 로컬 소스 빌드는 현재 체크아웃의 버전을 사용합니다. [이전 Maven Central 릴리스](https://repo.maven.apache.org/maven2/zone/ien/navigation/navigation/maven-metadata.xml)

### 자동 배포

[배포 워크플로](.github/workflows/publish.yml)는 GitHub Release 또는 프리릴리스를 공개할 때 실행됩니다. `gradle/libs.versions.toml`의 `lib-version-name`과 태그가 일치해야 합니다. 같은 릴리스 커밋의 CI 전체가 통과하면 모든 라이브러리 타깃을 서명하고 Maven Central에 업로드한 뒤 자동 공개합니다.

저장소의 Actions Secrets에 compose-hig와 같은 `SONATYPE_USERNAME`, `SONATYPE_PASSWORD`(Central Portal 토큰), `GPG_KEY`(ASCII 형식의 비밀키), `GPG_PASSWORD`(키 암호)를 등록해야 합니다. Central Portal 계정에는 `zone.ien.navite` 배포 권한이 있어야 하며, 서명 공개키도 키 서버에 등록되어 있어야 합니다. 워크플로는 Secret 값을 출력하지 않습니다.

<a id="3단계-navdisplay를-nativestack으로-감쌉니다"></a>
<a id="4단계-ios-진입점을-한-줄로-바꿉니다"></a>
<a id="quick-start"></a>

## 빠른 시작

탭이 없는 앱은 `NativeStack`을 사용합니다. 공유 모듈의 `commonMain`에 다음 `App.kt`를 둡니다. `SavedStateConfiguration`에 `NavKey` 하위 타입을 등록해 플랫폼 공통으로 백스택을 저장합니다. 앱 테마는 `NativeNavigationFrame.frame`에서 각 화면에 적용합니다.

```kotlin
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass
import zone.ien.navite.NativeNavigationFrame
import zone.ien.navite.NativeStack
import zone.ien.navite.nativeContentPadding
import zone.ien.navite.nativeScreen

@Serializable data object Home : NavKey
@Serializable data class Detail(val id: Int) : NavKey

private val navigationConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(Home::class)
            subclass(Detail::class)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    NativeNavigationFrame(frame = { content -> MaterialTheme { content() } }) {
        val backStack = rememberNavBackStack(navigationConfiguration, Home)
        val provider = remember(backStack) {
            entryProvider<NavKey> {
                entry<Home>(metadata = nativeScreen(title = "Home")) {
                    Button(
                        onClick = { backStack.add(Detail(1)) },
                        modifier = Modifier.padding(nativeContentPadding()),
                    ) { Text(text = "Open detail") }
                }
                entry<Detail>(metadata = { key -> nativeScreen(title = "Detail ${key.id}") }) { key ->
                    Text(text = "Detail ${key.id}", modifier = Modifier.padding(nativeContentPadding()))
                }
            }
        }
        NativeStack(backStack = backStack, entryProvider = provider) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text(text = title.orEmpty()) },
                        navigationIcon = {
                            if (canGoBack) TextButton(onClick = onBack) { Text(text = "Back") }
                        },
                    )
                },
            ) { padding ->
                NavDisplay(entries = entries, modifier = Modifier.padding(padding), onBack = onBack)
            }
        }
    }
}
```

Android는 `setContent { App() }`, Desktop은 윈도우 안에서 `App()`을 호출합니다. iOS는 공유 모듈의 `iosMain/MainViewController.kt`에서 기존 `ComposeUIViewController { App() }`를 다음과 같이 바꿉니다.

```kotlin
import platform.UIKit.UIViewController
import zone.ien.navite.NativeNavigationViewController

fun MainViewController(): UIViewController = NativeNavigationViewController { App() }
```

SwiftUI 앱은 기존 `UIViewControllerRepresentable`에서 이 컨트롤러를 반환합니다. `Shared`는 예제의 Kotlin 프레임워크 이름입니다. 앱의 프레임워크 `baseName`이 다르면 import를 바꿉니다.

```swift
import SwiftUI
import UIKit
import Shared

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }
    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
```

SwiftUI의 `WindowGroup`에는 `ComposeView().ignoresSafeArea()`를 배치해 UIKit이 화면 여백을 처리하도록 합니다. UIKit 앱은 반환값을 `window.rootViewController`에 지정합니다. **Open detail**을 누른 뒤 뒤로가기를 확인합니다. iOS는 시스템 내비게이션 컨트롤러, Android·Desktop은 위 Material 바를 사용합니다. 저장소의 전체 예제를 보려면 루트에서 `example/run-sample.sh ios` 또는 `example/run-sample.sh android`를 실행합니다.

<a id="도입-체크리스트"></a>
<a id="반드시-할-일"></a>
<a id="앱-구조에-따라-할-일"></a>
<a id="마지막-확인"></a>
<a id="기존-navigation-3-앱에서-옮기기"></a>
<a id="한눈에-보기"></a>
<a id="2단계-화면에서-탑바를-빼고-선언으로-바꿉니다"></a>
<a id="옮긴-뒤-확인할-것"></a>
<a id="migration"></a>

## 기존 Navigation 3 앱에서 옮기기

라우트, 내비게이터, 백스택, 엔트리 제공자, ViewModel, 화면 뒤로가기 핸들러는 유지합니다. 다음 부분을 옮깁니다.

| 기존 코드 | 변경 |
| --- | --- |
| `NavDisplay(backStack, entryProvider, entryDecorators, ...)` | `NativeStack` 또는 `NativeTabs`로 감싸고, receiver가 주는 decorated `entries`와 `onBack`을 `NavDisplay`에 전달 |
| Material `Scaffold`, 상단·하단 바 | `otherPlatforms`에 유지하고 `NativeNavigationScope`의 제목, 바 아이템, 검색, 탭으로 그림 |
| 화면 제목 | 고정 제목은 `nativeScreen`, 동적 제목은 `NativeBarItems`로 선언 |
| 화면별 `TopAppBar`와 뒤로 버튼 | 앱 공통 바로 옮기거나 기존 바를 `if (!LocalNativeScreen.current)`로 감싸 숨김 |
| 테마, DI, 루트 Scaffold, 스낵바 호스트 | DI locals는 `NativeNavigationFrame.providers`, 테마와 화면 UI 래퍼는 `frame`으로 전달 |
| 화면의 `innerPadding` | 스크롤 화면은 `rememberNativeScroll(state)`, 그 외는 `nativeContentPadding()` 사용 |
| 탭 위의 바깥 스택 | 탭 자체를 나타내던 엔트리를 제외한 상세 엔트리를 `NativeTabs(sharedBackStack = ...)`로 전달 |
| iOS `ComposeUIViewController { App() }` | `NativeNavigationViewController { App() }`로 바꾸고 `.ignoresSafeArea()`로 붙임 |

바를 옮긴 뒤 Android 동작을 확인합니다. iOS 18.x(18.2 이상)와 iOS 26 이상에서 push, 네이티브 뒤로가기, 가장자리 스와이프와 취소, 큰 제목 스크롤, 탭 상태 유지, 공유 화면, 선택적인 상태 복원을 확인합니다.

<a id="material3-integration"></a>

### 기본 Material 3 앱에 적용하기

[App.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/App.kt)의 Home·Settings 탭 예제를 기준으로 설명합니다. 먼저 [설치](#installation)를 적용합니다. 기존 Material 3 앱에서 Navigation 3를 아직 사용하지 않는다면, [빠른 시작](#quick-start)처럼 `NavKey` 라우트와 `rememberNavBackStack`, `entryProvider`를 구성합니다. 이 라이브러리는 Material 3 화면을 자동으로 분석하지 않으므로 내비게이션 구조와 제목을 명시해야 합니다.

#### 1. 기존 Material 구성을 확인합니다

다음은 기존 `App()`의 UI 부분입니다. `stacks`는 탭별 백스택, `selectedTab`은 선택 상태, `provider`는 기존 엔트리 제공자입니다.

```kotlin
MaterialTheme {
    Scaffold(
        topBar = { TopAppBar(title = { Text(text = "Home") }) },
        bottomBar = {
            NavigationBar {
                listOf("Home", "Settings").forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Text(text = label) },
                    )
                }
            }
        },
    ) { padding ->
        NavDisplay(
            backStack = stacks[selectedTab],
            entryProvider = provider,
            onBack = { stacks[selectedTab].removeLastOrNull() },
            modifier = Modifier.padding(padding),
        )
    }
}
```

라우트, 탭별 백스택과 `backStack.add(...)`로 이동하는 코드는 그대로 사용합니다. 예제의 라우트·직렬화 설정은 [AppNavigation.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/AppNavigation.kt)에 있습니다.

#### 2. 기존 Scaffold를 NativeTabs 블록으로 옮깁니다

예제의 `App()`은 탭별 백스택과 라우트별 네이티브 메타데이터를 선언합니다. 아래 코드를 실행하려면 예제의 화면 구현과 라우트를 함께 사용합니다. [App.kt 및 import](example/shared/src/commonMain/kotlin/zone/ien/navite/example/App.kt) · [Screens.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/Screens.kt)

```kotlin
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    val home = rememberNavBackStack(navigationConfiguration, HomeRoute)
    val settings = rememberNavBackStack(navigationConfiguration, SettingsRoute)
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var pendingUpdates by rememberSaveable { mutableIntStateOf(0) }
    val stacks = listOf(home, settings)
    val openDetail: (Int) -> Unit = { id -> stacks[selectedTab].add(DetailRoute(id)) }

    NativeNavigationFrame(frame = { content ->
        val colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
        MaterialTheme(colorScheme = colorScheme) {
            Surface { NativeScrollContent { content() } }
        }
    }) {
        NativeTabs(
            tabs = listOf(
                NativeTab("Home", "house", home),
                NativeTab("Settings", "gearshape", settings, image = null, badgeCount = pendingUpdates),
            ),
            selectedTab = selectedTab,
            onTabSelected = { selectedTab = it },
            entryProvider = entryProvider {
                entry<HomeRoute>(metadata = nativeScreen(title = "Home", largeTitle = true)) {
                    HomeScreen(onOpenDetail = openDetail, onRefreshCompleted = { pendingUpdates++ })
                }
                entry<SettingsRoute>(metadata = nativeScreen(title = "Settings", largeTitle = true)) {
                    SettingsScreen(
                        pendingUpdates = pendingUpdates,
                        onClearUpdates = { pendingUpdates = 0 },
                        onOpenDetail = { openDetail(42) },
                        onOpenPreview = { settings.add(DetailRoute(id = 42, preview = true)) },
                    )
                }
                entry<DetailRoute>(metadata = { route ->
                    if (route.preview) {
                        nativeScreen(title = "미리보기", hidesNavigationBar = true)
                    } else {
                        nativeScreen(
                            title = "Detail ${route.id}",
                            initialTrailing = listOf(
                                nativeBarTransitionPlaceholder(
                                    title = favoriteActionTitle,
                                    systemImage = "star",
                                ),
                            ),
                        )
                    }
                }) { route ->
                    if (route.preview) {
                        PreviewScreen(id = route.id, onBack = { settings.removeLastOrNull() })
                    } else {
                        DetailScreen(id = route.id)
                    }
                }
            },
        ) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text(text = title.orEmpty()) },
                        navigationIcon = {
                            if (canGoBack) TextButton(onClick = onBack) { Text(text = "Back") }
                        },
                    )
                },
                bottomBar = {
                    NavigationBar {
                        tabs.forEachIndexed { index, tab ->
                            NavigationBarItem(
                                selected = selectedTab == index,
                                onClick = { onTabSelected(index) },
                                icon = {
                                    BadgedBox(badge = {
                                        tab.badgeCount?.takeIf { it > 0 }?.let { count ->
                                            Badge { Text(text = count.toString()) }
                                        }
                                    }) {
                                        Text(text = tab.title)
                                    }
                                },
                            )
                        }
                    }
                },
            ) { padding ->
                NavDisplay(entries = entries, onBack = onBack, modifier = Modifier.padding(padding))
            }
        }
    }
}
```

- 기존 `MaterialTheme` 또는 앱 테마를 `NativeNavigationFrame.frame`으로 옮깁니다. `NativeScrollContent`는 iOS 스크롤 바운스를 화면 콘텐츠에 적용합니다.
- `NativeTabs`에는 기존 백스택과 탭 선택 상태를 전달하고, 엔트리에 `nativeScreen` 제목을 추가합니다. `house`·`gearshape`는 iOS SF Symbols 이름이며 Material 아이콘은 기존 `NavigationBarItem`에서 그립니다.
- 마지막 블록은 `otherPlatforms`입니다. Android·Desktop 등에서는 기존 `Scaffold`가 실행됩니다. 블록의 `entries`, `onBack`, `title`, `canGoBack`, `tabs`, `onTabSelected`를 사용하고, `NavDisplay`에는 `backStack`·`entryProvider` 대신 `entries`를 넘깁니다.
- iOS에서는 이 블록 대신 실제 UIKit 탭 바·내비게이션 바를 사용합니다. 화면 안에도 별도 `TopAppBar`가 있다면 `if (!LocalNativeScreen.current)`로 감싸 중복 표시를 막습니다.
- 탭 없는 앱은 [빠른 시작](#quick-start)의 `NativeStack(backStack, entryProvider = provider) { ... }`을 사용합니다. 엔트리별 ViewModel decorator를 이미 쓴다면 `NativeTabs` 또는 `NativeStack`의 `entryDecorators`로 옮깁니다.

#### 3. 화면의 스크롤과 여백을 연결합니다

기존 `LazyColumn`의 state를 재사용하고 반환된 두 값을 연결합니다. 아래는 스크롤 연결만 보여주는 코드입니다. 당겨서 새로고침과 바 부제목까지 포함한 `HomeScreen`은 [Screens.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/Screens.kt)에 있습니다.

```kotlin
val state = rememberLazyListState()
val scroll = rememberNativeScroll(state)
LazyColumn(
    state = state,
    userScrollEnabled = scroll.userScrollEnabled,
    contentPadding = scroll.contentPadding,
    modifier = Modifier.fillMaxSize(),
) {
    items(50) { id ->
        ListItem(
            headlineContent = { Text(text = "Row $id") },
            modifier = Modifier.clickable { onOpenDetail(id) },
        )
    }
}
```

스크롤하지 않는 화면은 `Modifier.padding(nativeContentPadding())`을 적용합니다. Android 등에서는 이 네이티브 여백이 0이므로 위 `Scaffold`의 `padding`을 그대로 사용합니다. iOS에서는 네이티브 바·키보드 여백을 제공하므로 시스템 바 여백이나 `imePadding()`을 다시 더하지 않습니다. 자세한 연결 방법은 [스크롤과 콘텐츠 여백](#scroll)을 참고하세요.

#### 4. iOS 진입점을 바꿉니다

기존 `ComposeUIViewController { App() }`를 다음으로 바꿉니다. Android·Desktop 진입점은 계속 `App()`을 호출합니다.

```kotlin
import zone.ien.navite.NativeNavigationViewController

fun MainViewController() = NativeNavigationViewController { App() }
```

SwiftUI의 기존 `UIViewControllerRepresentable`은 이 반환값을 그대로 사용하고 `.ignoresSafeArea()`로 붙입니다([빠른 시작의 브리지](#quick-start)). 적용 후 Android의 Material 바와 뒤로가기, iOS의 탭 전환·상세 push·뒤로 버튼·가장자리 스와이프·스크롤을 확인합니다.

<a id="지켜야-할-규칙"></a>
<a id="테마와-앱-전역-compositionlocal"></a>
<a id="composition"></a>

### 테마, locals, 상태 소유권

```kotlin
NativeNavigationFrame(
    providers = { content -> CompositionLocalProvider(LocalAppGraph provides graph, content = content) },
    frame = { content -> AppTheme { RootScaffold { content() } } },
) {
    NativeStack(backStack = backStack, entryProvider = entryProvider) {
        NavDisplay(entries = entries, onBack = onBack)
    }
}
```

이 코드는 앱에 이미 있는 `LocalAppGraph`, `graph`, `AppTheme`, `RootScaffold`를 사용한 부분 예제입니다.

- iOS 외 플랫폼은 `providers { frame { content() } }`으로 앱 전체를 한 번 감쌉니다. iOS는 엔트리마다 컨트롤러와 composition이 따로 있습니다. `providers`는 UI 없는 내비게이션 호스트와 각 화면을, `frame`은 각 화면을 감쌉니다.
- `providers`나 `frame`·내비게이션 선언의 `otherPlatforms` 블록 밖에는 UI를 두지 않습니다. iOS 호스트는 UI 노드를 거부합니다. 앱 수준의 대화상자는 화면 안으로 옮기거나 iOS에서 시스템 알림창을 사용하는 구현을 씁니다.
- 호스트는 lifecycle·ViewModel·saved state owner, `LocalUIViewController`, `LocalDensity`를 제공합니다. 공통 리소스 조회와 네이티브 알림창 연동에 사용할 수 있습니다. 화면 환경이 필요한 테마는 `frame`에 둡니다.
- 화면 내용이나 `frame` 안에서 `LocalNativeScreen.current`로 Compose 바를 숨기고 `imePadding()`을 네이티브 화면 외에서만 붙입니다. 네이티브 콘텐츠 여백에 바 높이가 들어 있으므로 시스템 바 여백을 다시 더하지 않습니다.
- 네이티브 바는 강제한 Compose 테마가 아니라 시스템 라이트·다크 모드를 따릅니다. 테마도 시스템을 따르면 일치합니다. `NativeNavigationFrame` 대신 기존 `NavEntryDecorator`로 화면 내용을 감싸도 됩니다.
- 엔트리는 백스택 변경 시 다시 만들어지므로 제공자가 캡처한 일반 값이 갱신되지 않을 수 있습니다. 변하는 값은 State, `rememberUpdatedState`, ViewModel로 읽습니다.
- 상태 홀더는 `rememberSaveable`이 반환한 `MutableState`를 직접 소유합니다. `SideEffect`로 저장 값에 복사하면 호출부가 재구성되지 않을 때 변경을 놓칩니다.

<a id="api"></a>

## API

공개 API의 패키지는 `zone.ien.navite`입니다. 선언과 KDoc은 [공통 소스](library/src/commonMain/kotlin/zone/ien/navite)와 [iOS 소스](library/src/iosMain/kotlin/zone/ien/navite)에 있습니다.

| API | 역할 |
| --- | --- |
| `NativeStack`, `NativeTabs`, `NativeTab`, `NativeSearchTab`, `NativeTabRole` | 스택, 탭, 탭별 스택, 검색 탭의 공통 선언 |
| `NativeNavigationScope<T>` | `otherPlatforms`에 전달하는 decorated 엔트리와 바 데이터 |
| `NativeNavigationFrame`, `LocalNativeScreen` | 앱 전역 providers·frame과 네이티브 화면 여부 |
| `nativeScreen`, `NavEntry.nativeTitle`, `nativeLargeTitle`, `nativeHidesTabBar`, `nativeTitleImage` | 엔트리 메타데이터와 접근자 |
| `nativeSheet`, `nativeFullScreenCover`, `NativeSheetDetent`, `NativePresentation`, `NavEntry.nativePresentation` | 엔트리를 시트나 전체 화면 커버로 표시 |
| `rememberNativeScroll`, `NativeScroll`, `NativeScrollContent`, `nativeContentPadding`, `Modifier.nativeScrollExclusion()` | 네이티브 세로 스크롤·콘텐츠 바운스·여백 |
| `NativeNavigationTint`, `NativeTabBarTint` | 내비게이션 액션과 선택 탭의 강조색 |
| `NativeTabSidebar` | 탭을 사이드바로 보여줄지 정하는 `NativeTabs` 옵션 |
| `NativeSidebar`, `NativeSidebarState`, `rememberNativeSidebarState` | 내비게이션 옆 앱 사이드바(iOS: 넓은 화면의 분할 화면 열) |
| `currentNativeFold`, `NativeFold`, `NativeFoldOrientation`, `currentNativeOcclusions`, `isNativeFoldAvailable` | 화면이 접힌 곳과 하드웨어가 가리는 영역(iOS 27.1 이상) |
| `NativeBarItems`, `NativeBarButton`, `NativeMenuAction`, `NativeBarContent` | 바 선언과 데이터 |
| `NativeSearchBar`, `NativeSearch` | 검색 선언과 데이터 |
| `NativeBarState`, `ProvideNativeBarState` | `NativeStack`·`NativeTabs` 없이 일반 `NavDisplay`의 선언 수집 |
| `NativeNavigationViewController`, `saveNativeNavigationState` | iOS 내비게이션 호스트와 선택적인 상태 직렬화 |
| `ComposeScreenViewController` | 앱 소유 `UINavigationController`에 넣는 독립 iOS Compose 화면 |

<a id="1-라우트와-백스택-공통"></a>
<a id="5-ios"></a>
<a id="탭-위의-공유-화면"></a>
<a id="딥링크"></a>
<a id="stack"></a>

### 스택, 탭, 공유 화면

관찰 가능한 백스택(`rememberNavBackStack` 또는 snapshot state 리스트)을 사용합니다. 화면 이동은 리스트를 변경하는 방식입니다.

```kotlin
backStack.add(Detail(3))
backStack.removeLastOrNull()
backStack[backStack.lastIndex] = Detail(103)
while (backStack.size > 1) backStack.removeLastOrNull()
```

순서대로 push, pop, replace, 루트까지 pop입니다. 탭을 쓰려면 제공자와 직렬화 설정에 탭·공유 라우트를 모두 등록하고 다음처럼 선언합니다.

```kotlin
val home = rememberNavBackStack(navigationConfiguration, Home)
val settings = rememberNavBackStack(navigationConfiguration, Settings)
val shared = rememberNavBackStack(navigationConfiguration)
var selectedTab by rememberSaveable { mutableIntStateOf(0) }

NativeTabs(
    tabs = listOf(
        NativeTab("Home", systemImage = "house", backStack = home),
        NativeTab("Settings", systemImage = "gearshape", backStack = settings),
    ),
    selectedTab = selectedTab,
    onTabSelected = { selectedTab = it },
    sharedBackStack = shared,
    entryDecorators = listOf(
        rememberSaveableStateHolderNavEntryDecorator(),
        rememberViewModelStoreNavEntryDecorator(),
    ),
    entryProvider = entryProvider,
) { MaterialChrome() }
```

이 부분 예제는 빠른 시작에 앱의 `Settings` 라우트, 제공자, `NativeNavigationScope<NavKey>.MaterialChrome()` 렌더러를 더한 것입니다. 저장소의 예제는 블록 안에 Material `Scaffold`와 `NavDisplay`를 직접 둡니다. [App.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/App.kt)

- iOS에서는 `UITabBarController`와 탭마다 하나의 `UINavigationController`가 됩니다. 다른 플랫폼도 탭별 decorated 엔트리를 유지하므로 저장 가능 상태와 ViewModel이 유지됩니다.
- `sharedBackStack`은 비어 있어도 됩니다. 공유 화면은 항상 탭 바를 숨기고 선택된 탭 위에 push됩니다. `onSharedBack`은 공유 엔트리 하나를 제거합니다. 공유 화면이 보이는 동안 앱이 `selectedTab`을 바꾸면 애니메이션 없이 새 탭으로 옮겨 갑니다.
- `NativeStack`과 `NativeTab`의 기본 `onBack`은 전달한 리스트가 변경 가능하면 마지막 엔트리를 제거합니다. 직접 지정하는 콜백과 `onSharedBack`은 반드시 엔트리 하나를 pop해야 합니다. 그렇지 않으면 UIKit과 Kotlin이 어긋나 다음 스택 변경 때 화면이 다시 push될 수 있습니다.
- `NativeStack`·`NativeTabs`는 기본으로 저장 가능 상태 decorator를 사용합니다. 엔트리별 ViewModel에는 `rememberViewModelStoreNavEntryDecorator()`를 추가합니다. `NavDisplay`에 넘기는 `entries`에 decorator를 다시 적용하지 않습니다.
- 루트는 한 번에 하나만 선언합니다. `if (signedIn)`으로 `NativeTabs`와 `NativeStack`을 바꿀 수 있습니다. iOS는 계층을 교차 페이드하고 이전 화면을 내립니다. 각 분기 안에서 decorator를 만들면 떠나는 흐름의 ViewModel과 저장 가능 상태가 정리됩니다.
- 딥링크 해석은 앱이 합니다. 탭을 선택하고 Kotlin 스택을 목적지 목록으로 교체하거나 확장합니다. 맨 위가 아닌 컨트롤러는 실제로 보일 때 처음 만듭니다.

<a id="4-android와-desktop"></a>
탭 아이콘에도 Compose `Painter`를 사용할 수 있습니다: `NativeTab(title = "Home", backStack = home, image = homePainter, selectedImage = selectedHomePainter)`. 호스트가 탭 표시 전에 두 이미지를 최대 25×25pt로 준비하고 기본으로 UIKit의 탭 색상을 적용합니다. `preservesImageColors = true`를 지정하면 iOS에서 두 이미지의 원본 색상을 유지합니다. `image`는 `systemImage`보다 우선하며, `selectedImage`를 생략하면 기본 이미지를 사용합니다. 기존 SF Symbols 생성자와 trailing `onBack` 람다도 유지합니다. iOS에서는 `selectionAnimation = NativeTabIconAnimation(frames)`을 넘기면 탭을 새로 선택할 때 `Painter` 프레임을 한 번 재생합니다. 재생이 끝나면 선택 이미지를 표시하고, 동작 줄이기가 켜져 있으면 선택 이미지를 바로 표시합니다.

`NativeTabBarTint(color) { NativeTabs(...) { ... } }`로 선택 탭 아이콘·제목 색을 지정할 수 있습니다. 색상이 바뀌면 기존 탭 바에 반영하고, `Color.Unspecified`는 시스템 기본색을 복원합니다. 비선택 탭 색과 바 외형은 UIKit 기본값을 유지합니다.

#### 검색 탭

`NativeSearchTab(backStack)`은 자기 백스택을 가진 검색 탭입니다. 검색 필드는 루트 화면에서 `NativeSearchBar`로 선언합니다.

```kotlin
val search = rememberNavBackStack(navigationConfiguration, SearchRoute)

NativeTabs(
    tabs = listOf(
        NativeTab("Home", systemImage = "house", backStack = home),
        NativeTab("Settings", systemImage = "gearshape", backStack = settings),
        NativeSearchTab(search),
    ),
    selectedTab = selectedTab,
    onTabSelected = { selectedTab = it },
    prominentTab = 2,
    entryProvider = entryProvider,
) { MaterialChrome() }
```

- iOS에서는 `UISearchTab`이 됩니다. 탭 제목과 아이콘은 시스템의 지역화된 제목과 돋보기를 사용합니다. `title`과 `systemImage`는 다른 플랫폼에서만 씁니다.
- `NativeTabs`에는 검색 탭을 하나만 둘 수 있습니다. 마지막 탭으로 선언합니다.
- `prominentTab`은 탭 바가 강조할 탭의 인덱스입니다. iOS 27 이상에서 검색 탭을 강조하면 탭 묶음 밖의 원형 버튼으로 표시합니다. iOS 27 미만에서는 무시합니다.
- `prominentTabPlacement = NativeProminentTabPlacement.Leading`은 강조 탭을 탭 묶음의 앞쪽(왼쪽에서 오른쪽으로 쓰는 앱에서는 왼쪽)에 둡니다. 기본값 `Trailing`은 뒤쪽입니다. `tabs`의 순서와 인덱스는 그대로입니다.
  - iOS 27 이상 iPhone에서만 적용합니다. `NativeSearchTab`이 있거나 `tabSidebar`가 `None`이 아니거나 탭 바가 세로로 놓이면(iPhone Duo) 무시합니다.
  - UIKit에 이 배치를 정하는 API가 없어 탭 바의 방향과 UIKit에 넘기는 탭 순서를 뒤집습니다. 그래서 보조 기술이 읽는 탭 순서는 거꾸로일 수 있습니다.
- `NativeSearchTab(search, automaticallyActivatesSearch = true)`는 iOS 26 이상에서 검색 탭을 고르는 즉시 검색 필드를 활성화합니다. 검색을 닫으면 UIKit이 이전 탭으로 돌아가며 `onTabSelected`를 호출합니다. 이때 `prominentTab`이 `null`이면 iOS 27 이상에서 이 검색 탭을 강조합니다. iOS 26 미만에서는 무시합니다.
- Android·Desktop·Web에서는 `NativeNavigationScope.tabs`의 `role`(`NativeTabRole.Search`)과 `prominentTab`을 사용해 앱이 직접 그립니다.

<a id="tab-bar-accessory"></a>

#### 탭 바 최소화와 액세서리

iOS 26 이상에서 아래로 스크롤하면 탭 바가 줄어들게 하고, 탭 바 위에 미니 플레이어 같은 액세서리를 둘 수 있습니다. 둘 다 iOS 26 미만에서는 무시합니다.

```kotlin
var playing by rememberSaveable { mutableStateOf(false) }

NativeTabs(
    tabs = tabs,
    selectedTab = selectedTab,
    onTabSelected = { selectedTab = it },
    tabBarMinimizeBehavior = NativeTabBarMinimizeBehavior.OnScrollDown,
    bottomAccessory = { placement ->
        AppTheme {
            MiniPlayer(
                compact = placement == NativeAccessoryPlacement.Inline,
                playing = playing,
                onPlayPause = { playing = !playing },
            )
        }
    },
    entryProvider = entryProvider,
) { MaterialChrome() }
```

- `tabBarMinimizeBehavior`는 UIKit의 `tabBarMinimizeBehavior`입니다. `Automatic`(기본값, 시스템 기본 동작), `OnScrollDown`(아래로 스크롤하면 줄고 위로 스크롤하면 펼침), `OnScrollUp`(그 반대. 채팅처럼 맨 아래에서 시작하는 콘텐츠용)을 지원합니다. 모든 탭에 함께 적용되므로, 화면마다 다르면 보이는 화면에 맞춰 값을 바꿉니다. 탭 바는 `rememberNativeScroll`로 연결한 화면의 스크롤을 따라 줄어듭니다.
- `bottomAccessory`는 UIKit의 `bottomAccessory`입니다. `null`이면 액세서리를 내리고, 다시 람다를 주면 같은 액세서리를 애니메이션과 함께 올립니다.
- `bottomAccessoryHeight`는 액세서리의 높이입니다(iOS 26 이상). 기본값 `NativeAccessoryHeight.System`은 시스템 높이(48pt)입니다. `Content`는 내용의 높이에 맞춰 자동으로 늘어나고 줄어들며, `Fixed(160.dp)`는 정한 높이를 씁니다. `Content`의 내용은 최대 높이 없이 측정되므로 `fillMaxHeight`로 높이를 채우거나 높이를 정하지 않은 세로 스크롤을 넣지 마세요. 한 줄 배치(`Inline`)에서도 측정하므로, 늘리려는 동안에는 배치와 상관없이 큰 내용을 그려야 줄어든 탭 바가 펼쳐집니다. 시스템 높이보다 크면 액세서리가 탭 바 위에서 위로 늘어나고, 화면의 안전 영역도 함께 늘어납니다. 시스템 높이보다 작거나 안전 영역을 넘는 값은 그 범위로 제한됩니다. 늘어난 동안 탭 바는 줄어들지 않으며, 줄어든 상태에서 늘리면 먼저 펼쳐집니다. 탭 바를 숨긴 화면에서는 시스템 높이로 표시됩니다. 내용은 위쪽에 맞춰 배치해야 높이가 바뀌는 동안 튀지 않습니다. UIKit에 높이 API가 없어 시스템 glass가 뷰의 크기를 따라오는 동작에 기댑니다(iOS 27.3에서 확인). 다른 플랫폼에는 `NativeNavigationScope.bottomAccessoryHeight`로 전달됩니다.
  - 탭 바가 줄었을 때는 `NativeAccessoryPlacement.Inline`, 평소에는 `Expanded`를 받습니다. 한 줄 배치는 폭이 좁으므로 버튼을 줄여 그립니다.
  - 크기는 UIKit이 정합니다(높이 48pt). 배경은 시스템 glass가 그리므로 액세서리는 배경을 그리지 않습니다.
  - 액세서리는 화면이 아니라서 `NativeNavigationFrame`의 `frame`(테마, Scaffold)을 거치지 않고 `providers`만 거칩니다. 테마가 필요하면 액세서리 안에서 감쌉니다.
  - 액세서리의 composition은 액세서리가 다시 화면에 나올 때(전체 화면 커버를 닫거나 `null`에서 돌아올 때) 새로 만들어집니다. `rememberSaveable` 값은 유지되고 `remember` 값은 초기화되므로, 재생 상태 같은 값은 앱에 둡니다.
  - `hidesTabBar` 화면과 공유 화면에서는 UIKit처럼 액세서리가 화면 아래에 `Inline`으로 남습니다. 네이티브 스크롤 여백과 FAB는 액세서리 위로 올라갑니다. 시트는 액세서리 위에 뜨고, 전체 화면 커버는 액세서리를 가립니다.
  - 특정 화면에서 액세서리를 빼려면 그 엔트리에 `nativeScreen(hidesBottomAccessory = true)`를 선언합니다. 화면이 맨 위에 있는 동안만 빠집니다. 뒤로 버튼이나 스와이프로 돌아갈 때는 전환을 시작할 때 다시 붙으므로, 탭 바가 처음부터 액세서리에 맞춘 모양으로 돌아옵니다. 스와이프를 취소하면 다시 빠집니다.
  - `NativeStack`에는 탭 바가 없어 액세서리를 지원하지 않습니다.
- iOS 26 미만에서 같은 UI를 화면 안에 그리려면 `isNativeBottomAccessoryAvailable`이 `false`인지 확인합니다. 라이브러리는 대체 UI를 그리지 않습니다.
- Android·Desktop·Web에서는 `NativeNavigationScope.tabBarMinimizeBehavior`와 `bottomAccessory`를 받아 앱이 직접 그립니다. 예를 들어 `NavigationBar` 위에 `bottomAccessory?.invoke(NativeAccessoryPlacement.Expanded)`를 둡니다. 마지막 엔트리가 `hidesBottomAccessory`를 선언하면 `bottomAccessory`는 `null`입니다.

<a id="sidebar-fold"></a>

#### 사이드바와 접힌 곳

iPad와 폴더블 iPhone처럼 넓은 화면에서는 탭을 사이드바로 보여주거나, 앱이 직접 만든 사이드바를 내비게이션 옆에 둘 수 있습니다. iOS 27.1 이상에서는 화면이 접힌 곳도 읽을 수 있습니다.

```kotlin
NativeTabs(
    tabs = tabs,
    selectedTab = selectedTab,
    onTabSelected = { selectedTab = it },
    tabSidebar = NativeTabSidebar.Preferred,
    entryProvider = entryProvider,
) { MaterialChrome() }

@Composable
fun ProfileScreen() {
    val fold = currentNativeFold()
    if (fold != null && fold.isSeparating && fold.orientation == NativeFoldOrientation.Vertical) {
        // fold.keepClearBounds의 양쪽에 두 영역을 둡니다. 좌표는 화면 Compose 루트의 픽셀입니다.
        TwoPane(splitAt = fold.keepClearBounds)
    } else {
        SinglePane()
    }
}
```

- `tabSidebar`는 UIKit `UITabBarController`의 `mode`와 사이드바 위치입니다. 기본값은 `None`(탭 바만)입니다.
  - `Adaptable`: iPad의 넓은 창(가로)에서 사이드바를, 그 밖에서는 탭 바와 사이드바 열기 버튼을 보입니다. iPhone은 탭 바를 씁니다.
  - `Preferred`: `Adaptable`에 더해 iOS 27 이상에서 사이드바를 우선합니다. 가로로 둔 Pro Max·Air 같은 넓은 iPhone과 폴더블 iPhone의 안쪽 화면에서도 사이드바를 보이고(iPhone 17은 가로에서도 탭 바), 반쯤 접으면 UIKit이 사이드바와 화면을 접힌 곳 양쪽에 둡니다. iPad에서는 `Adaptable`과 같게 보입니다. iOS 27 미만에서는 `Adaptable`과 같습니다.
  - 사이드바는 탭의 제목, 이미지, 배지를 씁니다. UIKit이 사이드바 폭만큼 화면의 안전 영역을 늘리므로 `rememberNativeScroll`과 `nativeContentPadding()`을 쓰는 화면은 바꿀 필요가 없습니다.
  - 사이드바의 Edit 버튼은 UIKit의 편집 모드를 엽니다. Navite 탭은 숨기거나 순서를 바꿀 수 없습니다.
- `currentNativeFold()`는 화면이 접힌 곳(`NativeFold`)을, 없으면 `null`을 돌려줍니다. 기기를 접고 펴면 값이 바뀌고 읽은 곳이 다시 구성됩니다.
  - `bounds`는 접힌 곳 자체, `keepClearBounds`는 콘텐츠를 비워 둘 영역, `orientation`은 방향, `isSeparating`은 반쯤 접힌 상태입니다. 좌표는 `positionInRoot()`와 같은 화면 Compose 루트의 픽셀입니다.
  - `currentNativeOcclusions()`는 카메라처럼 하드웨어가 가리는 영역입니다. 안전 영역이 이미 이 영역을 피하므로, 안전 영역보다 가까이 그릴 때만 씁니다.
  - iOS 27.1 이상에서만 값이 있고(`isNativeFoldAvailable`), 앱을 iOS 27.1 SDK 이상으로 빌드해야 합니다. 화면 콘텐츠(엔트리와 `NativeNavigationFrame`의 `frame`) 밖에서는 `null`입니다.
  - Android·Desktop·Web에서는 `null`입니다. Android 앱은 material3-adaptive의 `currentWindowAdaptiveInfo().windowPosture`로 힌지를 읽습니다.
- 다른 플랫폼에서는 `NativeNavigationScope.tabSidebar`를 받아 넓은 창에서 `NavigationRail` 등을 고를 수 있습니다. 라이브러리는 그리지 않습니다.

탭과 상관없는 앱 내용(폴더, 보관함, 필터 등)의 사이드바는 `NativeStack`이나 `NativeTabs`의 `sidebar`에 선언합니다.

```kotlin
val sidebarState = rememberNativeSidebarState()
NativeTabs(
    tabs = tabs,
    selectedTab = selectedTab,
    onTabSelected = { selectedTab = it },
    sidebar = NativeSidebar(sidebarState) { LibrarySidebar(sidebarState) },
    entryProvider = entryProvider,
) { MaterialChrome() }   // 다른 플랫폼: sidebar를 ModalNavigationDrawer 등으로 직접 그린다

// 보이고 숨기는 버튼. 예: 화면의 내비게이션 바. iOS의 좁은 창에는 사이드바가 없으므로 버튼을 뺀다.
if (sidebarState.isAvailable) {
    NativeBarItems(
        leading = listOf(NativeBarButton("사이드바", systemImage = "sidebar.left", onClick = sidebarState::toggle)),
    )
}
```

- iOS의 넓은 창(가로 크기 등급 regular: iPad, 가로로 둔 Pro Max·Air, 폴더블 iPhone 안쪽 화면)에서는 `UISplitViewController`의 왼쪽 열로 내비게이션 옆에 붙습니다. 열의 내비게이션 바에 있는 UIKit 버튼으로 숨길 수 있습니다.
  - 내비게이션은 사이드바 밑이 아니라 옆에 놓입니다. iOS 26부터 분할 화면은 콘텐츠를 사이드바 밑까지 잇지만, 탭 바와 바텀 액세서리는 그 여백을 따르지 않아 일부가 사이드바에 가려지기 때문입니다.
- 좁은 창(그 밖의 iPhone, 넓은 iPhone 세로, iPad Slide Over)에는 앱 사이드바가 없습니다. UIKit에 좁은 창의 옆 사이드바가 없고, 라이브러리는 대체 모양을 그리지 않습니다. `isAvailable`이 `false`가 되므로 사이드바 버튼을 빼고, 필요하면 같은 내용을 시트, 메뉴, 화면 같은 다른 곳에 두세요. 회전이나 창 크기 변화로 넓은 창이 되면 마지막 요청대로 옆 열이 다시 보입니다.
- `NativeSidebarState`에는 `show()`, `hide()`, `toggle()`, `isVisible`, `isAvailable`이 있습니다. 넓은 창에서 옆 열은 회전해도 마지막 요청을 따르고, UIKit 버튼으로 숨기면 상태도 바뀝니다. 다른 플랫폼에서 `isAvailable`은 항상 `true`입니다.
- 내용은 `NativeNavigationFrame`의 `frame`이 아닌 `providers` 안의 별도 composition에서 그려지므로 앱 테마를 직접 씌웁니다. 배경은 UIKit이 그리므로 그리지 않고, 여백은 `WindowInsets.safeDrawing`으로 둡니다. 좁은 창이 되어 옆 열이 빠지면 composition은 사라지지만 `rememberSaveable` 값은 유지됩니다.
- `NativeTabs`에서 `sidebar`를 선언하면 `tabSidebar`는 무시되어 사이드바가 하나만 보입니다.
- 다른 플랫폼에서는 `NativeNavigationScope.sidebar`를 받아 `isVisible`을 따르는 `ModalNavigationDrawer` 등으로 직접 그립니다. 라이브러리는 그리지 않습니다.
  - `sidebar`가 `null`인지에 따라 화면을 감싸는 구조를 바꾸지 말고, 서랍을 늘 두고 `gesturesEnabled`와 서랍 내용만 바꿉니다. 사이드바를 켜고 끌 때 `NavDisplay`의 자리가 바뀌면 화면이 새로 만들어지면서, Android에서 같은 엔트리의 저장 상태 키가 두 번 등록되어 앱이 종료됩니다(`Key ... was used multiple times`). 예제의 `SidebarDrawer`를 참고하세요.
- 좁은 창의 앱 사이드바, 목록·상세 분할 화면, 사이드바를 덮어 보이는 방식, 사이드바 폭 지정, 탭 그룹(`UITabGroup`), 힌지 각도는 지원하지 않습니다.

**좁은 창(iPhone)에서 사이드바 내용 두기**

iPhone에는 시스템 사이드바가 없지만, 사이드바에 있던 기능은 다른 자리로 옮겨 남겨야 합니다. Apple 앱도 같은 방식입니다. 메일과 메모는 iPad 사이드바의 메일상자·폴더 목록을 iPhone에서 첫 화면으로 쓰고, 파일은 위치 목록을 탭의 첫 화면으로 씁니다. 내용에 따라 다음처럼 옮깁니다.

| 사이드바 내용 | 좁은 창에서 둘 곳 | 방법 |
| --- | --- | --- |
| 앱의 큰 구역(홈, 검색, 보관함) | 탭 바 | 앱 사이드바 대신 `NativeTabs(tabSidebar = NativeTabSidebar.Adaptable)`. iPad에서는 사이드바, iPhone에서는 탭 바로 바뀝니다. |
| 폴더·계정처럼 고르면 목록이 바뀌고 항목이 많은 것 | 스택의 첫 화면 | `isAvailable`이 `false`인 동안 백스택 맨 앞에 목록 화면을 둡니다. 회전이나 창 크기 변화로 값이 바뀌면 그 화면을 넣고 뺍니다. |
| 몇 개 중 하나를 고르는 보기·필터 | 내비게이션 바 메뉴 | `NativeBarButton(menu = ...)`. iOS에서는 `UIMenu`입니다. |
| 설명이나 입력이 필요한 내용 | 시트 | [모달](#modals) 엔트리 |

사이드바 버튼과 대체 자리는 `isAvailable`로 나눕니다. 예제 MY 화면은 좁은 창에서 같은 보관함 목록을 메뉴로 고릅니다.

```kotlin
if (sidebarState.isAvailable) {
    NativeBarItems(
        leading = listOf(NativeBarButton("사이드바", systemImage = "sidebar.left", onClick = sidebarState::toggle)),
    )
} else {
    // iOS의 좁은 창: 사이드바와 같은 목록을 내비게이션 바 메뉴로 고른다.
    NativeBarItems(
        leading = listOf(
            NativeBarButton(
                title = "보관함 선택",
                systemImage = "folder",
                menu = folders.mapIndexed { index, name ->
                    NativeMenuAction(
                        title = name,
                        systemImage = if (index == selected) "checkmark" else null,
                        onClick = { selected = index },
                    )
                },
            ),
        ),
    )
}
```

- 선택한 값(위의 `selected`)은 사이드바와 대체 자리가 함께 쓰도록 둘 바깥에 둡니다. 그래야 회전해서 옆 열과 메뉴가 바뀌어도 선택이 유지됩니다.
- 좁은 창에서 `show()`를 불러도 아무것도 보이지 않습니다. 요청만 저장했다가 다음 넓은 창에 씁니다.
- Android·Desktop·Web에서는 `isAvailable`이 항상 `true`이므로 앱이 그리는 사이드바(예: `ModalNavigationDrawer`)를 그대로 씁니다.

<a id="navigation-tint"></a>

### 네이티브 내비게이션과 탭 강조색

`NativeNavigationTint`는 iOS 뒤로 버튼·바 액션·툴바에 적용할 강조색, `NativeTabBarTint`는 선택 탭 아이콘·제목 색을 지정합니다. 아래는 기존 앱의 `appAccent`, `AppTheme`, `backStack`, `provider`를 사용하는 부분 예제입니다.

```kotlin
import zone.ien.navite.NativeNavigationTint
import zone.ien.navite.NativeTabBarTint

NativeNavigationFrame(
    providers = { content ->
        NativeNavigationTint(appAccent) {
            NativeTabBarTint(appAccent) { content() }
        }
    },
    frame = { content -> AppTheme { NativeScrollContent { content() } } },
) {
    NativeStack(backStack = backStack, entryProvider = provider) {
        NavDisplay(entries = entries, onBack = onBack)
    }
}
```

탭 앱은 위 `NativeStack` 자리에 기존 `NativeTabs` 선언을 둡니다. 색은 `Color` 값으로 전달하며 `Color.Unspecified`는 각 호스트의 기본색을 복원합니다. 다른 플랫폼의 UI는 바꾸지 않으므로 앱 테마에서 색을 지정합니다. 비선택 탭 색과 시스템 바 배경·appearance는 덮어쓰지 않습니다.

이 공급자는 화면의 `frame` 안에만 두면 안 됩니다. iOS 내비게이션은 UI 없는 호스트 composition에서 선언되므로 위처럼 `providers`에 두거나 `NativeStack`·`NativeTabs`를 직접 감쌉니다. `MaterialTheme.colorScheme`처럼 화면 테마가 필요한 값을 호스트에서 읽지 말고, 앱이 선택한 강조색을 State나 UI 없는 색상 토큰 공급자로 전달합니다.

<a id="scope"></a>

### Android·Desktop·Web 렌더링

라이브러리는 이 플랫폼에서 UI를 그리지 않습니다. 블록 안에서 `NativeNavigationScope`의 다음 값을 읽어 기존 컴포넌트로 그립니다.

| 값 | 의미 |
| --- | --- |
| `entries` | 선택된 탭·스택 엔트리 뒤에 공유 엔트리를 붙인 decorated 목록 |
| `tabEntries`, `sharedEntries` | 탭 위에 바깥 `NavDisplay`를 둘 때 나눠 쓰는 두 목록 |
| `onBack`, `canGoBack` | 보이는 스택에서 pop, 맨 위 아래에 엔트리가 있는지 여부 |
| `title`, `largeTitle`, `titleImage` | 동적 제목 또는 metadata 제목, 큰 제목 여부, 선택적인 painter 람다 |
| `leading`, `trailing`, `toolbar`, `search` | 수집한 바·검색 선언 |
| `tabs`, `selectedTab`, `onTabSelected` | 탭 구성과 선택. `NativeStack`에는 탭 없음 |
| `tabBarVisible` | 탭이 있고 공유 화면이 없으며, push된 탭 엔트리 중 바를 숨기는 화면이 없으면 표시 |

탭 바까지 덮는 바깥 스택이 필요하면 엔트리로 `listOf(NavEntry<NavKey>(TabsKey) { TabsChrome(tabEntries) }) + sharedEntries`를 사용합니다. `TabsKey`와 `TabsChrome`은 앱에서 정의합니다.

아직 composition에 남은 화면 중 가장 최근에 등록한 바·검색 선언이 우선합니다. 새 화면이 선언하지 않으면 나가는 화면의 선언이 잠시 남을 수 있습니다. `systemImage`는 iOS SF Symbol 이름이므로 Android 아이콘은 렌더러에서 정합니다. 최소 도입 예제는 [App.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/App.kt)를 참고하세요. 툴바는 Home의 Row 5 상세 화면([Screens.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/Screens.kt))과 메모 시트([Modals.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/Modals.kt))에서, 검색은 검색 탭에서 확인할 수 있습니다. 선택 기능인 메뉴는 샘플에서 생략합니다.

<a id="1단계-엔트리에-화면-정보를-더합니다"></a>
<a id="2-엔트리와-화면-메타데이터-공통"></a>
<a id="metadata"></a>

### 화면 메타데이터와 제목 이미지

```kotlin
entry<Detail>(metadata = { key -> nativeScreen(title = "Detail ${key.id}", hidesTabBar = true) }) { key ->
    DetailScreen(key.id)
}
```

`DetailScreen`은 앱의 화면 Composable입니다.

| 매개변수 | 기본값 | iOS 동작 |
| --- | --- | --- |
| `title` | `null` | `navigationItem.title`. 고정 제목은 push 시작 전에 설정 |
| `largeTitle` | `false` | 스크롤에 따라 접히는 큰 제목. 스택 루트에서만 사용 권장 |
| `hidesNavigationBar` | 생략 | `true`로 설정하면 네이티브 상단 바를 숨깁니다. 이 옵션을 사용하는 스택에서는 값을 생략한 화면에 바가 표시됩니다. |
| `initialTrailing` | 생략 | push 시작 시 표시할 오른쪽 버튼입니다. 비활성 자리표시자는 `nativeBarTransitionPlaceholder`로 만듭니다. 전환이 끝나면 `NativeBarItems`의 버튼으로 교체합니다. |
| `hidesTabBar` | `false` | `UITabBarController`에서 숨김. 그 위로 push한 화면에서도 숨김 유지 |
| `hidesBottomAccessory` | 생략 | `true`면 이 화면이 맨 위에 있는 동안 `NativeTabs`의 `bottomAccessory`를 숨깁니다(iOS 26 이상). push를 시작할 때 빠지고, 뒤로 가기를 시작할 때 백스택이 바뀌기 전에 돌아옵니다. 그 위로 push한 화면에서는 다시 보입니다. |
| `titleImage` | `null` | `@Composable () -> Painter`를 종횡비를 유지한 높이 28pt `titleView`로 표시 |

로고는 기존 Compose 리소스로 `nativeScreen(title = "Home", titleImage = { painterResource(Res.drawable.logo) })`처럼 지정합니다. VoiceOver와 다음 화면의 뒤로 버튼을 위해 `title`을 유지합니다. iOS에서는 push 전에 호스트에서 painter를 실행하므로 화면 테마 색과 다크 모드 리소스가 적용되지 않습니다. 다른 플랫폼은 null 여부를 확인한 뒤 `Image(image(), contentDescription = title, modifier = Modifier.height(28.dp))`처럼 `titleImage`를 직접 그립니다. 제목 이미지는 이 프로젝트에서 시험 중인 기능입니다.

<a id="modals"></a>

### 모달: 시트와 전체 화면 커버

엔트리 메타데이터에 `nativeSheet()`나 `nativeFullScreenCover()`를 더하면 그 엔트리는 push되지 않고 앞 화면 위에 모달로 표시됩니다. 같은 백스택을 쓰므로 모달을 열고 닫는 것도 리스트 변경입니다.

```kotlin
entry<NewMessage>(
    metadata = nativeScreen(title = "New Message") +
        nativeSheet(listOf(NativeSheetDetent.Medium, NativeSheetDetent.Large)),
) { NewMessageScreen() }
entry<Welcome>(metadata = nativeScreen(title = "Welcome") + nativeFullScreenCover()) { WelcomeScreen() }

backStack.add(NewMessage) // 시트를 엽니다.
```

- 모달로 선언한 엔트리에서 새 모달이 시작됩니다. 그 뒤에 오는 모달 선언 없는 엔트리는 같은 모달 안에서 push되고, 다음 모달 엔트리는 그 위에 다시 모달로 열립니다. `[Home, Detail, NewMessage(시트), Recipient]`라면 Home과 Detail은 스택에, NewMessage와 Recipient는 시트 안에 놓입니다. 스택의 첫 엔트리에 선언한 모달은 무시합니다.
- iOS에서는 모달마다 자기 `UINavigationController`를 가진 page sheet(`nativeSheet`)나 full screen(`nativeFullScreenCover`)으로 표시합니다. 시트는 `NativeSheetDetent.Medium`·`Large` 높이를 지원하며 가장 낮은 높이로 열립니다. 기본값은 `Large`입니다.
- 사용자가 시트를 아래로 스와이프해 닫으면 시트 안의 엔트리 수만큼 `onBack`(공유 화면이면 `onSharedBack`)을 맨 위부터 호출합니다. 스와이프를 취소하면 백스택은 바뀌지 않습니다. 전체 화면 커버는 스와이프로 닫히지 않으므로 닫기 버튼에서 엔트리를 제거합니다.
- 앱이 모달 엔트리를 제거하면 모달이 닫히며 콜백은 호출하지 않습니다. 모달 안에서 push한 화면이 있으면 모달 엔트리와 그 위의 엔트리를 함께 제거합니다.
- 시트의 맨 위 화면에 back이 활성화된 [뒤로가기 핸들러](#back-handlers)가 있으면 시트를 스와이프해도 닫히지 않고 그 핸들러가 뒤로가기를 받습니다. 작성 중인 내용을 버릴지 물을 때 사용합니다.
- 탭에서는 선택된 탭의 모달만 표시합니다. 다른 탭을 선택하면 애니메이션과 콜백 없이 내리고, 그 탭을 다시 선택하면 다시 표시합니다. 모달 안 화면에는 탭 바가 없으므로 `hidesTabBar`를 무시합니다. 루트를 전환하면 이전 루트의 모달은 콜백 없이 닫힙니다.
- 바 아이템, 검색, FAB, 네이티브 스크롤, 키보드 여백, 상태 복원은 모달 안에서도 같습니다. 복원한 모달은 루트가 화면에 나타난 뒤 애니메이션 없이 표시합니다.

Android·Desktop·Web에서는 라이브러리가 모달을 그리지 않습니다. `NavEntry.nativePresentation`(`NativePresentation.Sheet`, `NativePresentation.FullScreenCover`)을 읽어 `NavDisplay`의 `SceneStrategy`에서 표시합니다. 예제의 [`NativeSheetSceneStrategy`](example/shared/src/commonMain/kotlin/zone/ien/navite/example/Modals.kt)는 맨 위 시트 엔트리를 Material 3 `ModalBottomSheet`로 띄웁니다. 시트의 바 선언은 별도 `NativeBarState`로 모아 시트 머리글에 그립니다. 이 단순한 전략에서는 시트 뒤에 push한 엔트리가 전체 화면으로 표시됩니다.

```kotlin
NavDisplay(
    entries = entries,
    onBack = onBack,
    sceneStrategies = remember { listOf(NativeSheetSceneStrategy(), SinglePaneSceneStrategy()) },
)
```

처음 버전은 시트 높이 두 가지와 전체 화면 커버만 제공합니다. 사용자 지정 높이, 선택한 높이의 상태, grabber, 모서리 반경, `formSheet`·popover·커스텀 전환, iPad 전용 크기 지정은 아직 없습니다.

<a id="3-화면-작성-공통"></a>
<a id="스크롤하는-화면"></a>
<a id="스크롤하지-않는-화면"></a>
<a id="scroll"></a>

### 스크롤과 콘텐츠 여백

화면의 주 세로 컨테이너를 연결합니다. UIKit이 pan·감속·바운스·맨 위 이동·키보드 여백을 처리하고 Compose가 offset을 따라갑니다. 반환된 두 값을 컨테이너에 전달합니다.

```kotlin
val state = rememberLazyListState()
val nativeScroll = rememberNativeScroll(state, background = MaterialTheme.colorScheme.background)
LazyColumn(
    state = state,
    userScrollEnabled = nativeScroll.userScrollEnabled,
    contentPadding = nativeScroll.contentPadding,
) { /* screen rows */ }
```

```kotlin
val state = rememberScrollState()
val nativeScroll = rememberNativeScroll(state)
Column(
    Modifier.verticalScroll(state, enabled = nativeScroll.userScrollEnabled)
        .padding(nativeScroll.contentPadding),
) { /* screen content */ }
```

- `LazyListState`, `LazyGridState`, `LazyStaggeredGridState`, `ScrollState`를 받는 오버로드가 있습니다. 세로 그리드에도 같은 방식으로 `userScrollEnabled`와 `contentPadding`을 연결합니다.
- iOS에서는 반환된 플래그로 컨테이너의 사용자 스크롤을 꺼야 합니다. 켜 두면 Compose가 드래그를 가져가 큰 제목이 다시 펼쳐지지 않을 수 있습니다. 자체 스크롤을 끌 수 없는 컨테이너는 제어 가능한 바깥 컨테이너로 구성하거나 교체해야 합니다.
- 네이티브 화면 외에서는 플래그가 `true`, 여백은 0입니다. 기존 Scaffold가 평소처럼 여백을 제공합니다.
- `background`는 overscroll로 드러나는 영역의 색이며, 생략하면 iOS `systemBackgroundColor`를 사용합니다.
- 화면마다 세로 컨테이너 하나만 연결합니다. 가로 리스트·그리드는 연결하지 않습니다. 그리기 영역처럼 포인터 이벤트를 소비하지 않고 세로 드래그를 따라가는 요소에는 `Modifier.nativeScrollExclusion()`을 붙여 그 안에서 시작한 드래그를 Compose에 넘깁니다. `detectVerticalDragGestures`처럼 드래그를 소비하는 제스처에는 필요하지 않습니다.
- 스크롤하지 않는 화면은 `Modifier.padding(nativeContentPadding())`을 사용합니다. 바 높이가 이미 포함되므로 `WindowInsets`나 네이티브 화면의 `imePadding()`으로 중복 여백을 주지 않습니다.
- `animateScrollToItem`, `bringIntoView`처럼 Compose에서 실행한 스크롤도 네이티브 바에 반영합니다.

<a id="content-bounce"></a>

#### 콘텐츠 바운스와 고정 요소

`rememberNativeScroll`은 스크롤 위치와 네이티브 바를 연결하고, `NativeScrollContent`는 끝을 넘어 당길 때 움직일 콘텐츠 영역을 지정합니다. 현재 예제처럼 고정 요소가 없으면 `NativeNavigationFrame.frame`에서 화면 내용을 한 번 감싸면 됩니다.

화면 자체의 Scaffold에 고정 버튼·바가 있다면 **콘텐츠 슬롯만** 감쌉니다. 아래의 `FixedActions`·`ScreenBody`는 앱의 기존 Composable입니다.

```kotlin
Scaffold(bottomBar = { FixedActions() }) { padding ->
    NativeScrollContent(modifier = Modifier.padding(padding)) {
        ScreenBody()
    }
}
```

중첩된 `NativeScrollContent`에서는 안쪽 콘텐츠가 바운스를 소유하므로 바깥 프레임이나 고정 버튼까지 함께 움직이지 않습니다. 이 래퍼는 자동으로 삽입되지 않으며 스크롤 state·`userScrollEnabled`·콘텐츠 여백 연결을 대신하지 않습니다. iOS 외 플랫폼에서는 일반 `Box`로 동작합니다.

<a id="bottom-input"></a>

#### 키보드 위에 붙는 입력창(채팅)

메시지 입력창처럼 화면 아래에 붙어 키보드를 따라 움직이는 바는 `NativeBottomBar`로 선언합니다. iOS에서는 UIKit 바에 그려집니다.

- **배경:** iOS 26 이상에서는 Liquid Glass, 그 아래 버전에서는 시스템 바 재질입니다. 콘텐츠는 바 뒤까지 그려져 배경 너머로 비칩니다.
- **키보드:** UIKit이 바를 키보드와 함께 옮깁니다. 목록을 키보드까지 끌어내리면 키보드가 손가락을 따라 내려가며 닫힙니다.

네이티브 툴바(`NativeBarButton`만 들어감)와 탭 바의 `bottomAccessory`(키보드를 따르지 않음)는 입력창으로 쓸 수 없습니다. 아래 `ChatComposer`와 `MessageBubble`은 앱의 Composable입니다.

```kotlin
entry<ChatRoute>(metadata = nativeScreen(title = "채팅", hidesTabBar = true, hidesBottomAccessory = true)) {
    ChatScreen()
}

@Composable
fun ChatScreen() {
    val state = rememberLazyListState()
    val scroll = rememberNativeScroll(state)
    val native = isNativeBottomBarAvailable
    Column(Modifier.fillMaxSize()) {
        NativeScrollContent(Modifier.weight(1f)) {
            LazyColumn(
                state = state,
                reverseLayout = true, // index 0 = 최신 메시지, 맨 아래
                userScrollEnabled = scroll.userScrollEnabled,
                // iOS: 네이티브 여백 아래쪽에 입력창 높이가 들어 있다.
                contentPadding = if (native) scroll.contentPadding else PaddingValues(),
            ) { items(messages) { MessageBubble(it) } }
        }
        if (!native) ChatComposer(Modifier.navigationBarsPadding().imePadding())
    }
    NativeBottomBar { ChatComposer() } // 배경 없이 그린다.
}
```

- 입력창에는 배경을 칠하지 않습니다. iOS에서는 바의 배경 위에 그려지기 때문입니다. 텍스트 필드도 컨테이너 색을 투명하게 둡니다.
- 바 배경의 모서리는 `NativeBottomBar(cornerRadius = 16.dp)`처럼 바꿉니다. 바 높이의 절반을 넘지 않습니다. 생략하면 높이의 절반, 최대 24dp입니다(바 높이가 48dp 이하이면 캡슐 모양). 바 안쪽 버튼의 모서리는 바 반지름에서 바 가장자리까지 거리를 뺀 값으로 맞추면 자연스럽습니다.
- 입력창 위에 상태 줄처럼 따로 떨어진 막대를 두려면 `NativeBottomBar(accessory = { StatusLine() }) { ... }`로 넘깁니다. 입력창과 8dp 떨어진 별도의 배경에 그려지고 키보드를 따라 함께 움직입니다. 화면의 네이티브 여백에도 들어갑니다. 모서리는 `cornerRadius`와 상관없이 기본값입니다.
- 바의 내용은 화면과 별도인 composition에서 실행됩니다.
  - 선언한 곳의 테마와 CompositionLocal, 엔트리의 ViewModel, lifecycle, `rememberSaveable` 상태, 뒤로가기 핸들러는 그대로 이어받습니다.
  - 포커스는 바가 따로 가집니다. 화면에서 `LocalFocusManager.current.clearFocus()`를 부르면 바의 입력도 끝나고 키보드가 내려갑니다.
- 화면의 네이티브 여백(`rememberNativeScroll`, `nativeContentPadding()`)에는 바 높이가 들어 있습니다. 그래서 목록의 마지막 항목이 바 위에서 멈춥니다. 역방향 목록은 키보드가 오르내려도 최신 메시지를 바 위에 유지합니다.
- 이 화면에서는 탭 바와 하단 액세서리를 숨기는 것이 좋습니다. 숨기지 않으면 키보드가 없을 때 바가 그 위에 놓입니다.
- `NativeBottomBar`는 화면당 하나만 선언합니다. iOS가 아닌 플랫폼(`isNativeBottomBarAvailable == false`)에서는 아무것도 그리지 않으므로 앱이 입력창을 직접 둡니다.
- 예제의 Settings 탭에서 이 화면을 열 수 있습니다([Chat.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/Chat.kt)).

<a id="바-버튼-메뉴-툴바"></a>
<a id="검색"></a>
<a id="bars"></a>

### 바 아이템, 메뉴, 검색

화면 Composable 안에서 `NativeBarItems`를 선언합니다. 아래 `EditorBar`는 화면의 상태와 콜백을 받아 바 버튼·메뉴 항목·툴바를 함께 구성하는 예제입니다. 실제 예제의 상세 화면에 선언한 바 액션도 확인할 수 있습니다. [Screens.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/Screens.kt)

```kotlin
import androidx.compose.runtime.Composable
import zone.ien.navite.NativeBarButton
import zone.ien.navite.NativeBarItems
import zone.ien.navite.NativeMenuAction

@Composable
fun EditorBar(
    unreadCount: Int,
    canSave: Boolean,
    canDelete: Boolean,
    onOpenNotifications: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    NativeBarItems(
        trailing = listOf(
            NativeBarButton(
                title = "Notifications",
                systemImage = "bell",
                badge = unreadCount,
                onClick = onOpenNotifications,
            ),
            NativeBarButton(
                title = "More",
                systemImage = "ellipsis.circle",
                menu = listOf(
                    NativeMenuAction(
                        title = "Notifications",
                        systemImage = "bell",
                        badge = unreadCount,
                        onClick = onOpenNotifications,
                    ),
                    NativeMenuAction(
                        title = "Delete",
                        systemImage = "trash",
                        destructive = true,
                        enabled = canDelete,
                        onClick = onDelete,
                    ),
                ),
            ),
            NativeBarButton(
                title = "Save",
                systemImage = "checkmark",
                enabled = canSave,
                isPrimary = true,
                onClick = onSave,
            ),
        ),
        toolbar = listOf(
            NativeBarButton("Notifications", systemImage = "bell", onClick = onOpenNotifications),
        ),
    )
}
```

`leading`과 `trailing`은 왼쪽에서 오른쪽 순서이며 네이티브 뒤로 버튼은 유지됩니다. 위 예제는 Save를 마지막에 두어 오른쪽 끝에 표시합니다. `toolbar`는 해당 화면이 맨 위일 때만 표시됩니다. iOS 26 이상의 `NativeTabs`에서는 떠 있는 탭 바가 툴바를 가리고, 탭 바를 숨긴 화면에서는 하단 액세서리가 툴바를 가립니다. 그래서 툴바가 있는 화면은 `nativeScreen(hidesTabBar = true, hidesBottomAccessory = true)`로 탭 바와 액세서리를 숨깁니다. 예제의 Row 5 상세가 이렇게 구성되어 있습니다. 동적 제목은 `NativeBarItems(title = ...)`로 덮어쓸 수 있지만, push 전환 시작부터 필요한 고정 제목은 `nativeScreen(title = ...)`에 둡니다.

`NativeBarItems(toolbar = actions, toolbarSharesBackground = true)`로 iOS 26 이상에서 일반 툴바 버튼을 하나의 Liquid Glass 배경에 묶을 수 있습니다. 버튼 간격을 유지하며 기본값은 분리형입니다. Row 5 상세의 **하단 툴바 배경**에서 **붙이기**와 **분리하기**를 바로 바꿀 수 있습니다.

<a id="bar-button-options"></a>

#### 바 버튼: NativeBarButton

| 속성 | 기본값 | 동작 |
| --- | --- | --- |
| `title` | 필수 | 텍스트. 이미지가 있으면 접근성 레이블 |
| `systemImage` | `null` | iOS SF Symbol 이름 |
| `image` | `null` | Compose `Painter`. 지정하면 `systemImage`보다 우선 |
| `enabled` | `true` | 버튼 활성 상태 |
| `badge` | `0` | `0`: 숨김, 양수: 숫자, 음수: 표시점 |
| `isPrimary` | `false` | UIKit `UIBarButtonItemStyleDone` 강조 스타일. 오른쪽에서 일반 버튼 다음에 배치하면 사이에 간격 추가 |
| `menu` | 빈 목록 | 비어 있지 않으면 버튼 클릭으로 메뉴를 열고 `onClick`은 호출하지 않음 |
| `onClick` | 빈 동작 | 메뉴가 없는 활성 버튼을 눌렀을 때 실행 |

iOS 바 버튼 배지는 시스템 `UIButton`과 배지 뷰를 바 아이템에 넣어 표시합니다. `isPrimary`는 UIKit 바 아이템 스타일이며, 배지를 위해 `customView`를 쓰는 버튼에 같은 강조 배경을 보장하는 옵션은 아닙니다. 위 예제처럼 주요 액션과 배지 버튼을 나누어 사용할 수 있습니다.

네이티브 아이템은 제목·이미지·활성 상태·배지·메뉴 등 모양이 바뀔 때만 다시 만듭니다. 클릭 콜백만 바뀌면 기존 아이템을 유지하면서 최신 동작을 실행합니다.

<a id="menu-items"></a>

#### 메뉴 항목: NativeMenuAction

메뉴 아이템 하나는 `NativeMenuAction`, 메뉴 목록은 `NativeBarButton(menu = listOf(...))`로 선언합니다. iOS에서는 각 항목이 `UIAction`, 목록이 `UIMenu`가 됩니다.

| 속성 | 기본값 | 동작 |
| --- | --- | --- |
| `title` | 필수 | 메뉴 항목 제목 |
| `systemImage` | `null` | iOS SF Symbol 이름 |
| `image` | `null` | Compose `Painter`. 지정하면 `systemImage`보다 우선 |
| `destructive` | `false` | 삭제 등 파괴적 동작을 시스템 스타일로 표시 |
| `enabled` | `true` | `false`이면 비활성으로 표시하고 콜백 실행 차단 |
| `badge` | `0` | `0`: 숨김, 양수: 숫자, 음수: `•`. iOS 메뉴에서는 배지 대신 **부제목**으로 표시 |
| `onClick` | 필수 | 활성 메뉴 항목을 선택했을 때 실행 |

메뉴 항목은 평면 목록이며 하위 메뉴·구분선·선택 상태 API는 제공하지 않습니다. 부모 버튼이 비활성이면 메뉴 동작도 실행되지 않습니다.

<a id="bar-images"></a>

#### 버튼과 메뉴 이미지

`NativeBarButton`과 `NativeMenuAction`의 `image`에 PNG·벡터 리소스는 `painterResource(...)`, `ImageVector`는 `rememberVectorPainter(...)`로 전달합니다. iOS는 종횡비를 유지해 최대 22×22pt로 맞추고 이미지의 알파 모양에 네이티브 tint를 적용합니다. 기존 생성자와 마지막 클릭 람다 호출도 유지됩니다.

```kotlin
NativeBarButton(
    title = "사용자 액션",
    image = painterResource(Res.drawable.my_icon),
) { performAction() }

NativeMenuAction(
    title = "벡터 액션",
    image = rememberVectorPainter(myImageVector),
) { performAction() }
```

`Res.drawable.my_icon`, `myImageVector`, `performAction`은 앱의 리소스·아이콘·동작을 사용합니다.

#### iOS 외 플랫폼에서 그리기

라이브러리는 바 UI를 만들지 않습니다. `NativeNavigationScope.leading`·`trailing`·`toolbar`의 버튼과 `button.menu`의 항목을 앱의 기존 디자인 시스템으로 그립니다. 버튼·항목의 `enabled`, `badge`, `image`, `destructive`, `isPrimary`도 렌더러에서 필요한 형태로 반영합니다. 메뉴가 있는 버튼은 메뉴를 열고, 항목을 선택하면 해당 `NativeMenuAction.onClick`을 호출합니다. SF Symbol은 iOS용이므로 다른 플랫폼의 아이콘은 앱에서 지정합니다.

현재 예제의 Material `TopAppBar`는 제목과 뒤로 버튼만 그립니다. `NativeBarItems`를 화면에 추가하는 것만으로 Android 바에 메뉴가 나타나지는 않습니다. Material 3 앱이면 `DropdownMenu`·`DropdownMenuItem`, 다른 UI 시스템이면 해당 메뉴 컴포넌트를 기존 바의 액션 슬롯에 연결합니다.

<a id="search-field"></a>

#### 검색

검색어와 필터링은 앱이 소유합니다.

```kotlin
var query by rememberSaveable { mutableStateOf("") }
NativeSearchBar(query = query, onQueryChange = { query = it }, placeholder = "Search")
```

iOS는 큰 제목 아래의 `UISearchController`를 사용하며 아래로 스크롤하면 숨기고 지우기·취소 버튼을 제공합니다. iOS 외에서는 `scope.search`를 직접 그립니다. 일반 `NavDisplay` 주변에서 선언을 수집하려면 remember한 `NativeBarState`와 `ProvideNativeBarState(state) { ... }`를 사용합니다.

<a id="뒤로가기-핸들러"></a>
<a id="back-handlers"></a>

### 화면 뒤로가기 핸들러

네이티브 화면 안에서 기존 `NavigationBackHandler`, `NavigationEventHandler`, 구형 `BackHandler`를 사용할 수 있습니다. back이 활성화된 핸들러는 pop 대신 네이티브 버튼과 가장자리 스와이프를 받습니다. forward 전용 핸들러는 네이티브 뒤로가기를 막지 않습니다.

```kotlin
NavigationBackHandler(
    state = rememberNavigationEventState(NavigationEventInfo.None),
    isBackEnabled = hasUnsavedChanges,
    onBackCompleted = { showDiscardDialog = true },
)
```

앱의 미저장 상태와 대화상자 상태를 사용합니다. 뒤로 버튼의 길게 누르기 메뉴로 여러 화면을 pop하면 핸들러를 거치지 않습니다. 핸들러가 받은 스와이프에는 진행·완료·취소 이벤트가 있지만 UIKit 전환 애니메이션은 없으므로 화면이 진행 상태를 직접 표현해야 합니다.

<a id="6-상태-복원-ios-선택"></a>
<a id="restoration"></a>

### 선택적인 iOS 상태 복원

라이브러리는 내비게이션과 엔트리의 `rememberSaveable` 상태(스크롤 위치 포함)를 `NSData`로 직렬화하고 저장은 앱이 담당합니다. `iosMain`에 다음 래퍼를 공개합니다.

```kotlin
fun MainViewController(restoredState: NSData?): UIViewController =
    NativeNavigationViewController(restoredState, stateVersion = 1) { App() }

fun saveNavigationState(controller: UIViewController): NSData? =
    saveNativeNavigationState(controller)
```

`platform.Foundation.NSData`, `platform.UIKit.UIViewController`, 위 두 `zone.ien.navite` API를 import합니다. 빠른 시작의 인자 없는 Swift 브리지 대신 다음 scene 저장 브리지를 사용합니다.

```swift
final class NavigationHolder { var controller: UIViewController? }

struct ComposeView: UIViewControllerRepresentable {
    let restoredState: Data?
    let holder: NavigationHolder

    func makeUIViewController(context: Context) -> UIViewController {
        let controller = MainViewControllerKt.MainViewController(restoredState: restoredState)
        holder.controller = controller
        return controller
    }
    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

struct ContentView: View {
    @SceneStorage("navigationState") private var navigationState: Data?
    @Environment(\.scenePhase) private var scenePhase
    @State private var holder = NavigationHolder()

    var body: some View {
        ComposeView(restoredState: navigationState, holder: holder)
            .ignoresSafeArea()
            .onChange(of: scenePhase) { _, phase in
                // .inactive에서 저장합니다. iOS는 .background 전에 scene 상태를 기록합니다.
                if phase != .active, let controller = holder.controller {
                    navigationState = MainViewControllerKt.saveNavigationState(controller: controller)
                }
            }
    }
}
```

- scene이 `.inactive`가 될 때 저장합니다. `.background`에서만 저장하면 scene 상태 기록보다 늦습니다. `@SceneStorage`는 시스템 종료 뒤 복원하고 사용자 강제 종료 뒤에는 버리며 scene마다 따로 보관합니다. UIKit 앱은 `UIScene.stateRestorationActivity`를 사용할 수 있습니다.
- 라우트 직렬화나 `rememberSaveable`·`rememberNavBackStack` 호출 수·순서가 바뀌면 `stateVersion`(기본값 `0`)을 올립니다. 버전이 다른 데이터는 무시합니다. 호스트의 최초 복원이 실패하면 저장 데이터 없이 재시도하지만, 잘못된 호출 위치에서 우연히 타입이 맞는 경우와 나중의 화면 composition 오류는 이 안전장치가 잡지 못합니다.
- 적합한 saver가 없는 임의 객체나 enum 등 저장할 수 없는 값은 제외하고 로그를 남깁니다. 해당 값은 초기값으로 시작합니다. ViewModel과 화면별 `SavedStateHandle`은 직렬화하지 않습니다.
- 공유 화면도 같은 방식으로 복원하며 항상 선택된 탭 위에 놓입니다.

<a id="요구-사항"></a>
<a id="ios에서-쓰지-않는-것"></a>
<a id="동작-규칙과-한계"></a>
<a id="compatibility"></a>

## 호환성과 한계

다음은 저장소에 설정된 버전입니다. 모든 버전 조합을 지원한다는 의미는 아닙니다.

| 구성 요소 | 설정 |
| --- | --- |
| Kotlin / Compose Multiplatform | 2.5.0 / 1.13.0 |
| Navigation 3 runtime / UI | 1.2.2 / 1.2.0 |
| Lifecycle / Material 3(예제) | 2.11.0 / 1.13.0 |
| AGP / Gradle | 9.4.1 / 9.7.0 |
| Gradle 데몬 / 컴파일 | JetBrains Runtime 25 / JDK 17 툴체인 |
| Android | minSdk 29, compileSdk/targetSdk 37 |
| iOS | 18.2 이상, `iosArm64`·`iosSimulatorArm64`. Liquid Glass는 iOS 26 이상 SDK 빌드 필요 |
| 기타 라이브러리 타깃 | `jvm`, 브라우저 전용 `js`·`wasmJs` |

CI는 JVM·Android host·iOS 시뮬레이터·JS·Wasm 테스트와 Android·Desktop 예제 빌드를 실행합니다. iOS 앱 빌드와 XCUITest는 실행하지 않습니다. [검증 이력](docs/verification.md)에 iOS 18.5·27.2 XCUITest와 Android 수동 검증 기록이 있습니다. 과거 결과이며 현재의 모든 변경을 보증하지 않습니다. 최근 기록(2026-12-20, 좁은 화면의 앱 사이드바 제거)에서는 iOS 27.3(iPhone 17)에서 UI 테스트 39개를 실행했습니다. 31개가 통과하고 3개가 실패했습니다. 2개는 이전부터 실패하던 탭 폭 검사이고, 1개는 테스트 코드를 고친 뒤 통과했습니다. 나머지는 해당 기기나 OS 버전 전용이라 건너뛰었습니다. 18.5 전체 실행은 기기 부하로 끝내지 못했고, 사이드바 UI 테스트만 통과를 확인했습니다.

알려진 제약은 다음과 같습니다.

- iOS 26 이상에서만 적용되는 동작은 그보다 낮은 버전에서 무시되거나 기존 모양으로 표시됩니다. 네이티브 FAB는 iOS 26 이상에서 glass 버튼, 그 아래에서 filled 버튼입니다. `NativeBarSubtitle`은 iOS 26 이상에서 내비게이션 바 부제목, 그 아래에서 `prompt`입니다. `NativeSearchTab`의 `automaticallyActivatesSearch`, `NativeTabs`의 `tabBarMinimizeBehavior`와 `bottomAccessory`는 iOS 26 이상, `prominentTab`과 `prominentTabPlacement`, `tabSidebar`의 `Preferred`는 iOS 27 이상에서만 적용됩니다. `currentNativeFold`는 iOS 27.1 이상에서만 값이 있습니다.
- 직접 만드는 glass 효과(`UIGlassEffect`)는 아직 제공하지 않습니다. 탭 바 최소화와 액세서리는 iPhone에서만 확인했고 iPad에서는 확인하지 않았습니다.
- 탭은 루트에서만 사용합니다. 로그인·메인 흐름은 루트 선언을 바꾸며, 중첩 탭은 지원하지 않습니다.
- 탭 사이드바는 iPad Pro 11, iPhone 17 Pro Max, iPhone Air, iPhone 17, iPhone Duo 시뮬레이터(iOS 27.3)에서, 접힌 곳 정보는 iPhone Duo 시뮬레이터에서 확인했습니다. 앱 사이드바는 iPad Pro 11, iPhone Air, iPhone 17 시뮬레이터(iOS 27.3)와 iPhone 16 시뮬레이터(iOS 18.5)에서 확인했습니다. 실기기와 Stage Manager 창 크기 변화는 확인하지 않았습니다. 목록·상세 분할 화면과 탭 그룹은 지원하지 않습니다.
- iOS는 `otherPlatforms`를 실행하지 않으므로 안의 `NavDisplay` 전환 설정과 `sceneStrategy`는 적용되지 않습니다. [모달](#modals)로 선언하지 않은 엔트리는 push되는 전체 화면입니다. 다이얼로그는 내비게이션 엔트리 대신 화면 내용 안에서 띄웁니다.
- 시트를 스와이프할 때는 시트 맨 위 화면의 뒤로가기 핸들러만 확인합니다. 시트 안에서 push한 화면이 위에 있으면 아래 화면의 핸들러를 거치지 않고 시트 전체가 닫힙니다. 모달은 iPhone에서만 확인했으며 iPad regular 너비의 시트 높이와 위치는 검증하지 않았습니다.
- 이전 화면의 큰 제목이 접힌 상태에서 가장자리 스와이프로 돌아가면, push된 화면의 큰 제목이 인라인 제목과 겹칠 수 있습니다. UIKit 동작이며 큰 제목은 스택 루트에서만 사용하는 것을 권장합니다.
- 같은 content key는 Navigation 3 상태를 공유합니다. 같은 라우트를 두 번 push할 수 있지만 push 횟수만으로 독립 상태가 되지는 않습니다.
- 화면마다 세로 스크롤 컨테이너 하나만 연결하고 중첩 세로 스크롤은 동기화하지 않습니다. Lazy 레이아웃에는 네이티브 스크롤 인디케이터가 없습니다. 컨테이너는 사용자 스크롤을 끌 수 있어야 합니다.
- 네이티브 바 버튼 안의 Compose 커스텀 뷰, 검색 scope·token·별도 검색 결과 컨트롤러는 지원하지 않습니다.
- 실기기, iPad, VoiceOver, 하드웨어 키보드 뒤로가기 전달, Compose 텍스트 필드 포커스·키보드 상호작용, 스크롤 성능은 충분히 검증하지 않았습니다. 화면 전체를 덮는 제스처와 가로 화면의 세밀한 안전 영역도 추가 확인이 필요합니다.

<a id="예제-앱"></a>
<a id="examples"></a>

## 예제 앱

[Navite Example](example)은 Android·Desktop·iOS에서 `App()` 하나를 공유합니다. iOS에서 Home의 Row 4를 열면 탭 바가 사라지고, 상세 화면이 닫힌 뒤 다시 나타납니다. Home에서 당겨서 새로고침하면 Settings 탭의 배지가 갱신됩니다. 상세 화면에서는 전환 중 비활성 버튼과 즐겨찾기 액션을, Settings의 미리보기에서는 네이티브 상단 바 숨김을 확인할 수 있습니다. MY 탭에서는 탭 사이드바 설정을 바꾸거나 앱 사이드바(iPad와 가로로 둔 넓은 iPhone에서 옆 열)를 켜고, 폴더블 iPhone을 반쯤 접었을 때 화면이 접힌 곳을 기준으로 나뉘는 것을 볼 수 있습니다.

```bash
example/run-sample.sh
example/run-sample.sh ios
example/run-sample.sh android
./gradlew :example:desktopApp:run
```

저장소 루트에서 실행합니다. 스크립트가 앱을 빌드·설치·실행합니다. iOS 시뮬레이터는 `IOS_SIM_UDID`, Android 기기는 `ANDROID_SERIAL`, 필요할 때 시작할 에뮬레이터는 `ANDROID_AVD`로 지정합니다. Xcode 27의 iOS 뷰어는 DeviceHub이며 스크립트가 사용 가능한 뷰어를 엽니다. 웹 예제 앱은 없습니다.

<a id="테스트"></a>
<a id="testing"></a>

## 빌드와 테스트

저장소 루트에서 실행합니다. iOS 태스크에는 macOS와 Xcode가 필요합니다. Gradle 데몬은 고정된 JetBrains Runtime 25, 컴파일은 JDK 17을 사용하며 없으면 자동으로 받습니다.

```bash
./gradlew jvmTest
./gradlew testAndroidHostTest
./gradlew iosSimulatorArm64Test
./gradlew jsTest wasmJsTest
./gradlew :example:androidApp:assembleDebug :example:desktopApp:jar
```

```bash
xcrun simctl list devices available
xcodebuild -project example/iosApp/iosApp.xcodeproj -scheme example.iosApp \
  -configuration Debug -destination 'platform=iOS Simulator,name=iPhone 17,OS=27.2' \
  -derivedDataPath build/xcode build
```

```bash
example/iosUITests/run.sh <UDID>
python3 -I example/iosUITests/timeline.py build/ui-tests/<UDID>
```

- 사용 가능한 시뮬레이터 이름·OS 또는 UDID로 바꿉니다. UI 테스트는 앱을 종료하고 재실행하므로 사람이 보는 예제와 별도 시뮬레이터를 사용합니다.
- `example.iosApp` 스킴은 현재 gitignore 대상 `xcuserdata`에 있습니다. 새 클론에서는 위 명령을 쓰기 전에 Xcode에서 스킴을 만들어야 할 수 있습니다.
- UI 하네스는 예제를 빌드·설치하고 별도 Xcode 프로젝트에서 테스트합니다. 결과·앱 로그·주기적인 캡처는 `build/ui-tests/<UDID>/`에 남습니다.
- 웹 테스트는 Node.js가 아닌 헤드리스 브라우저에서 실행합니다. 웹 의존성을 바꾸면 `./gradlew kotlinUpgradeYarnLock kotlinWasmUpgradeYarnLock`을 실행합니다.
- 오래 사용한 시뮬레이터에서 복원 테스트가 `RESTORE none`으로 실패하면 scene 세션 로그를 확인하고 지원 버전의 새 시뮬레이터에서 재검증합니다. 저장소에 시뮬레이터 scene 상태 실패 기록이 있습니다. 검색 테스트도 시뮬레이터 키보드에 따른 실패 기록이 있으므로 [검증 이력](docs/verification.md)을 확인하세요.

<a id="프로젝트-구조"></a>
<a id="structure"></a>

## 프로젝트 구조

```text
.
├── library/
├── example/
│   ├── shared/
│   ├── androidApp/
│   ├── desktopApp/
│   ├── iosApp/
│   ├── iosUITests/
│   └── run-sample.sh
├── gradle/libs.versions.toml
└── .github/workflows/
```

`library`는 배포할 KMP 모듈입니다. `example/shared`에 공통 앱과 정적 `Shared` 프레임워크가 있고 다른 앱 폴더는 플랫폼 진입점입니다. `iosApp`과 `iosUITests`는 Gradle 모듈이 아닌 Xcode 프로젝트입니다. `gradle.yml`은 CI, `publish.yml`은 GitHub Release 생성 시 라이브러리를 Maven Central에 배포하는 워크플로입니다.

<a id="기여"></a>
<a id="contributing"></a>

## 기여와 참고 자료

라이브러리 코드는 `library`, 예제·검증 전용 코드는 `example`에 둡니다. [기여 지침](AGENTS.md) · [아키텍처와 결정 기록](docs/architecture.md) · [빌드와 검증 이력](docs/verification.md)

관련 공식 자료는 다음과 같습니다.

- [JetBrains: Compose Multiplatform 앱의 Liquid Glass](https://kotlinlang.org/docs/multiplatform/ios-liquid-glass.html)
- [KotlinConf 앱 `lg-nav` 브랜치](https://github.com/JetBrains/kotlinconf-app/tree/lg-nav)
- [KotlinConf 네이티브 내비게이션 변경 비교](https://github.com/JetBrains/kotlinconf-app/compare/main...lg-nav)

참고 자료이며 의존성이나 동일한 아키텍처는 아닙니다. 이 라이브러리는 Kotlin/Native에서 UIKit을 제어하고 Kotlin 백스택을 기준으로 삼으며, 지원하는 모든 iOS 버전에서 네이티브 컨트롤러를 사용합니다.

<a id="라이선스"></a>
<a id="license"></a>

## 라이선스

[Apache License 2.0](LICENSE)
