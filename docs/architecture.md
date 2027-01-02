# 프로젝트 아키텍처와 결정 기록

기존 장 번호를 유지한다. 프로젝트 구조와 툴체인은 1–4장, UIKit·Navigation 3 구현은 6장, 설계 결정은 7장, 배포와 참고 자료는 9–10장에 있다.

날짜가 붙은 상태와 검증 결과는 당시의 기록이다. 현재 버전과 동작은 버전 카탈로그와 소스에서 확인한다.

[작업 지침](../AGENTS.md) · [빌드와 테스트 5장, 작업 검증 8장](verification.md)

## 1. 프로젝트 목표

**Navite(나바이트)**는 Compose Multiplatform용 네이티브 내비게이션 라이브러리다. Navigation과 Native를 결합한 이름으로, Native의 철자를 재구성해 `Nav`로 시작한다. 하나의 Kotlin Navigation 3 구조를 유지하면서 각 플랫폼의 내비게이션을 연결한다.

| 플랫폼 | 동작 |
| --- | --- |
| Android | 기존 Compose Navigation 3(`NavDisplay`)와 Material 3 내비게이션을 **그대로** 사용한다. 동작을 바꾸지 않는다. |
| iOS | 실제 Apple 시스템 컴포넌트인 UIKit `UITabBarController`/`UINavigationController`를 Kotlin/Native에서 직접 제어한다(6.1장). 최소 지원 버전인 iOS 18.2부터 모든 버전에서 네이티브 컨트롤러를 쓰고, iOS 26 이상에서는 Liquid Glass가 적용된다. |
| 공통 | 화면 Composable, ViewModel, 비즈니스 로직, Route 정의를 공유한다. |

이 라이브러리의 핵심은 **실제 네이티브 내비게이션 컨트롤러를 Navigation 3 아키텍처와 통합하는 것**이다. iOS처럼 보이는 Compose 컴포넌트로 바꾸거나 UI 스타일만 바꾸는 것은 목표가 아니며, 금지한다.

### iOS 요구사항

1. **하단 내비게이션**: `UITabBarController`를 사용한다. iOS 26 이상에서는 시스템 Liquid Glass 디자인을 지원한다. 탭을 바꿔도 각 탭의 내비게이션 상태를 유지한다. 상세 화면에서는 탭 바 표시 여부를 제어할 수 있어야 한다.
2. **화면 내비게이션**: `UINavigationController`를 사용한다. 다음을 모두 네이티브로 제공한다.
   - 뒤로가기 버튼과 화면 전환 애니메이션
   - 가장자리 스와이프 뒤로가기 제스처
   - 내비게이션 바와 타이틀
   - 필요한 경우 Toolbar
3. **Navigation 3 연동**
   - 기존 Route와 내비게이션 인터페이스를 최대한 재사용한다.
   - push, pop, replace, popTo 요청을 처리한다.
   - 시스템 뒤로가기(버튼, 스와이프)와 Kotlin 내비게이션 상태를 동기화한다.
   - 중복 백스택과 순환 이벤트를 막는다.
   - 딥링크와 상태 복원을 고려한다.

## 2. 현재 상태 (2026-11-17 기준)

다음을 구현했다. 남은 일은 각 장 끝에 정리했다.
- iOS 스크롤 연동(6.5장)
- Navigation 3 연동(6.6장)
- 탑바 액션과 toolbar(6.7장)
- 상태 복원(6.8장)
- 화면 안 뒤로가기 핸들러 연동(6.9장)
- 검색(6.10장)
- 모달: 엔트리 메타데이터로 선언하는 시트와 전체 화면 커버(6.11장)
- 루트 전환: `NativeStack`과 `NativeTabs` 사이 전환(6.6장)
- 공통 선언: `NativeStack`/`NativeTabs`를 commonMain에 두고, 앱의 루트 `App()` 하나를 모든 플랫폼이 쓴다(6.6장)
- 탭 위의 공유 화면: 어느 탭에서든 여는 화면을 `NativeTabs(sharedBackStack)` 하나로 둔다(6.6장)
- 탭 사이드바와 접힌 곳 정보: `NativeTabs(tabSidebar)`, `currentNativeFold()`(6.13장)
- 앱 사이드바: `NativeStack`/`NativeTabs`의 `sidebar`(`NativeSidebar`). 넓은 창에서만 `UISplitViewController` 옆 열로 보이고, 좁은 창에는 없다(6.14장)

- `:library` (패키지 `zone.ien.navite`, Maven 좌표 `zone.ien.navite:navite:<version>`)
  - commonMain 공개 API
    - 스크롤 연동: `rememberNativeScroll(state, background)`, `NativeScroll`, `nativeContentPadding`, `Modifier.nativeScrollExclusion()`
    - 화면 메타데이터: `nativeScreen(...)`(제목 이미지 `titleImage` 포함), 그리고 메타데이터를 읽는 `NavEntry.nativeTitle` 등
    - 모달: `nativeSheet(detents)`, `nativeFullScreenCover()`, `NativeSheetDetent`, `NativePresentation`, `NavEntry.nativePresentation`
    - 바 아이템과 검색: `NativeBarItems`, `NativeBarButton`, `NativeMenuAction`, `NativeSearchBar`, `NativeBarState`, `ProvideNativeBarState`
    - 내비게이션 선언: `NativeStack`, `NativeTabs`(탭 위의 공유 화면 `sharedBackStack` 포함), `NativeTab`, 그리고 iOS가 아닌 플랫폼의 블록이 받는 `NativeNavigationScope`
    - 앱 틀: `NativeNavigationFrame(providers, frame)`, 네이티브 화면 여부 `LocalNativeScreen`
    - 탭 사이드바와 접힌 곳: `NativeTabSidebar`, `currentNativeFold()`, `NativeFold`, `NativeFoldOrientation`, `currentNativeOcclusions()`, `isNativeFoldAvailable`(6.13장)
  - iosMain 공개 API
    - 화면 하나: `ComposeScreenViewController`
    - Navigation 3 앱 전체: `NativeNavigationViewController(restoredState, stateVersion) { ... }`
    - 상태 복원: `saveNativeNavigationState(controller)`
- `:example:shared`
  - Material 3 + Navigation 3 앱에 라이브러리를 연결하는 최소 예제다. Home·Settings 두 탭이 각각 백스택을 가지며 `DetailRoute(id)`를 연다.
  - `App()`이 `rememberNavBackStack`, 탭 선택 상태, `entryProvider`와 기존 `Scaffold`·`NavDisplay`를 직접 선언한다. 별도 내비게이션 상태 홀더를 두지 않는다.
  - 도입 접점은 `NativeTabs`, 엔트리의 `nativeScreen` metadata, `NativeNavigationFrame`의 테마·`NativeScrollContent`, 화면의 스크롤·여백 연결이다. `App.kt`의 `추가:` 주석으로 구분한다.
  - Settings 탭에서 메모 시트(`NoteRoute`, 시트 안에서 `RecipientRoute` push, 작성 중 뒤로가기 가드, 하단 툴바)와 소개 전체 화면 커버(`WelcomeRoute`)를 연다. Android·Desktop은 `Modals.kt`의 `NativeSheetSceneStrategy`로 시트를 바텀시트로 띄운다.
  - Settings 탭의 채팅 화면(`ChatRoute`, `Chat.kt`)은 역방향 메시지 목록 아래에 입력창을 둔다. 탭 바와 미니 플레이어를 숨긴다. iOS에서는 입력창을 `NativeBottomBar`로 선언한다(6.5장 화면 아래 입력창). 목록을 누르거나 키보드까지 끌어내리면 키보드가 내려간다. Android·Desktop은 목록 아래에 입력창을 직접 두고 `navigationBarsPadding().imePadding()`을 붙인다. `App.kt`의 `NavDisplay`가 Scaffold 여백을 소비한다.
  - Settings 탭의 탭 바 실험 화면(`TabBarPlaygroundRoute`, `TabBarPlayground.kt`)은 탭 바를 숨기지 않은 채 역방향·일반 목록을 스크롤하면서 `tabBarMinimizeBehavior`, `prominentTab`, `prominentTabPlacement`, `tabSidebar`, `bottomAccessory`와 `NativeBottomBar`의 `accessory`, `cornerRadius`를 바꾼다. 값은 `App.kt`가 가지므로 화면을 나가도 유지된다(입력창 설정은 화면 상태).
  - Home 탭의 Row 5 상세(`toolbarDetailId`)는 하단 툴바(메모 빼기, 메모 비우기)를 선언하고 탭 바를 숨긴다. 이 화면은 `nativeScreen(hidesBottomAccessory = true)`로 미니 플레이어 액세서리를 빼고(6.7장, 6.12장), Android·Desktop은 `App.kt`의 `Scaffold`가 툴바를 탭 바 위에 그린다.
  - Home 화면의 오른쪽 바 버튼(`NativeBarItems(trailing)`)으로 탭 바 모양을 비교한다. 검색 탭 분리·연결은 `prominentTab`을 2와 `null` 사이에서 바꾼다(iOS 27 이상에서만 모양이 바뀐다). 미니 플레이어 버튼은 미니 플레이어를 끄고 켠다. 앱 상태(`showsMiniPlayer`)로 `bottomAccessory`를 `null`로 넘기거나 되돌리고, iOS 18의 Settings 대체 UI도 함께 따른다. 끄면 탭 묶음이 탭 내용 폭으로 줄어든다(6.12장 **탭 묶음의 폭**). Android·Desktop은 `App.kt`의 `TopAppBar`가 화면의 `trailing`을 텍스트 버튼으로 그린다.
  - MY 탭 첫 화면(`Profile.kt`)은 탭 사이드바 설정(`None`, `Adaptable`, `Preferred`, 처음 값 `Preferred`)을 바꾸고, 접힌 곳 상태와 가림 영역 수를 보인다. 반쯤 접힌 폴더블 iPhone에서 접힌 곳이 콘텐츠 영역 안에 있으면 두 영역으로 나눈다(6.13장). Android·Desktop은 "접힌 곳 정보 없음"을 보이고 `tabSidebar` 값을 쓰지 않는다. 같은 화면에서 앱 사이드바(보관함 목록, `Sidebar.kt`)를 켜고 끈다. "Home 탭을 왼쪽에 분리"를 켜면 검색 탭을 빼고 Home을 강조해 `prominentTabPlacement = Leading`으로 둔다(탭 사이드바 `None`에서만 바뀐다). 켜면 내비게이션 바 왼쪽 버튼과 화면의 보기·숨기기 버튼으로 보이고 숨긴다. Android·Desktop은 `SidebarDrawer`가 Material 3 `ModalNavigationDrawer`로 그린다(6.14장).
  - 로그인·공유 화면·메뉴·제목 이미지 등 선택 기능의 데모는 포함하지 않는다. 라이브러리 API는 그대로 제공한다.
- `example/iosApp`: SwiftUI `App` → `UIViewControllerRepresentable` → `MainViewController()` 구조다. `MainViewController()`는 `NativeNavigationViewController { App() }`를 반환한다. 선택적인 프로세스 간 상태 복원이나 추적 코드는 넣지 않는다.
- `example/iosUITests`: 예제 앱을 실제 터치로 검증하는 XCUITest 프로젝트다(5장).
- `example/run-sample.sh`: 예제 앱을 iOS 시뮬레이터와 Android 에뮬레이터에 설치하고 실행한다. 사람이 직접 만져 보는 용도다(5장).

템플릿 교체(2026-11-13 완료)
- 이름: `rootProject.name`, group, namespace, artifactId, 패키지, `pom`
- 소스: Fibonacci 소스와 테스트를 지웠다.
- `linuxX64` 타깃: 제거했다.
- 문서: README를 다시 썼다.
- 아직 남은 것: 템플릿 README가 쓰던 `images/` 폴더는 지우지 않았다.

## 3. 저장소 구조

```
.
├── library/                 # 배포 대상 KMP 라이브러리 (Maven Central, com.vanniktech.maven.publish)
├── example/
│   ├── shared/              # 공유 Compose UI. :library에 의존하고 iOS용 static framework `Shared`를 만든다
│   ├── androidApp/          # Android 진입점 (MainActivity → App())
│   ├── desktopApp/          # Desktop(JVM) 진입점
│   ├── iosApp/              # Xcode 프로젝트 (Gradle 모듈이 아니다)
│   ├── iosUITests/          # 예제 앱용 XCUITest 프로젝트와 실행 스크립트 (run.sh, timeline.py)
│   └── run-sample.sh        # 예제 앱을 시뮬레이터/에뮬레이터에 설치·실행 (수동 확인용)
├── gradle/libs.versions.toml
└── .github/workflows/       # gradle.yml(CI), publish.yml(릴리스 시 Maven Central 배포)
```

- iOS 앱은 Xcode 빌드 단계 `Compile Kotlin Framework`에서 `./gradlew :example:shared:embedAndSignAppleFrameworkForXcode`를 호출해 `Shared` 프레임워크를 만든다.
- 라이브러리 코드는 `library/`에, 데모·검증용 코드는 `example/`에 둔다. 예제에만 필요한 코드를 라이브러리에 넣지 않는다.

## 4. 버전과 툴체인

| 항목 | 버전 | 위치 |
| --- | --- | --- |
| Kotlin | 2.4.21 | `gradle/libs.versions.toml` |
| Compose Multiplatform | 1.12.2 | 〃 |
| Compose Material3 | 1.12.0-alpha03 | 〃 |
| AGP | 9.3.1 | 〃 (Kotlin 2.4.2x가 완전히 지원하는 범위: 8.5.2–9.3.1) |
| Gradle | 9.7.0 | `gradle/wrapper/gradle-wrapper.properties` |
| AndroidX Lifecycle (JetBrains) | 2.11.0 | `gradle/libs.versions.toml` |
| Android compileSdk / targetSdk / minSdk | 37 / 37 / 29 | 〃 |
| Gradle daemon JVM | JetBrains Runtime 25 | `gradle/gradle-daemon-jvm.properties` |
| 컴파일 툴체인 | JDK 17 (`jvmToolchain(17)`) | 각 `build.gradle.kts` |
| Kotlin/Native iOS SDK 바인딩 | iOS 26.4 SDK | Kotlin 2.4.21 배포본의 `konan.properties` |
| 최소 지원 iOS (라이브러리, 예제 앱 Deployment Target) | 18.2 | `example/iosApp/iosApp.xcodeproj` |

- 버전은 반드시 `gradle/libs.versions.toml`에 둔다. `build.gradle.kts`에 버전 문자열을 직접 쓰지 않는다.
- AGP나 Gradle을 올릴 때는 `libs.versions.toml` 상단 주석에 적힌 Kotlin Gradle plugin 호환 범위를 지킨다.

### Navigation 3 의존성

모두 `gradle/libs.versions.toml`에 있다.

- 라이브러리
  - commonMain: `androidx.navigation3:navigation3-runtime:1.2.0`를 `api`로 둔다. Google이 모든 KMP 타깃용으로 배포한다.
  - iosMain: 호스트 composition의 owner를 위해 lifecycle-runtime-compose, lifecycle-viewmodel-compose(2.11.0), savedstate-compose(1.4.0)를 쓴다.
- 예제
  - `org.jetbrains.androidx.navigation3:navigation3-ui:1.2.0`(`NavDisplay`)
  - `org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-navigation3:2.11.0`
  - kotlinx-serialization 플러그인(`@Serializable` 라우트용)
- 라이브러리는 `navigation3-ui`에 의존하지 않는다. iOS는 `NavDisplay`를 쓰지 않고, Android UI는 앱이 직접 그린다. 앱은 `NativeStack`/`NativeTabs`의 블록에서 decorated 엔트리를 받아 `NavDisplay(entries, onBack = onBack)`를 부른다.

### 타깃 제약

- 라이브러리는 Compose(runtime, foundation, ui)에 의존한다. 타깃은 android, jvm, iosArm64, iosSimulatorArm64, js, wasmJs다.
- `linuxX64`는 Compose가 지원하지 않아 제거했다. CI 매트릭스와 README에서도 뺐다.
- 웹(js, wasmJs) 타깃은 브라우저 전용이다.
  - Compose UI의 Skiko 런타임은 Node.js에서 불러올 수 없다. 그래서 `nodejs()`를 쓰지 않는다.
  - Compose 플러그인 검사(CMP-4906) 때문에 `binaries.executable()`을 선언한다.
- 웹 의존성이 바뀌면 `kotlin-js-store/yarn.lock` 갱신이 필요하다. `./gradlew kotlinUpgradeYarnLock kotlinWasmUpgradeYarnLock`을 실행한다.

## 6. 아키텍처 방향

### 6.1 iOS 구현 방식: UIKit (결정)

iOS 내비게이션은 **UIKit `UITabBarController`와 탭마다 하나씩 둔 `UINavigationController`로 구현하고, 모두 `iosMain`의 Kotlin/Native 코드로 제어한다.** 라이브러리에는 Swift 코드를 두지 않는다(7장).

**앱과의 연결 방식**
- 라이브러리는 Kotlin에서 루트 `UIViewController`(탭 컨트롤러)를 만들어 반환한다.
- SwiftUI 앱은 지금 예제처럼 `UIViewControllerRepresentable` 하나로 이 컨트롤러를 붙인다. UIKit 앱은 `window.rootViewController`에 넣는다.
- 라이브러리 사용자가 내비게이션용 Swift 코드를 추가로 작성하거나 복사할 필요가 없어야 한다.

**SwiftUI 대신 UIKit을 고른 이유**
- **배포**: KMP 라이브러리는 klib으로 배포된다. SwiftUI 코드를 넣으려면 다음 중 하나가 필요한데, 모두 비용이 크다.
  - 사용자가 Swift 파일을 복사한다.
  - 별도 Swift Package로 배포한다. 이 경우 Swift 코드가 앱마다 이름이 다른 Kotlin 프레임워크(`Shared` 등)를 import해야 해서, 패키지가 혼자서는 컴파일되지 않는다.
  - Swift를 static library로 빌드해 cinterop으로 klib에 넣는다.

  UIKit 방식은 klib 하나로 끝난다.
- **백스택의 주인**: Kotlin 백스택(Navigation 3)을 주인으로 두는 구조(6.3장)를 `setViewControllers`로 바로 반영할 수 있다. SwiftUI는 Kotlin 상태를 Swift `@Observable` 모델로 옮기는 연결 코드가 더 필요하다.
- **네이티브 동작**: `TabView`와 `NavigationStack`도 같은 시스템 탭 바와 내비게이션 바를 쓴다. 뒤로 버튼, 전환 애니메이션, 가장자리 스와이프, Liquid Glass 자동 적용은 두 방식이 같다.
- **SwiftUI 전용 기능**: SwiftUI 쪽 이점으로 꼽히는 `.tabBarMinimizeBehavior` 같은 iOS 26 기능은 UIKit에도 같은 API(`UITabBarController.tabBarMinimizeBehavior` 등)가 있다. 도입할 때는 6.4장의 버전 처리 규칙을 따른다.

**감수하는 비용과 대응**
- SwiftUI의 path 바인딩이 대신해 주던 일을 직접 구현해야 한다. 백스택 diff, 스와이프 도중 취소 처리, 전환 중 들어온 요청의 대기열이 여기에 해당한다. 이 로직은 UIKit에 의존하지 않는 순수 Kotlin으로 분리하고 `commonTest`로 검증한다(8장).
- Kotlin/Native로 UIKit 클래스를 상속하거나 delegate를 작성하는 코드는 Swift보다 장황하다. 상속은 꼭 필요한 곳에만 쓴다.

**UIKit 구현 지침**
- 화면은 엔트리마다 `ComposeUIViewController`를 하나씩 두고, 엔트리 고유 키와 컨트롤러를 매핑해 재사용한다.
- 상세 화면의 탭 바 숨김은 `UITabBarController.setTabBarHidden(_:animated:)`로 처리한다. 하단 탭 바는 순수 UIKit의 `hidesBottomBarWhenPushed`와 같은 모양으로 전환한다(27.3, 18.5 대조군 녹화, 7장 2026-12-17).
  - iOS 26 이상: 탭 바는 제자리에서 전환과 함께 페이드되고, 탭 바 액세서리도 전환을 따라 움직인다(6.12장 **push와 pop**). 나타나는 화면의 `viewWillAppear`에서 전환의 alongside 애니메이션으로 `setTabBarHidden(_, animated: true)`를 부른다. 다음 main queue 턴에 등록하면 UIKit이 탭 바와 액세서리를 전환이 끝난 뒤에야 바꾼다. 두 화면의 안전 영역은 UIKit이 전환 중 유지하므로 전환용 탭 바를 쓰지 않는다.
  - iOS 26 미만: 탭 바가 그 탭 바를 보이는 화면과 함께 움직인다. push는 실제 탭 바를 바로 숨기고 나가는 화면에, pop은 돌아오는 화면에 현재 UIKit 탭 항목으로 만든 비대화형 탭 바를 붙인다. 전환을 마치면 실제 탭 바로 교체한다. 탭 바를 붙인 화면은 전환 중 하단 안전 영역을 `additionalSafeAreaInsets`로 유지한다.
  - 전환을 취소하면 현재 화면에 맞춰 탭 바 표시 상태를 복원한다. iPad의 상단 탭 바는 UIKit 표시 애니메이션을 사용한다.
- 타이틀은 `navigationItem.title`, toolbar는 `navigationItem`의 bar button item 또는 `toolbarItems`로 구성한다. 버튼 동작은 selector 대신 `UIAction` 클로저로 연결한다.
- 네이티브에서 시작된 pop(뒤로 버튼, 스와이프)은 `UINavigationControllerDelegate`의 `navigationController(_:didShow:animated:)`에서 감지한다. 인터랙티브 전환은 `transitionCoordinator`로 완료 여부를 확인한다.
- 최소 지원 버전이 18.2이므로 iOS 18에서 추가된 UIKit API(`UITab`, `UITabGroup`, `UITabBarController.tabs`)는 쓸 수 있다. `NativeTabs`는 `UITabBarController.tabs`(`UITab`, 검색 탭은 `UISearchTab`)로 탭을 만든다(7장 2026-12-16).
  - 이 방식에서 `UITabBarController.viewControllers`는 `null`이다. 탭의 화면은 `UITab.viewController`와 `selectedViewController`로 찾는다.
  - Kotlin/Native에서 Objective-C 객체를 `===`로 비교하면 같은 객체도 다르다고 나올 수 있다. `UITab`과 컨트롤러는 `==`(`isEqual:`)로 비교한다.

**구현에 필요한 확인된 사실**
- Kotlin 2.4.21과 2.5.0의 `platform.UIKit` 바인딩은 iOS 26.4 SDK에서 생성됐다. 바인딩에는 `UITabBarController.tabBarMinimizeBehavior`, `bottomAccessory`, `UIGlassEffect` 같은 iOS 26 API도 들어 있다. 이 API들은 6.4장 규칙에 따라 `Ios26.kt`에서만 부른다. Kotlin 2.5.0 바인딩으로는 iOS 27 API인 `UITabBarController.prominentTabIdentifier`도 컴파일된다(2026-12-16 확인).
- Kotlin에는 Swift의 `#available`이 없다. 컴파일러는 18.2보다 나중에 나온 API 호출을 막아 주지 않으므로, UIKit API를 쓸 때마다 SDK 헤더나 Apple 문서에서 도입 버전을 확인한다. 같은 클래스 안에서도 속성마다 도입 버전이 다를 수 있다. 예: `UITab`은 iOS 18.0이지만 `UITab.selectedImage`는 26.1이다.

**참고한 공식 구현 (SwiftUI 기반)**
- JetBrains 공식 가이드와 KotlinConf `lg-nav` 브랜치(10장 참고)는 같은 구조의 SwiftUI 셸을 사용한다.
  - `TabView` 안에 탭마다 `NavigationStack(path:)`을 둔다. Swift 코디네이터(`@Observable`)가 상세 화면 경로를 소유한다.
  - 탭 루트마다 `ComposeUIViewController`를 하나 두고, 그 안에서 `NavDisplay`를 실행한다. `snapshotFlow`로 백스택을 관찰하다가 루트 너머의 엔트리를 `onNavigate` 콜백으로 Swift에 넘기고, 자기 백스택은 루트까지 잘라낸다.
  - 상세 화면마다 새 `ComposeUIViewController`를 만든다. Swift는 `RouteWrapper`(UUID로 식별)로 같은 Route의 중복 push를 구분한다.
  - 가이드는 Kotlin `expect`/`actual` 코디네이터가 `UITabBarController`와 `UINavigationController`를 제어하는 UIKit 대안도 언급하지만, 구현 예시는 없다.
- KotlinConf `lg-nav`의 다음 한계는 이 라이브러리에서 그대로 따라 하지 않는다.
  - 상세 화면이 `NavEntry`/`entryProvider`를 거치지 않는다. 별도의 `when(route)` 디스패처(`ScreenContent`)로 화면을 다시 매핑하고, NavEntry decorator(saveable state, ViewModel store)도 적용하지 않는다.
  - 상세 화면 스택이 Swift 메모리에만 있어 상태 복원과 딥링크로 스택을 재구성할 수 없다. 스와이프 뒤로가기도 Kotlin에 전달되지 않는다.
  - 상세 화면에서 탭 바를 숨기는 처리가 없다.
  - 타이틀을 Route 프로퍼티에 넣는 방식이라, `data object` Route를 `data class`로 바꿔야 한다.
  - Compose 화면마다 `LocalUseNativeNavigation`을 확인해 자체 헤더, 뒤로 버튼, 하단 바를 숨겨야 한다.
  - iOS 26 미만에서는 네이티브 내비게이션을 쓰지 않고 기존 Compose 내비게이션으로 대체한다. 이 라이브러리는 iOS 26 미만에서도 네이티브 컨트롤러를 쓴다(7장).

### 6.2 계층 분리 원칙

- `commonMain`: 플랫폼 중립 공개 API를 둔다. 예: Route(`NavKey`), 내비게이터 인터페이스(push, pop, replace, popTo, 탭 선택), 엔트리 메타데이터(타이틀, 탭 바 표시 여부, toolbar 항목), 내비게이션 선언(`NativeStack`, `NativeTabs`).
- `androidMain`(그리고 jvm, web): 기존 Navigation 3 `NavDisplay`와 Material 3 구성을 그대로 통과시킨다. 공통 `NativeStack`/`NativeTabs`는 앱이 넘긴 블록을 실행할 뿐이다. 라이브러리가 Android UI를 새로 정의하거나 바꾸지 않는다.
- `iosMain`: Navigation 3 상태와 `UITabBarController`/`UINavigationController`를 잇는 어댑터를 Kotlin으로 둔다. 라이브러리에는 Swift 코드를 두지 않는다.
- 화면 Composable과 앱의 루트 Composable(`App()`)은 한 번만 작성한다. 플랫폼별로 복제하지 않는다. 플랫폼마다 다른 것은 진입점 한 줄과, iOS가 아닌 플랫폼에서만 실행되는 블록(앱의 Material 구성)이다.
- 기존 Route, Navigator, NavEntry, 백스택 관리 방식은 최소한으로 바꾼다. 전면 교체하지 않는다.

### 6.3 상태 동기화 규칙

어떤 구현 방식을 고르더라도 지킨다.

1. **단일 진실 공급원**: 백스택의 주인을 Kotlin과 네이티브 중 하나로 정하고 문서화한다. 양쪽이 각자 독립된 상태를 갖지 않게 한다. 딥링크, 상태 복원, Android와의 공유를 고려하면 Kotlin 백스택(Navigation 3)을 주인으로 두는 쪽이 기본값이다. 다르게 정했다면 7장에 이유를 남긴다.
2. **순환 방지**: Kotlin에서 네이티브로 변경을 적용하는 동안 발생한 delegate 콜백을 Kotlin에 다시 보내지 않는다. 네이티브 이벤트로 Kotlin 상태를 맞춘 뒤에는 그 변경을 네이티브에 다시 명령하지 않는다. 상태를 맞추는 diff는 멱등이어야 한다. 이미 일치하면 아무 일도 하지 않는다.
3. **중복 방지**: 엔트리를 Route의 동등성이 아니라 엔트리 고유 키로 식별한다. 같은 Route를 두 번 push할 수 있어야 하고, 컨트롤러 매핑이 엉키면 안 된다.
4. **인터랙티브 pop**: 가장자리 스와이프는 취소될 수 있다. 전환이 끝나기 전에는 Kotlin 상태를 바꾸지 않는다. 완료가 확정된 시점(예: `navigationController(_:didShow:animated:)`)에만 반영한다.
5. **전환 중 요청**: 전환 애니메이션이 진행 중일 때 들어온 요청은 큐에 쌓거나 합친다. 여러 단계가 한꺼번에 바뀌면 `setViewControllers(_:animated:)`처럼 한 번에 적용한다.
6. **생명주기와 상태**: 엔트리마다 `ViewModelStoreOwner`와 saved state를 유지한다. 엔트리가 백스택에서 실제로 제거될 때만 정리한다. 탭 전환이나 일시적인 화면 가림에서는 정리하지 않는다.
7. **스레드와 메모리**: UIKit 호출은 메인 스레드에서만 한다. `UINavigationController.delegate`처럼 weak로 잡히는 객체는 Kotlin 쪽에서 강한 참조를 유지한다. Kotlin/Native와 Objective-C 사이의 참조 순환(클로저, delegate)을 만들지 않는다.

### 6.4 iOS 버전 처리

- **내비게이션의 기본 경로는 하나다.** 탭, 스택, 화면 전환, 스크롤 연동은 iOS 18.2에서 쓸 수 있는 API로 만들고, 지원하는 모든 버전에서 같은 코드 경로로 동작한다. iOS 26 미만에서도 Compose 내비게이션으로 대체하지 않는다.
- **18.2보다 나중에 나온 UIKit API는 `Ios26.kt`에서만 부른다** (2026-12-16 결정, 7장).
  - Kotlin/Native에는 Swift `#available` 같은 컴파일 검사가 없다. 바인딩이 iOS 27.0 SDK(Kotlin 2.5.0)로 만들어져 iOS 26·27 API도 컴파일되지만, iOS 18에서 그 셀렉터를 부르면 `unrecognized selector`로 크래시가 난다.
  - 바인딩보다 나중 SDK의 API(iOS 27.1의 reserved region)는 Kotlin에서 보이지 않는다. 이런 API도 `Ios26.kt`에서 버전을 확인한 뒤 Objective-C 런타임(`objc_msgSend`, KVC)으로 부른다(6.13장).
  - 그래서 OS 버전 확인(`isIos26` 등)과 이런 API 호출을 `iosMain`의 `Ios26.kt` 한 파일에 둔다. 다른 파일은 `Ios26.kt`의 함수만 부르고 OS 버전을 직접 비교하지 않는다. 버전 비교가 흩어지지 않고, iOS 18.x에서 확인할 범위가 이 파일로 좁혀진다.
  - **18.2보다 나중에 나온 클래스는 Kotlin에서 클래스로 참조하지 않는다.** 생성자 호출, `is`/`as` 검사, companion, 클래스 리터럴이 여기에 해당한다. Kotlin/Native는 이런 참조의 클래스 기호(`_OBJC_CLASS_$_...`)를 강하게 링크한다. 그래서 그 코드를 실행하지 않아도 iOS 18에서는 dyld가 실행 즉시 앱을 종료한다(`Symbol not found: _OBJC_CLASS_$_UITabAccessory`, 18.5 실측, 7장 2026-12-17). 그런 클래스의 메서드와 속성은 셀렉터 호출이라 버전 확인만 하면 된다. 객체를 만들어야 하면 `Ios26.kt`의 `tabAccessoryIfAvailable`처럼 Objective-C 런타임(`NSClassFromString`, `objc_msgSend`)으로 만든다. 검증은 연결한 바이너리의 `nm -u`에 해당 기호가 없는지 보고, iOS 18.x 시뮬레이터에서 실행하는 방법으로 한다. 18.0에 나온 `UITab`, `UISearchTab`은 해당하지 않는다.
- **공개 API는 OS 버전과 상관없이 선언한다.** iOS 26 전용 옵션은 그보다 낮은 버전에서 조용히 무시하고, KDoc에 적용 버전("iOS 26 이상에서만 적용")을 적는다.
  - 대체 UI가 필요한 기능은 `isXxxAvailable`을 함께 제공해 앱이 대체 UI를 고르게 한다. 라이브러리는 대체 모양을 직접 그리지 않는다.
  - iOS가 아닌 플랫폼에는 같은 선언을 `NativeNavigationScope`로 넘긴다. 라이브러리는 그 플랫폼의 UI를 그리지 않는다(6.2장).
- iOS 26 이상: 앱을 iOS 26 SDK 이상으로 빌드하면 시스템 바(`UITabBar`, `UINavigationBar`, `UIToolbar`)에 Liquid Glass가 자동 적용된다. 앱이 `UIDesignRequiresCompatibility`로 이를 끈 경우는 예외다. 라이브러리는 커스텀 배경이나 appearance 설정으로 이를 덮어쓰지 않는다.
- iOS 18.2 이상 26 미만: 같은 네이티브 컨트롤러가 기존 디자인으로 동작한다. iOS 26 전용 옵션은 적용되지 않는다.
- 지금 iOS 26 이상에서만 다르게 동작하는 것(`Ios26.kt`)
  - 네이티브 FAB(`NativeFloatingActionButton`): iOS 26 이상은 glass 버튼(`prominentGlassButtonConfiguration`), 그 아래는 filled 버튼이다.
  - 화면 부제목(`NativeBarSubtitle`): iOS 26 이상은 `navigationItem.subtitle`, 그 아래는 `prompt`다.
  - 바의 텍스트 라벨(`NativeBarLeadingLabel`): iOS 26 이상에서 `hidesSharedBackground`로 공유 glass 배경을 끈다.
  - 탭 선택 이미지: iOS 26.1 이상은 `UITab.selectedImage`, 그 아래는 탭 화면의 `tabBarItem.selectedImage`다. 두 경우 모두 탭 바에 반영된다(18.5, 27.3 확인).
  - 검색 탭의 `automaticallyActivatesSearch`(`NativeSearchTab`): iOS 26 이상에서만 적용한다.
  - 강조 탭(`NativeTabs`의 `prominentTab`): iOS 27 이상에서 `prominentTabIdentifier`로 적용한다. 화면에 보이는 탭 바는 호출하는 동안 잠깐 숨긴 채 애니메이션 없이 바꾼다(6.10장 **강조 탭 변경**). `prominentTabPlacement`가 `Leading`이면 탭 바 앞쪽에 둔다(6.10장 **강조 탭 왼쪽 배치**).
  - 탭 바 최소화(`NativeTabs`의 `tabBarMinimizeBehavior`)와 탭 바 액세서리(`bottomAccessory`): iOS 26 이상에서만 적용한다(6.12장). 앱은 `isNativeBottomAccessoryAvailable`로 대체 UI를 고른다.
  - push·pop 중 하단 탭 바: iOS 26 이상은 제자리에서 전환과 함께 바꾸고, 그 아래는 탭 바를 보이는 화면에 전환용 탭 바를 붙인다(6.1장).
  - 탭 사이드바(`NativeTabs`의 `tabSidebar`): `mode`는 iOS 18 API라 모든 버전에 적용한다. `Preferred`의 `sidebar.preferredPlacement`는 iOS 27 이상에서만 적용한다(6.13장).
  - 접힌 곳 정보(`currentNativeFold`, `currentNativeOcclusions`): iOS 27.1 이상에서만 값이 있다. 앱은 `isNativeFoldAvailable`로 확인한다(6.13장).
- 아직 도입하지 않은 iOS 26 기능: 직접 만드는 glass 효과(`UIGlassEffect`). 도입할 때 위 규칙을 따르고 7장에 기록한다.
- 최소 지원 버전은 iOS 18.2다. 라이브러리 klib에는 배포 타깃이 따로 없어 빌드가 새 API 사용을 막지 못한다. 예제 앱의 Deployment Target(18.2)과 iOS 18.x 시뮬레이터 실행으로 이를 검증한다. 18.2보다 나중에 나온 API를 `Ios26.kt` 밖에서 부르지 않았는지도 함께 확인한다.
- 특정 플랫폼이나 OS 버전에서 지원하지 않는 기능을 지원하는 것처럼 가정하지 않는다. 지원하지 않는 기능은 문서에 명시하거나 명확하게 동작을 생략한다.

### 6.5 탑바와 스크롤 연동

iOS에서는 탑바 전체가 시스템 `UINavigationBar`다. Compose는 바 아래 콘텐츠만 그린다.

- **탑바 구성**
  - 뒤로가기는 `UINavigationController`가 만든다.
  - 타이틀은 `navigationItem.title`, 액션은 SF Symbol을 쓴 `UIBarButtonItem`과 `UIMenu`로 구성한다.
  - 화면 Composable 안에 Material `TopAppBar`를 직접 그리지 않는다. 탑바 정보는 엔트리 메타데이터(`nativeScreen(...)`, 6.6장)로 선언한다.
    - iOS에서는 라이브러리가 `navigationItem`으로 그린다.
    - Android에서는 앱이 `nativeTitle` 등을 읽어 자기 Material 3 `TopAppBar`에 쓴다. 라이브러리는 Android UI를 그리지 않는다(6.2장).
  - 액션 아이콘은 플랫폼별로 지정한다. Android는 `ImageVector`, iOS는 SF Symbol 이름이다.

**확인된 UIKit 제약** (2026-11-13, iOS 27.2와 18.5 시뮬레이터)
- 큰 타이틀이 접히는 동작, 바 배경 전환(iOS 18), scroll edge effect(iOS 26 이상)는 모두 화면의 content scroll view를 보고 동작한다. Compose에는 UIKit이 추적할 `UIScrollView`가 없다.
- 프로그램으로 `contentOffset`만 바꾸면 큰 타이틀이 연속으로 접히지 않는다. 순수 UIKit 스크롤 뷰로 한 대조 실험에서도 같았다. 레이아웃 시점에 펼침과 접힘 둘 중 하나로만 바뀐다.
- `isDragging()`/`isTracking()`을 override해 드래그 상태를 위장해도 연속으로 접히지 않는다. UIKit은 스크롤 뷰의 실제 pan 제스처 경로를 쓴다.

**방식: proxy `UIScrollView`가 세로 스크롤을 소유한다**
- **구조**
  - 화면 컨트롤러의 루트 뷰를 proxy `UIScrollView`로 두고 `setContentScrollView`로 등록한다.
  - Compose 뷰(`ComposeUIViewController.view`)는 proxy의 subview로 두고 viewport에 고정한다. 고무줄 overscroll 중에만 가장자리에 붙여 함께 움직인다.
- **스크롤 처리**
  - 세로 스크롤 제스처와 물리 동작(감속, 바운스, 상태 바 탭)은 proxy가 처리한다. 화면의 주 리스트는 `userScrollEnabled = false`로 두고, proxy offset을 delta로 받아 `dispatchRawDelta`로 따라간다.
  - `LazyColumn(reverseLayout = true)`에서는 Compose 목록의 시작점을 UIKit의 아래쪽에 대응시킨다. 전체 높이를 재계산하면 아래쪽 경계까지의 거리를 유지해 현재 항목이 밀리지 않게 한다. 이때 위치는 `contentOffset`에 대입한다. `setContentOffset(_:animated: false)`는 진행 중인 관성을 멈추고, 관성이 남은 채 다시 잡은 목록을 보정한 만큼 튀게 한다(순수 UIKit도 같음, 27.3 실측). 상태 바를 탭하면 Compose가 마지막 항목의 위쪽 끝까지 이동하고 proxy가 그 위치를 따라간다.
  - Compose 쪽 사용자 스크롤은 반드시 꺼야 한다(`NativeScroll.userScrollEnabled`).
    - 켜 두면 Compose의 드래그 감지가 터치를 가져가 proxy pan이 시작되지 않는다.
    - 그러면 바는 Compose 스크롤을 따라 접히지만(프로그램 이동), 맨 위로 돌아와도 큰 타이틀이 다시 펼쳐지지 않는다. 2026-11-14 Hotpot의 라이선스 목록과 설정 화면에서 발견했다.
  - `userScrollEnabled`를 받지 않는 컨테이너(서드파티 리스트, 스크롤을 내장한 설정 화면 등)는 그대로 쓸 수 없다.
    - 스크롤을 끌 수 있는 컨테이너로 직접 그린다. 예: 컨테이너에 scroll state를 넘기지 않고 바깥에 `verticalScroll(state, enabled = nativeScroll.userScrollEnabled)`를 단다.
    - 상위 `nestedScroll`로 사용자 스크롤만 소비해 막는 방법은 실험에서 실패했다. 드래그 감지가 여전히 터치를 가져가 리스트가 아예 움직이지 않았다.
  - Compose가 스스로 스크롤하면 같은 delta로 proxy를 옮긴다. 대표적인 경우가 `animateScrollToItem`과 `bringIntoView`이고, `isScrollInProgress`가 켜져 있거나 proxy가 보낸 delta가 없는데 위치가 바뀐 경우로 판별한다. proxy가 애니메이션 중일 때는 덮어쓰지 않는다.
- **여백과 끝 처리**
  - 콘텐츠 여백은 `WindowInsets`가 아니라 proxy의 `adjustedContentInset`을 쓴다. 큰 타이틀이 접히는 동안 이 값이 프레임마다 바뀐다.
  - 끝까지 남은 거리를 알면 `contentSize`를 정확히 둔다. 네이티브 최대 offset이 Compose의 끝과 같아져서, 감속이 끝에 닿으면 UIKit이 보통 스크롤 뷰처럼 바운스한다.
    - `ScrollState`는 처음부터 안다(`maxValue - value`).
    - 리스트와 그리드는 마지막 아이템이 배치되면 안다(마지막 아이템 끝 + `afterContentPadding` − `viewportEndOffset`). staggered 그리드는 아이템을 가장 짧은 줄에 넣으므로, 마지막 아이템이 배치되면 그보다 아래에서 시작하는 아이템이 없다.
    - 끝을 모르는 동안은 `contentSize`를 넉넉히(화면 3배 이상) 두고 줄이지 않는다.
    - 끝을 넘는 이동(바운스)은 Compose에 보내지 않는다. 바운스는 `NativeScrollContent`로 감싼 Scaffold 콘텐츠 영역만 움직이고, 화면 루트와 고정 바는 뷰포트에 유지한다. 중첩 Scaffold는 안쪽 콘텐츠 영역이 바운스를 소유하므로, 바깥 RootWrapper가 내부 화면의 CTA까지 움직이지 않는다. Compose 스크롤 위치는 끝에 그대로 있다.
  - 이전 방식은 `canScrollForward == false`가 된 프레임에야 `contentSize`를 실제 끝으로 줄였다. 2026-11-14 Hotpot에서 "바닥에서 끊긴다"는 보고가 있어 프레임 추적 로그로 확인했다.
    - 바운스가 되돌아오는 동안 Compose가 끝에서 2pt쯤 떨어지면 `canScrollForward`가 다시 `true`가 되어 `contentSize`가 커졌다.
    - 다음 프레임에 다시 줄면서 UIKit이 offset을 한 번에 잘라 냈다(약 77pt). 바운스가 도중에 끊겼다.
    - 예제 `testBottomEdge` 한 번에 이런 왕복이 28번, offset 잘림이 27번 있었다. 고친 뒤에는 각각 2번(처음 표시와 끝 도달)과 0번이다.
    - 고친 뒤 화면 이동량은 끝에 닿을 때 프레임당 41 → 36 → 24 → 16 → 9 → 4pt로 줄고, 넘어간 만큼 부드럽게 되돌아온다. Hotpot의 설정 탭(`ScrollState`)과 라이선스 목록(`LazyColumn`)을 녹화로 분석한 결과도 같았다.
  - 가로 pan은 proxy가 시작하지 않고 Compose(LazyRow, pager, slider)에 넘긴다.
- **구현 위치** (`library/src`, 패키지 `zone.ien.navite`)
  - `commonMain/NativeScroll.kt`: 공개 API `rememberNativeScroll(LazyListState | LazyGridState | LazyStaggeredGridState | ScrollState)`, `NativeScroll(userScrollEnabled, contentPadding)`, `nativeContentPadding()`가 있다. 플랫폼 호스트 인터페이스 `NativeScrollHost`는 `LocalNativeScrollHost`로 제공된다. 호스트가 없으면 아무 일도 하지 않으므로 Android 동작은 바뀌지 않는다.
  - `commonMain/ScrollSync.kt`: 네이티브 offset과 Compose 위치 사이의 판단 로직이다. UIKit에 의존하지 않으며 `commonTest`에서 테스트한다.
  - `commonMain/ScrollPosition.kt`: 레이아웃마다 위치를 기록한다. 두 레이아웃 사이의 실제 이동량은 양쪽에 모두 보이는 같은 key의 아이템으로 계산한다. `dispatchRawDelta`가 보고하는 소비량은 리스트 끝에서 실제와 다를 수 있어서 쓰지 않는다.
    - 리스트, 그리드, staggered 그리드는 모두 `LazyLayoutSnapshot`(보이는 아이템의 key와 세로 offset)으로 기록한다. 그래서 이동량 계산은 하나다.
    - 절대 위치는 0번 아이템이 보이는 동안만 정확하다(큰 타이틀이 접히는 범위). 그 밖에서는 추정값이다. 리스트는 평균 아이템 높이, 그리드는 평균 행 높이, staggered 그리드는 평균 아이템 높이 × (index / lane 수)로 추정한다.
  - `iosMain/ScrollProxy.kt`: proxy `UIScrollView`다. 연결된 리스트가 없으면 스크롤하지 않는다.
  - `iosMain/ComposeScreenViewController.kt`: 공개 팩토리다. proxy를 루트 뷰로 두고 Compose를 호스팅한다.

**실제 터치로 검증한 결과** (XCUITest, iOS 27.2와 18.5 모두 통과. 프로토타입과 라이브러리 버전 `ComposeScreenViewController` + `rememberNativeScroll(LazyListState)`를 각각 확인했다.)
- 드래그하는 동안 큰 타이틀이 연속으로 접힌다. 손을 떼면 네이티브처럼 펼침이나 접힘으로 스냅된다.
- 플링하면 네이티브 감속으로 스크롤되고 인라인 바로 바뀐다. 바 배경은 iOS 18에서 블러와 구분선으로 바뀌고, iOS 26 이상에서는 scroll edge effect가 적용된다.
- 상태 바를 탭하면 맨 위로 스크롤되고 큰 타이틀이 다시 펼쳐진다.
- 맨 위에서 당기면 큰 타이틀이 늘어나고 고무줄처럼 늘어난다. 리스트 끝에서도 바운스한다.
- `animateScrollToItem`으로 Compose가 스크롤하면 바도 함께 접히고 펼쳐진다.
- 가로 스와이프(LazyRow)와 행 탭이 정상 동작한다.
- 검증 하네스는 `example/iosUITests`(`ScrollUITests`)에 있다(5장). `animateScrollToItem` 검증에 쓴 `-autoScroll` 단계는 예제가 내비게이션 앱으로 바뀌면서 빠졌다.

**아직 확인하지 않은 것과 한계**
- 실기기, iPad, 성능(접히는 동안 매 프레임 바뀌는 padding으로 인한 재측정)
- 가로 화면은 회전, push, pop이 동작하는 것만 확인했다(`ScrollUITests.testLandscape`). 노치 쪽 좌우 여백이 맞는지는 눈으로만 보았다.
- VoiceOver 스크롤과 키보드 포커스 이동
- 세로 드래그를 따라가면서 포인터 이벤트를 소비하지 않는 Compose 콘텐츠(위치만 읽는 그리기 영역 등)는 proxy pan과 충돌한다.
  - `detectVerticalDragGestures`나 `detectDragGesturesAfterLongPress`처럼 드래그를 소비하는 제스처는 제외하지 않아도 화면이 스크롤되지 않는다(27.3과 18.5 실측, 2026-12-31).
  - 해당 요소에 `Modifier.nativeScrollExclusion()`을 붙이면, 그 안에서 시작한 pan은 proxy가 시작하지 않고 Compose에 넘긴다.
  - proxy에 붙인 보조 recognizer의 delegate가 첫 터치를 받을 때 Compose 뷰의 좌표로 제외 여부를 기록한다. 보조 recognizer는 터치를 받지 않고, proxy는 팬을 시작할 때 기록한 값을 쓴다. 팬을 인식한 위치로 판정하면 손가락이 인식 거리를 움직이는 동안 제외 영역의 경계를 넘을 수 있다.
  - 예제 서명 화면(`SignatureRoute`)과 `ScrollUITests.testDraggingInAnExcludedAreaDoesNotScrollThePage`로 확인한다. 서명란 안의 드래그는 획만 긋고 화면은 그대로이며, 서명란 밖이나 제외를 끈 서명란의 드래그는 화면을 스크롤한다.
  - 바텀시트처럼 화면 전체를 덮는 제스처는 아직 확인하지 않았다.
- 화면당 주 세로 스크롤 하나만 연동한다. 그 안에 중첩된 세로 스크롤은 연동하지 않는다.
- 소프트웨어 키보드
  - 키보드가 화면을 가리는 만큼 proxy의 `contentInset.bottom`을 늘린다(`KeyboardInset.kt`). `UITableViewController`가 하는 일이며, 일반 스크롤 뷰는 하지 않는다. 그래서 가려진 내용을 키보드 위로 스크롤할 수 있다(`SearchUITests`).
  - 이 inset은 키보드 알림의 최종 위치를 바로 쓴다. 키보드 프레임은 화면 좌표에서 viewport와 비교한다. 키보드가 화면 하단에 닿고 viewport 너비를 덮을 때만 키보드가 가린 높이를 하단 inset에 반영한다.
  - Compose 콘텐츠 여백의 키보드 부분은 이 inset이 아니라 CMP의 `ime` 여백을 쓴다(2026-12-18). CMP는 키보드 알림의 duration과 curve로 더미 뷰를 애니메이션하고 매 프레임 진행률을 읽으므로, 이 값은 키보드와 함께 움직인다. 그래서 콘텐츠 아래에 고정한 입력창이 키보드를 타고 오르내린다(예제 채팅 화면, `ChatUITests`).
    - 이전에는 여백이 알림 시점에 최종값으로 바뀌었다. 27.3 녹화에서 입력창은 한 프레임에 294pt 올라갔고, 키보드는 약 330ms에 걸쳐 따라왔다.
    - 화면이 보이는 동안(`KeyboardInset.start`부터 `stop`까지)만 따른다. 마지막 키보드 변경이 모달에 가려진 동안 왔으면 그 키보드는 모달의 것이므로 따르지 않는다(`KeyboardInset.follows`).
    - 플로팅 키보드가 떠 있을 때는 CMP의 `ime` 여백도 하단 여백에 반영하지 않는다. 플로팅 상태를 무시하는 UIKit `keyboardLayoutGuide`와 같은 위치에 입력창과 콘텐츠 하단을 유지한다.
  - CMP의 포커스 이동(`onFocusBehavior = FocusableAboveKeyboard`, `OffsetToFocusedRect`)과 겹치지 않는다. CMP는 포커스된 필드가 `ime` 여백에 가려질 때만 화면을 민다. 입력창은 같은 프레임의 같은 `ime` 값만큼 올라가 있으므로 가려지지 않는다. 27.3과 18.5에서 내비게이션 바와 목록이 제자리에 있고, 입력창이 키보드(제안 막대 포함) 바로 위에 놓이는 것을 확인했다(`ChatUITests`).
  - 키보드가 내려갈 때 입력창은 키보드보다 약 65ms 늦게 출발한다. 목록을 눌러 포커스를 놓은 뒤 Compose의 첫 프레임이 늦게 나오기 때문이다. 이 변경 전에도 같은 지점에서 120ms 동안 멈춰 있다가 한 번에 내려갔다(27.3 녹화).
  - 역방향 목록(채팅)에서는 키보드 inset이 바뀌어도 아래에서의 거리를 유지한다(`ScrollProxy.setBottomContentInset`). UIKit은 inset이 줄면 setter 안에서 범위를 넘은 offset을 당기고, 새 adjusted inset은 그 뒤에 알린다. 이전에는 이 이동이 예전 최대 offset으로 계산되어 Compose로 넘어가, 키보드를 내리면 목록이 키보드 높이(27.3: 294pt)만큼 밀려 최신 메시지가 입력창 아래로 사라졌다. 일반 목록은 UIKit 콘텐츠처럼 이 이동을 따라간다(`ScrollProxyTest`).
  - 끌어내려 닫기(`keyboardDismissMode = .interactive`)는 `NativeBottomBar`를 선언한 화면에서만 켠다. 다른 화면은 끈다.
- 화면 아래 입력창(`NativeBottomBar`, 2026-12-18, `BottomBar.kt`)
  - 화면이 선언한 내용을 UIKit 바에 그린다. 바 배경은 iOS 26 이상에서 Liquid Glass(`UIGlassEffect`, `Ios26.kt`에서 런타임으로 생성), 그 아래에서는 시스템 바 재질(`UIBlurEffect`의 `systemChromeMaterial`)이다. 내용은 배경 위의 투명한 `ComposeUIView`(별도 composition)에 그린다.
    - Compose는 화면 전체를 Metal 레이어 한 장에 그린다. 자기 아래 화면을 샘플링하는 유리는 화면의 Compose 뷰와 바의 Compose 뷰 사이에 있는 UIKit 뷰여야 한다.
  - 바는 `keyboardLayoutGuide`(`usesBottomSafeArea = false`) 위, 그리고 키보드가 없을 때의 화면 하단 여백(홈 인디케이터, 탭 바, 툴바) 위 중 낮은 자리에 둔다. UIKit이 키보드와 함께 옮기므로 끌어내려 닫는 동안에도 손가락을 따라간다.
  - 바는 proxy 스크롤 뷰 안에 있다. 스크롤 뷰는 안전 영역을 콘텐츠 inset으로 가져가므로 하위 뷰의 안전 영역은 0이다. 27.3에서 `keyboardLayoutGuide`는 처음에는 홈 인디케이터(34pt)를 반영했지만, 키보드를 한 번 내린 뒤에는 화면 끝을 썼다. 그래서 하단·좌우 여백은 화면이 계산해 넘긴다(`ScreenBottomBar.setInsets`).
  - 바의 호스트 뷰는 Compose 뷰와 같은 곳에서 같은 frame으로 viewport에 고정한다(`ScrollProxy.pinnedOverlay`).
    - 키보드 알림 안에서 바꾼 inset은 offset 변화를 키보드 애니메이션으로 움직인다.
    - `frameLayoutGuide` 제약으로 고정했을 때는 호스트만 다음 레이아웃에서 애니메이션 없이 옮겨졌다. 그래서 키보드를 올릴 때 바가 늦었고, 끌어내려 닫은 뒤에는 키보드 높이(294pt)만큼 튀었다가 내려왔다(27.3 녹화).
  - 화면 콘텐츠 여백과 스크롤 범위에 바 높이를 더한다. 콘텐츠는 바 뒤까지 그려지고 유리 너머로 보인다.
  - 바 composition의 CompositionLocal은 세 겹으로 준다.
    1. 선언 위치의 값 전체(테마 등)
    2. 바 뷰 자신의 플랫폼 값(포커스, 텍스트 입력, 창)
    3. 선언 위치의 레이아웃 방향과 엔트리의 ViewModel 저장소, lifecycle, saveable 레지스트리, 뒤로가기 dispatcher
    - 2를 빼고 화면 값을 그대로 쓰면 텍스트 필드가 화면 composition의 텍스트 입력에 연결된다.
  - 포커스는 바 composition의 것이다. 화면의 `LocalFocusManager.clearFocus()`는 바의 입력도 끝낸다(`endEditing`). CMP는 텍스트 입력 뷰가 resign될 때 포커스를 놓는다.
  - 모달이 화면을 가린 동안 온 키보드는 따르지 않는다. `KeyboardInset.follows`가 키보드 제약을 끈다.
    - 이 값은 화면 뷰가 로드되기 전에도 바뀐다. 바의 뷰가 한 계층에 들어간 뒤(`install`)에 제약을 켠다. 먼저 켜면 UIKit이 `NSGenericException`으로 종료한다(18.5 `StackCoordinatorTest`).
  - 내용 높이는 바 composition이 잰다(`onSizeChanged`). 줄이 늘면 다음 프레임에 바가 커진다.
  - 배경 모서리는 `layer.cornerRadius`다. 선언한 `cornerRadius`(pt)를 쓰고, 없으면 24pt를 쓴다. 어느 쪽이든 배경 높이의 절반을 넘지 않는다(기본값은 높이 48pt 이하에서 캡슐). 선언이 바뀔 때와 바가 배치될 때 다시 적용한다. iOS 26의 유리도 이 값을 따른다. 18.x의 블러는 `clipsToBounds`로 모서리를 자른다.
  - 액세서리(`accessory`, 2026-12-29)는 같은 바 뷰 안에서 입력창 배경보다 8pt 위에 놓인 두 번째 배경이다. 자기 `ComposeUIView`를 가지며, 처음 선언할 때 만들고 빠지면 숨긴다. 바 뷰의 높이가 두 배경을 모두 담으므로 키보드 추적, 콘텐츠 여백, 스크롤 제외 영역은 그대로 바 뷰 기준이다. 제외 영역은 바의 크기뿐 아니라 창 위치가 바뀔 때도 갱신한다(`hostLaidOut`). 모서리는 늘 기본값이다.
  - 탭 바가 액세서리와 함께 줄거나 펼쳐지면 바도 UIKit의 애니메이션 안에서 움직인다(2026-12-30).
    - UIKit은 안전 영역(27.3: 하단 139pt ↔ 83pt)을 자기 애니메이션 안에서 한 번에 바꾸고, 화면 레이아웃은 그 뒤에 한다. 레이아웃에서만 배치하면 바가 한 프레임에 56pt 튄다. 순수 UIKit에서 `safeAreaLayoutGuide`에 붙인 뷰도 같다(27.3 실측).
    - 그래서 애니메이션 안에서 불리는 `scrollViewDidChangeAdjustedContentInset`에서 바를 배치한다(`ComposeScreenController.movesWithSafeArea`).
    - push·pop·회전과 탭 바를 숨긴 화면은 레이아웃에서 배치한다. 탭 바를 숨긴 화면은 pop을 취소할 때 UIKit이 한 프레임 동안 다른 안전 영역을 거치므로 제외한다.
    - 접힐 때 UIKit이 액세서리를 바보다 늦게, 다른 곡선으로 움직여 입력창 아래쪽과 약 50~100ms 동안 5~13pt 겹친다. 이 곡선은 공개 API로 얻을 수 없다.
  - 이때 Compose 하단 여백도 같은 애니메이션을 따른다(2026-12-30, `ScrollProxy.kt`의 `BottomInsetAnimation`). 이전에는 한 번에 바뀌어 역방향 목록이 한 프레임에 56pt 옮겨졌다(27.3).
    - 숨긴 뷰를 UIKit의 애니메이션으로 옮기고, 프레임마다 표시 위치를 읽어 여백에 남은 거리를 더한다. 지속 시간, 곡선, 높이를 가정하지 않는다. 스크롤 범위는 최종 inset을 바로 쓴다.
    - 일반 목록의 끝이 배치된 상태에서 여백이 늘 때는 콘텐츠가 움직이지 않으므로 한 번에 바꾼다. 매 프레임 바꾸면 당김과 튕김이 끊긴다.
    - push·pop, 회전과 창 크기 변경(`viewWillTransitionToSize`), 탭 바를 숨긴 화면은 레이아웃에서 한 번에 바꾼다.
    - 목록 끝을 당기거나 튕기는 중에 여백이 바뀌면 한 프레임 이동이 남는다(27.3: 약 50~123pt, 이전 약 100~121pt).
  - 접근성 좌표: Compose Multiplatform은 접근성 요소의 frame을 semantics 동기화 때 창 좌표로 계산해 둔다. 바가 키보드를 따라 UIKit 레이아웃으로 움직이면 Compose 쪽 변화가 없어 좌표가 이전 자리에 남는다(27.3에서 보내기 버튼이 실제 y 480인데 774로 보고돼 XCUITest가 누르지 못했다).
    - 호스트 뷰의 `layoutSubviews`에서 바의 창 y가 바뀌면 상태 값을 올리고, 바 내용의 semantics 속성(`NaviteBottomBarWindowPosition`)이 그 값을 읽어 Compose가 접근성 트리를 다시 동기화하게 한다.
  - 측정(27.3 녹화, 보내기 버튼과 키보드 윗변)
    - 올릴 때: 처음에 바가 최대 20pt 앞섰다가 약 150ms 안에 맞춰진다.
    - 탭해서 내릴 때: 바로 출발하고, 가장 빠른 구간에서 최대 30pt 뒤진다.
    - 끌어내리는 동안: 1프레임 안쪽 차이로 따라간다.
  - 확인하지 않은 것: VoiceOver, iPad, 가로 화면, 시트 안 화면, 바의 내용이 커질 때 한 프레임 잘림, 키보드가 있는 채로 push·pop.
- 상태 연결은 `LazyListState`, `LazyGridState`, `LazyStaggeredGridState`, `ScrollState`를 지원한다.
  - `ScrollState`는 Detail 화면에서 실제 터치로 확인했다(`GestureUITests`).
  - 그리드 두 종류는 Gallery 탭에서 실제 터치로 확인했다(`GridUITests`). 드래그하는 동안 큰 타이틀이 연속으로 접히고(106 → 86pt), 플링, 끝 바운스, 상태 바 탭, 타일 탭 후 Detail에서 돌아오기가 동작한다.
  - 세로 방향만 지원한다. `LazyRow`, `LazyHorizontalGrid`, `LazyHorizontalStaggeredGrid`의 state를 넘기면 안 된다. 가로 스크롤은 연결하지 않아도 Compose가 그대로 처리한다.
- Lazy 레이아웃(리스트, 그리드)의 전체 길이를 몰라 네이티브 스크롤 인디케이터는 끄고 있다.
- overscroll로 드러나는 영역은 `rememberNativeScroll(state, background = ...)`로 지정한 색이다. 지정하지 않으면 `systemBackgroundColor`다.
- 탭 바가 아래쪽 끝에서 배경을 바꾸는 전환(iOS 18)은 탭 바를 붙인 뒤 확인한다.
- 리스트 끝에서 멈추는 위치가 플링할 때마다 1~2px(1pt 미만) 달라진다. 눈에 보이는 문제는 없지만 원인은 아직 확인하지 않았다.

### 6.6 Navigation 3 연동 (iOS)

**구조**
- **호스트 composition**: `NativeNavigationViewController { ... }`의 content는 UI가 없는 composition에서 실행된다(`HostComposition.kt`).
  - 자체 `Recomposer`와 frame clock으로 메인 스레드에서 돈다. Molecule과 같은 방식이다.
  - 여기서 앱의 공통 `App()`이 실행된다. 백스택을 만들고(`rememberNavBackStack`), `NativeStack`이나 `NativeTabs`를 호출한다. 그러면 탭마다 `rememberDecoratedNavEntries`가 엔트리를 만든다.
  - Lifecycle(RESUMED), ViewModelStoreOwner, SavedStateRegistryOwner, SaveableStateRegistry를 제공한다. 그래서 `rememberNavBackStack`, `rememberSaveableStateHolderNavEntryDecorator`, `rememberViewModelStoreNavEntryDecorator`가 그대로 동작한다.
  - 숨긴 Compose 뷰를 두는 방식은 쓰지 않았다. 크기가 0인 뷰가 렌더링과 재구성을 계속하는지 보장할 수 없기 때문이다.
- **엔트리 하나 = 네이티브 화면 하나**(`EntryScreen`): 엔트리마다 `ComposeScreenController`(6.5장 proxy 포함)를 둔다. 호스트에서 decorator가 적용된 엔트리의 `Content()`를 그 화면의 composition에서 그린다.
  - Navigation 3는 "백스택에서 빠졌고 `Content()`가 composition을 떠남"을 일반 Kotlin 집합과 `DisposableEffect`로 추적한다. 그래서 다른 composition에서 그려도 decorator의 `onPop`(saveable state 제거, ViewModelStore clear)이 올바르게 호출된다(소스 확인: `DecoratedNavEntries.kt`).
  - 화면이 스택에서 제거되면 내용을 composition에서 내린다.
    - 앱이 애니메이션으로 pop하면 전환이 끝난 뒤에 내린다(`StackCoordinator.retire`). `NavDisplay`가 나가는 엔트리를 애니메이션 동안 그리는 것과 같다.
    - window를 떠난 화면의 composition은 다시 그려지지 않는다. 그래서 내용을 내리라는 상태 변경은 CMP가 그 scene을 dispose할 때(아래 CMP 동작, 최대 약 0.5초) 실제로 반영된다.
- **화면 메타데이터**: `nativeScreen(title, largeTitle, hidesTabBar, titleImage)`를 엔트리 metadata에 넣는다. 그러면 `navigationItem.title`, `largeTitleDisplayMode`, 탭 바 숨김 상태, `titleView`(6.7장 제목 이미지)가 적용된다. 키별로 다른 값이 필요하면 `entry<K>(metadata = { key -> ... })`를 쓴다.
  - 제목은 push 전에 정해져야 전환과 함께 보인다. 화면 상태와 무관한 제목은 metadata로 선언한다(6.7장 제목의 적용 시점).

**탭 이미지**: `NativeTab(image, selectedImage)`는 Compose `Painter`를 받는다. 호스트에서 기존 이미지 변환기로 최대 25×25pt의 UIKit template 이미지로 준비해 `UITab.image`와 선택 이미지(6.4장)에 전달한다. `preservesImageColors = true`이면 기본 이미지와 선택 이미지를 모두 원본 색상으로 전달한다. 기본 이미지는 SF Symbols보다 우선하며, 선택 이미지를 생략하면 UIKit이 기본 이미지를 사용한다. 기존 SF Symbols 생성자와 trailing `onBack` 호출은 유지한다. `selectionAnimation`의 프레임도 같은 방식으로 미리 변환한다. 탭이 새로 선택되면 기본 UIKit 탭의 선택 이미지에 프레임을 차례로 전달한다. 완료하거나 다른 탭으로 이동하면 선택 이미지를 복원하고 동작 줄이기에서는 재생을 건너뛴다.

**공통 선언** (commonMain `NativeNavigation.kt`)
- `NativeStack`, `NativeTabs`, `NativeTab`은 commonMain에 있다. 그래서 앱은 루트 Composable(`App()`)을 하나만 쓴다. iOS 진입점은 `NativeNavigationViewController { App() }`, Android는 `setContent { App() }`이다.
- 두 함수는 먼저 `rememberDecoratedNavEntries`로 엔트리를 만든다. `NativeTabs`는 탭마다 따로 만든다(`key(index)`). 그다음 플랫폼에 따라 나뉜다.
  - **iOS**: 루트 컨트롤러가 호스트 composition에 `LocalNativeNavigationHost`를 제공한다. 엔트리를 그 호스트(`RootNavigationHost`)에 넘기면 아래 동기화가 시작된다. 마지막 블록(`otherPlatforms`)은 실행하지 않으므로 `App()`은 iOS에서 UI를 내보내지 않는다.
  - **그 밖의 플랫폼**: 호스트가 없으면 `NativeBarState`를 제공하고 블록을 실행한다. 블록의 receiver(`NativeNavigationScope`)는 보이는 백스택의 엔트리(`entries`, 나눠 쓰는 `tabEntries`·`sharedEntries`), `onBack`, `canGoBack`, 제목(`NativeBarItems` 제목, 없으면 metadata 제목), 바 아이템, 검색, 탭, `tabBarVisible`을 준다. 앱은 이것으로 Material 구성과 `NavDisplay(entries, onBack = onBack)`를 그린다.
  - iOS에서 호스트 없이 호출하면 예외를 던진다(`usesNativeNavigation`, 플랫폼별 `actual`). iOS에서 Compose로 대신 그리는 경로를 두지 않는다(6.4장).
- Android도 탭마다 `rememberDecoratedNavEntries`를 따로 두므로, 탭을 바꿔도 다른 탭 엔트리가 백스택에 남아 상태(`rememberSaveable`, ViewModel)가 유지된다. Navigation 3의 여러 백스택 샘플(`MultipleBackStackSample`)과 같은 방식이다.
- `tabBarVisible`은 UIKit `hidesBottomBarWhenPushed`처럼 선택된 탭에서 push된 화면(루트 제외) 중 하나라도 `hidesTabBar`면 `false`다. iOS에서 루트 화면의 `hidesTabBar`가 어떻게 동작하는지는 확인하지 않았다(예제에는 그런 루트가 없다).
- **앱 틀** (commonMain `NativeNavigationFrame.kt`): 앱이 지금 `NavDisplay`를 감싸는 것(테마, DI `CompositionLocalProvider`, 루트 Scaffold)을 `NativeNavigationFrame(providers, frame) { ... }`에 넘긴다.
  - iOS가 아닌 플랫폼: `providers { frame { content } }`. 앱 전체를 한 번 감싼다.
  - iOS 호스트: `providers`만 호스트에 씌우고(상태 홀더, 알림창이 본다), `providers { frame { ... } }`를 각 화면에 씌운다. 화면에는 가장 바깥 엔트리 decorator로 들어간다(`rememberFramedDecorators`). iOS 화면은 composition이 따로 있어 호스트에서 감싼 값이 닿지 않기 때문이다.
  - `providers`는 UI를 내보내면 안 된다(호스트에서도 실행된다). `frame`은 화면 안에서만 실행되므로 UI를 둬도 된다.
  - `frame` 등 화면 안의 코드는 `LocalNativeScreen.current`(iOS 네이티브 화면에서 `true`)로 플랫폼별 처리를 한다. 예: 화면별 Compose 탑바 숨김, Android에서만 `imePadding()`.
  - 호스트 composition은 `LocalUIViewController`(루트 컨트롤러)와 `LocalDensity`(`UIScreen.mainScreen.scale`)를 기본으로 제공한다. 그래서 공통 코드의 adaptive 알림창과 `stringResource`가 호스트에서 그대로 동작한다.
  - 엔트리 decorator로 화면마다 테마를 씌우는 방식도 그대로 쓸 수 있다.
  - 예제는 테마를 decorator로 옮기면서 iOS 화면에도 `MaterialTheme`이 적용됐다. 그 전에는 iOS 화면에 테마가 없어 기본 글자 스타일이 Android(`bodyLarge`, 16sp/24sp)와 달랐다(`TextStyle.Default`). 그래서 Home 행 높이가 52pt로 커졌고, `ScrollUITests.testLandscape`는 가로 화면에서 아래로 밀린 Row 2 대신 Row 0을 누르도록 바꿨다.
- **함정: 저장 값을 `SideEffect`로 복사하는 상태 홀더.** 예제 `rememberAppNavigation()`은 `signedIn`, `selectedTab`을 `SideEffect`로 `rememberSaveable` 값에 복사했다. `SideEffect`는 호출한 scope가 recompose될 때만 실행된다.
  - 이전 iOS 진입 람다는 `navigation.signedIn`을 직접 읽어 함께 recompose됐다. `App()`으로 옮긴 뒤에는 그 값을 `App()` 안에서만 읽어 진입 람다가 recompose되지 않았다. 그래서 로그아웃 상태가 저장되지 않았다(`RestorationUITests.testRestoreSignedOut` 실패, iOS 27.2).
  - 상태 홀더가 `rememberSaveable`의 `MutableState`를 직접 들게 고쳤다(`var signedIn by signedInState`). 앱에도 같은 방식을 권한다.

**동기화** (`StackCoordinator.kt`, 6.3장 규칙 적용)
- **Kotlin → UIKit**: 현재 화면과 목표 엔트리를 `contentKey` 기준으로 앞에서부터 비교한다(`StackUpdate.kt`, 순수 함수, `commonTest`).
  - 하나를 push하면 `pushViewController`, 뒤가 잘리면 `popToViewController`, 그 밖에는 `setViewControllers`를 쓴다. replace와 딥링크는 `setViewControllers`에 해당한다.
  - 입력이 같으면 아무 일도 하지 않는다.
  - 첫 적용은 애니메이션 없이 한다.
- **UIKit → Kotlin**: 뒤로 버튼, 가장자리 스와이프, 뒤로 버튼 길게 누르기 메뉴, 탭 재탭으로 UIKit이 pop하면 `didShow`에서 사라진 화면 수만큼 `onBack()`을 호출한다.
  - 인터랙티브 pop 중에는 UIKit의 `viewControllers`가 잠시 줄어들지만, `didShow` 전에는 반영하지 않는다. 취소된 스와이프가 상태를 바꾸지 않는 이유다(실측으로 확인).
- **전환 중 요청**: `transitionCoordinator`가 있으면 적용을 미루고, `didShow`에서 최신 목표를 적용한다. 전환 중 목표의 content key 목록이나 공유 화면 경계가 바뀌면 새 Kotlin 백스택을 우선하고, 이전 네이티브 pop의 콜백으로 새 스택을 다시 줄이지 않는다. 메타데이터만 바뀐 경우에는 네이티브 pop을 그대로 반영한다.
- **탭**: `UITabBarControllerDelegate`의 `didSelectTab`은 `onTabSelected`로, Kotlin의 `selectedTab`은 `UITabBarController.selectedTab`으로 반영한다. 둘 다 멱등이다.
  - UIKit은 실행할 때 처음 보이는 탭과, iOS 18에서는 앱이 코드로 고른 탭도 delegate로 알린다. 앱이 이미 고른 탭이면 `onTabSelected`로 전달하지 않는다(`TabsLayoutTest`, 18.5에서 확인).
  - 선택되지 않은 탭의 내비게이션 컨트롤러 뷰는 그 탭이 화면에 나올 때까지 로드하지 않는다. iOS 18은 화면에 나오기 전에 로드된 내비게이션 뷰의 바를 인라인으로 배치해, 그 탭의 큰 제목이 접힌 채 시작한다(18.5 실측). 강조색은 로드된 뷰와 바·툴바에만 넣고, 나중에 로드되는 뷰는 루트의 tint를 상속한다.

**탭 위의 공유 화면** (`NativeTabs(sharedBackStack, onSharedBack)`)
- 어느 탭에서든 여는 화면(프로필, 편집 화면 등)을 백스택 하나에 둔다. 탭 화면 전체를 바깥 `NavDisplay`로 덮던 앱(Hotpot)이 그 백스택을 그대로 쓰게 하려고 만들었다. 비어 있어도 된다.
- **의미**: 공유 화면은 항상 선택된 탭 위에 있고, 항상 탭 바를 숨긴다(metadata와 무관). 그래서 공유 화면이 보이는 동안 사용자는 탭을 바꿀 수 없다.
  - 앱이 그동안 `selectedTab`을 바꾸면 공유 화면이 새 탭으로 옮겨 간다. 탭 재탭은 탭 바가 숨겨져 있어 일어나지 않는다.
  - 공유 화면이 늘 선택된 탭에 붙으므로 상태 복원에 따로 저장할 값이 없다. 백스택은 앱의 `rememberNavBackStack`이 복원한다.
- **iOS** (`TabsLayout`, `StackCoordinator`)
  - 선택된 탭의 목표 스택은 그 탭 엔트리 뒤에 공유 엔트리를 붙인 것이다. 나머지 탭에는 붙이지 않는다. diff와 전환은 기존 규칙(Kotlin → UIKit)을 그대로 쓴다.
  - 공유 화면은 `EntryScreen.shared`로 탭 바 숨김을 요청한다. `ComposeScreenController`가 화면 전환에 맞춰 숨김을 적용한다. 하단 탭 바는 공유 화면 아래의 탭 화면과 함께 전환된다.
  - UIKit이 pop하면 사라진 화면마다 공유 화면은 `onSharedBack`, 탭 화면은 그 탭의 `onBack`을 위에서부터 부른다.
  - 화면에 보이는 탭만 애니메이션한다. 선택되지 않은 탭이나 이번에 선택이 바뀌는 탭의 스택은 애니메이션 없이 바꾼다. 그래서 앱이 탭을 바꾸면 공유 화면은 이전 탭에서 빠지고 새 탭에 바로 붙는다.
    - 이전에는 선택되지 않은 탭도 애니메이션으로 바꿨다. 화면 밖이라 보이지 않았고, 진행 중인 전환이 남아 다음 적용이 `didShow`까지 미뤄질 수 있었다.
  - 옮겨 간 공유 화면은 새 컨트롤러다. 같은 content key를 쓰므로(6.6장 같은 `contentKey`) 이전 탭의 화면이 composition을 떠난 뒤(최대 약 0.5초) 내용이 그려진다. `rememberSaveable`과 ViewModel은 같은 엔트리라 유지된다.
- **그 밖의 플랫폼**: 블록의 `entries`는 선택된 탭 엔트리 뒤에 공유 엔트리를 붙인 목록이고 `onBack`은 공유 화면이 있으면 `onSharedBack`이다. 그래서 탭용 Material 구성(`NavDisplay(entries)` + 하단 탭)을 그대로 쓸 수 있다. 상세 화면이 탭 바까지 덮으며 들어오게 하려면 `tabEntries`와 `sharedEntries`로 바깥 `NavDisplay`를 따로 그린다.
- 검증
  - `StackCoordinatorTest`(iosTest, 실제 `UINavigationController`): 공유 화면이 탭 화면 위에 쌓이고 탭 바를 숨기는지, UIKit pop이 맞는 콜백으로 가는지(탭 재탭 포함), 앱이 공유 화면을 뺄 때 콜백이 없는지 확인한다.
  - `NativeNavigationScopeTest`: `entries`, `tabEntries`, `sharedEntries`, 제목, `canGoBack`, `tabBarVisible`.
  - `NavigationUITests.testSharedStack`(실제 터치, iOS 27.2): Home에서 연 Profile이 탭 바를 숨기고, 그 위 Detail 50(짝수지만 탭 바 숨김), 스와이프와 뒤로 버튼으로 돌아온다. Settings에서 다시 연 Profile은 pop 때 정리된 상태(0)로 시작하고, 앱이 Gallery를 고르면 Profile이 `rememberSaveable` 상태(1)를 그대로 가진 채 Gallery로 옮겨 간다.

**루트 전환** (`NativeNavigationViewController.kt`)
- content는 `NativeStack`이나 `NativeTabs`를 한 번에 하나만 선언한다. 어느 것을 선언할지는 바뀔 수 있다. 예: `if (signedIn) NativeTabs(...) else NativeStack(signInStack, ...)`
- **선언 식별**: 각 호출은 `remember`한 객체로 식별한다. `DisposableEffect`에서 루트에 등록(`declare`)하고 해제(`retract`)한다.
  - Compose는 한 번의 apply에서 떠나는 쪽의 `onDispose`를 먼저, 들어오는 쪽의 effect를 그다음에, `SideEffect`를 마지막에 실행한다. 그래서 `if`/`else` 전환은 해제 → 등록 → 갱신 순서가 된다.
  - 두 선언이 동시에 composition에 있으면 예외를 던진다.
- **교체**: 다른 선언이 갱신을 보내면 새 계층(`StackLayout`, `TabsLayout`)을 만들어 루트의 child로 바꿔 끼운다.
  - 윈도우의 루트 뷰 컨트롤러를 바꿀 때처럼 교차 페이드(0.3초)한다. 이전 계층의 스냅샷(`snapshotViewAfterScreenUpdates`)을 위에 올려 흐리게 지우고, 새 계층은 처음부터 살아 있고 터치를 받는다.
  - 이전 계층의 화면은 즉시 모두 내린다(`StackCoordinator.dispose`). 내비게이션 delegate도 끊어서, 진행 중이던 전환의 콜백이 앱 백스택에 `onBack`을 보내지 않는다.
  - 새 선언 없이 해제만 되면 다음 메인 큐 차례에 이전 계층을 내리고 빈 화면을 둔다.
- **Navigation 3 의미**: 떠나는 선언의 `rememberDecoratedNavEntries`는 `onPop`을 호출하지 않는다. `NavDisplay`가 composition을 떠날 때와 같다(소스 확인: `DecoratedNavEntries.kt`).
  - decorator를 분기 안에서 만들면, decorator가 떠날 때 상태가 정리된다. `rememberViewModelStoreNavEntryDecorator`는 `clearAllKeys()`로 ViewModel을 정리하고(소스 확인: `RememberViewModelStoreProvider.kt`), saveable state holder는 저장한 상태를 함께 버린다.
  - decorator를 분기 밖에 두면 상태가 남는다. 이건 앱이 고른다.
- 선언 자체(예: `signedIn`)는 앱 상태다. `rememberSaveable`에 두면 상태 복원으로 돌아온다(`RestorationUITests.testRestoreSignedOut`).

**같은 `contentKey`를 가진 화면** (`ContentLeases.kt`)
- 같은 라우트를 두 번 push하면 Navigation 3에서는 같은 내용으로 취급하고 decorator 상태(ViewModel 포함)를 공유한다.
- UIKit은 가려진 화면도 살려 두므로 두 composition이 같은 key를 동시에 쓸 수 있다. 그러면 `SaveableStateHolder`가 예외를 던진다.
- 그래서 한 key는 한 번에 한 화면만 composition에 올린다.
  - 가장 최근에 나타난(`viewWillAppear`) 화면이 key를 가져간다.
  - 새 화면은 이전 화면이 내용을 내린 뒤에 그린다.
  - 스택에서 제거된 화면도 내용이 실제로 composition을 떠날 때까지 key를 쥔다. `forget`은 lease만 끝낸다.
    - 이전에는 제거 즉시 key를 놓았다. 그래서 닫은 화면의 composition이 아직 남아 있는 동안 같은 라우트를 다시 열면 `SaveableStateHolder`가 "Key ... was used multiple times" 예외를 던졌다(Hotpot `CustomIngredient(null)`, 2026-11-14).
    - 지금은 닫은 직후 같은 라우트를 다시 열면, CMP가 이전 화면의 scene을 정리한 뒤(최대 약 0.5초) 새 화면의 내용이 그려진다. metadata 제목은 그 사이에도 보인다.
- 한 번도 나타나지 않은 화면(딥링크의 중간 화면)은 내용을 만들지 않는다. 보일 때 처음 만든다.

**확인한 Compose Multiplatform 동작** (1.12.2 소스)
- `ComposeUIViewController`는 자신이나 상위 컨트롤러가 window hierarchy에 있으면 composition을 유지한다(`CMPViewController.m`의 `cmp_isInWindowHierarchy`). 그래서 스택에서 가려진 화면은 composition이 살아 있다.
- 컨트롤러가 hierarchy를 떠나면 0.5초 주기 검사나 dealloc 시점에 scene을 dispose한다. dispose는 composition을 닫으므로 Popup과 Dialog도 이때 닫힌다(`ComposeSceneMediator.dispose` → `scene.close()`).
- 첫 composition은 Compose 뷰가 window에 들어가 크기가 정해진 뒤에 한다(`runOnceOnAppeared`). push 중에는 UIKit이 내비게이션 바 전환을 정한 다음이다.
  - Scaffold 내용처럼 레이아웃 단계에서 subcompose되는 부분은 첫 프레임 측정 때 composition된다. Hotpot 실측으로 push 시작 후 30~110ms였다.
- Popup과 Dialog는 window 바로 아래 뷰에 전체 화면 레이어로 붙는다(`ComposeLayersViewController.layersContainerView`). 화면과 함께 움직이지 않는다.
- 화면이 UIKit 전환으로 움직인 뒤에도 접근성 요소의 좌표는 갱신되지 않는다.
  - pop으로 다시 나타난 화면의 접근성 좌표는 전환 시작 위치(화면 폭의 -30%)에 머문다(Hotpot, iOS 27.2 실측).
  - XCUITest에서 그 화면 요소의 `tap()`은 빗나간다. 테스트는 보이는 위치를 좌표로 누른다.
  - VoiceOver 초점 위치도 어긋날 것으로 보이지만 확인하지 않았다.
- CMP는 composition에 활성 `BackHandler`나 NavigationEvent 핸들러가 있으면, window 바로 아래 뷰에 자체 가장자리 스와이프 recognizer를 켠다(`UIKitNavigationEventInput`). 화면 뷰가 window에 있을 때만 붙인다. 라이브러리 화면은 콘텐츠에 자체 dispatcher를 제공하므로 이 recognizer를 쓰지 않는다(6.9장).

**API 사용 예** (예제 `App.kt`, commonMain)
```kotlin
// home/settings는 rememberNavBackStack, selectedTab은 rememberSaveable 상태다.
NativeNavigationFrame(frame = { content ->
    MaterialTheme { NativeScrollContent { content() } }
}) {
    NativeTabs<NavKey>(
        tabs = listOf(NativeTab("Home", "house", home), NativeTab("Settings", "gearshape", settings)),
        selectedTab = selectedTab,
        onTabSelected = { selectedTab = it },
        entryProvider = entryProvider,
    ) {
        // 기존 Material Scaffold 안에서 NavDisplay(entries, onBack = onBack)를 그린다.
    }
}

// iosMain. Android/Desktop 진입점은 기존 App() 호출을 유지한다.
fun MainViewController() = NativeNavigationViewController { App() }
```

**남은 일과 한계**
- 탑바 액션과 toolbar는 6.7장, 검색(`UISearchController`)은 6.10장에서 다룬다.
- `hidesTabBar`는 UIKit의 `hidesBottomBarWhenPushed` 의미를 따른다. 이 값이 켜진 화면 위로 push한 화면은 자기 값과 상관없이 탭 바가 숨겨진 채로 있다(실측 확인).
- 프로세스 종료 후 상태 복원은 6.8장에서 다룬다.
- `onBack`이 실제로 pop하지 않으면 네이티브 화면은 이미 사라진 상태로 남는다. 다음 재구성 때 Kotlin 상태로 다시 push된다.
- 탭 개수가 바뀌면 모든 탭 스택을 새로 만든다. 이전 스택의 화면은 내린다.
- 탭 바는 루트에만 둘 수 있다. push한 화면 안의 탭(중첩 탭)은 지원하지 않는다. iOS 관례상 탭 바는 앱의 최상위 구조다.
- 모달(sheet, full-screen cover)은 6.11장에서 다룬다. 로그인처럼 흐름 전체가 바뀌는 경우는 계속 루트 전환으로 처리한다.
- 같은 decorator를 두 선언이 공유하고 같은 `contentKey`가 양쪽에 있으면, 이전 화면의 composition이 내려가기 전에 새 화면이 같은 key를 쓸 수 있다. 이 경우는 확인하지 않았다. decorator는 분기마다 따로 만든다.
- 호스트 content는 UI를 그리면 안 된다(그리면 예외).
- 화면 전환 애니메이션은 UIKit 기본값이다. Navigation 3의 transition spec은 iOS에서 쓰지 않는다.
- 화면 안의 `BackHandler`와 `NavigationBackHandler`는 6.9장에서 다룬다.
- Hotpot을 공통 `App()` 구조로 옮기면서(2026-11-14, Hotpot worktree `feature/test-cmp-swift-nav`) 앱이 직접 채운 부분이다.
  - 해결함(2026-11-15): 호스트의 `LocalDensity`·`LocalUIViewController`는 라이브러리가 제공한다. 네이티브 화면 여부는 `LocalNativeScreen`, 테마·DI·루트 Scaffold는 `NativeNavigationFrame`으로 준다. Hotpot의 iOS 전용 코드는 `MainViewController` 한 줄(`NativeNavigationViewController { App(rootGraph) }`)만 남았고, expect/actual 3개 파일과 `LocalNativeChrome`을 지웠다.
  - 루트 전환(`NativeStack` ↔ `NativeTabs`)은 Android에서 블록이 통째로 바뀌어 전환 애니메이션이 없다.
    - 앱에서 새 블록을 페이드인해 봤다. 그런데 Main의 첫 구성이 무거운 동안 프레임이 늦어 흰 화면이 4~6초 보였다(에뮬레이터). 그래서 뺐다.
  - Main 위에 올라온 스택(게스트 로그인)의 첫 화면에서 Android 시스템 뒤로가기는 블록의 `NavDisplay`가 받지 않는다(엔트리가 하나뿐). 앱이 `NavigationBackHandler`로 Main에 돌아가게 했다.

### 6.7 탑바 액션과 toolbar

**API** (commonMain `NativeBarItems.kt`)
- 화면 Composable 안에서 선언한다. 선언 위치가 화면 안이라 ViewModel 상태를 따라 바뀔 수 있다.

```kotlin
NativeBarItems(
    title = "Detail 3 (2)",                  // 선택. nativeScreen 타이틀을 덮어쓴다
    leading = listOf(...),
    trailing = listOf(
        NativeBarButton("Add one", systemImage = "plus", onClick = viewModel::increment),
        NativeBarButton("More", systemImage = "ellipsis.circle", menu = listOf(NativeMenuAction("Reset", destructive = true) { ... })),
    ),
    toolbar = listOf(NativeBarButton("Decrease", systemImage = "minus.circle", enabled = count > 0) { ... }),
)
```

**iOS** (`NativeBarApplier.kt`)
- **매핑**
  - `leading`과 `trailing`은 `navigationItem`의 왼쪽·오른쪽 버튼(`UIBarButtonItem`)이 된다. 둘 다 왼쪽에서 오른쪽 순서로 선언한다.
  - 뒤로 버튼은 유지한다(`leftItemsSupplementBackButton`).
  - 버튼 동작은 `UIAction` 클로저, 메뉴는 `UIMenu`다. destructive 속성을 지원하고, `title`은 접근성 레이블이 된다.
- **배지와 메뉴 활성 상태**: `NativeBarButton.badge`·`NativeMenuAction.badge`는 0이면 숨김, 양수이면 숫자, 음수이면 표시점이다. 바 버튼은 배지가 있을 때만 UIKit `UIButton`과 원본 색상을 보존한 배지 `UIImageView`를 `customView` 안에 배치하며, 메뉴는 `UIAction.subtitle`로 표시한다. 메뉴의 `enabled`는 disabled 속성과 클릭 시점 검사에 모두 반영한다. iOS 26 전용 배지 API는 사용하지 않는다.
- **내비게이션 강조색**: `NativeNavigationTint(color)`가 UI 없는 호스트에서 스택·탭 내비게이션의 강조색을 공급한다. 루트·각 navigation controller의 뷰와 내비게이션 바·툴바 tint를 갱신한다. `Color.Unspecified`는 호스트의 기본색을 복원하며, 탭 선택색은 기존 `NativeTabBarTint`가 관리한다.
- **주요 액션**: `NativeBarButton.isPrimary`는 iOS 18.2부터 지원하는 `UIBarButtonItemStyleDone`으로 전달한다. 최신 UIKit에서는 시스템의 prominent 스타일이 된다. 오른쪽 일반 액션과는 fixed-space 아이템으로 간격을 둔다.
- **툴바**
  - `toolbar`는 화면의 `toolbarItems`가 된다. 버튼 사이에는 flexible space를 넣는다.
  - `toolbarSharesBackground = true`이면 iOS 26 이상에서 버튼 사이 flexible space의 `hidesSharedBackground`를 끈다. 버튼 간격을 유지하며 일반 버튼의 Liquid Glass 배경을 연결한다.
  - 툴바는 navigation controller 하나에 하나뿐이다. 그래서 나타나는 화면(`viewWillAppear`)이 자기 항목 유무에 따라 보이거나 숨긴다. 스와이프를 취소해 원래 화면이 다시 나타날 때도 같다.
  - iOS 26 이상의 툴바는 화면 아래에 떠 있는 glass 버튼이다. UIKit은 이 툴바를 `UINavigationController.toolbar` 밖의 별도 뷰로 그리고, `toolbar` 객체는 창에 붙이지 않는다(27.3 실측: `toolbar.window`가 nil이고 frame은 화면 전체).
    - 탭 바가 보이는 화면에서는 떠 있는 탭 바가 툴바 자리를 덮는다. 툴바 버튼이 탭 바 영역 안에 놓이고, 그 위치의 터치는 탭 바가 받는다. 순수 UIKit 대조군(27.3)도 같았다. iOS 18은 툴바를 탭 바 위에 놓는다.
    - 탭 바를 숨긴 화면에서는 탭 바 액세서리가 아래에 남아 툴바를 덮는다(순수 UIKit 대조군 27.3: 액세서리 y 768–816, 툴바 버튼 y 784–804, 터치는 액세서리가 받음, 6.12장).
    - 그래서 `NativeTabs`에서 툴바를 쓰는 화면은 탭 바와 액세서리를 숨긴다(`nativeScreen(hidesTabBar = true, hidesBottomAccessory = true)`, 6.12장). 라이브러리가 툴바를 보고 자동으로 하지 않고 `NativeBarItems` KDoc에 적었다(7장 2026-12-17).
  - 탭 바를 숨긴 화면의 하단 여백(`ComposeScreenController.screenBottomInset`)은 툴바 높이를 포함한다. iOS 18은 툴바 frame으로 계산한다. iOS 26 이상은 툴바가 창 밖에 있어 frame으로 잴 수 없으므로 화면의 안전 영역을 쓴다(`showsFloatingToolbar`, 27.3: 82pt). 이전에는 iOS 26 이상에서 여백이 홈 인디케이터(34pt)뿐이어서 FAB가 툴바 버튼을 덮었다.
  - **툴바의 적용 시점**: 툴바는 전환을 기다리지 않는다. `NativeBarItems`는 push가 시작된 뒤에 등록되고(아래 **제목의 적용 시점**), 그때 `leading`·`trailing`이나 왼쪽 라벨이 바뀌면 `NativeBarApplier`는 바 버튼을 전환이 끝난 뒤로 미룬다. 툴바는 이때도 `toolbarItems`를 바로 설정하고 보인다(`applyToolbarEarly`). UIKit은 push 중에 보인 툴바를 들어오는 화면과 함께 옮기고, 화면의 안전 영역도 처음부터 툴바를 포함한다. 그래서 FAB 같은 내용이 최종 위치에서 들어온다. 이전에는 툴바도 바 버튼과 함께 미뤄져, push가 끝난 뒤에 툴바가 나타나고 FAB가 약 48pt 위로 튀었다(27.3 녹화 프레임, 7장 2026-12-17).
  - 예제
    - Home의 Row 5 상세(`DetailScreen(showsToolbar = true)`): 탭 바를 숨기고 툴바를 보인다. `hidesBottomAccessory`로 이 화면이 맨 위에 있는 동안 미니 플레이어 액세서리가 빠진다. FAB는 push를 시작할 때부터 툴바 위에 놓인다. 툴바가 없는 화면으로 돌아가면 툴바가 숨겨지고, 액세서리는 pop을 시작할 때, 탭 바는 pop이 끝난 뒤 돌아온다.
    - 메모 시트(`NoteScreen`): 시트의 `ModalNavigationController`가 툴바를 가지며, 시트 안에서 push한 받는 사람 화면에서는 숨겨진다(6.11장).
- **재생성 최소화**: 버튼 모양(`BarShape`: 제목, 아이콘, 활성 여부, 메뉴 구성)이 같으면 UIKit 아이템을 새로 만들지 않는다. 클릭할 때 최신 선언의 람다를 찾아 호출하므로, 다시 그릴 때마다 람다가 새로 생겨도 깜빡임이 없고 열린 메뉴도 닫히지 않는다. 버튼·메뉴·툴바의 액션은 `NativeBarApplier`를 약하게 참조해 화면 컨트롤러로 돌아가는 강한 참조 순환을 만들지 않는다.
- **적용 시점**: 선언은 `NativeBarState`에 등록되고, 화면 호스트가 리스너로 같은 프레임에 바로 반영한다.
- **제목**: 선언한 제목이 있으면 그것을, 없으면 metadata 제목을 쓴다. 값이 바뀔 때만 `navigationItem.title`에 쓴다. 화면은 자주 다시 그려지고(예: 1초마다 바뀌는 타이머) 그때마다 같은 제목을 다시 선언하기 때문이다.
- **제목의 적용 시점**: `NativeBarItems`의 제목은 화면 내용이 composition된 뒤에 등록된다. 그때는 push가 이미 시작된 뒤다(6.6장 CMP 동작).
  - UIKit은 push를 시작할 때의 제목으로 바를 전환한다. 그래서 이 제목은 전환이 끝난 뒤에 나타난다.
  - Hotpot 녹화로 확인했다(2026-11-14, iOS 27.2). push하는 동안 들어오는 화면에 큰 제목과 뒤로 버튼이 없었다. Hotpot은 화면 내용이 Scaffold 안에 있어 첫 측정 때 등록되므로 특히 늦었다.
  - 그래서 화면 상태와 무관한 제목은 `nativeScreen(title)`로 선언한다. `NativeBarItems`의 `title`은 화면이 보이는 동안 바뀌는 제목에 쓴다.
  - Hotpot은 iOS 호스트에서 라우트별 제목을 엔트리 metadata로 넣었다. 그 뒤로는 push 첫 프레임부터 큰 제목이 내용과 함께 들어왔다.
  - 버튼(`leading`, `trailing`)도 같은 시점에 등록되므로 전환이 끝난 뒤에 나타날 수 있다.
- **바 버튼·메뉴 이미지** (2026-11-16): `NativeBarButton(image: Painter?)`, `NativeMenuAction(image: Painter?)`에 Compose 리소스나 `rememberVectorPainter`를 전달한다. 이미지가 있으면 `systemImage`보다 우선한다.
  - 기존 생성자는 보조 생성자로 유지해 위치 인수·기본 인수·마지막 클릭 람다 호출을 보존한다.
  - `TitleImage.kt`의 `renderNativeImage`를 제목 이미지와 함께 재사용한다. 버튼 이미지는 비율을 유지해 최대 22×22pt로 만들고 UIKit template 이미지로 네이티브 tint를 적용한다.
  - `NativeBarApplier`는 현재 바에 쓰이는 Painter의 변환 결과만 보관한다. 같은 Painter를 쓰면 이미지와 버튼을 재사용하고, 다른 Painter로 바꾸면 갱신한다. 동일 Painter 내부의 프레임 애니메이션은 지원하지 않는다.
  - 이전 기능 데모의 Home PNG, Detail `ImageVector` 버튼·툴바, 메뉴 벡터 리소스로 확인했다. 현재 최소 예제에서는 생략한다.
- **제목 이미지** (2026-11-15, 시험용. 사용자가 되돌릴 예정이다): `nativeScreen(titleImage = { painterResource(Res.drawable.logo) })`
  - 로고처럼 제목 글자 대신 이미지를 보일 때 쓴다. `title`은 그대로 둔다. VoiceOver와 위에 push한 화면의 뒤로 버튼이 쓴다.
  - iOS에서는 `navigationItem.titleView`의 `UIImageView`가 된다(`TitleImage.kt`, `NativeBarApplier`). 접근성 레이블은 제목이고 trait는 header다.
  - **그리는 곳**: painter 람다는 호스트 composition에서 실행한다(`rememberTitleImages`). 만든 `UIImage`를 content key별로 `TitleImages`에 넣은 뒤 스택을 갱신하므로, push할 화면이 만들어질 때 이미 이미지가 있다.
    - 화면 composition에서 그리면 늦다. 화면 내용은 push가 시작된 뒤에 composition되므로(6.6장 CMP 동작) 이미지가 전환이 끝난 뒤에 나타난다.
  - **크기**: 높이 28pt, painter 비율 유지(intrinsic size가 없으면 정사각형). 화면 배율의 비트맵으로 만든다.
    - painter보다 작게 그릴 때(512px PNG 등) 먼저 목표의 최대 4배 크기로 그린다. 그다음 Core Graphics 고품질 보간으로 줄인다. painter는 bilinear(밉맵 없음)로 줄여서, 크게 줄이면 계단이 생기기 때문이다.
    - 변환은 Skia(`asSkiaBitmap`, PNG 인코딩) → `UIImage` → `UIGraphicsImageRenderer`다. 엔트리마다 painter가 바뀔 때만 한다.
  - **한계**
    - 호스트에는 화면의 테마와 다크 모드가 없다. 다크 모드용 리소스(`drawable-dark`)와 테마 색은 적용되지 않는다.
    - 높이는 고정이다. 바꾸는 옵션이 없다.
  - **큰 제목 화면**: 펼쳐진 동안 로고는 위 인라인 줄에, 큰 제목 글자는 그 아래에 함께 나온다. 스크롤해 바가 접히면 인라인 줄에는 제목 글자 대신 로고가 남는다(iOS 27.2 실측). 로고만 보이려면 `largeTitle = false`로 둔다.
  - **그 밖의 플랫폼**: `NativeNavigationScope.titleImage`로 넘긴다. 이전 기능 데모는 `TopAppBar`의 title 자리에 `Image(painter, Modifier.height(28.dp))`를 그렸다(Pixel 7a에서 확인).
  - XCUITest의 `navigationBars["Profile"]`는 `titleView`가 있어도 그대로 바를 찾는다(`testSharedStack` 통과).

**Android와 Desktop**
- 라이브러리는 아무것도 그리지 않는다.
- `NativeStack`/`NativeTabs`가 블록에 `NativeBarState`를 제공하고, 블록의 `NativeNavigationScope`로 `title`, `leading`, `trailing`, `toolbar`, `search`를 넘긴다. 앱은 이것으로 자기 Material UI를 그린다(예제 `App.kt`의 `Scaffold`).
- 두 함수 없이 `NavDisplay`만 쓰는 앱은 `NativeBarState`를 만들어 `ProvideNativeBarState(state) { NavDisplay(...) }`로 감싸면 같은 값을 받는다.
- `NavDisplay`가 전환 중에 두 화면을 함께 그려도 가장 최근에 등록한 화면이 이긴다(`commonTest`).

**아이콘**: `systemImage`는 SF Symbol 이름이다. Android 아이콘은 앱이 정한다(예제는 텍스트 버튼).

**검증** (2026-11-13, iOS 27.2와 18.5, `BarItemsUITests` 통과)
- 바 버튼과 툴바 버튼이 ViewModel을 바꾼다. 개수가 0이면 "Decrease"가 비활성이 된다.
- 동적 타이틀 "Detail 3 (1)"이 메뉴의 Reset 뒤에 metadata 타이틀로 돌아간다.
- 메뉴의 내비게이션 동작이 동작한다.
- 툴바는 Detail에서만 보이고 Home으로 돌아오면 숨겨진다. 탭 바가 보이는 화면(Detail 42)에서는 툴바가 탭 바 위에 표시된다. 2026-12-17에 다시 재 보니 iOS 26 이상(27.3)에서는 떠 있는 탭 바가 툴바를 덮었다(6.7장 툴바).
- 아직 composition되지 않은 화면은 툴바 표시를 결정하지 않는다. 그래서 툴바가 있는 화면끼리 push하거나 pop할 때 깜빡임이 없다(100ms 간격 추적으로 확인).
- iOS 26 이상에서는 내비게이션 바 버튼이 glass 캡슐로 묶이고 툴바 버튼이 떠 있는 glass 버튼이 된다. iOS 18에서는 기존 모양이다.

**남은 일과 한계**
- 같은 `contentKey`를 연속으로 push하면, 새 화면은 이전 화면이 내용을 내려놓은 뒤에야 바 아이템을 등록한다(6.6장). 이 경우에만 툴바가 짧게 사라졌다 나타날 수 있다.
- 뒤로 갈 때 큰 제목과 인라인 제목이 겹쳐 보이는 현상(Hotpot 실기기, 2026-11-14)은 UIKit 자체 동작이다(2026-11-15 확인).
  - 조건
    - 큰 제목 루트를 스크롤해 바가 접혀 있다.
    - 그 상태에서 큰 제목(펼침) 상세 화면을 push한다.
    - 가장자리 스와이프로 돌아간다.
  - 스와이프 도중 바가 큰 제목 높이에서 인라인 높이로 줄어든다. 그래서 떠나는 화면의 큰 제목이 바 윗줄로 올라가 인라인 제목과 겹친다.
  - Compose와 라이브러리 없이 순수 UIKit으로 같은 구조를 만들어 확인했다. `UITabBarController` + `UINavigationController`, `prefersLargeTitles`, `largeTitleDisplayMode = always`, `setContentScrollView`로 구성했다. iOS 27.2 시뮬레이터에서 스와이프를 멈추고 찍으니 같은 모습이었다.
  - 상세 화면을 인라인 제목(`nativeScreen(largeTitle = false)`)으로 두면 겹치지 않는다(같은 실험).
  - 권장: 큰 제목은 스택의 첫 화면(탭 루트)에만 쓰고, push되는 화면은 인라인 제목으로 둔다. 예제가 이미 그렇고, Hotpot도 상세 화면을 인라인으로 바꿨다(2026-11-15). 라이브러리는 metadata 값을 그대로 따르고 강제하지 않는다.
  - 처음에 재현하지 못한 이유: 루트를 스크롤하지 않은 상태만 봤다. 이번 재현에서는 XCUITest의 `tap()`이 화면 밖 항목을 누르려고 목록을 스크롤해 루트의 바가 접혔다. Hotpot 스크린샷도 설정 목록 아래쪽 항목에서 들어간 경우였다.
  - 앞서 고친 두 경우(늦게 등록되는 제목, 같은 제목의 반복 설정)는 이 현상의 원인이 아니었다. 다만 전환 중 제목이 늦게 나타나거나 바뀌는 다른 문제를 막으므로 그대로 둔다.
- 바 버튼에 Compose UI를 넣는 기능(`customView`)은 지원하지 않는다(네이티브가 아님).
- iOS 26의 `UIBarButtonItem` 그룹과 공유 배경 같은 세부 설정은 노출하지 않는다. 시스템 기본값을 쓴다.

### 6.8 상태 복원 (iOS)

**범위**: 시스템이 백그라운드에서 앱을 종료한 뒤 다시 실행했을 때 다음을 되살린다.
- 탭별 백스택과 선택된 탭
- 엔트리별 `rememberSaveable` 상태(스크롤 위치 포함)

ViewModel은 저장하지 않는다(Android도 프로세스가 죽으면 잃는다). 화면별 composition의 `SavedStateHandle`도 저장하지 않는다.

**API**
- `saveNativeNavigationState(controller): NSData?`가 상태를 직렬화한다.
- `NativeNavigationViewController(restoredState: NSData?) { ... }`가 그 데이터로 복원한다.
- 어디에 저장할지는 앱이 정한다. SwiftUI에서는 `@SceneStorage`를 쓸 수 있다. 현재 최소 예제에서는 선택 기능인 프로세스 간 상태 복원 연결을 생략한다.
  - iOS 고유 의미 그대로다. 시스템이 종료하면 복원하고, 사용자가 앱 전환기에서 강제 종료하면 버리고, scene(창)마다 따로 저장한다.
  - UIKit 앱은 `UIScene.stateRestorationActivity`로 같은 일을 한다.
- **저장 시점**: `scenePhase`가 `.inactive`가 될 때 저장한다(`.background` 때도 다시 저장한다). 실측 결과, iOS는 `.background` 처리 전에 scene 상태를 기록한다. 그래서 `.background`에서만 저장하면 복원되지 않는다.

**구현** (`HostComposition.kt`, `SavedStateCodec.kt`)
- 호스트 composition의 `SaveableStateRegistry`와 `SavedStateRegistry`를 통째로 저장한다.
- 엔트리별 상태는 `SaveableStateHolder`의 saver가 모은다. saver는 아직 composition에 있는 다른 화면의 registry까지 함께 저장한다.
- **직렬화 형식**: 자체 텍스트 형식이다(태그 + 길이 접두). 새 의존성이 없다. Navite 이전에 저장한 scene 상태를 읽을 수 있도록 형식 식별자를 유지한다.
  - 지원 타입: 기본형, 문자열, Char, 기본형 배열, Array, List, Set, Map, `SavedState`, `mutableStateOf`(기본 policy 3종), `mutableIntStateOf`/`Long`/`Float`/`Double`
  - snapshot state는 정확한 타입으로 되살린다. `MutableIntState`를 `MutableState`로 되살리면 `ClassCastException`이 나기 때문이다.
- **저장할 수 없는 값**(enum, 임의 객체)
  - 등록은 막지 않는다(`canBeSaved = { true }`). Android처럼 막으면, 지금 iOS에서 메모리 저장으로 문제없이 도는 공통 코드가 크래시한다.
  - 대신 저장할 때 그 값을 담은 registry 항목만 뺀다(`prune`). 그 `rememberSaveable`만 초기값으로 시작한다. 뺀 항목은 로그로 남긴다.
- 읽을 수 없는 데이터(형식이 다르거나 손상됨)는 무시하고 새로 시작한다.
- 복원된 화면의 스크롤 위치는 화면이 보이기 전에 proxy에 반영된다. 그래서 스크롤된 화면으로 돌아왔을 때 바가 접힌 상태로 맞게 나온다(실측).

**과거 기능 데모 검증** (`RestorationUITests`, `SavedStateCodecTest`)
- 상태를 만들었다. Settings 카운트 2, Home 스크롤, 스택 Home → Detail 42 → Detail 43.
- 홈 버튼을 눌러 백그라운드로 보낸 뒤 종료하고 다시 실행했다.
- 결과: 맨 위 Detail 43, 뒤로 가면 Detail 42, Home 스크롤 위치와 접힌 바, Settings 카운트 2가 모두 복원됐다.
- `simctl terminate`로 시스템 종료와 비슷하게 끝낸 수동 실험에서도 복원됐다(`-demoDeepLink`).

**남은 일과 한계**
- 앱을 업데이트해 라우트 구조(직렬화)나 `rememberSaveable` 호출 구성이 바뀌면, 예전 데이터를 복원하다 예외가 날 수 있다.
  - `rememberSaveable` 값은 호출 위치(composite key)로 짝지어진다. 그래서 호출을 끼워 넣으면 뒤 호출이 다른 타입의 값을 받는다.
  - 실제 사례(2026-11-13): 예제 `rememberAppNavigation()`에 `rememberNavBackStack(SignInRoute)`를 넣었다. 이전 빌드가 저장한 상태를 복원하자, 그 호출이 이전의 `selectedTab`(`MutableIntState`)을 받아 `ClassCastException`이 났다.
  - iOS는 같은 scene 데이터를 실행할 때마다 다시 준다. 그래서 크래시가 실행마다 반복됐다(강제 종료나 재설치 전까지).
  - **버전으로 구분**: `NativeNavigationViewController(restoredState, stateVersion = N)`의 버전을 올리면, 이전 버전 데이터를 무시하고 새로 시작한다. 버전은 저장 데이터에 함께 들어간다. 예제는 위 변경으로 1이 됐다.
  - **안전장치**: 복원 데이터로 시작한 호스트의 첫 composition이 예외로 실패하면, 복원 데이터를 버리고 새 호스트 composition으로 다시 시작한다(`startHost`). 로그를 남긴다. 복원 데이터 없이 실패하면 앱 오류이므로 그대로 던진다. 같은 시나리오로 실측해, 크래시 없이 새로 시작하고 이후 저장과 복원이 정상인 것을 확인했다.
  - **안전장치의 한계**
    - 예외가 나지 않고 타입이 우연히 맞아 엉뚱한 값으로 복원되는 경우는 막지 못한다. 그래서 구조를 바꾸면 버전을 올려야 한다.
    - 나중에 처음 composition되는 곳에서 나는 예외도 막지 못한다. 예: 각 화면 composition 안의 `rememberSaveable`, 처음에는 그려지지 않던 분기.
  - 라이브러리 코드가 바뀌어도 composite key가 달라질 수 있다. 실측에서는 라이브러리의 호스트 content 람다 위치만 바뀐 빌드가 이전 데이터를 크래시 없이 무시했다. 원인까지는 확인하지 않았다.
- 저장 데이터 크기는 예제 기준 약 1.4KB다. 스택과 화면이 많아지면 커진다. `@SceneStorage`에 적합한 크기인지 아직 측정하지 않았다.

### 6.9 화면 안의 뒤로가기 핸들러 (iOS)

화면 Composable 안의 `BackHandler`(deprecated), `NavigationBackHandler`, `NavigationEventHandler`(navigationevent)를 Android와 같은 의미로 연결한다.
- 뒤로가기(back)가 켜진 핸들러가 있으면 뒤로가기는 pop하지 않고 그중 가장 위의 핸들러로 간다.
- 없으면 네이티브 pop이 된다. 앞으로 가기(forward)만 켜진 핸들러는 뒤로가기를 받지 않는다. `NavigationEventHandler`는 `isForwardEnabled`가 기본 `true`라서, 저장 확인 가드를 꺼 둔 화면이 흔히 이 경우다.

**구현** (`NativeBackHandling.kt`, `NativeBackSwipe.kt`)
- **화면 전용 dispatcher**: 화면마다 `NavigationEventDispatcher`를 만들어 콘텐츠에 `LocalNavigationEventDispatcherOwner`로 제공한다. 콘텐츠의 핸들러는 CMP의 dispatcher가 아니라 여기에 등록된다.
  - navigationevent는 활성 핸들러 유무를 back과 forward를 합쳐서만 알려 준다(`onHasEnabledHandlersChanged`). 그래서 뒤로가기를 받을 핸들러를 미리 정하지 않고, dispatcher가 실제로 보낼 때 고르게 한다(back이 켜진 핸들러 중 가장 위).
  - CMP의 dispatcher에는 핸들러가 없으므로 CMP의 자체 가장자리 스와이프는 켜지지 않는다.
- **뒤로 버튼**: 활성 핸들러가 있는 동안 `navigationItem.backAction`(iOS 16+)이 dispatcher로 뒤로가기를 보낸다. 받는 핸들러가 없으면 dispatcher의 fallback(`onBackCompletedFallback`)이 네이티브 pop을 한다.
  - 루트 화면에는 `backAction`을 두지 않는다. 루트에 `backAction`이 있는 채로 왼쪽 바 아이템이 다시 설정되면 UIKit이 루트에도 뒤로 버튼을 보인다(실측).
  - 화면의 위치가 바뀔 수 있으므로 나타날 때(`viewWillAppear`)와 스택이 바뀔 때마다 다시 정한다.
- **가장자리 스와이프**: 내비게이션 컨트롤러마다 `UIScreenEdgePanGestureRecognizer`를 하나 둔다(`NativeBackSwipe`). `interactivePopGestureRecognizer`는 이것이 실패하기를 기다린다.
  - 스와이프가 시작될 때 맨 위 화면이 정한다. 가장 낮은 우선순위의 탐지 핸들러를 잠깐 켜고 시작 이벤트를 보낸다.
  - 콘텐츠 핸들러가 받으면 진행 이벤트(predictive back)와 완료·취소를 계속 그 핸들러에 보낸다.
  - 탐지 핸들러가 받으면 취소하고 recognizer를 실패시킨다. 그러면 UIKit 인터랙티브 pop이 동작한다. 콘텐츠 핸들러에는 아무 이벤트도 가지 않는다.
  - 완료 여부는 손을 뗄 때 정한다. 빠르게 튕기면 방향으로, 아니면 화면 절반을 넘었는지로 정한다(`BackSwipeDecision.kt`, `commonTest`).
  - 라이브러리 화면이 처음 나타날 때(`viewWillAppear`) 그 내비게이션 컨트롤러에 한 번 설치한다. 그래서 앱이 직접 만든 `UINavigationController`에 단독 화면(`ComposeScreenViewController`)을 넣어도 동작한다.
  - 내비게이션 컨트롤러의 뷰가 recognizer를, recognizer가 스와이프 객체를 잡는다. 스와이프 객체는 내비게이션 컨트롤러를 약하게 참조해 순환을 만들지 않는다(6.3장 7). 뒤로 버튼의 `UIAction`도 화면을 약하게 참조한다.
  - 계층이 루트에서 내려가면(`StackCoordinator.dispose`) 진행 중인 스와이프를 취소하고 recognizer를 끈다. recognizer는 내비게이션 컨트롤러와 함께 사라진다.

**검증** (2026-11-14)
- `NativeBackHandlingTest`(iosTest, 실제 dispatcher와 UIKit 컨트롤러)
  - forward 전용 핸들러는 스와이프와 버튼을 받지 않고, 버튼은 pop한다.
  - back 핸들러는 스와이프(시작·진행·완료·취소)와 버튼을 받는다.
  - 루트 화면에는 `backAction`이 없다.
- `GestureUITests`(실제 터치)
  - `testBackHandler`: 가드를 켠 Detail 3에서 뒤로 버튼과 스와이프가 핸들러로 갔고 pop은 없었다. 그 위 Detail 4는 네이티브 스와이프로 pop됐다. 가드를 끄면 뒤로 버튼과 스와이프로 pop된다.
  - Detail 화면에는 forward 전용 핸들러를 항상 둔다. 그래서 Detail을 쓰는 모든 테스트(`NavigationUITests` 포함)가 이 경로를 지난다. 수정 전 코드에서는 G5b(스와이프가 pop되지 않음)에서 실패했다.
  - `testRootHandlerHasNoBackButton`: Settings 탭 루트에서 핸들러를 켜고 왼쪽 바 아이템을 바꿔도 뒤로 버튼이 없다. 수정 전 코드에서는 `Back` 버튼이 생겨 실패했다.
- 두 문제는 Hotpot 앱 연동에서 발견했다. 저장 확인용 `NavigationEventHandler`가 있는 화면에서 뒤로가기가 막혔고, 바텀시트(Compose `Dialog`)를 쓴 뒤 탭 루트에 뒤로 버튼이 생겼다. 고친 라이브러리로 두 화면 모두 정상인 것을 실제 터치로 확인했다.

**한계**
- 뒤로 버튼을 길게 눌러 여는 메뉴로 여러 단계를 한 번에 pop하면 핸들러를 거치지 않는다.
- 핸들러가 받은 스와이프에는 UIKit 전환 애니메이션이 없다. 화면이 진행 이벤트로 직접 표현해야 한다.
- CMP의 dispatcher에 직접 연결된 다른 입력(예: 하드웨어 키보드)이 있다면, 그 뒤로가기는 화면 핸들러에 닿지 않는다. 확인하지 않았다.

### 6.10 검색 (iOS)

**API** (commonMain `NativeBarItems.kt`): 화면 Composable 안에서 `NativeSearchBar(query, onQueryChange, placeholder)`로 선언한다. 검색어 상태와 필터링은 앱(화면)이 갖는다.

**iOS**: 화면의 `navigationItem.searchController`(`UISearchController`)가 된다.
- **설정**: `obscuresBackgroundDuringPresentation = false`, `hidesSearchBarWhenScrolling = true`, 화면에 `definesPresentationContext = true`를 준다.
- **입력 반영**: 입력은 `UISearchResultsUpdating`으로 `onQueryChange`에 전달된다. 앱이 검색어를 바꾸면 필드 텍스트에 반영한다. 같은 값이면 쓰지 않아 커서가 튀지 않는다.
- **모양**: 큰 타이틀 아래에 붙고, 스크롤하면 숨는다(proxy 덕분에 네이티브 동작). 검색 중에는 내비게이션 바가 올라가고 시스템 지우기·취소 버튼이 나타난다.
- **늦게 붙는 검색 바**: 나중에 선택한 탭의 루트처럼 화면이 나온 뒤 compose되는 화면은 검색 바도 그때 붙는다. UIKit은 스크롤할 수 있는 콘텐츠 위에 나중에 붙은 검색 바를 가린 채 둔다. 화면이 맨 위에 있으면 콘텐츠 크기를 잠시 0으로 두고 바를 배치해 검색 바를 보인 채로 시작한다(`ScrollProxy.layoutTopBarAtTop`, 7장 2026-12-16). iOS 26 이상에서 검색 바가 큰 제목 아래가 아닌 다른 위치에 통합(`searchBarPlacement = integrated`)되면 화면은 맨 위에 그대로 있다.

**Android와 Desktop**: 라이브러리는 아무것도 그리지 않는다. 앱이 블록의 `search`(또는 `NativeBarState.search`)를 읽어 직접 그린다(예제: `TopAppBar` 아래 `OutlinedTextField`).

**검증** (`SearchUITests`, iOS 27.2와 18.5)
- "Row 4"를 입력하면 Compose 리스트가 걸러진다.
- 키보드가 올라온 상태에서 마지막 결과를 키보드 위로 스크롤해 탭할 수 있다.
- 지우면 모든 행이 돌아온다.

**한계**
- 검색 범위(scope bar), 토큰, 별도 결과 컨트롤러는 지원하지 않는다.

**탭 바 검색 탭** (`NativeSearchTab`, 7장 2026-12-16)
- 자기 백스택을 가진 탭이다. 검색 필드는 검색 탭 루트 화면의 `NativeSearchBar`(위 `UISearchController`)다. `NativeTabs`에 하나만 둘 수 있다.
- iOS는 `UISearchTab`(`preferredPlacement = pinned`)이다. 제목과 아이콘은 시스템 값을 쓴다.
- 탭을 추가하거나 제거할 때는 같은 인덱스에 같은 역할로 남은 탭과 내비게이션 컨트롤러를 재사용한다. 검색 탭을 끝에 추가해도 기존 탭의 화면과 배지가 유지된다.
- iOS 27.3: 검색 탭은 다음 중 하나일 때만 탭 묶음 밖의 원형 버튼으로 따로 표시된다(실측). 둘 다 아니면 다른 탭과 한 묶음에 일반 탭으로 들어간다. `pinned`만으로는 분리되지 않는다.
  - `NativeTabs(prominentTab)`으로 검색 탭을 강조한다(`prominentTabIdentifier`).
  - `automaticallyActivatesSearch`를 켜고 `prominentTab`을 비운다.
- iOS 27.3: 검색을 활성화하면 검색 필드가 키보드 위로 내려가고 닫기 버튼이 생긴다. `automaticallyActivatesSearch`가 켜져 있으면 닫기 버튼이 UIKit을 이전 탭으로 돌려 보내고, delegate가 `onTabSelected`로 알린다.
- iOS 18.5: 검색 탭은 일반 탭처럼 표시된다. iOS 26 이후 속성은 설정하지 않는다.
- 검증: `SearchTabUITests`(검색어 입력, 결과 push, 뒤로가기 후 검색어 유지), `TabsLayoutTest`(iosTest).

**강조 탭 변경** (`setProminentTabIfAvailable`, 7장 2026-12-17)
- iPhone Duo의 바깥 화면(27.3)에서는 탭 바가 내비게이션 바 버튼과 함께 화면 오른쪽 가장자리의 세로 레일에 놓인다. 이 배치에서 강조 탭을 한 번 바꾼 뒤 다시 바꾸면(예: 검색 탭 연결 뒤 분리) UIKit이 `-[_UILendableViewContainer lend]`에서 "View has already been loaned out" 예외를 던져 앱이 종료됐다. 호출 경로는 `setProminentTabIdentifier:animated:` → `-[UITabBar _prominentItemDidChangeAnimated:]` → `_UITabBarHostedPlatterViewsHandle`이다.
  - 연타와 상관없이 천천히 바꿔도 났다. 애니메이션을 끄거나, 바 버튼의 제목을 고정하거나, 같은 탭을 다시 설정(`setTabs`)해도 났다.
  - 예제 앱의 화면을 순수 UIKit `UITabBarController`(Swift)로 바꿔도 같은 예외가 났다. UIKit 문제다.
  - 탭 바를 숨긴 상태(`setTabBarHidden(true, animated: false)`)에서 바꾸고 다시 보이면 예외가 나지 않았다.
  - iPhone 17(27.3)과 iosTest 창(Duo에서도 탭 바가 아래에 놓임)에서는 재현되지 않았다.
- 그래서 `setProminentTabIfAvailable`은 창에 있고 보이는 탭 바를 잠깐 숨긴 채 애니메이션 없이 바꾸고 다시 보인다. 이미 숨긴 탭 바(`hidesTabBar` 화면)는 그대로 둔다. 어느 기기에서 문제가 나는지 미리 알 수 없어 모든 기기에 적용한다. 그래서 iPhone에서도 강조 탭 변경에 애니메이션이 없다.

**강조 탭 왼쪽 배치** (`NativeTabs(prominentTabPlacement = Leading)`, `Ios26.kt`의 `showTabs`, 7장 2026-12-29)
- UIKit은 강조 탭을 항상 탭 바의 뒤쪽 끝에 둔다. 위치를 정하는 API가 없다. 그래서 탭 바의 `semanticContentAttribute`를 앱 방향의 반대로 바꾸고, `setTabs`에 탭을 역순으로 넘긴다. 화면에는 강조 탭, 나머지 탭이 앱의 순서로 보인다. 탭 인덱스와 `onTabSelected`는 앱의 순서 그대로다.
- `setTabs`는 배열의 첫 탭(역순이면 앱의 마지막 탭)을 선택하고 그 화면을 로드한다. 그래서 앱이 선택한 탭만 먼저 넘긴 뒤 전체를 넘긴다. `setTabs` 중에 온 선택 알림은 사용자의 선택이 아니므로 앱에 보고하지 않는다.
- 방향을 바꿀 때도 **강조 탭 변경**처럼 보이는 탭 바를 잠깐 숨긴다.
- 적용하지 않는 경우(`Trailing`으로 표시)
  - iOS 27 미만: 강조 탭이 떨어지지 않는다.
  - iPad와 `tabSidebar`가 `None`이 아닐 때: 상단 탭 바와 사이드바는 탭 바의 방향을 따르지 않아 역순 목록이 그대로 보인다.
  - `NativeSearchTab`이 있을 때: UIKit이 `UISearchTab`을 배열 끝에 고정해 순서가 어긋나고, 다른 탭이 저절로 선택됐다(27.3 실측).
  - iPhone Duo의 세로 막대: 탭 바의 방향을 따르지 않아 순서만 위아래로 뒤집혔다(27.3 실측). trait `verticalBarEdge`(27.1)로 판단하고, trait이 바뀌면 다시 배치한다(`NativeTabBarController.onTraitsChanged`).
- 줄어든 탭 바 옆의 한 줄 액세서리: UIKit은 탭 바와 액세서리를 함께 담은 뷰(`tabBar.superview`)의 방향으로 자리를 계산한다. 탭 바만 뒤집으면 양쪽 원형 버튼의 앞뒤가 바뀌어 폭이 음수가 되고, 액세서리가 화면 오른쪽 밖(x 388pt, 폭 374pt)에 놓였다(27.3 실측). 그래서 레이아웃마다 그 뷰의 `semanticContentAttribute`를 탭 바와 맞춘다(`NativeTabBarController.viewDidLayoutSubviews`). 맞추면 `Trailing`과 같은 폭(222pt)으로 두 버튼 사이에 놓인다.
  - 방향은 하위 뷰로 전해지지 않으므로 액세서리 내용의 방향은 그대로다. 컨트롤러 뷰나 액세서리 뷰의 방향을 바꾸는 것은 효과가 없었다.
- 한계: UIKit의 탭 목록이 역순이라 접근성 순서도 역순일 수 있다.

### 6.11 모달: 시트와 전체 화면 커버 (iOS)

**API** (commonMain `NativePresentation.kt`): 엔트리 메타데이터에 `nativeSheet(detents)`나 `nativeFullScreenCover()`를 더한다. `nativeScreen(...)`과 `+`로 합친다. 다른 플랫폼은 `NavEntry.nativePresentation`으로 읽는다. 별도 모달 백스택은 두지 않는다(7장 2026-12-16).

**세그먼트 규칙** (`ModalUpdate.kt`의 `modalStarts`)
- 백스택(탭이면 탭 엔트리 + 공유 엔트리)을 모달 선언이 있는 엔트리에서 나눈다. 첫 조각은 기존 스택, 그 뒤 조각은 각각 모달 하나다.
- 모달 선언이 없는 엔트리는 앞 조각 안에서 push된다. 그래서 모달 안 push와 모달 위 모달이 같은 규칙으로 표현된다.
- 첫 엔트리의 모달 선언은 무시한다. 모달을 띄울 화면이 없다.

**iOS 구조** (`ModalCoordinator.kt`)
- 스택(`NativeStack`, 또는 탭 하나)마다 `ModalCoordinator`가 하나다. 기존 `StackCoordinator`(base)와 모달마다 `ModalNavigationController` + `StackCoordinator`를 가진다. 모달 안의 push·pop·바 아이템·스크롤은 6.6장 규칙을 그대로 쓴다.
- 시트는 `.pageSheet`, 커버는 `.fullScreen`이다. 시트 높이는 `sheetPresentationController.detents`(medium, large)다. 선택한 높이는 UIKit이 가진다(가장 낮은 높이로 열림).
- 사용한 API는 모두 iOS 15 이하에 나왔다(`presentViewController` 5.0, `.pageSheet` 3.2, `UIAdaptivePresentationControllerDelegate`의 dismiss 콜백 13.0, `UISheetPresentationController`·detent·`animateChanges` 15.0). 그래서 `Ios26.kt`를 거치지 않는다.

**Kotlin → UIKit**
- 모달은 (첫 엔트리의 `contentKey`, 커버 여부)로 비교한다(`keptModals`). 같은 모달이면 유지하고, 시트 높이만 바뀌면 그 자리에서 바꾼다. 다르면 그 모달과 위 모달을 내리고 새로 띄운다.
- UIKit 전환은 한 번에 하나만 실행한다. present·dismiss·push 전환 중에 받은 상태는 전환이 끝난 뒤 다시 적용한다. 같은 입력을 다시 적용하면 아무것도 바뀌지 않는다(멱등).
- 내릴 모달이 있으면 먼저 내리고, 끝난 뒤 나머지를 적용한다. 여러 모달을 새로 띄울 때는 가려지는 모달을 애니메이션 없이, 맨 위 모달만 애니메이션으로 띄운다.
- 앱이 모달 엔트리를 빼서 내린 경우는 Kotlin에 다시 알리지 않는다(6.3장).

**UIKit → Kotlin**
- 사용자가 시트를 스와이프로 닫으면 `presentationControllerDidDismiss`에서 그 시트와 위 모달의 엔트리 수만큼 콜백을 맨 위부터 호출한다. 공유 엔트리는 `onSharedBack`, 나머지는 `onBack`이다(`nativeRemovals`).
- `presentationControllerWillDismiss`부터 전환이 끝날 때까지는 Kotlin 상태를 적용하지 않는다. 스와이프를 취소하면 아무것도 보고하지 않고 그동안 받은 상태를 적용한다.
- 스와이프 중에 Kotlin 백스택이나 엔트리의 표시 방식이 바뀌면 새 상태를 적용한다. 같은 키의 시트를 전체 화면 커버로 바꾸는 경우에도 이전 시트의 닫기 콜백을 보고하지 않는다. 모달 안 스택의 네이티브 pop도 같은 이유로 맨 위 스택이고 대기 중인 상태가 없을 때만 보고한다.
- 시트의 맨 위 화면에 back이 켜진 핸들러가 있으면 `presentationControllerShouldDismiss`가 `false`를 돌려주고, `presentationControllerDidAttemptToDismiss`에서 그 핸들러에 back을 보낸다(6.9장의 probe를 쓴다, `NativeBackHandling.takesDismissal`). forward 전용 핸들러는 시트를 막지 않는다.

**탭, 공유 화면, 루트 전환**
- 탭은 선택된 탭의 모달만 띄운다. 탭을 바꾸면 이전 탭의 모달을 애니메이션과 콜백 없이 내린다. 엔트리는 백스택에 그대로 있고, 탭을 다시 고르면 애니메이션 없이 다시 띄운다. 모달 화면은 탭 바 상태를 바꾸지 않는다(`hidesTabBar` 무시).
- 공유 화면은 탭 엔트리 뒤에 붙은 채로 같은 세그먼트 규칙을 따른다.
- 루트를 바꾸면 이전 계층의 모달을 애니메이션과 콜백 없이 내린다.

**함께 동작하는 기능**
- 강조색: 모달은 루트 뷰의 tint를 상속하지 않으므로 `ModalNavigationController`가 내비게이션 강조색을 직접 갖는다.
- 호스트 composition의 alert: 호스트는 루트 컨트롤러에서 present한다(`LocalUIViewController`). 모달이 떠 있으면 루트가 present할 수 없으므로, 루트의 `presentViewController`는 맨 위 모달에서 present한다.
- 키보드 여백: page sheet는 아래 화면의 `viewDidDisappear`를 부르지 않는다. 모달에 가린 화면의 `KeyboardInset`은 키보드 알림을 무시한다(`isCoveredByModal`).
- 상태 복원: 복원한 백스택의 모달은 루트가 화면에 나타난 뒤(`viewDidAppear`) 애니메이션 없이 띄운다. 화면 밖에서는 present할 수 없다.
- 상태 저장과 ViewModel 정리, 바 아이템, 검색, FAB, 네이티브 스크롤은 모달 안의 `StackCoordinator`가 기존 방식으로 처리한다. 스와이프로 닫힌 시트의 화면은 콜백을 보낸 뒤 composition에서 내린다.

**Android와 Desktop**: 라이브러리는 모달을 그리지 않는다. 앱이 `NavDisplay`의 `SceneStrategy`에서 `nativePresentation`을 읽는다. 예제의 `NativeSheetSceneStrategy`는 맨 위 시트 엔트리를 Material 3 `ModalBottomSheet`(`OverlayScene`)로 띄우고, 시트의 바 선언을 별도 `NativeBarState`로 모아 시트 머리글에 그린다. 툴바 선언은 시트 아래쪽에 그린다. 시트가 절반 높이로 열려 있으면 바텀시트의 아래쪽이 화면 밖에 있어서 툴바는 시트를 끝까지 올려야 보인다. 이 단순한 전략에서는 시트 뒤에 push한 엔트리가 전체 화면으로 보인다.

**검증**
- `ModalUpdateTest`(commonTest): 세그먼트 분할, 모달 유지 판단, 스와이프 보고와 새 상태 우선, 메타데이터 접근자.
- `ModalCoordinatorTest`(iosTest): 앱 scene이 없는 테스트 프로세스에서는 UIKit present가 끝나지 않는다(iOS 27.3 실측: 애니메이션 없이 띄워도 `isBeingPresented`에 머문다). 그래서 `ModalCoordinator`의 present·dismiss를 `ModalPresenter`로 분리하고, 테스트는 모달마다 자기 창에 띄우는 가짜 presenter를 쓴다. UIKit 자체의 시트 전환과 스와이프는 XCUITest로 확인한다.
- `ModalUITests`(XCUITest, iOS 18.5와 27.3): 시트 스와이프 닫기와 취소, large 높이와 시트 안 스크롤, 시트 안 push와 가장자리 스와이프, 작성 중 핸들러 가드와 키보드, 시트 안 툴바(상태를 따르는 활성 여부, push한 화면에서 숨김과 돌아왔을 때 표시), 커버의 닫기 버튼과 커버 안 push. 결과는 docs/verification.md 8장에 있다.
- 확인하지 않은 것: 루트의 present 전달(호스트 alert), 모달에 가린 화면의 키보드 알림 무시, 탭·루트 전환 때의 실제 UIKit dismiss(iosTest의 가짜 presenter로만 확인), 검색이 활성화된 화면 위의 present.

**한계**
- 시트를 스와이프할 때는 시트 맨 위 화면의 핸들러만 확인한다. 시트 안에서 push한 화면이 위에 있으면 아래 화면의 핸들러를 거치지 않고 시트 전체가 닫힌다(뒤로 버튼 길게 누르기 메뉴와 같은 성격, 6.9장).
- 처음 버전에서 뺀 것: 사용자 지정 높이, 선택한 높이 상태, grabber, `largestUndimmedDetentIdentifier`, 모서리 반경, edge-attached, iPad `prefersPageSizing`, `formSheet`·popover·`overFullScreen`·커스텀·zoom 전환, 앱 옵션으로서의 `isModalInPresentation`, iOS 26 이후 시트 API(glass 배경, `preferredPlacement`, `backgroundEffect`), 자동 닫기 버튼, 다른 플랫폼에서 라이브러리가 그리는 시트, scope의 세그먼트 도우미.
- iPad regular 너비에서 시트 높이와 위치는 확인하지 않았다.

### 6.12 탭 바 최소화와 액세서리 (iOS 26 이상)

**API** (commonMain `NativeTabBarAccessory.kt`, `NativeNavigation.kt`)
- `NativeTabs(tabBarMinimizeBehavior = ...)`: `Automatic`(기본값), `OnScrollDown`, `OnScrollUp`(2026-12-29, 채팅처럼 맨 아래에서 시작하는 콘텐츠용)이 있다. UIKit의 `never`는 요청이 없어 넣지 않았다.
- `NativeTabs(bottomAccessory = { placement -> ... })`: Compose로 선언하는 액세서리다. 배치는 `NativeAccessoryPlacement`(`Expanded`, `Inline`)로 받는다. `null`이면 액세서리가 없다.
- `isNativeBottomAccessoryAvailable`: iOS 26 이상에서만 `true`다. 다른 플랫폼은 항상 `false`다.
- `nativeScreen(hidesBottomAccessory = true)`: 그 화면이 맨 위에 있는 동안 액세서리를 숨긴다(아래 **화면별 숨김**). 1.0.0의 `nativeScreen` 두 오버로드는 그대로 두고, `hidesBottomAccessory`를 필수로 받는 오버로드를 더했다(`hidesNavigationBar`는 `Boolean?`, `null`이면 선언하지 않음). 두 필수 매개변수 오버로드는 JVM 시그니처가 같아질 수 없어 하나로 합쳤다.
- 다른 플랫폼: `NativeNavigationScope.tabBarMinimizeBehavior`와 `bottomAccessory`로 넘긴다. 마지막 엔트리가 `hidesBottomAccessory`이면 `bottomAccessory`는 `null`이다. 1.0.0 기준으로 scope를 구현한 앱 코드가 컴파일되도록 기본값을 둔다(7장 2026-12-16 `prominentTab`과 같은 이유).
- `NativeStack`에는 탭 바가 없으므로 두 기능을 두지 않는다.

**최소화** (`Ios26.kt`의 `setMinimizeBehaviorIfAvailable`)
- 시스템은 `setContentScrollView`로 등록한 스크롤 뷰를 보고 탭 바를 줄인다. Navite의 스크롤 proxy(6.5장)는 실제 `UIScrollView`라서 순수 UIKit과 결과가 같다(27.3 실측). 빠르게 아래로 끌면 줄고, 위로 끌면 펼쳐진다. 느리고 짧게 끈 뒤 맨 위로 돌아가도 펼쳐지지 않는 것까지 순수 UIKit과 같다.
- 스크롤하지 않는 화면(`nativeContentPadding`만 쓰는 화면)에서는 줄지 않는다.
- `OnScrollUp`: 맨 위에서 당기면 UIKit이 그때마다 접힘과 펼침을 번갈아 바꾼다(순수 UIKit도 같음, 27.3 실측). 그래서 맨 위 150pt(짧은 콘텐츠는 절반) 안에서는 `ScrollProxy.updateTabBarScrollView()`가 `setContentScrollView(_:for: .bottom)`에 움직이지 않는 스크롤 뷰를 넣어 탭 바가 지금 상태로 남게 한다. `nil`을 넣으면 UIKit이 화면의 스크롤 뷰를 다시 찾아 막히지 않는다. 바운스를 끄면 러버밴딩이 사라지고, 팬이 시작될 때만 위쪽 여백을 늘리면 되튀는 중에 빠르게 다시 당길 때 막히지 않아 쓰지 않는다. `OnScrollDown`은 맨 아래에서 같은 일이 있지만 시스템 동작 그대로 둔다.
- `OnScrollUp`: 위로 끌면 줄고, 튕겨서 맨 아래에 닿으면 펼쳐진다. 천천히 끌어 맨 아래에서 멈추면 줄어든 채로 남는다. 순수 UIKit 대조군도 같다(27.3 실측, 2026-12-29).
- `OnScrollUp`과 다른 값 사이를 바꾸면 `TabsLayout`이 각 화면을 다시 레이아웃해 탭 바가 따를 스크롤 뷰를 바로 정한다. 다음 팬이 시작된 뒤에 바꾸면 UIKit이 그 팬을 무시해, 맨 위에서 `OnScrollDown`으로 바꾼 직후의 첫 스크롤에 탭 바가 줄지 않았다(27.3 실측, 2026-12-30).
- iPhone(27.3)에서 `Automatic`은 빠르게 아래로 스크롤해도 탭 바를 줄이지 않는다(예제를 잠시 `Automatic`으로 바꿔 XCUITest로 확인). iPad에서는 확인하지 않았다.

**액세서리 구조** (`BottomAccessory.kt`)
- `TabsLayout`은 처음 액세서리를 받을 때 `BottomAccessory`를 만들고, 탭이 있는 동안 유지한다. `UITabAccessory`와 content view를 하나씩 만들어 재사용한다.
  - `null`을 받으면 `setBottomAccessory(nil, animated)`로 내린다. 다시 람다를 받으면 같은 객체를 붙인다. 처음 적용할 때만 애니메이션 없이 붙인다.
  - 람다가 바뀌면 상태(`mutableStateOf`)만 바꾼다. `null`인 동안에도 마지막 람다를 유지해서, 다시 나타날 때 바로 그린다.
- UIKit은 content view를 하나만 쓴다(`initWithContentView:`, readonly). 배치 변화는 그 뷰의 trait `tabAccessoryEnvironment`로 알린다. `Regular`는 `Expanded`, `Inline`은 `Inline`으로 바꾼다. 그 밖(`None`, `Unspecified`)에서는 마지막 배치를 유지한다. UIKit은 액세서리를 애니메이션으로 뗄 때 약 0.3초 동안 창에 남은 뷰에 `None`을 준다(27.3 iosTest 측정). 이전처럼 `Expanded`로 바꾸면, 한 줄 자리에서 사라지는 액세서리가 잠깐 펼친 배치로 그려졌다(녹화 프레임). 뷰는 `traitCollectionDidChange`와 `didMoveToWindow`에서 trait을 읽는다. `registerForTraitChanges`는 26.0 클래스 `UITraitTabAccessoryEnvironment`를 참조해야 해서 쓰지 않는다(6.4장).
- `UITabAccessory`는 Objective-C 런타임으로 만든다(6.4장).
- content view에는 `ComposeUIView(opaque = false)`를 올린다. CMP는 이 뷰가 창에 들어가면 composition을 만들고, 창에서 나가면 바로 dispose한다(27.3 실측). 탭 전환과 시트에서는 composition이 유지된다. 전체 화면 커버와 `null`에서는 다시 만들어진다.
- 상태: 호스트 composition의 `rememberSaveableStateHolder`로 감싼다. 그래서 액세서리 안의 `rememberSaveable`은 composition을 다시 만들어도 유지되고, 호스트 상태와 함께 저장된다. `remember`는 초기화되므로 재생 상태 같은 값은 앱이 갖는다.
- 순환 참조: composition 람다는 상태 객체만 잡는다. 뷰를 잡으면 뷰 → composition → 뷰로 참조가 돌아 둘 다 해제되지 않는다.
- 테마: `NativeNavigationFrame`의 `providers`만 적용하고 `frame`은 적용하지 않는다(`NativeScreenFrame.Provide`). `frame`은 Scaffold, Surface 같은 화면 UI를 그릴 수 있어 높이 48pt인 액세서리에 맞지 않는다. 앱은 액세서리 안에서 테마를 감싼다.
- 크기, 터치, 접근성: 높이를 선언하지 않으면 UIKit이 content view의 크기와 위치를 정한다(iPhone 17, 27.3: 펼침 폭 360pt, 한 줄 222pt, 높이 48pt). 터치와 접근성은 `ComposeUIView`가 처리한다. XCUITest는 액세서리 안 버튼을 접근성 라벨로 찾아 탭한다.

**탭 바를 숨긴 화면** (`hidesTabBar`, 공유 화면)
- UIKit은 `hidesBottomBarWhenPushed` 화면에서도 액세서리를 화면 아래에 `Inline`으로 남긴다(순수 UIKit 대조군, 27.3: 하단 안전 영역 76pt). Navite도 액세서리를 그대로 둔다.
- 이 화면의 하단 여백은 원래 창의 하단 안전 영역(홈 인디케이터, 34pt)이다. 액세서리가 있으면 스택(`UINavigationController.view`)의 하단 안전 영역을 쓴다(`NativeTabBarController.bottomInsetWithHiddenTabBar`). 그래서 네이티브 스크롤 여백과 FAB가 액세서리 위로 올라간다.
  - 탭 바가 아직 보이는 push 시작 시점에는 같은 창 크기에서 마지막으로 잰 값을 쓴다. 탭 바를 숨긴 직후 다시 잰다.
  - 액세서리가 없거나 iOS 26 미만이면 이전처럼 창의 값을 쓴다.
- 검토한 대안: 탭 바와 함께 액세서리를 숨기는 방식은 UIKit 동작과 다르다. 또 composition이 다시 만들어져서 돌아올 때 액세서리가 잠깐 비어 보인다.
- 이 화면에 툴바가 있으면 액세서리가 툴바를 덮는다(순수 UIKit도 같음). 그 화면은 `hidesBottomAccessory`로 액세서리를 숨긴다(6.7장 툴바, 예제 Row 5, 아래 **화면별 숨김**).

**탭 묶음의 폭** (iPhone 18 Pro 크기 402pt, 27.3 순수 UIKit 측정, 탭 2개와 검색 탭)
- 검색 탭을 강조하면(원형 버튼으로 분리):
  - 액세서리가 없으면 탭 묶음은 내용 폭만큼이다(x 21pt, 폭 188pt, 탭 94pt). 검색 원형 버튼(x 319pt, 폭 62pt)과 110pt 떨어진다.
  - 액세서리가 있으면 UIKit은 탭 묶음을 액세서리 폭에 맞춰 늘린다(폭 290pt, 탭 141pt, 원형 버튼과 8pt).
- 검색 탭을 강조하지 않으면(같은 묶음에 세 번째 탭):
  - 액세서리가 없으면 묶음이 가운데에 내용 폭으로 놓인다(x 64pt, 폭 274pt, 탭 94pt).
  - 액세서리가 있으면 묶음이 액세서리 폭이 된다(x 21pt, 폭 360pt, 탭 124pt).
- `tabBarMinimizeBehavior`와 `UITabBar.itemPositioning`(`.centered`, `.fill`)은 폭을 바꾸지 않았다. 27.3 SDK에서 이 배치에 영향을 주는 API는 `prominentTabIdentifier`, `automaticallyActivatesSearch`, `bottomAccessory`뿐이다. 액세서리 없이 분리한 묶음을 원형 버튼까지 늘리는 방법은 없다.
- 그래서 액세서리를 붙이거나 떼면 탭 바 모양이 바뀐다.

**화면별 숨김** (`hidesBottomAccessory`, 7장 2026-12-17)
- `NativeTabBarController.screenHidesAccessory`: 선택된 탭에서 UIKit이 보이는 화면이 액세서리를 숨기는지다. `BottomAccessory`는 앱이 액세서리를 선언했고 이 값이 `false`일 때만 붙인다.
- 화면은 나타날 때(`viewWillAppear` 뒤의 `updateTabBarVisibility`, 스택 갱신 뒤의 같은 함수) 자기 값을 쓴다. 탭 바 처리보다 먼저 쓴다.
  - push: 숨기는 화면이 나타나면서 액세서리를 애니메이션으로 뗀다.
  - 뒤로 버튼·스와이프 pop: 돌아오는 화면의 `viewWillAppear`가 전환 시작에 액세서리를 다시 붙인다. Kotlin 백스택은 전환이 끝난 뒤에 바뀌므로, 앱이 `bottomAccessory`를 `null`로 바꾸는 방식으로는 이 시점을 맞출 수 없다. 탭 바는 아래 **push와 pop**처럼 전환과 함께 돌아오고, 처음부터 넓은 모양이다.
  - 스와이프 취소: 전환 완료 콜백과 다시 나타나는 원래 화면이 그 화면의 값으로 되돌린다. 스와이프하는 동안에는 액세서리가 탭 바와 함께 손가락을 따라 올라온다. 취소하면 아래로 돌아간 뒤 사라진다(27.3 녹화 프레임). 완료 콜백은 탭 바를 먼저 되돌리고 액세서리를 뗀다. 순서가 반대이면 탭 바가 보이는 상태에서 떼어져, 액세서리가 FAB 위(약 750pt)로 올라가며 사라졌다.
  - 탭 전환에서도 나타나는 화면이 정한다(iosTest). 전체 화면 커버를 닫을 때도 같은 경로(`viewWillAppear`)지만 확인하지 않았다. 모달 안 화면은 탭 바 컨트롤러가 없어 관여하지 않는다.
- 앱 상태 변화(같은 화면의 metadata 변경)는 스택 갱신에서 애니메이션 없이 반영한다.
- 이전 방식(앱이 백스택의 맨 위를 보고 `null`을 넘김)에서는 pop이 끝난 뒤에 액세서리가 붙었다. 전환 중과 직후의 탭 바가 좁은 모양으로 나왔다가 넓어졌다.

**높이** (`bottomAccessoryHeight`, 7장 2026-12-30)
- UIKit에는 액세서리의 높이를 정하는 API가 없다. 슬롯은 content view가 요청하는 크기와 상관없이 48pt다(27.3).
- 선언한 높이가 슬롯보다 크면 `BottomAccessory.place()`가 content view의 frame을 슬롯 위로 늘린다. 시스템 glass는 content view의 frame과 `cornerConfiguration`을 따라온다. 문서에 없는 동작이며 27.3에서 실측했다. 슬롯 크기는 `superview.bounds`로만 읽는다.
- 높이는 `NativeAccessoryHeight`로 고른다. `System`(기본값, 48pt), `Content`(내용 높이), `Fixed(dp)`가 있다.
- `Content`: 내용을 최대 높이 없이, 시스템 높이를 최솟값으로 재고(`wrapContentHeight(unbounded = true)`) 위쪽에 맞춘다. 잰 값은 `onSizeChanged`에서 받아 다음 main queue 턴에 적용한다. 높이를 바꾸면 Compose 레이아웃이 다시 돌기 때문이다. 처음 잰 값은 애니메이션하지 않는다.
  - `Inline`에서도 잰다. 그때는 위쪽 48pt만 보이지만, 앱이 큰 내용을 그려야 탭 바를 펼칠 수 있다. 예제는 보이지 않는 부분을 접근성에서 뺀다.
  - 기본값으로 하지 않은 이유: 높이를 채우거나 세로로 스크롤하는 기존 내용은 최대 높이가 없으면 모양이 바뀌거나 종료된다.
- 높이는 시스템 높이와 안전 영역 위쪽 끝 사이로 제한한다. 시스템 높이보다 큰 값을 한 번도 선언하지 않으면 content view에 손대지 않는다.
- 안전 영역: 늘어난 만큼을 탭 바가 보이는 화면마다 `additionalSafeAreaInsets`에 넣는다. 탭 바 컨트롤러에 넣으면 탭 바도 올라간다. 스택에 넣으면 push와 pop 중에 탭 바를 숨긴 화면이 움직인다.
- 터치: UIKit의 뷰는 슬롯 밖의 터치를 받지 않는다. 늘어난 동안 탭 바 컨트롤러의 뷰 위에 투명한 `AccessoryTouchView`를 두고 `hitTest`를 content view로 넘긴다. 나머지 터치는 화면으로 간다.
- 최소화: 늘어난 동안 `never`를 쓰고, 접으면 선언한 값으로 되돌린다. 줄어든 탭 바는 `never`가 되는 즉시 애니메이션 없이 펼쳐진다. 그래서 content view를 이전에 보이던 자리에 다시 놓고 거기서 애니메이션한다. 그 자리에 탭이 나타나므로 탭 바는 0.15초 뒤에 페이드인한다. 접은 뒤에는 다음 스크롤까지 펼친 상태로 남는다.
  - 새 높이가 시스템 높이 이하라면 최소화 설정과 탭 바의 투명도를 그대로 둔다.
- 애니메이션: frame, 안전 영역, 입력창, 목록의 하단 여백이 한 스프링(0.4초, bounce 0)으로 움직인다. 줄어든 탭 바가 펼쳐질 때 UIKit은 안전 영역(83→139pt)을 애니메이션 없이 바꾼다. 그 변화는 `followSafeArea`(`ScrollProxy.followInsets`)로 감싸 같은 스프링을 따르게 한다. 이전에는 목록만 첫 프레임에 56pt 튀었다(27.3). 도중에 바꾸면 현재 위치에서 이어진다. Reduce Motion이면 바로 적용한다.
- 탭 바를 숨긴 화면에서는 시스템 높이로 돌아가고, 돌아오면 선언한 높이가 된다. 전환과 스와이프를 따라 바뀐다.
- 확인하지 않은 것: 실제 기기, iPad, iPhone Duo, 26.x, RTL, VoiceOver 탐색.

**push와 pop** (탭 바를 숨기는 화면, 7장 2026-12-17)
- 순수 UIKit `hidesBottomBarWhenPushed`(27.3 대조군, presentation layer 측정)
  - push: 탭 아이콘이 첫 프레임에 사라지고, 빈 glass가 제자리에서 전환 곡선을 따라 약 0.3초 동안 페이드된다. 액세서리는 전환을 따라 내려가며(735pt에서 798pt, 폭 360pt에서 346pt) `Inline`이 된다.
  - pop: 탭 바가 처음부터 보이고, 액세서리가 전환을 따라 올라간다.
  - 스와이프 pop: 액세서리 위치가 손가락 진행을 따라간다.
- Navite는 나타나는 화면의 `viewWillAppear`에서 전환의 alongside 애니메이션으로 `setTabBarHidden(_, animated: true)`를 등록한다(`transitionTabBarInPlace`). 액세서리가 있든 없든 같은 경로다.
  - push는 순수 UIKit과 프레임 단위로 같다. pop은 탭 바가 페이드인된다. alongside 안에서는 `animated: false`로 불러도 페이드되어, 처음부터 보이는 모양은 얻지 못했다.
  - 스와이프 pop: 탭 바의 투명도와 액세서리 위치가 손가락 진행을 따라간다(27.3 예제, 손을 멈춘 동안의 프레임).
  - 등록 시점: 같은 `viewWillAppear` 안이어야 한다. 다음 main queue 턴에 등록하면 27.3은 탭 바와 액세서리가 전환 내내 그대로 있다가 끝에서 점프했고, 18.5는 등록되지 않았다. 이전에 "UIKit은 전환이 끝날 때까지 액세서리를 옮기지 않는다"고 본 것은 이 때문이었다.
  - 안전 영역: UIKit이 전환 중 두 화면의 안전 영역을 유지한다(27.3: 139pt). 그래서 전환용 탭 바와 `additionalSafeAreaInsets` 예약을 쓰지 않는다. push에서는 숨긴 직후 `performWithoutAnimation` 안에서 레이아웃하고 하단 여백을 다시 잰다(위 **탭 바를 숨긴 화면**).
  - 스와이프 취소: 완료 콜백이 맨 위 화면에 맞춰 탭 바를 애니메이션 없이 다시 숨긴다. UIKit은 화면에서는 변경을 되돌리지만 탭 바의 상태는 바뀐 채로 둔다. 그래서 애니메이션으로 숨기면 탭 바와 액세서리가 한 프레임 다 보였다가 내려간다(27.3 대조군: 투명도 1, 액세서리 735pt). 순수 UIKit도 덜하지만 같은 모양이다(투명도 0.71, 753pt).
- iOS 26 미만은 6.1장의 전환용 탭 바를 쓴다. 액세서리는 없다.

**모달**: 시트는 액세서리 위에 뜨고, 액세서리 composition은 유지된다. 전체 화면 커버는 탭 바 컨트롤러를 창에서 떼므로 composition이 dispose되고, 커버를 닫으면 다시 만들어진다.

**검증**
- `NativeNavigationScopeTest`(commonTest): scope 전달과 기본값, 1.0.0 기준 구현의 컴파일, `hidesBottomAccessory` metadata와 마지막 엔트리에서만 `bottomAccessory`가 `null`인지.
- `TabsLayoutTest`(iosTest, 18.5와 27.3): 최소화 값 반영, 액세서리 객체 유지·`null`·재설정, 런타임 생성의 참조 수, trait과 배치의 대응, 탭 바를 숨긴 화면의 여백, push와 pop 중 탭 바 상태와 액세서리의 화면상 위치(iOS 26 이상은 전환용 탭 바 없이 시작값과 끝값 사이, 그 아래는 전환용 탭 바), `hidesBottomAccessory` 화면이 맨 위일 때만 떼기(위로 push, 탭 전환 포함), UIKit이 시작한 pop에서 백스택이 바뀌기 전에 다시 붙이기. 18.5에서는 아무것도 적용되지 않는지 확인한다.
- `TabBarUITests`(XCUITest): 스크롤로 줄이고 펼치기, 한 줄 배치에서 탭, 전체 화면 커버 뒤 `rememberSaveable` 유지, 탭 바를 숨긴 화면에서 FAB가 액세서리 위에 있는지, 뒤로 버튼과 스와이프로 돌아오면 펼친 배치인지. 18.5에서는 예제의 대체 UI를 확인한다.
- 영상(27.3, 녹화 프레임): 뒤로 버튼 pop, 느린 스와이프 pop, 취소한 스와이프. 2026-12-17 push와 pop 변경 뒤에는 push, 뒤로 버튼 pop, 손을 멈춘 느린 스와이프(취소와 완료, Row 4와 Row 5)를 다시 봤다. 취소 직후의 깜빡임은 녹화 프레임의 액세서리 위치로 비교했다.
- 툴바가 있는 숨김 화면(2026-12-17): `TabsLayoutTest`가 여백이 툴바를 포함하는지, `NavigationUITests`가 예제 Row 5(`hidesBottomAccessory`)에서 FAB와 툴바 위치, 스와이프 취소 뒤 액세서리가 다시 빠지는지, 탭 바와 액세서리 복귀와 넓은 탭 묶음을 확인한다. 27.3 녹화 프레임으로 push, 뒤로 버튼 pop, 취소한 스와이프를 봤다. `TabsLayoutTest`는 push 중에 바 버튼이 기다리는 동안 툴바가 이미 보이고 화면의 안전 영역이 툴바를 포함하는지도 확인한다. 액세서리를 남긴 채 툴바를 쓰는 화면은 UIKit이 툴바를 덮으므로 지원하지 않는다.
- 확인하지 않은 것: iPad(사이드바, 상단 탭 바), 가로 모드, 공유 화면의 액세서리(탭 바 숨김 화면과 같은 코드 경로), 상태 복원 뒤 액세서리의 `rememberSaveable`.

**한계**
- 처음 버전에서 뺀 것: `never` 최소화, 탭별 액세서리 표시(앱이 `null`로 처리한다), iPad 사이드바와 탭 그룹. 화면별 숨김은 `hidesBottomAccessory`로 지원한다.

### 6.13 탭 사이드바와 접힌 곳 정보 (iOS)

**API** (commonMain `NativeTabBarAccessory.kt`, `NativeFold.kt`)
- `NativeTabs(tabSidebar = ...)`: `NativeTabSidebar`의 세 값이다. 기본값은 `None`이다. 앱 사이드바(`sidebar`, 6.14장)를 선언하면 무시한다(2026-12-19에 `sidebar`에서 이름을 바꿈).
  - `None`: `mode = .automatic`. 탭 바만 쓴다.
  - `Adaptable`: `mode = .tabSidebar`. iPad는 넓은 창(가로)에서 사이드바를, 그 밖에서는 탭 바와 사이드바 열기 버튼을 보인다. iPhone은 탭 바를 쓴다.
  - `Preferred`: `Adaptable`에 iOS 27 이상의 `sidebar.preferredPlacement = .sidebar`를 더한다. 폴더블 iPhone의 안쪽 화면과 가로로 둔 Pro Max·Air처럼 넓은 iPhone은 이 값이어야 사이드바를 보인다. iPhone 17 같은 일반 iPhone은 가로에서도 탭 바다. iPad에서는 `Adaptable`과 같게 보인다. 27 미만에서는 `Adaptable`과 같다.
  - 다른 플랫폼: `NativeNavigationScope.tabSidebar`로 넘긴다. 1.0.0 기준 scope 구현이 컴파일되도록 기본값(`None`)을 둔다.
- `currentNativeFold(): NativeFold?`, `currentNativeOcclusions(): List<Rect>`, `isNativeFoldAvailable`
  - `NativeFold(bounds, keepClearBounds, orientation, isSeparating)`. 좌표는 화면 Compose 루트의 픽셀이다(`positionInRoot()`와 같은 좌표계). `bounds`는 접힌 곳 자체(Duo에서는 폭 0), `keepClearBounds`는 콘텐츠를 비워 둘 영역이다. `isSeparating`은 반쯤 접힌 상태다.
  - iOS 27.1 이상에서만 값이 있다. 그 아래와 다른 플랫폼은 `null`과 빈 목록이고 `isNativeFoldAvailable`은 `false`다. Android 앱은 material3-adaptive의 `currentWindowAdaptiveInfo().windowPosture`로 힌지를 읽는다(7장 2026-12-18).
  - 화면 콘텐츠(엔트리와 `frame`)에서만 값이 있다. 호스트 composition, 탭 바 액세서리, 하단 입력창의 composition에서는 `null`이다.
- 분할 화면(`UISplitViewController`), 탭 그룹(`UITabGroup`), 사이드바 머리글·바닥글, 힌지 각도와 닫힘 상태는 두지 않는다(아래 **한계**).

**사이드바** (`Ios26.kt`의 `setSidebar`, `TabsLayout.update`, 27.3 실측)
- 값이 바뀔 때만 `mode`와 `preferredPlacement`를 쓴다. 탭, 각 탭의 스택, 선택한 탭은 그대로다(`TabsLayoutTest.sidebarFollowsTheDeclaration`).
- 사이드바 항목은 `UITab`의 제목·이미지·배지를 쓴다. 사이드바에서 고른 탭도 탭 바와 같은 delegate(`didSelectTab`)로 앱에 전달된다.
- UIKit은 화면을 사이드바 아래 창 전체 폭에 두고, 사이드바 폭만큼 화면의 왼쪽 안전 영역을 늘린다. `rememberNativeScroll`과 `nativeContentPadding()` 여백이 이를 포함하므로 화면 코드는 바꿀 필요가 없다.
- iPad Pro 11(M5)
  - 세로: `Adaptable`과 `Preferred` 모두 위쪽 떠 있는 탭 바와 사이드바 열기 버튼을 보인다.
  - 가로: 사이드바(항목 폭 244pt)를 보인다. `hidesTabBar` 화면을 push해도 사이드바는 남는다.
  - 사이드바의 Edit 버튼은 편집 모드("Drag to customize items in the sidebar or tab bar")를 연다. Navite는 `UITab.allowsHiding`을 켜지 않아 항목을 숨기거나 옮길 수 없다(끌어도 순서가 그대로). 탭 매핑은 `UITab` 객체로 하므로 순서와 상관없다.
  - `None`으로 바꾸면 사이드바가 닫히고 위쪽 탭 바만 남는다. 다시 `Adaptable`로 바꾸면 사이드바가 돌아온다.
  - 사이드바에도 내비게이션 바가 있다. XCUITest에서 `app.navigationBars.buttons` 첫 버튼은 화면의 뒤로 버튼이 아니라 Edit 버튼일 수 있다.
- iPhone Duo 안쪽 화면(951×669pt, regular·regular)
  - `None`과 `Adaptable`은 오른쪽 가장자리의 세로 탭 바 레일(x=881)을 쓴다. `Adaptable`만으로는 `sidebar.isAvailable`이 `false`다.
  - `Preferred`: 사이드바(항목 폭 240pt)를 보인다. 반쯤 접으면 UIKit이 사이드바를 접힌 곳 왼쪽 절반(항목 폭 435pt)에, 화면을 오른쪽 절반에 둔다(화면의 왼쪽 안전 영역 495.67pt).
  - 반쯤 접힌 상태의 미니 플레이어 액세서리: 사이드바가 있으면 오른쪽 절반 아래에 좁게(약 170pt), 없으면 왼쪽 절반으로 옮겨진다. 둘 다 UIKit의 배치다.
  - 바깥 화면(466×678pt, compact)에서는 사이드바를 쓰지 않고 오른쪽 레일(x=396)에 탭 바를 둔다.
- iPhone 17 Pro Max(27.3, 가로 956×440pt): `Preferred`는 사이드바(항목 폭 186pt)를, `Adaptable`과 `None`은 하단 탭 바를 보인다. 세로는 세 값 모두 탭 바다.
- iPhone Air(27.3, 가로 912×420pt): Pro Max와 같다. `Preferred`는 사이드바(항목 폭 180pt)를, `Adaptable`과 `None`은 하단 탭 바를 보인다. 세로는 `Preferred`도 탭 바다.
- iPhone 17(27.3): 세로와 가로(874×402pt) 모두 `Preferred`도 하단 탭 바다. 가로 크기 등급이 regular인 iPhone(Pro Max, Air)만 가로에서 사이드바를 받는 것으로 보인다. 크기 등급은 직접 읽지 않았다. iOS 18.5는 `mode`만 적용한다.

**접힌 곳 읽기** (`Ios26.kt`의 `reservedRegionsIfAvailable`, `ReservedRegionsProbe.kt`)
- iOS 27.1의 `UIView.reservedRegions(ofKind:options:)`로 division(접힌 곳)과 occlusion(가림) 영역을 비활성 영역까지 읽는다. 바인딩(27.0 SDK)에 없는 API라 Objective-C 런타임으로 부르고, `UIViewReservedRegion`의 `frame`, `margins`, `active`는 KVC로 읽는다(6.4장).
- 각 화면(`ComposeScreenController`)은 Compose 뷰 맨 뒤에 빈 뷰(probe)를 하나 넣는다. probe가 Compose 뷰 전체를 덮으므로 영역이 Compose 루트 좌표로 나온다. 터치를 받지 않고, 27.1 미만에서는 만들지 않는다.
- probe는 `layoutSubviews`에서 영역을 읽는다. UIKit은 레이아웃 중 읽은 영역이 바뀌면 그 뷰를 다시 레이아웃한다. 반쯤 접기와 펼치기처럼 크기가 그대로인 변화도 따라갔다(`SidebarFoldUITests`). 창 밖에서는 마지막 값을 유지하고, 창에 들어오면 다시 읽는다. 값이 같으면 상태를 쓰지 않는다. 가로 iPad에서 30초 동안 probe 레이아웃은 6번이었다.
- 변환(`NativeFold.kt`의 `fold`): 활성 division 영역이 있으면 그것을, 없으면 첫 영역을 쓴다. `keepClearBounds`는 `frame`, `bounds`는 `frame`에서 `margins`를 뺀 영역이다. 높이가 폭 이상이면 `Vertical`이다. occlusion은 활성인 것만 돌려준다.
- 실측(Duo 27.3)
  - 안쪽 화면: division `{455.5, 0, 40×669}`, 좌우 margin 20pt. 펼치면 비활성, 반쯤 접으면 활성이다. occlusion은 `{677.3, 21, 58×37}`(비활성)과 `{867, 0, 84×124}`(활성)이다.
  - 바깥 화면: division이 없고 활성 occlusion이 2개다.
  - 디스플레이를 바꾸는 동안 이전 값이나 회전한 값이 잠깐 보일 수 있다(실험 로그). 값이 바뀌면 다시 읽으므로 곧 맞춰진다.
  - iPad Pro 11, iPhone 17에는 division이 없다.
- UIKit은 iOS 27.1 SDK 이상으로 빌드한 앱에만 영역을 채운다(SDK 헤더). 예제는 Xcode 27.3으로 빌드했다.

**예제** (`Profile.kt`): MY 탭 첫 화면이 내비게이션 바와 사이드바 여백(`nativeContentPadding()`)을 뺀 콘텐츠 영역을 `boundsInRoot()`로 잰다. 반쯤 접혔고 `keepClearBounds`가 그 영역 안에 있으면 두 영역으로 나눈다. 반쯤 접힌 Duo에서 사이드바가 있으면 접힌 곳이 사이드바 쪽에 있어 나누지 않는다.

**검증**
- commonTest: `NativeFoldTest` 7개, `NativeNavigationScopeTest.tabSidebarReachesTheScope`
- iosTest: `TabsLayoutTest.sidebarFollowsTheDeclaration`, `ReservedRegionsTest`(27.1 이상에서 probe 위치·터치·크기와 값 전달, 그 아래에서 probe 없음)
- XCUITest `SidebarFoldUITests` 3개: iPhone(설정을 바꿔도 탭 바 유지), iPad(가로 사이드바, 편집 모드, `None`·`Adaptable` 전환), iPhone Duo(펼침·반쯤 접힘·닫힘과 사이드바, 접힌 곳 기준 분할)

**한계**
- 분할 화면(`UISplitViewController`, 목록·상세)과 탭 그룹(`UITabGroup`), 사이드바 머리글·바닥글은 지원하지 않는다.
- 사이드바 편집 모드에서 항목을 숨기거나 옮기는 사용자 설정은 쓸 수 없다(`allowsHiding`을 켜지 않음).
- 힌지 각도와 닫힘 상태(`UIHingeInteraction`)는 제공하지 않는다. 접힌 상태는 바깥 화면으로 바뀌므로 화면에는 접힌 곳이 없는 것으로 나온다.
- Android·Desktop·Web은 접힌 곳을 읽지 않는다. 다른 플랫폼에서 `tabSidebar`는 값만 넘긴다.
- 확인하지 않은 것: 실기기, iPad의 Stage Manager 창 크기 변화, 시트 안 화면의 접힌 곳 좌표, iPhone 17 Pro Max·iPhone Air·iPhone 17 외 iPhone의 가로 화면.

### 6.14 앱 사이드바 (iOS)

탭과 상관없는 앱 내용(폴더, 보관함, 필터)을 내비게이션 옆에 두는 사이드바다. 탭 사이드바(6.13장)는 탭 목록을 다르게 보여 줄 뿐이라, 앱 내용을 넣을 수 없다. 넓은 창에서만 보인다. 좁은 창에는 UIKit의 옆 사이드바가 없고, 라이브러리는 대체 모양을 그리지 않는다.

**API** (commonMain `NativeSidebar.kt`)
- `NativeStack(sidebar = ...)`, `NativeTabs(sidebar = ...)`: `NativeSidebar(state, content)` 또는 `null`.
- `NativeStack`은 1.0.0 시그니처를 유지하고, `sidebar`를 명시하는 오버로드를 제공한다.
- `NativeSidebarState`(`rememberNativeSidebarState(initiallyVisible = true)`로 저장): `show()`, `hide()`, `toggle()`, `isVisible`, `isAvailable`.
  - 저장하는 값은 마지막 요청(`isOpen`) 하나다. 넓은 창의 옆 열은 이 값을 따른다. 좁은 창에서 받은 요청도 남겨 다음 넓은 창에 쓴다.
  - iOS 루트가 붙어 있으면 `isVisible`과 `isAvailable`은 루트가 알린 값(옆 열이 보이는지, 창이 넓은지)이다. 좁은 창에서는 둘 다 false다. 다른 플랫폼은 마지막 요청이 곧 `isVisible`이고 `isAvailable`은 true다(앱이 직접 그림).
  - 좁은 창에서는 앱이 `isAvailable`을 보고 사이드바 버튼을 빼고, 같은 내용을 탭 바, 스택의 첫 화면, 내비게이션 바 메뉴, 시트 중 맞는 곳에 둔다(README의 "좁은 창(iPhone)에서 사이드바 내용 두기"). 예제 MY 화면은 같은 보관함 목록을 내비게이션 바 메뉴(`NativeBarButton(menu)`)로 고른다.
- `NativeTabs`에서 `sidebar`를 선언하면 `tabSidebar`를 `None`으로 넘긴다. 둘을 함께 켜면 iPad 가로에서 서로 가렸다(아래 실험).
- 다른 플랫폼: `NativeNavigationScope.sidebar`로 넘긴다. 기본값은 `null`이다. 예제는 Material 3 `ModalNavigationDrawer`로 그린다.

**구조** (iosMain `Sidebar.kt`의 `RootContent`)
- 루트(`NativeNavigationRootController`)는 내비게이션 계층(`UINavigationController` 또는 `UITabBarController`)을 `RootContent`에 맡긴다. `RootContent`는 계층을 루트에 바로 두거나 `UISplitViewController`(double column)의 오른쪽 열에 둔다.
- split은 사이드바가 선언되고 루트의 가로 크기 등급이 regular일 때만 있다. 좁은 창이 되거나 선언이 없어지면 split을 떼고 계층을 루트로 옮긴다.
  - compact가 되기 전에(`willTransitionToTraitCollection`, super 호출 전에) 뗀다. split이 compact를 받으면 UIKit이 접는다. 그러면 사이드바 위에 계층을 push한 내비게이션 스택이 생기고, 맨 위에 Back 버튼이 있는 바가 하나 더 생긴다(아래 실험). trait override처럼 전환 없이 바뀌는 경우는 `traitCollectionDidChange`에서 맞춘다.
  - 계층 컨트롤러는 그대로 옮긴다. 화면, 백스택, composition은 다시 만들지 않는다(`SidebarTest.theHierarchyMovesWhenTheSizeClassChanges`).
  - 계층은 split이 화면에 붙기 전에 오른쪽 열로 옮기고, split을 떼기 전에 루트로 옮긴다. split을 먼저 화면에 붙이고 계층을 나중에 옮겼을 때 iPad에서 앱 사이드바를 켜면 Settings 탭이 빈 화면으로 남았다(2026-12-20 XCUITest).
  - 계층의 부모는 `==`(Objective-C `isEqual:`)로 비교한다. Kotlin에서 만든 순수 UIKit 객체(`UIViewController`)와 UIKit이 돌려준 같은 객체(`parentViewController`)를 `===`로 비교하면 false였다(2026-12-20, 지금은 뺀 서랍 컨테이너에서). 오른쪽 열은 Kotlin 하위 클래스라 `===`도 맞지만 같은 방식으로 비교한다.
- 오른쪽 열(`SidebarContentController`): iOS 26 이상에서 UIKit은 열의 컨트롤러를 내비게이션 컨트롤러로 감싼다(18.5에서는 왼쪽 열만 감쌌다). 계층이 자기 바를 가지므로 감싼 바는 숨긴다. 생성 직후에는 감싼 컨트롤러가 아직 없어서 `viewDidLoad`와 `viewWillAppear`에서 숨긴다.
  - iOS 26부터 오른쪽 열은 사이드바 밑까지 이어지고, 사이드바 폭은 열의 안전 영역 여백으로만 빠진다. `UITabBarController`는 이 가로 여백을 따르지 않아 탭 바와 바텀 액세서리를 열 전체 폭에 놓는다. 그래서 iPhone Air 가로의 하단 탭 바와 iPad의 미니 플레이어 왼쪽이 사이드바 밑에 깔렸다(27.3 실측).
  - split과 콘텐츠 열을 배치할 때 사이드바 프레임을 콘텐츠 열 좌표로 변환해 겹치는 가로 영역만 계층 프레임에서 뺀다. 열이 이미 사이드바 옆에서 시작하거나 사이드바가 닫히면 계층이 열을 채운다. RTL에서 사이드바가 오른쪽에 놓여도 같은 규칙이 적용된다(`SidebarTest.theTabsStayBesideTheSidebar`).
  - 대가로 iOS 26의 "사이드바 밑으로 이어지는 콘텐츠"(유리 사이드바 너머로 흐리게 보이는 화면)는 없다. 사이드바 밑에는 루트 배경(`systemBackground`)이 보인다.
- 왼쪽 열(`SidebarColumnController`): 감싼 바는 남긴다. UIKit이 그 바에 사이드바 숨기기 버튼을 둔다.
- split 동작: `preferredSplitBehavior = .tile`(콘텐츠 옆에 붙임). 요청에 따라 `preferredDisplayMode`를 `.oneBesideSecondary` 또는 `.secondaryOnly`로 두고, 화면에 있으면 `showColumn`/`hideColumn`으로 애니메이션한다.
  - 사용자가 UIKit 버튼으로 숨기거나 보이면 `splitViewController(_:willChangeTo:)`로 받아 `isOpen`과 `isVisible`을 바꾸고, 다음 크기 변화에도 유지되도록 `preferredDisplayMode`를 다음 runloop에 맞춘다. split이 자기 delegate다(delegate는 weak, 순환 참조 없음).
- 내용: `ComposeUIView` 하나(`opaque = false`)를 왼쪽 열이 자기 뷰에 붙인다(`adoptSidebar`). 좁은 창이 되어 split이 창에서 빠지면 composition이 사라지고, 넓은 창에서 다시 생긴다. `rememberSaveable` 값은 호스트 composition의 `SaveableStateHolder`에 남는다(바텀 액세서리와 같은 방식, 6.12장). `NativeNavigationFrame`의 `providers` 안에서 그리고 `frame`은 씌우지 않는다.
- 루트 계층을 바꿀 때(스택↔탭)의 교차 페이드 스냅샷은 이전 계층이 있던 뷰(루트 또는 오른쪽 열)에 같은 프레임으로 놓는다.

**사전 실험** (2026-12-19, 27.3, 예제 진입점을 split으로 감쌈)
- iPhone 17(세로·가로): split이 접혀 사이드바가 안 보였다. 맨 위에 Back 버튼이 있는 감싼 바가 생기고 Navite 바가 그 아래로 밀렸다(바 두 줄). 서랍처럼 옆에서 나오는 표시는 없다.
- iPad Pro 11 세로: 사이드바(320pt)가 옆에 붙고, 숨기면 감싼 바에 Show Sidebar 버튼이 생겼다. `.oneOverSecondary`는 사이드바가 콘텐츠를 덮고 나머지를 어둡게 했다. 감싼 바 때문에 Navite 바가 54pt 밀리고 큰 제목 위치가 어긋났다.
- iPad 가로: 탭 사이드바(`Preferred`)와 split 사이드바가 서로 가렸다. 처음엔 탭 사이드바만, Show Sidebar 뒤에는 split 사이드바만 보였다.
- 이 결과로 좁은 창 처리, 탭 사이드바와 동시 사용 금지, 감싼 바 숨김을 정했다(7장 2026-12-19).

**좁은 창에서 해 보고 뺀 방식** (2026-12-19~20, 7장 2026-12-20)
- 시트(2026-12-19): 앱이 `show()`하면 사이드바 내용을 중간 높이 시트로 띄웠다. 사용자가 아래에서 올라오는 시트는 사이드바답지 않다고 했다.
- 서랍(2026-12-20): 라이브러리가 UIKit 뷰로 만든 서랍이다. 사이드바가 앞쪽 가장자리에서 들어오고, 계층(바, 탭 바, 화면 전체)이 사이드바 폭만큼 밀리며 어두워졌다. 앱 버튼과 첫 화면의 가장자리 스와이프로 열고, 어두운 영역 탭과 스와이프로 닫았다. iOS 27.3과 18.5에서 UI 테스트를 통과했지만, 시스템 구성 요소가 아니라 대체 모양이어서 뺐다. Liquid Glass가 없고 이후 OS의 디자인 변화를 따라가지 않으며, VoiceOver의 두 손가락 Z 제스처도 지원할 수 없었다.
- 서랍을 만들며 확인한 것(다시 만들 때 참고)
  - 계층을 프레임이나 `transform`으로 옮기면 UIKit이 안전 영역을 다시 계산해 떠난 가장자리 여백이 0이 된다(27.3 임시 iosTest: 가로 iPhone 62pt → 0). 부모 레이어의 `sublayerTransform`은 여백을 바꾸지 않는다.
  - 모델 레이어의 `sublayerTransform`은 터치 판정과 `convertRect`에 들어간다. Compose 1.13(`Accessibility.ios.kt`)은 접근성 위치를 semantics나 레이아웃이 바뀔 때만 `convertRect(toView = null)`로 다시 계산한다. 그래서 18.5에서 연 사이드바 항목의 접근성 위치가 닫힌 자리(x=-309)에 남아 XCUITest가 누르지 못했다. 프레젠테이션 레이어에서만 움직이면(끝나도 남는 애니메이션) 둘 다 피할 수 있었다.
  - Kotlin/Native에서는 카테고리 메서드인 `accessibilityPerformEscape`를 override할 수 없다.

**검증**
- commonTest: `NativeSidebarStateTest` 4개(플랫폼 없는 요청, 넓은 창의 요청과 보고, 좁은 창은 보이지 않고 요청만 남김, Saver), `NativeNavigationScopeTest.sidebarReachesTheScope`
- iosTest: `SidebarTest` 6개.
  - compact: 사이드바 없음(계층이 루트에 있고, 요청은 남고, composition 없음).
  - regular: 옆 열과 감싼 바 숨김, 크기 등급 전환 때 같은 계층 이동(compact에서 루트로, 다시 regular에서 요청대로 옆 열), 사이드바 제거, 탭 사이드바 대체, 탭이 사이드바 옆에 놓임. regular는 trait override로 만든다.
- XCUITest `SidebarFoldUITests`의 앱 사이드바 3개: 일반 iPhone(사이드바와 버튼 없음, 내비게이션 바 메뉴로 보관함 선택, 가장자리 스와이프로 열리지 않음, push와 뒤로 가기 스와이프 유지), iPhone 회전(넓은 iPhone은 가로에서만 옆 열, 가로에서 숨긴 상태가 세로를 거쳐도 유지, 좁은 iPhone은 가로에서도 없음), iPad 옆 열(앱 버튼·UIKit 버튼으로 숨김, 회전 유지, 끄면 탭 사이드바 복귀). 옆 열이 보일 때 탭 바와 미니 플레이어가 사이드바 밖에 있는지 확인한다.

**한계**
- 좁은 창(일반 iPhone, 넓은 iPhone 세로, iPad Slide Over)에는 앱 사이드바가 없다. 앱이 `isAvailable`을 보고 내용을 다른 곳에 둔다.
- 사이드바를 콘텐츠 위에 덮는 방식(`.overlay`), 폭 지정, 사이드바 열의 제목은 없다.
- 목록·상세 분할(세 번째 열, 인스펙터 열)은 지원하지 않는다.
- 사이드바를 다시 보이는 버튼은 앱이 둔다(예: `NativeBarItems`). 오른쪽 열의 감싼 바를 숨겨 UIKit의 Show Sidebar 버튼이 없기 때문이다.

## 7. 결정 기록

결정을 내릴 때마다 날짜, 결정, 이유, 검토한 대안을 짧게 추가한다.

| 날짜 | 결정 | 이유 / 대안 |
| --- | --- | --- |
| 2026-11-13 | 라이브러리 이름을 `compose-swift-navigation3`로 한다. `rootProject.name`과 Maven artifactId에 쓴다. (아래 2026-11-15 결정으로 artifactId가 바뀜) | 저장소 이름과 같다. |
| 2026-11-13 | group, 소스 패키지, Android namespace를 모두 `zone.ien.navigation`으로 한다. | Maven 좌표는 `zone.ien.navigation:navigation`이다(2026-11-15에 artifactId 변경). |
| 2026-11-13 | 최소 지원 iOS 버전은 18.2다. | 예제 앱의 기존 Deployment Target과 같다. iOS 18 UIKit API(`UITab`, `UITabGroup`)를 쓸 수 있다. |
| 2026-11-13 | OS 버전 분기를 두지 않는다. iOS 18.2에서 쓸 수 있는 API만 사용한다. (아래 2026-12-16 결정으로 바뀜) | 코드 경로가 하나라 버전별 동작 차이와 검증 부담이 없다. Liquid Glass는 시스템이 자동 적용하므로 분기 없이도 iOS 26 요구사항을 충족한다. 대신 탭 바 최소화, `bottomAccessory` 같은 iOS 26 전용 기능은 제공하지 않는다. |
| 2026-11-13 | iOS 구현은 UIKit(`UITabBarController` + 탭별 `UINavigationController`)으로 하고, `iosMain`의 Kotlin/Native로만 제어한다. 라이브러리에 Swift 코드를 두지 않는다. | klib 하나로 배포되고 사용자가 Swift를 추가할 필요가 없다. Kotlin 백스택을 주인으로 두는 구조와 바로 맞는다. 네이티브 동작과 Liquid Glass는 SwiftUI와 같다. 대안이었던 SwiftUI(`TabView` + `NavigationStack`)는 Swift 코드를 복사하거나 별도로 배포해야 하고, 그 이점인 iOS 26 전용 modifier는 버전 분기를 두지 않아 쓰지 않는다. 비용: 백스택 diff와 인터랙티브 pop 처리를 직접 구현해야 한다. 상세 내용은 6.1장. |
| 2026-11-13 | iOS에서 화면의 주 세로 스크롤은 proxy `UIScrollView`가 소유하고, Compose 리스트는 그 offset을 따라간다(6.5장). | 큰 타이틀이 손가락을 따라 접히는 동작은 실제 pan 제스처가 있어야 일어난다. 대안인 프로그램 offset 동기화와 드래그 상태 위장은 실험에서 실패했다. 비용: iOS에서는 주 리스트의 스크롤 물리가 Compose가 아니라 UIKit이 되고, 화면이 스크롤 상태를 라이브러리에 연결해야 한다. |
| 2026-11-13 | 스크롤 연동 공개 API는 `rememberNativeScroll(state)`가 돌려주는 `NativeScroll(userScrollEnabled, contentPadding)`다. 화면은 이 두 값을 자기 리스트에 넘긴다. 바운스는 공통 Scaffold의 콘텐츠를 `NativeScrollContent`로 한 번 감싸 처리한다. | 화면 코드는 한 번만 작성하고, Android에서는 아무 일도 하지 않는다. 대안이었던 라이브러리 전용 `LazyColumn` 래퍼는 Compose 리스트 API 전체를 다시 노출해야 하고 Grid나 `verticalScroll`로 확장하기 어렵다. |
| 2026-11-13 | 라이브러리의 웹 타깃은 브라우저 전용이다. | Compose UI의 Skiko 런타임은 Node.js에서 불러올 수 없어 `wasmJsNodeTest`가 실패했다. |
| 2026-11-13 | iOS의 Navigation 3 상태는 UI 없는 호스트 composition(자체 Recomposer)이 소유한다. 엔트리는 화면별 `ComposeUIViewController`에서 그린다. | 화면마다 composition이 따로 있어도 decorator의 정리 시점이 소스상 보장된다. 대안이었던 숨긴 Compose 뷰는 크기가 0일 때 재구성이 계속되는지 보장할 수 없었다. 단일 composition 안에 UIKit 내비게이션을 interop으로 넣는 방식은 interop 제약 때문에 택하지 않았다. |
| 2026-11-13 | 네이티브 pop은 사라진 화면 수만큼 `onBack()`을 호출해 Kotlin에 반영한다. API 모양은 `NavDisplay`와 맞춘다. | 기존 Navigation 3 코드의 `onBack`과 back stack을 그대로 쓴다. 대안이었던 "백스택 직접 수정"은 앱의 내비게이터 로직을 우회한다. |
| 2026-11-13 | 같은 `contentKey`는 한 화면만 composition에 올린다. 가장 최근에 나타난 화면이 가져가고, 이전 화면이 내려놓은 뒤 그린다. | Navigation 3 의미(같은 key는 같은 상태)를 지키면서 `SaveableStateHolder`의 중복 key 예외를 막는다. |
| 2026-11-13 | 바 아이템은 화면 Composable 안의 `NativeBarItems(...)`로 선언한다. iOS는 `navigationItem`과 `toolbarItems`로 그리고, 다른 플랫폼에서는 앱이 `NativeBarState`로 받아 직접 그린다. | 버튼 상태와 동작은 화면의 ViewModel에 있으므로 화면 안에서 선언해야 한다. 대안이었던 엔트리 metadata는 고정값이라 화면 상태에 접근할 수 없다. 라이브러리가 Android UI를 그리지 않는 원칙(6.2장)을 지킨다. |
| 2026-11-13 | iOS UI 테스트 하네스를 `example/iosUITests`(별도 Xcode 프로젝트)로 저장소에 둔다. | 저장소 밖 임시 디렉터리에 두었던 하네스가 사라진 일이 있었다. 예제 앱 Xcode 프로젝트를 바꾸지 않고 설치된 앱을 bundle id로 구동한다. |
| 2026-11-13 | iOS 상태 복원은 라이브러리가 `NSData`를 주고받고, 저장소는 앱이 고른다(예제: `@SceneStorage`). 저장은 `.inactive`에서 한다. | 시스템 의미(백그라운드 종료 시 복원, 강제 종료 시 폐기, scene별 저장)를 그대로 얻는다. 대안이었던 라이브러리 파일 저장은 강제 종료를 구분할 수 없어 네이티브와 다르게 동작한다. 앱 쪽 Swift는 약 15줄이다. |
| 2026-11-13 | 호스트의 `canBeSaved`는 모든 값을 허용하고, 저장할 때 직렬화할 수 없는 registry 항목만 뺀다. | Android처럼 등록 시점에 막으면 enum 같은 값을 쓰는 공통 코드가 iOS에서 크래시한다. 빠진 항목만 초기값으로 돌아가는 편이 안전하다. |
| 2026-11-13 | 화면 안의 뒤로가기 핸들러가 켜져 있으면 iOS 뒤로 버튼(`backAction`)과 스와이프(CMP 제스처)를 핸들러로 보내고, `UINavigationController` 스와이프 pop을 끈다. (아래 결정으로 구현 방식이 바뀜) | Android의 `BackHandler` 의미와 같다. 두 스와이프 recognizer가 경쟁하지 않는다. 대안이었던 "핸들러 무시하고 항상 네이티브 pop"은 저장 확인 같은 흔한 패턴을 깨뜨린다. |
| 2026-11-13 | 세로 드래그 충돌은 요소 단위 제외(`Modifier.nativeScrollExclusion()`)로 푼다. | 제외 영역에서 시작한 pan만 Compose에 넘기면 나머지 화면은 네이티브 스크롤을 유지한다. 대안이었던 화면 단위로 네이티브 스크롤을 끄는 방식은 큰 타이틀 연동을 잃는다. |
| 2026-11-13 | iOS 26 미만에서도 네이티브 컨트롤러를 쓴다. Liquid Glass만 iOS 26 이상에서 시스템이 적용한다. | 지원하는 모든 iOS 버전에서 내비게이션 코드 경로가 하나다. 대안이었던 KotlinConf 방식(26 미만은 Compose 내비게이션으로 대체)은 iOS에서 두 경로를 유지해야 해서 택하지 않았다. |
| 2026-11-13 | 복원 데이터로 시작한 호스트의 첫 composition이 실패하면, 데이터를 버리고 한 번 새로 시작한다. | 이전 버전의 저장 구조가 맞지 않아 나는 예외는 iOS가 같은 scene 데이터를 계속 주기 때문에 실행마다 반복된다(실측). 대안이었던 "그대로 크래시"는 사용자가 앱을 강제 종료하거나 재설치하기 전까지 앱을 쓸 수 없게 만든다. `stateVersion`이 정확한 수단이고, 이것은 안전장치다. 복원 데이터 없이 실패하면 앱 오류로 보고 그대로 던진다. |
| 2026-11-13 | 루트 선언(`NativeStack`/`NativeTabs`)을 실행 중에 바꿀 수 있게 한다. 바뀌면 이전 계층을 내리고 교차 페이드로 새 계층을 보인다. 탭 바는 계속 루트에만 둔다. | 로그인 → 메인 탭 같은 흐름을 Navigation 3 코드에서 `if`로 그대로 쓸 수 있다. 의미는 `NavDisplay`가 composition을 떠날 때와 같다. 검토한 대안: 중첩 탭(push한 화면 안의 `UITabBarController`)은 iOS 관례가 아니다. 앱이 Swift에서 `NativeNavigationViewController`를 두 개 갈아 끼우는 방식은 호스트 composition이 나뉘어 상태 공유와 복원이 어렵다. 모달 API는 별도 작업으로 남긴다. |
| 2026-11-14 | 화면 콘텐츠의 뒤로가기 핸들러를 화면 전용 dispatcher에 모은다. 뒤로 버튼은 dispatcher의 fallback으로, 스와이프는 시작 시점의 판별로 처리한다. 루트 화면에는 `backAction`을 두지 않는다(6.9장). | navigationevent는 back과 forward를 합친 활성 여부만 알려 준다. 그래서 이전 방식(활성 핸들러가 있으면 가로챔)은 forward만 켜진 핸들러(`NavigationEventHandler` 기본값)가 있는 화면의 뒤로가기를 막았다(Hotpot에서 발견). 검토한 대안: 앱에 `isForwardEnabled = false`를 요구하는 방식은 실수하기 쉽고 기본값과 어긋난다. 비용: CMP의 가장자리 스와이프 대신 라이브러리의 recognizer를 쓴다. |
| 2026-11-14 | 스택에서 제거된 화면은 내용이 composition을 떠날 때까지 content key를 쥔다. 앱이 애니메이션으로 pop한 화면의 내용은 전환이 끝난 뒤 내린다(6.6장). | window 밖의 composition은 다시 그려지지 않아, 제거된 화면의 내용은 CMP가 scene을 dispose할 때까지 `SaveableStateHolder`에 등록된 채로 남는다. 제거 즉시 key를 놓으면 그사이 같은 라우트를 다시 연 화면이 같은 key를 써서 예외가 났다(Hotpot). 비용: 닫은 직후 같은 라우트를 다시 열면 새 화면의 내용이 최대 약 0.5초 늦게 그려진다. 검토한 대안: CMP에는 scene을 즉시 dispose하는 공개 API가 없다. |
| 2026-11-14 | 화면 상태와 무관한 내비게이션 바 제목은 엔트리 metadata(`nativeScreen(title)`)로 선언하도록 문서화한다. `NativeBarItems`의 제목은 바뀌는 제목에 쓴다. 제목은 바뀔 때만 UIKit에 쓴다(6.7장). | 화면 내용은 push가 시작된 뒤에 composition되므로, `NativeBarItems` 제목은 전환에 들어가지 못하고 끝난 뒤에 나타났다(녹화로 확인). 검토한 대안: 새 화면을 먼저 composition한 뒤 push하는 방식은 CMP가 window 밖에서는 composition하지 않아 화면을 임시로 window에 붙여야 하고, 탭에 대한 push 반응도 늦어진다. |
| 2026-11-14 | proxy의 `contentSize`는 Compose가 끝까지 남은 거리를 알 때 그 값으로 정확히 정한다. `ScrollState`는 항상, 리스트와 그리드는 마지막 아이템이 배치되면 안다. 끝을 넘는 이동은 Compose에 보내지 않는다(6.5장). | `canScrollForward`만 보고 끝에서야 `contentSize`를 줄이면, 바운스 중에 Compose가 끝에서 조금만 떨어져도 크기가 커졌다 줄기를 반복해 UIKit이 offset을 잘라 냈다(Hotpot "바닥에서 끊김", 프레임 추적으로 확인). 남은 거리로 정하면 크기가 Compose 위치와 무관해서 왕복이 없다. 검토한 대안: 끝 근처에서 `canScrollForward` 변화를 무시하는 방식은 끝을 지난 뒤에야 크기를 줄이는 문제(감속 중 잘림)가 그대로 남는다. |
| 2026-11-14 | 사용자 스크롤을 끌 수 없는 컨테이너는 proxy 스크롤과 함께 쓸 수 없다고 문서화한다(6.5장). 상위 nested scroll로 막는 API는 넣지 않는다. | 실험에서 Compose 드래그 감지가 터치를 가져가 proxy pan이 시작되지 않았고, 리스트가 아예 움직이지 않았다. 동작하지 않는 API는 내보내지 않는다. 앱은 스크롤을 끌 수 있는 컨테이너로 직접 그린다(Hotpot의 라이선스 목록과 설정 화면). |
| 2026-11-14 | `NativeStack`, `NativeTabs`, `NativeTab`을 commonMain으로 옮긴다. iOS에서는 네이티브 컨트롤러를 선언하고, 다른 플랫폼에서는 앱이 넘긴 마지막 블록(`otherPlatforms`)을 `NativeNavigationScope`(decorated 엔트리, 제목, 바 아이템, 탭)와 함께 실행한다. 앱의 루트 `App()`을 모든 플랫폼이 함께 쓴다(6.6장). | 이전에는 iOS 진입점과 Android `App()`이 백스택 사용, decorator, 탭 구성을 따로 가져 흐름이 갈라졌다. 블록으로 Android의 Material 구성만 남기면, 기존 앱은 `NavDisplay`를 감싸고 iOS 진입점 한 줄만 바꾸면 된다. 라이브러리는 여전히 Android UI를 그리지 않고 `navigation3-ui`·`material3`에 의존하지 않는다(6.2장). 검토한 대안: 라이브러리가 `material3`와 `navigation3-ui`에 의존해 Android 셸까지 그리는 방식은 Material 설정을 모두 API로 다시 노출해야 하고 6.2장과 맞지 않는다. Material 슬롯(`TopAppBar` 등)의 내용을 읽어 iOS 네이티브 바로 옮기는 방식은 Composable 슬롯의 내용을 읽을 수 없어 불가능하다. iOS에서 호스트가 없을 때 블록으로 대신 그리는 방식은 6.4장(대체 경로 없음)에 어긋나므로 예외로 막는다. |
| 2026-11-15 | 앱의 iOS 전용 코드를 진입점 한 줄로 줄인다. 호스트 composition이 `LocalUIViewController`와 `LocalDensity`를 제공하고, 공개 `LocalNativeScreen`과 `NativeNavigationFrame(providers, frame)`을 둔다(6.6장). | Hotpot에서 앱이 iOS용으로 따로 쓴 코드(호스트 locals, 화면 데코레이터와 앱 틀 expect/actual, 자체 `LocalNativeChrome`, 화면마다 다시 넣는 DI)는 모두 "화면마다 composition이 따로 있다"는 같은 이유였다. 앱이 지금 `NavDisplay`를 감싸는 코드를 그대로 `providers`와 `frame`으로 나눠 넘기면 Android는 지금과 같고 iOS는 화면마다 씌운다. 검토한 대안: 호스트의 CompositionLocal을 화면으로 자동 전달하는 방식은 앱 코드를 더 줄이지만, 화면이 직접 갖는 owner(lifecycle, ViewModel, saved state, density)와 겹치는 key를 골라내야 하고 호스트에서 계산한 값(예: 다크 모드)이 화면과 어긋난다. 그래서 앱이 넘길 범위를 `providers`로 명시하게 했다. |
| 2026-11-15 | (시험용) 제목 이미지는 `nativeScreen(titleImage = { Painter })`로 받는다. iOS는 호스트 composition에서 painter를 `UIImage`로 그려 `titleView`에 넣는다(6.7장). | 공통 코드에 로고를 한 번만 선언하고, Android는 같은 painter를 그린다. 검토한 대안: iOS 에셋 카탈로그 이름(`UIImage(named:)`)은 다크 모드 변형과 벡터를 iOS가 그대로 처리해 더 네이티브하지만, 로고를 Xcode에 한 번 더 넣어야 하고 Android는 이름을 보고 앱이 그림을 골라야 한다. 사용자가 Compose 리소스 방식으로 시험하기로 했다. 화면 composition에서 그리는 방식은 이미지가 push 전환 뒤에 나타난다. |
| 2026-11-15 | `NativeTabs`에 탭 위의 공유 화면(`sharedBackStack`, `onSharedBack`)을 둔다. iOS는 선택된 탭의 `UINavigationController`에 이어서 push하고, 공유 화면은 항상 탭 바를 숨긴다. 앱이 탭을 바꾸면 공유 화면이 새 탭으로 옮겨 간다(6.6장). | 탭 화면 전체를 바깥 `NavDisplay`로 덮는 앱(Hotpot)은 상세 라우트를 탭마다 따로 쌓도록 내비게이션을 다시 짜야 했다(약 1,000줄). 공유 백스택이면 원래 백스택과 이동 코드를 그대로 쓴다. 탭 바를 항상 숨기면 "공유 화면이 보이는 중 사용자의 탭 전환"이 생기지 않아 의미가 단순하다. 검토한 대안: 탭 바를 보이게 두고 탭 전환 때 공유 화면을 비우거나 남기는 방식은 사용자가 보는 결과를 예측하기 어렵다. 중첩 선언(공유 스택의 루트 엔트리 안에 `NativeTabs`)은 iOS에서 화면 composition 안에 탭 컨트롤러를 두어야 해 6.6장 구조와 맞지 않는다. iOS 관례(탭마다 독립 스택)와 다르지만, 탭 바를 가리는 화면에서는 사용자 눈에 차이가 없다. |
| 2026-11-16 | 바 버튼과 메뉴는 `image: Painter?`로 사용자 이미지를 받는다. | 공통 코드의 PNG·벡터 리소스와 `ImageVector`를 재사용하면서 실제 UIKit 버튼·메뉴를 유지한다. 제목 이미지의 변환기를 함께 쓰고, 최대 22×22pt의 template 이미지로 네이티브 tint를 적용한다. 기존 생성자는 유지한다. |
| 2026-11-18 | 탭 바 숨김은 push 전환 완료 후 `UITabBarController.setTabBarHidden(_:animated:)`로 적용한다. | Hotpot과 순수 UIKit에서 `hidesBottomBarWhenPushed` 또는 push 직후 숨김을 적용하면 이전 큰 제목이 위로 움직였다. 전환 중 탭 바의 투명도만 변경해 여백을 유지하면 UIKit이 기존 큰 제목을 같은 높이에서 가로로 전환한다. 실제 애니메이션이 없는 화면에서는 즉시 적용한다. 전환이 완료될 때 해당 화면과 탭이 여전히 표시된 경우에만 숨긴다. |
| 2026-11-24 | 하단 탭 바는 push 시작 시 페이드아웃하고 pop이 완료되면 페이드인한다. | 상세 화면을 닫는 동안 탭 바를 숨겨 두므로 뒤로 스와이프를 취소해도 탭 바가 드러나지 않는다. |
| 2026-11-15 | 이전 Maven 좌표의 artifactId를 `navigation`으로 정했다. | 기존 릴리스는 이 좌표를 유지한다. [Navite 마이그레이션](../README_ko.md#navite-migration) |
| 2026-11-24 | 브랜드는 Navite, 저장소와 Gradle 프로젝트 식별자는 `navite`, Kotlin 패키지는 `zone.ien.navite`, Maven 좌표는 `zone.ien.navite:navite`로 정한다. | Navigation과 Native를 결합한 이름으로, 공통 Kotlin 내비게이션과 플랫폼의 실제 네이티브 UI를 연결한다는 목적을 드러낸다. |
| 2026-12-01 | 역방향 목록에서 상태 바를 탭하면 Compose가 실제 위쪽 끝까지 이동한다. | UIKit에서 임시 높이로 상단 이동을 시작하면 높이 재계산에 따른 offset 보정이 진행 중인 애니메이션을 중단한다(6.5장). |
| 2026-12-07 | 하단 탭 바 스냅샷을 탭이 있는 화면과 함께 전환한다. | pop 완료 뒤 탭 바를 표시하면 돌아온 화면의 하단 여백이 바뀌어 FAB가 이동한다. 탭 화면은 push 중 탭 바 여백을 유지하고 pop 시작 시 이를 복원한다. 상세 화면의 탭 바 없는 여백은 화면이 스택에서 빠진 뒤 전환이 끝날 때까지 유지한다. |
| 2026-12-07 | 하단 탭 바 스냅샷이 전환되는 동안 `setTabBarHidden`으로 UIKit 탭 바를 숨긴다. | 투명도만으로 가리던 구현에서 전환 중 화면 위의 탭 바와 이전 화면의 스냅샷이 겹쳤다. 탭 화면의 하단 여백은 해당 컨트롤러의 안전 영역으로 유지한다. |
| 2026-12-07 | 복귀 화면에 UIKit 탭 항목으로 만든 전환용 탭 바를 붙인다. | 윈도 캡처는 화면의 버튼을 포함하고, 탭 바 자체를 캡처하면 UIKit의 비선택 탭이 빠질 수 있다. 탭 항목을 다시 표시하면 화면의 콘텐츠를 복제하지 않고 전체 항목을 복귀 화면과 함께 이동할 수 있다. |
| 2026-12-16 | iOS 26 전용 기능을 도입한다. 공개 API는 OS 버전과 상관없이 선언하고 지원하지 않는 OS에서는 무시한다. 18.2보다 나중에 나온 UIKit API 호출과 OS 버전 확인은 `iosMain`의 `Ios26.kt` 한 파일에 모은다(6.4장). 이미 있던 분기 세 곳(FAB, 부제목, 텍스트 라벨의 공유 배경)도 이 파일로 옮긴다. | 검색 탭, 탭 바 최소화, `bottomAccessory` 같은 iOS 26 탭 바 기능을 제공하려면 버전 분기가 필요하다. 2026-11-13 결정 뒤에도 실제로는 분기가 세 곳에 생겨 있었다. Kotlin/Native는 `#available` 검사가 없어 iOS 18에서 iOS 26 셀렉터를 부르면 런타임에 크래시가 나므로, 호출 위치를 한 파일로 좁혀 검토와 iOS 18.x 검증 범위를 줄인다. 검토한 대안: 분기 없이 iOS 26 기능을 계속 빼는 방식은 요구가 생긴 기능을 막는다. 공개 API를 iOS 26에서만 노출하는 방식은 공통 코드에서 OS 버전을 알 수 없어 불가능하다. 대체 UI는 앱이 `isXxxAvailable`로 고른다. |
| 2026-12-16 | `NativeTabs`의 탭을 `UITabBarController.tabs`(`UITab`, `UISearchTab`)로 만든다. 이전에는 `setViewControllers`와 `UITabBarItem`을 썼다. | 검색 탭(`UISearchTab`)은 `UITab` API에서만 쓸 수 있다. `UITab`은 iOS 18.0 API라 분기 없이 쓴다. 탭 재탭 pop, 배지, 선택 동기화, `setTabBarHidden`이 그대로 동작하는 것을 18.5와 27.3에서 확인했다. 주의: 이 방식에서 `viewControllers`는 `null`이고, Objective-C 객체는 `==`로 비교한다(6.1장). |
| 2026-12-16 | 검색 탭은 `NativeSearchTab(...)` 팩토리와 `NativeTab.role`(`NativeTabRole`)로 선언한다. | 다른 플랫폼의 앱이 `NativeNavigationScope.tabs`에서 검색 탭을 구분해 그릴 수 있다. 검토한 대안: `NativeTab(..., role = Search)` 생성자 파라미터는 trailing `onBack` 람다 때문에 위치가 어색하고, 검색 탭에 쓰지 않는 `image` 등을 노출한다. |
| 2026-12-16 | 강조할 탭은 `NativeTabs(prominentTab: Int?)`로 지정한다(iOS 27 이상). 이전 시그니처의 `NativeTabs`는 숨긴 오버로드로 남기고, `NativeNavigationScope.prominentTab`은 기본값 `null`을 둔다. | UIKit의 `prominentTabIdentifier`는 탭 바 컨트롤러 속성이고 검색 탭이 아닌 탭도 지정할 수 있다. 검토한 대안: `NativeSearchTab(prominent = ...)`은 검색 탭만 강조할 수 있고, 여러 탭이 동시에 강조를 요청할 수 있다. 1.0.0을 쓰는 라이브러리의 바이너리 호환을 위해 이전 시그니처를 `DeprecationLevel.HIDDEN`으로 유지한다. `NativeNavigationScope`는 공개 인터페이스라, 추상 멤버를 더하면 1.0.0 기준으로 이를 구현한 앱 코드(예: 미리보기용 가짜 scope)가 컴파일되지 않는다(PR #11 리뷰에서 재현). |
| 2026-12-16 | 선택되지 않은 탭의 내비게이션 컨트롤러 뷰를 화면에 나오기 전에 로드하지 않는다. | 강조색을 넣으며 모든 탭의 `navigation.view`를 읽어 뷰가 미리 로드됐고, iOS 18.5에서 처음 선택되지 않은 탭(Settings, Search)의 큰 제목이 접힌 채 시작했다(HEAD에도 있던 문제). 로드하지 않자 큰 제목으로 시작했다. 나중에 로드되는 뷰는 루트 뷰의 tint를 상속하므로 강조색 결과는 같다. |
| 2026-12-16 | `didSelectTab`이 앱이 이미 고른 탭을 알리면 `onTabSelected`로 전달하지 않는다. | iOS 18.5의 UIKit은 앱이 코드로 고른 탭과 실행 시 처음 보이는 탭도 delegate로 알린다. Kotlin 변경에서 생긴 delegate 이벤트를 Kotlin에 다시 보내지 않는다는 규칙(6.3장)을 지킨다. 사용자가 고른 탭과 검색 닫기 후 UIKit이 고른 이전 탭은 그대로 전달한다. |
| 2026-12-16 | 탭 하나를 따로 표시하는 탭 바(iOS 26 이상 `automaticallyActivatesSearch` 검색 탭, iOS 27 이상 강조 탭)는 pop 중 전환용 탭 바를 미리보기용 `UITabBarController`로 그린다. 그 밖의 탭 바는 기존 탭 항목 복사본을 쓴다. | 독립 `UITabBar`는 모든 탭을 한 묶음으로 배치해, 검색 탭을 분리한 실제 탭 바와 모양이 달랐다(27.3 실측: 실제는 묶음 21pt·188pt와 원형 버튼 319pt, 복사본은 묶음 64pt·274pt). 같은 탭 구성의 탭 바 컨트롤러는 실제와 같은 배치를 그린다. 돌아오는 화면이 탭 바 높이만큼 안전 영역을 늘려 두므로, 미리보기는 창의 하단 안전 영역에 맞춰 배치한다. 검토한 대안: 탭 바 캡처는 2026-12-07 결정의 이유로 쓰지 않는다. pop이 끝난 뒤 실제 탭 바를 보이는 방식은 탭 바가 돌아오는 화면과 함께 움직이지 않는다. |
| 2026-12-16 | 화면이 나온 뒤 맨 위에서 붙은 검색 바는 콘텐츠 크기를 잠시 0으로 두고 내비게이션 바를 배치해 보인 채로 시작한다. | iOS 18.5에서 나중에 선택한 탭(검색 탭)의 루트는 화면에 나온 뒤 compose되므로 `searchController`가 늦게 붙는다. UIKit은 스크롤할 수 있는 콘텐츠 위에 늦게 붙은 검색 바를 가린 채 둔다(순수 UIKit도 같음). 스크롤 proxy는 콘텐츠를 화면에 꼭 맞게 채우므로 항상 스크롤할 수 있다. 콘텐츠가 스크롤되지 않을 때는 UIKit이 검색 바를 보인다. 검토한 대안: `hidesSearchBarWhenScrolling = false`는 스크롤해도 검색 바가 숨지 않아 시스템 동작과 다르다. 바를 배치한 뒤 콘텐츠를 아래로 당기는 방식은 18.5에서 효과가 없었다. iOS 27.3은 검색 바를 다른 위치에 통합하므로 이 문제가 없다. |
| 2026-12-16 | 모달은 엔트리 메타데이터(`nativeSheet`, `nativeFullScreenCover`)로 선언하고, 같은 백스택을 세그먼트 규칙으로 나눈다(6.11장). 2026-11-13에 별도 작업으로 남긴 모달 API다. | 백스택이 하나라 딥링크, 상태 복원, `onBack` 규칙이 그대로다. `NativeStack`·`NativeTabs`·`sharedBackStack`에 파라미터를 더하지 않는다. 검토한 대안: 모달 전용 백스택 파라미터는 두 리스트의 순서와 복원, 탭과의 관계를 앱과 라이브러리가 따로 맞춰야 한다. Navigation 3 `DialogSceneStrategy` 메타데이터와 맞추는 방식은 `navigation3-ui` 의존성이 필요하고(라이브러리는 이 의존성을 두지 않는다) 시트 전략이 없어 버렸다. 대신 Android 앱의 `SceneStrategy`가 Navite 메타데이터를 읽는다. |
| 2026-12-16 | 모달 안 push와 모달 위 모달을 지원한다. 모달 선언 뒤의 엔트리는 그 모달의 `UINavigationController`에 push한다. | 시트 안의 다단계 흐름(작성 → 받는 사람 선택)은 흔한 iOS 패턴이다. 세그먼트 규칙 하나로 두 경우가 함께 표현된다. 대안이었던 "모달은 엔트리 하나"는 시트 안 이동을 루트 교체나 화면 내부 상태로 바꾸게 만든다. |
| 2026-12-16 | 탭은 선택된 탭의 모달만 띄운다. 탭을 바꾸면 이전 탭의 모달을 콜백 없이 내렸다가, 다시 고르면 애니메이션 없이 띄운다. | UIKit에서 한 탭의 모달은 탭 바 컨트롤러 전체를 덮으므로 다른 탭이 보일 수 없다. 앱이 `selectedTab`을 바꾼 것은 Kotlin 변경이므로 콜백을 보내지 않는다. 대안이었던 "탭을 바꾸면 모달 엔트리를 pop"은 백스택 소유 규칙을 어긴다. |
| 2026-12-16 | 시트의 맨 위 화면에 back 핸들러가 켜져 있으면 스와이프 닫기를 막고 그 핸들러에 back을 보낸다. | 뒤로 버튼과 가장자리 스와이프(6.9장)와 같은 의미다. 저장 확인 같은 패턴을 시트에서도 같은 코드로 쓴다. 대안이었던 `isModalInPresentation` 공개 옵션은 핸들러와 같은 일을 하는 두 번째 수단이 되어 넣지 않았다. |
| 2026-12-16 | 루트 컨트롤러의 `presentViewController`는 맨 위 모달에서 present한다. | 호스트 composition의 alert는 루트에서 present하는데, 모달이 떠 있으면 UIKit이 거부한다. |
| 2026-12-16 | `ModalCoordinator`의 present·dismiss를 `ModalPresenter`로 분리하고, iosTest는 모달을 자기 창에 띄우는 가짜를 쓴다. | 앱 scene이 없는 테스트 프로세스에서는 UIKit present가 끝나지 않는다(애니메이션 없이도). `UIApplication`이 없어 창을 scene에 붙일 수도 없다(시도하면 크래시). 대안이었던 "iosTest에서 모달을 빼고 XCUITest만"은 멱등성, 전환 중 상태, 탭 전환 규칙을 빠르게 확인할 수 없다. |
| 2026-12-17 | 탭 바 최소화는 `NativeTabs(tabBarMinimizeBehavior)`로 지정하고, 처음 버전은 `Automatic`과 `OnScrollDown`만 둔다(6.12장). | 스크롤 proxy가 실제 `UIScrollView`라서 시스템 최소화가 그대로 동작한다. 순수 UIKit 대조군과 결과가 같은 것을 27.3에서 확인했다. 요청한 값만 넣고, 다른 값은 enum에 항목을 더해 나중에 추가할 수 있다. |
| 2026-12-17 | `NativeTabs`의 하위 호환용 숨은 오버로드를 제거한다. 이 결정은 2026-12-16의 오버로드 유지 결정을 대체한다. | 기존 시그니처로 컴파일한 호출부는 다시 빌드해야 한다. `entryDecorators` 이후의 인자를 위치로 넘기던 호출은 현재 순서에 맞추거나 이름 있는 인자를 사용한다. |
| 2027-01-02 | `bottomAccessoryHeight`를 받는 `NativeTabs` 오버로드를 추가하고 직전 공개 시그니처를 유지한다. | 기존 위치 인수 호출과 JVM 메서드 시그니처를 유지한다. 높이를 생략하면 기존 오버로드가 시스템 높이로 위임한다. |
| 2026-12-17 | 탭 바 액세서리는 `NativeTabs(bottomAccessory: (@Composable (NativeAccessoryPlacement) -> Unit)?)`로 선언한다. 액세서리 객체와 content view는 탭이 있는 동안 하나씩 재사용하고, composition에는 `NativeNavigationFrame.providers`만 적용한다. 액세서리 안의 `rememberSaveable`은 호스트의 `SaveableStateHolder`로 유지한다. | UIKit은 content view를 하나만 쓰고 배치를 trait으로 알린다(SDK 헤더와 27.3 실측). 그래서 람다 하나가 배치를 인자로 받는다. CMP는 창에서 나간 `ComposeUIView`의 composition을 바로 dispose하므로(전체 화면 커버, `null`) 상태는 앱이나 `rememberSaveable`에 둔다. `frame`은 화면 UI를 그릴 수 있어 48pt 액세서리에 맞지 않는다. 검토한 대안: 배치마다 다른 람다(expanded, inline)는 UIKit의 뷰 하나 구조와 맞지 않는다. `null`일 때 액세서리를 버리고 새로 만드는 방식은 상태 유지가 어렵다. |
| 2026-12-17 | 18.2보다 나중에 나온 클래스는 Kotlin에서 클래스로 참조하지 않는다. `UITabAccessory`는 Objective-C 런타임(`NSClassFromString`, `objc_msgSend`)으로 만든다(6.4장). | `UITabAccessory(contentView)`를 Kotlin에서 부르면 그 분기를 실행하지 않아도 iOS 18.5에서 앱이 실행 즉시 종료됐다(dyld `Symbol not found: _OBJC_CLASS_$_UITabAccessory`). Kotlin/Native는 클래스 기호를 강하게 링크하고, 라이브러리는 앱의 링크 옵션을 정할 수 없다. 런타임으로 만들자 `nm -u`에서 기호가 사라졌고, 18.5에서 실행되고 27.3에서 같은 객체가 동작했다. 메서드와 속성 호출은 셀렉터 호출이라 기존 버전 확인으로 충분하다. |
| 2026-12-17 | 탭 바를 숨긴 화면에서도 액세서리를 화면 아래에 둔다. 이 화면의 하단 여백은 액세서리가 있으면 스택의 하단 안전 영역을 쓴다. | 순수 UIKit `hidesBottomBarWhenPushed`가 같은 동작이다(27.3: 액세서리가 아래에 `Inline`으로 남고 하단 안전 영역 76pt). 창의 값(34pt)을 그대로 쓰면 FAB가 액세서리에 겹쳤다(스크린샷 확인). 검토한 대안: 탭 바와 함께 액세서리를 숨기면 UIKit과 다르고, composition이 다시 만들어져 돌아올 때 잠깐 비어 보인다. |
| 2026-12-17 | 액세서리가 있으면 pop에서 전환용 탭 바를 쓰지 않는다. 전환 중에는 탭 바를 숨긴 채 두고, 전환이 끝나면 `setTabBarHidden(false, animated: true)`로 보인다. | UIKit은 내비게이션 전환이 끝날 때까지 액세서리를 옮기지 않는다(27.3 측정: 화면상 위치가 전환 내내 그대로였다가 끝에서 점프). 그래서 전환용 탭 바(2026-12-07)는 액세서리에 가려졌고, 전환이 끝날 때 액세서리가 점프했다(영상 확인). 설계 때 계획한 alongside 애니메이션과 전환 시작의 애니메이션 표시도 같은 점프를 냈다. 전환 뒤에 보이면 액세서리가 UIKit 애니메이션으로 부드럽게 올라간다. 순수 UIKit처럼 스와이프 진행을 따라 올리려면 `hidesBottomBarWhenPushed`가 필요하지만, 이전 화면의 큰 제목을 먼저 접어서 쓰지 않는다. 액세서리가 없으면 기존 방식을 유지한다. |
| 2026-12-17 | `NativeTabs`에서 툴바를 쓰는 화면은 앱이 탭 바를 숨기고 액세서리를 `null`로 넘긴다. 라이브러리는 이를 자동으로 하지 않고 KDoc에 적는다. iOS 26 이상에서 탭 바를 숨긴 화면의 하단 여백은 툴바가 보이면 화면의 안전 영역을 쓴다. | iOS 26 이상의 떠 있는 툴바는 탭 바가 보이면 탭 바에, 탭 바를 숨기면 액세서리에 덮인다(순수 UIKit 대조군, 27.3). 또 `UINavigationController.toolbar`가 창 밖에 있어 기존의 frame 계산이 0을 내서 FAB가 툴바를 덮었다(17e 27.3 XCUITest). 화면의 안전 영역은 툴바를 포함한다(82pt). 검토한 대안: 툴바가 있으면 라이브러리가 탭 바를 숨기는 방식은 툴바 선언이 push가 시작된 뒤 등록되어 탭 바가 늦게 숨겨지고, `hidesTabBar`와 겹치는 규칙이 생긴다. 탭 바와 툴바를 함께 두고 한계로만 적는 방식은 툴바를 쓸 수 없는 화면을 남긴다. |
| 2026-12-17 | 화면이 맨 위에 있는 동안 액세서리를 숨기는 `nativeScreen(hidesBottomAccessory)`를 둔다. 선택된 탭에서 나타나는 화면이 정하므로 뒤로 버튼·스와이프 pop을 시작할 때 다시 붙는다. 바로 위 결정 중 "액세서리를 `null`로 넘긴다"를 대체한다. | 액세서리 유무가 탭 묶음 폭을 바꾼다(27.3: 188pt ↔ 290pt, 6.12장). 앱이 `null`을 넘기는 방식은 UIKit이 시작한 pop에서 백스택이 바뀌는 전환 끝에야 액세서리를 붙여, 돌아온 탭 바가 좁게 나왔다가 넓어졌다. 화면 metadata는 라이브러리가 전환 시작에 읽을 수 있다. 검토한 대안: 맨 위 화면에 툴바가 있으면 자동으로 떼는 방식은 API가 늘지 않지만, 툴바 선언이 push가 시작된 뒤 등록되어 push에서 늦게 떼고 바로 위 결정(자동으로 하지 않음)을 뒤집는다. 전환 상태를 앱에 알리는 방식은 앱이 백스택 밖의 상태를 따로 다뤄야 한다. `nativeScreen`의 기존 오버로드에 매개변수를 더하면 1.0.0 바이너리 호환이 깨지므로 새 오버로드로 더했다. |
| 2026-12-17 | 액세서리 content view의 trait이 `None`·`Unspecified`이면 배치를 바꾸지 않는다(이전: `Expanded`). | UIKit은 액세서리를 애니메이션으로 뗄 때 약 0.3초 동안 창에 남은 뷰에 `None`을 준다(27.3 iosTest). 스와이프를 취소해 한 줄 자리의 액세서리를 뗄 때 펼친 배치가 잠깐 그려졌다(녹화 프레임). |
| 2026-12-17 | 전환 중에 바 버튼(`leading`, `trailing`, 왼쪽 라벨)이 바뀌어 적용을 미룰 때도 툴바는 바로 적용한다(6.7장). | 툴바 선언은 push가 시작된 뒤에 등록되는데, 같은 화면의 바 버튼이 바뀌어 전체 적용이 전환 끝으로 미뤄졌다. 그래서 예제 Row 5에서 툴바가 push가 끝난 뒤에 나타나고 FAB가 약 48pt 튀었다(27.3 녹화 프레임). 툴바는 navigation controller의 것이지만 push 중에 보이면 UIKit이 들어오는 화면과 함께 옮긴다(27.3 iosTest: 바 버튼이 기다리는 동안 툴바가 보이고 화면의 안전 영역이 창보다 크다). 바 버튼을 미루는 기존 동작은 그대로 둔다. |
| 2026-12-17 | 강조 탭(`prominentTab`) 변경은 보이는 탭 바를 잠깐 숨긴 채 애니메이션 없이 적용한다(6.10장 **강조 탭 변경**). | iPhone Duo 바깥 화면(27.3)에서 강조 탭을 다시 바꾸면 UIKit이 "View has already been loaned out"으로 앱을 종료했다. 순수 UIKit 대조군도 같았고, 애니메이션 끄기와 같은 탭 다시 설정은 효과가 없었으며, 숨긴 상태에서 바꾸면 나지 않았다. 문제가 나는 배치를 미리 알 수 없어 모든 기기에 적용한다. 비용: iPhone에서도 강조 탭이 바뀔 때 애니메이션이 없다. 검토한 대안: 예제에서 토글을 빼는 방식은 앱이 런타임에 `prominentTab`을 바꾸면 같은 크래시가 나므로 라이브러리에서 막는다. |
| 2026-12-17 | 하단 탭 바는 push·pop에서 순수 UIKit `hidesBottomBarWhenPushed`와 같은 모양으로 전환한다(6.1장, 6.12장 **push와 pop**). iOS 26 이상은 나타나는 화면의 `viewWillAppear`에서 전환의 alongside 애니메이션으로 `setTabBarHidden(_, animated: true)`를 부르고, 전환용 탭 바와 안전 영역 예약을 쓰지 않는다. iOS 26 미만은 push에서도 나가는 화면에 전환용 탭 바를 붙인다. 스와이프를 취소하면 완료 콜백에서 탭 바를 애니메이션 없이 다시 숨긴다. 이 결정은 2026-12-16의 미리보기용 `UITabBarController`(`TabBarPreview.kt` 삭제)와 2026-12-17의 "액세서리가 있으면 pop이 끝난 뒤 탭 바를 보인다"를 대체한다. | push에서 탭 바가 한 프레임에 사라지고, 27.3에서는 액세서리가 첫 프레임에 바닥으로 점프했다(사용자 보고). 순수 UIKit 대조군(27.3, 18.5 녹화와 presentation layer 측정): 27.3은 아이콘이 첫 프레임에 사라지고 빈 glass가 전환 곡선을 따라 페이드되며 액세서리가 전환을 따라 내려간다. pop은 반대로 올라간다. 18.5는 탭 바가 나가는 화면과 함께 밀려 나간다. "UIKit은 전환이 끝날 때까지 액세서리를 옮기지 않는다"는 이전 결론은 Navite가 다음 main queue 턴에 등록해서 생긴 결과였다. 같은 시점에 등록하면 27.3에서 순수 UIKit과 프레임 단위로 같았다. 다음 턴에 등록하면 27.3은 끝에서 점프했고, 18.5는 등록되지 않았다. 두 화면의 안전 영역은 UIKit이 전환 중 그대로 둔다(27.3: 139pt). 그래서 다음 턴으로 미루던 원래 이유(나가는 화면의 큰 제목이 먼저 접힘, 2026-11-18)가 생기지 않는다(`sharedPushHidesTabBarAndKeepsOutgoingScreenInsets`). 검토한 대안: 18.5에서 alongside 애니메이션으로 숨기면 탭 바가 아래로 미끄러져 UIKit 모양과 다르다. alongside 안에서 `animated: false`로 보여도 27.3은 페이드한다. 그래서 pop의 탭 바는 순수 UIKit처럼 처음부터 다 보이지 않고 페이드인된다. 스와이프 pop에서는 탭 바와 액세서리가 손가락을 따라간다(27.3 대조군과 예제). 취소한 뒤 애니메이션으로 다시 숨기면 UIKit이 남긴 탭 바 상태 때문에 탭 바와 액세서리가 한 프레임 다 보였다가 내려갔다(대조군: 투명도 1, 액세서리 735pt). 애니메이션 없이 숨기면 나지 않았다. |
| 2026-12-18 | 화면 아래 입력창은 UIKit 바(`NativeBottomBar`)로 그린다. 배경은 유리(iOS 26 이상)이고, 위치는 `keyboardLayoutGuide`를 따르며, 내용은 별도 `ComposeUIView`에 그린다(6.5장 화면 아래 입력창). | Liquid Glass는 Compose로 그릴 수 없다. UIKit이 키보드와 함께 옮기므로 끌어내려 닫기도 따라간다. 검토한 대안: Compose 콘텐츠 안 입력창과 CMP `ime` 여백(바로 아래 행, 유리를 쓸 수 없고 내릴 때 65ms 늦음). 탭 바 액세서리(높이 48pt 고정, 키보드를 따르지 않음, 탭 공통). 툴바(`UIBarButtonItem`만 넣을 수 있음). `inputAccessoryView`(첫 응답자가 CMP 내부 텍스트 입력 뷰라 붙일 수 없음). 화면 composition 안의 `UIKitView` 오버레이(Compose 레이아웃이 위치를 정하므로 키보드 추적이 다시 CMP `ime`에 묶임). |
| 2026-12-18 | 화면 콘텐츠 여백의 키보드 부분은 CMP의 `ime` 여백(키보드와 함께 애니메이션되는 값)을 같은 프레임에 읽는다. 스크롤 뷰의 `contentInset`(스크롤 범위)은 지금처럼 키보드의 최종 위치를 바로 쓴다(6.5장 소프트웨어 키보드). | 콘텐츠 아래에 고정한 입력창(채팅)이 키보드보다 먼저 한 프레임에 올라갔다(27.3 녹화: 입력창 294pt 점프, 키보드 약 330ms). CMP의 `OffsetToFocusedRect`는 같은 `ime` 값을 보고 포커스된 필드가 가려질 때 화면을 민다. 같은 값을 같은 프레임에 쓰면 입력창이 가려지는 프레임이 없어 이동이 겹치지 않는다. 검토한 대안: Navite가 키보드 알림의 curve로 직접 애니메이션하는 방식(더미 뷰와 display link, CMP와 같은 기법)은 CMP 값과 샘플링 시점이 달라 한 프레임쯤 어긋날 수 있고, 그 프레임에 CMP가 화면을 밀어 흔들린다. 스크롤 범위까지 `ime`를 따르게 하는 방식은 범위가 매 프레임 바뀌는데, 검증된 기존 경로(`SearchUITests`)를 바꿀 이유가 없다. |
| 2026-12-18 | 역방향 목록에서는 키보드 inset이 바뀌어도 아래에서의 거리를 유지한다. 키보드 inset은 `ScrollProxy.setBottomContentInset`으로만 바꾸고, 그사이 UIKit이 당긴 offset은 Compose로 보내지 않는다. 일반 목록은 그대로 따라간다. | UIKit은 inset이 줄면 setter 안에서 범위를 넘은 offset을 당기고, 새 adjusted inset은 그 뒤에 알린다(27.3 로그). proxy는 이 이동을 예전 최대 offset으로 계산해 Compose에 보냈고, 키보드를 내리면 채팅 목록이 키보드 높이만큼 밀려 최신 메시지가 입력창 아래로 사라졌다. 이 변경 전부터 있던 문제다(같은 테스트가 변경 전 라이브러리에서도 실패). 일반 목록은 끝에서 UIKit 콘텐츠처럼 내려오는 것이 맞으므로 바꾸지 않는다(`ScrollProxyTest`). 검토한 대안: 모든 목록에서 이동을 무시하면 일반 목록의 Compose 위치와 네이티브 offset이 어긋난다. |
| 2026-12-18 | 화면 하단에 도킹된 키보드만 네이티브 스크롤 범위와 Compose 콘텐츠 하단 여백에 반영한다. | UIKit 가이드는 플로팅 키보드를 따라가지 않는다. 플로팅 키보드의 윗변부터 화면 끝까지를 하단 여백으로 쓰면 목록과 입력창 사이가 벌어진다. |
| 2026-12-18 | `NativeBarItems`에서 `toolbarSharesBackground`를 선택할 수 있다. | 버튼 간격과 기존 호출부의 분리형 배치를 유지하면서, 필요한 화면에서 UIKit의 배경 공유를 사용할 수 있다. |
| 2026-12-18 | 탭 사이드바는 `NativeTabs(sidebar: NativeTabSidebar)`(2026-12-19에 `tabSidebar`로 이름을 바꿈)의 세 값(`None`, `Adaptable`, `Preferred`)으로 둔다. `Adaptable`은 `mode = .tabSidebar`, `Preferred`는 여기에 iOS 27의 `sidebar.preferredPlacement = .sidebar`를 더한다(6.13장). | iPad는 `.tabSidebar`만으로 사이드바를 보이지만, iPhone Duo 안쪽 화면은 placement도 있어야 보인다(27.3 실측: `isAvailable` false → true). 둘을 나눠 두면 iPad에서만 사이드바를 쓰고 Duo는 탭 바를 쓰는 선택이 남는다. 검토한 대안: Boolean 하나는 이 선택을 할 수 없다. UIKit의 `mode`와 placement를 그대로 노출하면 뜻없는 조합(`.tabBar`와 `.sidebar`)이 생긴다. |
| 2026-12-18 | 접힌 곳 정보는 iOS 27.1의 reserved region(division, occlusion)만 `currentNativeFold()`, `currentNativeOcclusions()`로 제공한다. 힌지 각도와 닫힘 상태는 제공하지 않는다. | SDK 헤더가 레이아웃에는 힌지 업데이트가 아니라 reserved region을 쓰라고 한다. `UIHingeInteraction`은 바인딩이 없고 블록 핸들러를 Objective-C 런타임으로 만들어야 한다. 닫으면 앱이 바깥 화면으로 옮겨져 화면에는 접힌 곳이 없다. |
| 2026-12-18 | Android·Desktop·Web은 접힌 곳을 읽지 않는다(`null`, `isNativeFoldAvailable = false`). | 라이브러리 의존성(androidx.window)을 늘리지 않는다. Android 앱은 material3-adaptive의 `currentWindowAdaptiveInfo().windowPosture`로 이미 읽을 수 있다. 검토한 대안: androidx.window의 `FoldingFeature`로 같은 `NativeFold`를 채우면 공통 API 하나로 끝나지만, 의존성과 Android 폴더블 에뮬레이터 검증이 는다. |
| 2026-12-18 | reserved region은 각 화면의 Compose 뷰 뒤에 둔 빈 뷰가 `layoutSubviews`에서 읽는다. 좌표는 화면 Compose 루트의 픽셀이다. | UIKit은 레이아웃 중 읽은 영역이 바뀌면 그 뷰를 다시 레이아웃하므로 알림 없이 값을 따라간다(Duo 27.3에서 반쯤 접기·펼치기 확인). 화면마다 읽으면 화면의 원점과 상관없이 그 화면 좌표로 나오고, `positionInRoot()`와 같은 좌표계라 앱이 비교하기 쉽다. 검토한 대안: 루트 컨트롤러 하나에서 창 좌표로 읽고 화면마다 변환하는 방식은 화면별 변환과 전파가 필요하다. |
| 2026-12-19 | 탭과 상관없는 앱 사이드바를 `NativeStack`/`NativeTabs`의 `sidebar: NativeSidebar?`로 둔다. 넓은 창(가로 크기 등급 regular)은 `UISplitViewController`의 왼쪽 열, 좁은 창은 앱이 `show()`할 때만 뜨는 시트다(6.14장, 2026-12-20에 좁은 창 표시를 뺌). 탭 사이드바 인자는 `tabSidebar`로 이름을 바꾼다. | 사용자가 내비게이션과 상관없는 네이티브 사이드바를 요청했다. UIKit에서 내비게이션 옆에 앱 내용을 두는 컨트롤러는 split view뿐이다. 좁은 창에서 UIKit은 사이드바를 앱 화면 아래 페이지로 접는다(실험: Back 버튼과 바 두 줄). 사용자가 시트를 골랐다. 검토한 대안: UIKit 접힘 그대로(탭 바가 내비게이션 스택 안에 들어가 구현·검증이 크다), 좁은 창에서 숨김(앱이 대체 UI를 그려야 한다). 이름은 아직 배포하지 않은 탭 사이드바 인자를 바꿔 `sidebar`를 앱 사이드바에 쓴다. |
| 2026-12-19 | 앱 사이드바를 선언하면 탭 사이드바를 끈다(`tabSidebar`를 `None`으로 넘김). | iPad 가로에서 둘을 함께 켜면 한쪽만 보이고 서로 가렸다(27.3 실험). 사용자가 동시 사용 금지를 골랐다. 검토한 대안: 탭 사이드바의 머리글·바닥글에 앱 내용을 합치는 방식은 두 경로를 모두 만들어야 한다. |
| 2026-12-19 | split은 넓은 창에서만 루트에 두고, compact가 되기 전에 떼어 계층을 루트로 옮긴다. 오른쪽 열의 감싼 내비게이션 바는 숨긴다. | split이 compact를 받으면 UIKit이 계층을 사이드바 위에 push한 스택으로 접어 Back 버튼과 바 두 줄이 생긴다. compact 열(`.compact`)에 계층을 넣는 방식도 결국 같은 컨트롤러를 옮겨야 하고, 옮기는 시점을 UIKit이 정한다. 감싼 바를 두면 Navite 바가 아래로 밀린다(실험: 54pt). |
| 2026-12-19 | 오른쪽 열의 계층은 사이드바 밑으로 이어지지 않고 사이드바 옆에만 놓는다(열의 안전 영역 중 사이드바 몫만큼 프레임을 줄임). | iOS 26부터 열이 사이드바 밑까지 이어지는데, `UITabBarController`의 탭 바와 바텀 액세서리는 가로 안전 영역을 따르지 않아 사이드바 밑에 깔렸다(27.3 실측: iPhone Air 가로 탭 바, iPad 미니 플레이어). 검토한 대안: 이어지게 두고 탭 바만 옮기는 방법은 UIKit이 탭 바와 액세서리를 직접 배치해서 공개 API로 할 수 없다. 대가는 유리 사이드바 너머로 콘텐츠가 흐리게 보이는 iOS 26 모양이 없는 것이다. |
| 2026-12-20 | 좁은 창(가로 크기 등급 compact)에는 앱 사이드바를 두지 않는다. split을 떼고 계층을 루트에 두며, `NativeSidebarState.isAvailable`(false)로 앱에 알린다. 앱은 사이드바 버튼을 빼고 내용을 다른 곳에 둔다. `showsAsSheet`(2026-12-19)와 `showsAsDrawer`(같은 날)는 `isAvailable`로 바꾼다(6.14장). | UIKit에는 좁은 창에서 내비게이션 옆에 두는 사이드바가 없다(split은 접힌다). 시트를 만들었다가 사용자가 사이드바답지 않다고 해서, 라이브러리가 UIKit 뷰로 만든 서랍(화면 전체가 밀림)으로 바꿨다. 서랍은 27.3과 18.5 UI 테스트를 통과했지만 시스템 구성 요소가 아니어서 Liquid Glass와 이후 OS 디자인을 따라가지 않는다. 사용자가 iPhone에서 시스템이 쓰지 않는 사이드바는 하지 말자고 했다. AGENTS.md의 "라이브러리가 대체 모양을 그리지 않는다"와도 맞는다. 검토한 대안: UIKit 접힘 그대로(사이드바가 내비게이션의 첫 페이지가 되고, 탭이 있으면 탭 바 전체가 그 다음 단계로 들어간다), 서랍을 앱이 켜는 선택 사항으로 남기기(대체 모양을 그리는 경로가 남는다). 서랍을 만들며 확인한 안전 영역과 Compose 접근성 위치 문제는 6.14장에 남긴다. 배포 전이라 이름을 바로 바꾼다. |
| 2026-12-21 | 콘텐츠 열에서 실제 사이드바 프레임과 겹치는 부분을 뺀다(6.14장). | iOS 26.5의 CI에서 안전 영역을 기준으로 둔 탭 바가 사이드바 옆으로 이동하지 않았다. 두 열의 프레임을 같은 좌표계에서 비교하면 UIKit이 콘텐츠 열을 이미 옆으로 옮겼을 때도 여백을 중복 적용하지 않는다. |
| 2026-12-29 | 강조 탭의 위치는 `NativeTabs(prominentTabPlacement)`로 지정한다. `Leading`은 탭 바의 방향과 UIKit에 넘기는 탭 순서를 뒤집는다(6.10장 **강조 탭 왼쪽 배치**). | 떨어진 탭을 왼쪽에 두려는 앱이 있는데 UIKit은 뒤쪽 끝만 지원한다. 앱이 직접 뒤집으면 탭 인덱스, 선택 알림, OS·기기 예외를 앱마다 다뤄야 한다. 뒤집은 배치가 깨지는 구성(검색 탭, 사이드바, iPad, 세로 막대)에서는 무시한다. 비용: 접근성 탭 순서가 역순일 수 있다. |
| 2026-12-29 | 입력창과 떨어진 막대는 `NativeBottomBar(accessory)`로 받는다(6.5장 화면 아래 입력창). | 바의 배경은 하나라서 내용 안에서 간격을 띄워도 한 덩어리로 보인다. 앱이 화면 콘텐츠에 직접 그리면 유리를 쓸 수 없고 키보드를 내릴 때 입력창과 어긋난다. 비용: 액세서리를 쓰는 화면은 Compose 뷰가 하나 더 생긴다. |
| 2026-12-29 | 강조 탭을 왼쪽에 둘 때도 액세서리와 함께 탭 바를 최소화한다. 탭 바를 담은 뷰의 방향을 탭 바와 맞춘다(6.10장 **강조 탭 왼쪽 배치**). 처음에는 액세서리가 있으면 최소화를 껐다. | 액세서리가 화면 밖으로 나간 원인이 두 뷰의 방향 차이였다. 공개 API(`semanticContentAttribute`)만으로 바로잡힌다. 비용: `tabBar.superview`가 두 뷰를 함께 담는다는 UIKit 구조에 기댄다. 구조가 바뀌면 `testTheProminentTabMovesToTheLeadingEnd`가 실패한다. |
| 2026-12-30 | 탭 바 액세서리의 높이는 `NativeTabs(bottomAccessoryHeight)`로 선언하고(`System`, `Content`, `Fixed`), 액세서리가 제자리에서 위로 늘어난다(6.12장 **높이**). Inline인 채로 커진 모양은 지원하지 않는다. | 사용자가 시트 대신 제자리 확장을 골랐다. UIKit에 높이 API가 없어(27.3 실측: 슬롯 48pt 고정) 시스템 glass가 content view의 frame을 따라오는, 문서에 없는 동작에 기댄다. 이 기능에 한해 허용한다. 비용: OS 업데이트로 glass 모양이 어긋날 수 있고, 안전 영역과 터치를 라이브러리가 직접 맞춘다. |

## 9. Git과 배포

- 기본 브랜치는 `main`이고 작업 브랜치는 `dev`다. CI(`gradle.yml`)는 `main` 대상 push와 PR에서만 실행된다.
- 커밋, 푸시, PR 생성은 사용자가 요청할 때만 한다.
- 파일을 만들거나 고친 뒤에는 `git add .`로 스테이징한다(커밋은 하지 않는다).
- `local.properties`, `xcuserdata`, `.kotlin`, `build`는 gitignore 대상이다. 커밋하지 않는다.
- 현재 버전은 `gradle/libs.versions.toml`의 `lib-version-name`에서 관리한다. Navite의 첫 배포에는 새 좌표와 사용하지 않은 릴리스 태그를 사용한다.
- `publish.yml`은 GitHub Release·프리릴리스 공개(`published`) 시 같은 커밋의 CI 전체를 실행하고, 통과하면 `:library`를 서명해 Maven Central에 업로드·자동 공개한다. 태그는 `v<lib-version-name>`과 일치해야 한다.
- 배포 Secret 이름은 compose-hig와 같은 `SONATYPE_USERNAME`, `SONATYPE_PASSWORD`, `GPG_KEY`, `GPG_PASSWORD`다. 실제 Secret 값은 변경하지 않는다. 로컬 Maven 배포는 서명 없이 실행한다.
- GitHub 저장소는 `ienground/navite`이며 로컬 `origin` URL은 `https://github.com/ienground/navite.git`이다. 외부 연동에 저장소 URL을 직접 설정한 경우 함께 갱신한다. [GitHub 저장소 이름 변경](https://docs.github.com/en/repositories/creating-and-managing-repositories/renaming-a-repository)
- 첫 Maven Central 릴리스 전에 Central Portal의 배포 계정에 `zone.ien.navite` 권한이 있는지 확인한다. 필요한 경우 네임스페이스를 등록하고 검증한다. 릴리스에는 [Navite 마이그레이션 안내](../README_ko.md#navite-migration)를 연결한다. [Central Portal 네임스페이스 등록](https://central.sonatype.org/register/namespace/)

## 10. 참고 자료

- JetBrains 공식 가이드, iOS Liquid Glass와 네이티브 내비게이션: https://kotlinlang.org/docs/multiplatform/ios-liquid-glass.html
- KotlinConf 앱 공식 구현(`lg-nav` 브랜치): https://github.com/JetBrains/kotlinconf-app/tree/lg-nav
- KotlinConf 앱 `main...lg-nav` 비교: https://github.com/JetBrains/kotlinconf-app/compare/main...lg-nav

공식 예제는 참고만 한다. 이 프로젝트는 앱이 아니라 라이브러리이므로 공개 API와 아키텍처를 그에 맞게 설계한다.

`lg-nav`는 Kotlin 2.3.20, Compose Multiplatform 1.11.0-beta03, `navigation3-ui` 1.1.0-beta01, Lifecycle 2.11.0-alpha02를 사용한다. 이 프로젝트의 버전(4장)보다 낮으므로 API를 옮길 때 현재 버전에서 시그니처를 다시 확인한다.

- `NativeTabBarTint(color)`는 UI 없는 호스트 composition에서 `NativeTabs`의 선택 탭 색을 공급한다. UIKit에서는 `tabBar.tintColor`만 갱신하며 비선택 색·appearance는 덮어쓰지 않는다. `Color.Unspecified`는 탭 바 생성 시 저장한 시스템 tint로 기본값을 복원한다. UI에 의존하지 않는 IenTheme 토큰 공급자는 호스트와 화면 양쪽의 providers에 둔다. IenAdaptiveTheme·CupertinoTheme는 LocalHapticFeedback 등 UI 환경을 요구하므로 화면 frame에 유지한다.
