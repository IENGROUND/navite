# 빌드와 검증

기존 장 번호를 유지한다. 5장에는 빌드·실행·XCUITest 명령과 검증 이력이, 8장에는 작업 흐름과 검증 체크리스트가 있다. 날짜가 붙은 결과는 당시 예제와 환경의 기록이다.

[작업 지침](../AGENTS.md) · [아키텍처와 결정 기록](architecture.md)

## 5. 빌드와 테스트 명령

```bash
# 테스트 (CI와 같다. 이름만 쓴 태스크는 library와 example/shared에서 모두 실행된다)
./gradlew jvmTest
./gradlew testAndroidHostTest
./gradlew iosSimulatorArm64Test          # macOS 필요
./gradlew jsTest wasmJsTest              # 헤드리스 브라우저에서 실행

# 예제 앱 컴파일 확인 (CI와 같다)
./gradlew :example:androidApp:assembleDebug :example:desktopApp:jar

# 예제 앱 실행
./gradlew :example:androidApp:installDebug
./gradlew :example:desktopApp:run

# iOS 예제 앱 빌드 (시뮬레이터)
xcodebuild -project example/iosApp/iosApp.xcodeproj -scheme example.iosApp \
  -configuration Debug -destination 'platform=iOS Simulator,name=iPhone 17,OS=27.2' \
  -derivedDataPath build/xcode build
```

- 스킴 `example.iosApp`은 gitignore 대상인 `xcuserdata`에만 있다. 새로 클론한 환경이나 CI에서는 없을 수 있다. iOS 빌드를 CI에 넣을 때는 공유 스킴(`xcshareddata`)을 커밋한다.
- 시뮬레이터 이름과 OS는 `xcrun simctl list devices available`로 확인해 환경에 맞게 바꾼다.
- iOS 26 미만 동작은 18.2 이상의 iOS 18.x 시뮬레이터로 검증한다. 18.2 미만 런타임(예: 18.1)은 지원 범위 밖이다. 해당 런타임에 기기가 없으면 `xcrun simctl create`로 만든다.
- 현재 CI는 iOS 앱(Xcode)을 빌드하지 않는다. iOS 쪽 변경은 위 `xcodebuild` 명령으로 직접 확인한다.

**샘플 앱 띄우기 (사람이 직접 확인)**

```bash
example/run-sample.sh            # iOS + Android
example/run-sample.sh ios        # iOS만 (기본: 가장 최신 "iPhone 18 Pro" 시뮬레이터, IOS_SIM_UDID로 변경)
example/run-sample.sh android    # Android만 (연결된 모든 기기, ANDROID_SERIAL이면 그 기기만. 없으면 첫 AVD를 켠다. ANDROID_AVD로 변경)
```

- 기능을 하나 마칠 때마다 이 스크립트로 최신 예제를 띄워 사용자가 볼 수 있게 한다.
- UI 테스트와 같은 시뮬레이터를 쓰지 않는다. UI 테스트는 앱을 종료하고 다시 실행하기 때문이다.
- Xcode 27에는 Simulator.app이 없고 `Xcode.app/Contents/Applications/DeviceHub.app`이 시뮬레이터 화면을 보여준다. 스크립트가 있는 쪽을 연다.

**iOS UI 테스트 (실제 터치)**

```bash
example/iosUITests/run.sh <시뮬레이터 UDID>                                   # 전체
example/iosUITests/run.sh <UDID> -only-testing:UITests/NavigationUITests       # 일부
python3 -I example/iosUITests/timeline.py build/ui-tests/<UDID>               # 결과 타임라인
```

- `run.sh`가 하는 일
  - 예제 앱을 빌드해 설치하고, 별도 프로젝트 `example/iosUITests/iosUITests.xcodeproj`의 UI 테스트를 실행한다. 예제 앱 Xcode 프로젝트는 건드리지 않는다.
- 테스트는 설치된 `NaviteExample.app`을 번들 ID `zone.ien.navite.example`로 띄운다.
- 결과는 `build/ui-tests/<UDID>/`에 남는다.
  - `xcodebuild.log`: 테스트 결과와 `[HARNESS]` 단계 표시
  - `app.log`: 앱의 시스템 로그
  - `shots/`: 약 1초 간격 스크린샷
- 현재 테스트 목록(2026-12-20 기준, 총 39개)
  - `NavigationUITests`(12개): MY 탭(원본 색상 아이콘) 선택·해제, push·뒤로 버튼, 스와이프 취소·완료, 나중에 고른 탭의 큰 제목과 검색 필드, 선택한 탭 다시 누르기 pop, 탭별 백스택 유지, 상세 바와 FAB, 상세 화면 툴바(탭 바와 미니 플레이어를 뺀 자리, FAB가 툴바 위, 활성 여부, 스와이프 취소에 유지, pop하면 숨김과 탭 바·미니 플레이어 복귀), Home 오른쪽 바 버튼으로 미니 플레이어 끄기·켜기(탭 바 위 재생 버튼과 Settings의 미니 플레이어), Home 오른쪽 바 버튼으로 검색 탭 연결·분리(iOS 27 이상), 미리보기의 내비게이션 바 숨김·복원, 상세 화면 툴바 배경 공유를 제자리에서 바꾸기
  - `ScrollUITests`(3개): 당겨서 새로고침과 배지, 탭 전환 후 스크롤 위치 유지, 가로 화면
  - `SearchTabUITests`(1개): 검색 탭에서 입력, 걸러진 결과 push, 뒤로가기 후 검색어 유지
  - `ModalUITests`(6개): 시트 스와이프 닫기(pop과 상태 초기화)와 취소, large 높이와 시트 안 스크롤, 시트 안 push와 가장자리 스와이프, 작성 중 뒤로가기 가드와 시트 안 키보드, 시트 안 툴바(상태를 따르는 활성 여부, 버튼 동작, push한 화면에서 숨김과 돌아왔을 때 표시), 전체 화면 커버(스와이프로 닫히지 않음, 커버 안 push와 FAB, 닫기 버튼)
  - `TabBarUITests`(5개): 아래로 스크롤할 때 탭 바 최소화와 인라인 액세서리, 전체 화면 커버 아래 액세서리 상태 유지, 탭 바를 숨긴 화면의 액세서리와 FAB 위치, iOS 26 미만 Settings 화면의 대체 플레이어, 검색 탭 연결·분리 반복과 연타 뒤 앱 유지(iOS 27 이상, iPhone Duo 회귀)
  - `ChatUITests`(7개): 탭 바를 숨긴 채팅 화면의 `NativeBottomBar` 입력창. 분리된 액세서리가 입력창과 간격을 유지하며 키보드를 따라 움직임. iPad 플로팅 키보드에서 입력창이 화면 아래에 남음(iPad 전용). 키보드 위에 붙고 내비게이션 바는 움직이지 않음과 목록을 눌러 키보드를 내린 뒤 위치 복귀, 목록을 키보드까지 끌어내려 닫기, 키보드가 있을 때 목록 양 끝까지 스크롤, 여러 줄 입력에 바가 커지고 보낸 뒤 원래 높이, 보낸 메시지가 입력창 위에 보임
  - `SidebarFoldUITests`(6개): iPhone에서 사이드바 설정(`None`, `Adaptable`, `Preferred`)을 바꿔도 탭 바와 선택한 탭 유지, iPad 가로의 탭 사이드바(탭 선택, `hidesTabBar` 화면, 편집 모드에서 끌어도 탭 매핑 유지, `None`·`Adaptable` 전환), iPhone Duo(27.1 이상)의 펼침·반쯤 접힘·닫힘에 따른 접힌 곳 정보와 사이드바, 사이드바가 없을 때 접힌 곳 기준 분할. 앱 사이드바(`NativeSidebar`): 일반 iPhone(사이드바와 사이드바 버튼 없음, 내비게이션 바 메뉴(`UIMenu`)로 보관함 선택, 첫 화면 가장자리 스와이프로도 열리지 않음, push와 가장자리 스와이프 뒤로 가기 유지), iPhone 회전(넓은 iPhone은 가로에서만 옆 열이고 메뉴 버튼은 없음, 가로에서 숨긴 상태가 세로를 거쳐도 유지, 좁은 iPhone은 가로에서도 없음), iPad 옆 열(앱 버튼·UIKit 버튼으로 숨김, 회전 유지, 탭 바와 미니 플레이어가 사이드바 밖, 끄면 탭 사이드바 복귀). 기기 종류에 맞지 않는 테스트는 건너뛴다.
  - iPad에서는 사이드바에도 내비게이션 바(Edit 버튼)가 있다. `tapBack()`(첫 내비게이션 바 버튼)은 Edit을 누를 수 있으므로 화면의 내비게이션 바를 이름으로 찾는다. 사이드바 항목은 `cell`, 탭 바 항목은 `button`으로 드러나고 둘이 함께 있을 수 있다.
  - iPhone Duo 시뮬레이터는 디스플레이가 둘이라 `run.sh`의 `simctl io screenshot`이 `--display` 없이 실패한다(`shots/`가 빈다). 테스트의 `XCTAttachment` 스크린샷은 xcresult에 남는다(`xcrun xcresulttool export attachments`).
  - Compose 텍스트 필드는 XCUITest의 `textFields`로 드러나지 않고, 입력한 값도 식별자로 찾을 수 없다. 좌표로 눌러 `app.typeText`로 입력하고 결과는 화면의 다른 반응으로 확인한다.
  - XCUITest의 키보드 요소(`app.keyboards`) 영역에는 위쪽 추천 단어 줄이 빠져 있다(27.3에서 44pt, 18.5에서 약 45pt). 키보드 위에 붙은 요소는 이 영역의 위쪽 끝보다 그만큼 위에 있다.
  - `run.sh`는 시뮬레이터의 `AutomaticMinimizationEnabled`를 끈다. 켜져 있으면 `typeText`가 하드웨어 키보드 입력으로 취급돼 소프트웨어 키보드가 최소화된다.
  - `typeText`는 하드웨어 키 입력으로 전달돼, 이 설정을 꺼도 입력 뒤 소프트웨어 키보드가 내려갈 때가 있다. 입력 뒤의 위치는 키보드가 아니라 보내기 버튼을 기준으로 확인한다.
  - `NativeBottomBar`의 버튼은 별도 Compose 뷰에 있다. Compose Multiplatform은 접근성 좌표를 semantics가 바뀔 때만 다시 계산하므로, 바가 UIKit 레이아웃으로 움직이면 라이브러리가 semantics를 바꿔 좌표를 갱신한다(architecture 6.5장). 갱신이 없으면 XCUITest가 버튼을 이전 자리에서 찾아 `isHittable`이 false가 된다.
- 아래 검증 기록은 당시의 기능 데모 예제를 기준으로 한다. 최소 예제에는 앱 내부 추적 로그를 넣지 않는다.
- 2026-11-13 루트 전환을 추가한 뒤 13개를 실행했다.
  - iOS 18.5: 13개 모두 통과했다.
  - iOS 27.2: 13개 모두 통과했다. 처음 실행에서는 `SearchUITests`가 S2 단계에서 실패했다. 하네스를 고친 뒤 13개를 한 번에 다시 실행해 모두 통과했다.
    - 원인은 시뮬레이터 설정이었다. Mac 키보드로 입력한 적이 있는 시뮬레이터는 하드웨어 키보드가 있다고 보고 소프트웨어 키보드를 숨긴다(`com.apple.keyboard.preferences`의 `AutomaticMinimizationEnabled`).
    - 키보드가 없으면 걸러진 리스트가 스크롤 없이 화면에 다 들어간다. 그래서 검색어를 지우면 맨 위(Row 0)가 보이는 것이 맞다. 테스트는 Row 40까지 스크롤돼 있다고 가정했다.
    - 그래서 `run.sh`가 이 값을 끄고, 테스트는 소프트웨어 키보드가 보이는지 먼저 확인한다.
- 2026-11-14 뒤로가기 처리를 바꾼 뒤(6.9장) 14개(`testRootHandlerHasNoBackButton` 추가)를 실행했다.
  - iOS 27.2: 14개 모두 통과했다.
  - iOS 18.5: 새로 만든 시뮬레이터에서 14개 모두 통과했다.
  - 오래 쓴 iOS 18.5 시뮬레이터에서는 복원 테스트가 재실행 때 저장 데이터를 받지 못했다(`RESTORE none`). 수정 전 라이브러리에서도 같은 일이 있었다.
    - 원인: iOS가 이전 장면 세션을 다시 연결하지 않고 새 세션을 만들었다. 시스템 로그에서 재실행 직후 "Persistent SceneSession Map Update"가 찍히는 쪽이 실패한 경우다.
    - 앱 문제가 아니라 시뮬레이터 상태 문제다. 복원 테스트가 `RESTORE none`으로 실패하면 새 시뮬레이터(`xcrun simctl create`)에서 다시 확인한다.
- 2026-11-14 Hotpot에서 나온 문제를 고친 뒤 실행했다. 고친 것은 같은 key 재진입 크래시, 제목 지연, 제목 반복 설정이다(6.6장, 6.7장).
  - iOS 18.5(새로 만든 iPhone 16): 14개 모두 통과했다.
  - iOS 27.2(새로 만든 iPhone 17): 13개 통과, `SearchUITests`만 S2에서 실패했다. 검색어를 지우면 목록이 Row 40 근처에 머물지 않고 맨 위로 돌아갔다.
    - 변경 전 코드(HEAD)로 같은 시뮬레이터에서 돌려도 같은 단계에서 실패했다. 이번 변경 때문이 아니다.
    - 이 시뮬레이터는 한국어 키보드(후보 막대 때문에 더 높음)를 보였다. 원인은 아직 확인하지 않았다.
  - Gradle: `jvmTest`, `testAndroidHostTest`, `iosSimulatorArm64Test`, 예제 Android·Desktop 빌드가 통과했다.
- 2026-11-14 `NativeStack`/`NativeTabs`를 commonMain으로 옮기고 예제를 `App()` 하나로 합친 뒤 실행했다(6.6장).
  - 첫 실행(iOS 27.2 iPhone 17)에서 두 개가 실패했다. 둘 다 고친 뒤 다시 돌렸다.
    - `testRestoreSignedOut`: 로그아웃 상태가 저장되지 않았다. 예제 `rememberAppNavigation()`의 `SideEffect` 복사 문제였다(6.6장 함정).
    - `testLandscape`: iOS 화면에 테마가 적용되며 행이 커져, 가로 화면에서 Row 2가 화면 아래로 밀렸다. Row 0을 누르도록 바꿨다.
  - 오래 쓴 iOS 18.5 iPhone 16에서는 `testRestoreSignedOut`이 `RESTORE none`으로 실패했다. 재실행 직후 "Persistent SceneSession Map Update"가 찍힌, 위에 적은 시뮬레이터 상태 문제다.
  - 최종 코드: iOS 27.2(iPhone 17)와 새로 만든 iOS 18.5(iPhone 16 `UI test 18.5`)에서 14개 모두 통과했다.
  - Gradle: `jvmTest`, `testAndroidHostTest`, `iosSimulatorArm64Test`, `jsTest`, `wasmJsTest`, 예제 Android·Desktop 빌드가 통과했다. 새 `NativeNavigationScopeTest`(제목 fallback, 탭 바 규칙, 바 아이템) 8개를 포함한다.
- 2026-11-15 `NativeNavigationFrame`, `LocalNativeScreen`, 호스트 기본 locals를 추가하고 예제 테마를 frame으로 옮긴 뒤 실행했다(6.6장).
  - iOS 27.2(iPhone 18 Pro): 14개 모두 통과했다. iOS 18.x는 이번에 실행하지 않았다(사용자 요청으로 이미 켜진 시뮬레이터만 썼다).
  - Gradle: `jvmTest`, `testAndroidHostTest`, `iosSimulatorArm64Test`, `jsTest`, `wasmJsTest`, 예제 Android·Desktop 빌드가 통과했다.
  - Android 예제(에뮬레이터)에서 frame으로 준 테마가 Material 바와 화면에 적용되는 것을 눈으로 확인했다.
  - Hotpot: iOS 빌드와 투어(탭, 상세 push와 뒤로, 테마, Compose 탑바 숨김)를 iPhone 18 Pro에서, Android 실행을 에뮬레이터에서 확인했다. host 테스트 289개가 통과했다.
- 2026-11-15 탭 위의 공유 화면(`NativeTabs(sharedBackStack)`)을 추가한 뒤 실행했다(6.6장). 15개(`testSharedStack` 추가)다.
  - iOS 27.2(iPhone 18 Pro): 14개 통과, `SearchUITests`만 S2에서 실패했다. 검색어를 지우면 목록이 Row 40 근처가 아니라 맨 위로 돌아갔다(2026-11-14 iPhone 17과 같은 증상).
    - 이번 변경 전 상태(스테이징된 코드)로 같은 시뮬레이터에서 돌려도 같은 단계에서 실패했다. 이번 변경 때문이 아니다. 같은 날 앞선 실행에서는 통과했으므로 시뮬레이터 상태(키보드)와 관련된 것으로 보이지만 원인은 아직 확인하지 않았다.
  - iOS 18.x는 실행하지 않았다(사용자 요청으로 이미 켜진 시뮬레이터만 썼다).
  - Gradle: `jvmTest`, `testAndroidHostTest`, `iosSimulatorArm64Test`(라이브러리 82개, 새 `StackCoordinatorTest` 4개 포함), `jsTest`, `wasmJsTest`, 예제 Android·Desktop 빌드가 통과했다.
  - Android 예제(에뮬레이터): Home에서 Profile 열기(하단 탭 숨김), 시스템 뒤로가기, Settings에서 연 Profile을 Gallery로 옮긴 뒤 뒤로가기를 화면으로 확인했다.
    - Profile은 바 아이템을 선언하지 않는다. 그래서 push 직후 Home이 composition에 남아 있는 동안 Home의 "Open 42"와 검색 필드가 Material 바에 잠깐 보였다(가장 최근에 등록한 화면이 이기는 규칙, 6.7장). 몇 초 뒤에는 사라졌다.
  - Hotpot: 상세 화면과 게스트 로그인 화면을 공유 스택으로 옮겼다. iOS 투어(설정 → 상세 push와 뒤로 버튼, 다시 연 상세의 가장자리 스와이프, 탭 전환)를 iPhone 18 Pro에서 통과했고 host 테스트 289개가 통과했다. 시뮬레이터가 실제 계정으로 로그인돼 있어 게스트 로그인 화면은 확인하지 않았다.
- 2026-11-15 제목 이미지(시험용, 6.7장)를 추가한 뒤 실행했다. 예제 Home(PNG 로고, 큰 제목)과 Profile(벡터 로고)에 `titleImage`를 넣은 상태다.
  - iOS 27.2(iPhone 18 Pro): 15개 모두 통과했다(`SearchUITests` 포함). iOS 18.x는 실행하지 않았다.
  - Gradle: `jvmTest`, `testAndroidHostTest`, `iosSimulatorArm64Test`(라이브러리 83개, 새 `titleImageComesFromTheTopEntryMetadata` 포함), 예제 Android·Desktop 빌드가 통과했다. `jsTest`, `wasmJsTest`는 실행하지 않았다.
  - Android 예제(Pixel 7a): Home의 Material 탑바 제목 자리에 로고가 나오는 것을 화면으로 확인했다.
- 2026-11-16 탭 바 숨김을 `UITabBarController.setTabBarHidden`으로 옮기고 push의 전환 준비 뒤에 적용했다. `hidesBottomBarWhenPushed`가 이전 화면의 큰 제목을 먼저 접던 문제를 피한다.
  - iOS 27.2(iPhone 17): Navigation UI 테스트 4개와 탭 전환 후 스크롤 유지 테스트 1개가 통과했다. 새 `testTabBarVisibilityDuringCancelledPop`은 스와이프 취소 후 숨김 유지와 완료 후 탭 바 복원을 확인한다.
  - iOS 18.5(iPhone 16): Navigation UI 테스트 4개가 모두 통과했다.
  - Gradle: `jvmTest`, `testAndroidHostTest`, 라이브러리 `iosSimulatorArm64Test`(99개, `StackCoordinatorTest` 13개 포함), 예제 Android·Desktop 빌드가 통과했다.
  - Hotpot: iOS 27.2(iPhone 18 Pro)에서 설정 → 타이머 알림 → 뒤로가기 UI 테스트가 통과했다. 녹화에서 이전 설정 largeTitle이 크기를 유지한 채 왼쪽으로 이동하는 것을 확인했다. 실기기 실행은 하지 않았다.
- 2026-11-16 바 버튼·메뉴에 `Painter` 이미지를 추가했다.
  - 라이브러리: JVM·Android host·JS·Wasm 테스트 각각 65개와 iOS 시뮬레이터 테스트 105개가 통과했다. 기존 생성자 호환성, 이미지 교체·재사용, 비율과 크기, 메뉴 이미지, 컨트롤러 해제를 확인한다.
  - iOS 27.2(iPhone 17)와 iOS 18.5(iPhone 16): `BarItemsUITests`가 통과했다. PNG 버튼, `ImageVector` 버튼·툴바, 벡터 리소스 메뉴의 실제 터치를 확인한다.
  - 예제 Android·Desktop 빌드가 통과했다. iPhone 18 Pro 시뮬레이터와 Pixel 7a에서 최신 예제를 실행해 이미지 표시를 확인했다. PNG 검증용 투명 배경 리소스 `example_bar_icon.png`를 예제에 추가했다.
- 2026-12-16 `NativeTabs`를 `UITab` 방식으로 바꾸고 검색 탭(`NativeSearchTab`)과 `prominentTab`을 추가했다(6.6장, 6.10장, 7장 2026-12-16). iOS 26 이상 검증은 27.x로만 했고 26.x는 실행하지 않았다.
  - XCUITest 11개: iOS 18.5(iPhone 16)와 iOS 27.3(iPhone 17)에서 모두 통과했다.
    - 같은 날 앞선 실행(검색 바 수정 전)에서는 18.5에서 2개(`testTabsSelectedLaterStartWithLargeTitles`, `testSearchFiltersPushesAndKeepsItsQuery`)가 검색 필드를 찾지 못해 실패했다. 나중에 붙은 검색 바가 가려진 채 시작한 문제였다. 고친 뒤 통과했다.
  - 라이브러리 `iosSimulatorArm64Test` 143개: 18.5와 27.3에서 모두 통과했다. 새 `TabsLayoutTest`(6개)와 `SearchBarTest`(1개)를 포함한다.
    - `TabsLayoutTest`의 두 수정(탭 뷰 미리 로드 안 함, 앱이 고른 탭 무시)과 `SearchBarTest`의 수정(`layoutTopBarAtTop`)은 각각 되돌리면 18.5에서 실패하는 것을 확인했다.
    - iOS 18.5 테스트 환경에서는 아직 보이지 않은 탭으로 코드에서 전환하면 전환 코디네이터가 끝나지 않는 경우가 있다(순수 UIKit도 같음). 테스트는 이 경로에 기대지 않는다.
  - Gradle: `jvmTest`, `testAndroidHostTest`, `jsTest`, `wasmJsTest`(라이브러리 각 70개), 예제 Android·Desktop 빌드가 통과했다.
  - PR #11 리뷰 반영(`NativeNavigationScope.prominentTab` 기본값, `gradlew.bat` 줄바꿈 복원) 뒤 `jvmTest`, `testAndroidHostTest`, `jsTest`, `wasmJsTest`(라이브러리 각 71개, 1.0.0 멤버만 구현한 scope 컴파일 테스트 포함)와 iOS 컴파일이 통과했다. iOS 테스트와 XCUITest는 다시 실행하지 않았다(공통 인터페이스의 기본값만 바뀜).
  - iPhone 18 Pro(27.3)에서 `run-sample.sh`로 최신 예제를 띄워 검색 탭이 원형 버튼으로 따로 표시되는 것을 확인했다.
- 2026-12-16 모달(시트, 전체 화면 커버)을 추가했다(architecture 6.11장, 7장 2026-12-16). 예제 Settings 탭에 메모 시트와 소개 커버를 넣었다. iOS 26 이상 검증은 27.x로만 했다.
  - 라이브러리 `iosSimulatorArm64Test` 170개: iOS 27.3(iPhone 18 Pro)과 18.5(iPhone 16)에서 모두 통과했다. 새 `ModalCoordinatorTest`(17개, 가짜 `ModalPresenter`)와 `ModalUpdateTest`(9개)를 포함한다.
    - 처음에는 `ModalCoordinatorTest` 전체가 "the chain must settle"로 실패했다. 테스트 프로세스에서는 UIKit present가 애니메이션 없이도 끝나지 않았다. `ModalPresenter`로 분리해 해결했다.
    - 전체 실행에서 `NativeBarApplierTest`의 해제 확인 7개가 실패했다(단독 실행은 통과). 앞선 `ModalCoordinatorTest`가 main queue를 처리한 뒤 Kotlin/Native가 Objective-C 해제를 main queue로 미뤘기 때문이다. 테스트가 GC 뒤 run loop를 돌리게 고쳤다.
    - PR #12 리뷰 반영: 앱이 탭을 바꾸면 시트가 애니메이션 없이 다시 떴지만, 사용자가 탭을 누르면(UIKit이 먼저 탭을 바꿈) 애니메이션과 함께 떴다. 다시 보이게 된 체인은 애니메이션 없이 적용하도록 고치고 `aSheetComesBackWithoutAnimationWhenTheUserSelectsItsTab`을 추가했다. 수정 전에는 이 테스트의 마지막 present가 애니메이션이었다. XCUITest는 다시 실행하지 않았다(예제에 이 흐름이 없음).
  - XCUITest 16개(`ModalUITests` 5개 포함)
    - iOS 27.3(iPhone 17): 모두 통과했다. 처음 실행에서는 `testABackHandlerHoldsTheSheetWhileTyping`이 Compose 텍스트 필드를 `textFields`로 찾지 못해 실패했다. 좌표 탭과 `app.typeText`로 고친 뒤 통과했다.
    - iOS 18.5(iPhone 16): 첫 전체 실행은 15개 통과, `testSwipingTheSheetDownPopsItAndACancelledSwipeKeepsIt` 1개가 실패했다. '도장 1개' 확인 직후 접근성 트리에서 시트 내비게이션 바를 찾지 못했다. 같은 구간에 `simctl` 스크린샷도 23초 멈췄다. 그 테스트 단독 실행, `ModalUITests` 재실행(5개), 두 번째 전체 실행(16개)은 모두 통과했다.
    - `ModalUITests` 재실행 중 한 번은 앱 로그와 `simctl` 스크린샷이 함께 약 9분 멈췄다가 이어서 통과했다(`testTheSheetGrowsToLargeAndItsListScrolls` 615초). 시뮬레이터 전체가 멈춘 것으로 보고, 원인은 확인하지 못했다.
    - 확인한 동작: medium으로 열린 시트의 스와이프 취소는 상태를 유지하고, 끝까지 스와이프하면 pop되어 다시 열 때 상태가 초기화된다. large로 올린 시트 안 목록 스크롤, 시트 안 push와 가장자리 스와이프, 받는 사람 선택 후 pop, 입력 중 키보드가 필드를 가리지 않음, 입력이 있을 때 스와이프가 막히고 핸들러가 확인 문구를 띄움, 커버가 스와이프로 닫히지 않음, 커버 안 push와 FAB, 닫기 버튼.
    - large에서 끌어내린 시트를 핸들러가 막으면 UIKit은 시트를 medium에 둔다(27.3 스크린샷).
  - Gradle: `jvmTest`, `testAndroidHostTest`, `jsTest`, `wasmJsTest`(라이브러리 각 80개), 예제 Android 빌드(`assembleDebug`)와 Desktop `jar`가 통과했다.
  - 수동 확인: `run-sample.sh`로 iPhone 18 Pro(27.3, UI 테스트와 다른 시뮬레이터)에 최신 예제를 띄웠다. Android 에뮬레이터(Pixel_10_Pro AVD)에서는 adb로 메모 시트를 열어 Material 3 바텀시트와 시트 머리글(닫기, 새 메모)을 확인했다. '도장 찍기' 후 아래로 스와이프하면 닫히고 다시 열면 '도장 0개'였다(pop). 시스템 뒤로가기도 시트를 닫았다. 확인 중 예제 상단 바가 시트 뒤에서 시트 제목과 Back을 보여 주던 것을 시트 아래 화면 제목으로 고쳤다.
- 2026-12-17 탭 바 최소화(`tabBarMinimizeBehavior`)와 탭 바 액세서리(`bottomAccessory`)를 추가했다(architecture 6.12장, 7장 2026-12-17). 예제에 미니 플레이어와 `OnScrollDown`을 넣었다. iOS 26 이상 검증은 27.x로만 했다.
  - 라이브러리 `iosSimulatorArm64Test` 177개: iOS 27.3(iPhone 17)과 18.5(iPhone 16)에서 모두 통과했다. `TabsLayoutTest`에 새 테스트 6개를 더했다. 18.5에서는 iOS 26 기능이 아무것도 적용되지 않는 것을 확인한다.
  - XCUITest 20개(새 `TabBarUITests` 4개 포함)
    - iOS 27.3(iPhone 17): 19개 통과, iOS 26 미만 전용 1개는 건너뛰었다.
    - iOS 18.5(iPhone 16): 17개 통과, iOS 26 이상 전용 3개는 건너뛰었다. 예제 Settings 화면의 대체 미니 플레이어를 확인했다.
    - 처음 27.3 전체 실행에서 `ScrollUITests.testTabSwitchKeepsScroll`이 실패했다. 예제가 `OnScrollDown`으로 바뀌어 스크롤 뒤 탭 바가 줄었고, 줄어든 탭 바는 XCUITest에서 `TabBar`로 잡히지 않는다. 테스트가 위로 크게 스크롤해 탭 바를 펼친 뒤 위치를 재도록 고쳤다. 짧고 느린 스크롤로는 펼쳐지지 않았고(순수 UIKit과 같음), 줄어든 탭 바의 버튼은 접근성에 "Home"으로 노출되지 않았다.
    - 예제 미니 플레이어의 아이콘을 글자 기호에서 벡터로 바꾼 뒤 `TabBarUITests`만 27.3과 18.5에서 다시 실행해 통과했다. "⏭"가 U+FE0E를 붙여도 컬러 이모지로 그려졌기 때문이다.
  - pop 전환은 설계와 다르게 구현했다. iosTest에서 presentation layer를 측정하니, UIKit은 내비게이션 전환이 끝날 때까지 액세서리를 옮기지 않았다. alongside 애니메이션이나 전환 시작의 애니메이션 표시로 탭 바를 보여도 액세서리가 끝에서 점프했다. 전환이 끝난 뒤 보이는 방식으로 바꾸고 27.3 녹화 영상에서 뒤로 버튼, 느린 스와이프, 취소한 스와이프를 확인했다.
  - 예제를 잠시 `Automatic`으로 바꿔 XCUITest로 확인했다. iPhone 27.3에서는 빠르게 스크롤해도 탭 바가 줄지 않았다. 확인 뒤 되돌렸다.
  - 연결한 예제 앱과 iosTest 바이너리의 `nm -u`에 `UITabAccessory`, `UITraitTabAccessoryEnvironment` 기호가 없다.
  - Gradle: `jvmTest`, `testAndroidHostTest`, `jsTest`, `wasmJsTest`(라이브러리 각 81개), 예제 Android 빌드(`assembleDebug`)와 Desktop `jar`가 통과했다.
  - 수동 확인: `run-sample.sh`로 iPhone 18 Pro(27.3, UI 테스트와 다른 시뮬레이터)에 최신 예제를 띄워 탭 바 위 미니 플레이어를 확인했다. Android 에뮬레이터(emulator-5554)에서는 `NavigationBar` 위의 미니 플레이어와 재생 버튼을 확인했다.
  - 확인하지 않은 것: iPad, 가로 모드의 액세서리, 공유 화면의 액세서리, 상태 복원 뒤 액세서리의 `rememberSaveable`, 다크 모드의 액세서리 색.
  - 확인하지 않은 것: iPad, 검색이 활성화된 화면 위의 present, 루트 컨트롤러의 present 전달(호스트 alert), 탭 전환과 루트 전환 시 실제 UIKit dismiss(iosTest는 가짜 presenter로만 확인), 모달에 가린 화면의 키보드 여백 무시(`isCoveredByModal`).
- 2026-12-17 예제 메모 시트(`NoteScreen`)에 툴바(메모 지우기, 받는 사람 선택, 도장 빼기)를 넣었다(architecture 6.7장, 6.11장). 라이브러리 코드는 바꾸지 않았다. iOS 26 이상 검증은 27.x로만 했다.
  - XCUITest: 새 `testTheSheetToolbarFollowsTheNoteAndHidesOnPush`가 시트 아래쪽 툴바, 화면 상태를 따르는 활성 여부, 툴바 버튼 동작, push한 받는 사람 화면에서 숨김, 뒤로 돌아왔을 때 다시 표시를 확인한다.
    - iOS 27.3(iPhone 17e): `ModalUITests` 6개가 모두 통과했다.
    - iOS 27.3(iPhone 18 Pro Max): 툴바 테스트가 통과했다. 같은 실행의 `ModalUITests` 전체에서는 `testABackHandlerHoldsTheSheetWhileTyping`이 실패했다. large 시트를 500pt 끌어내리면 이 큰 화면에서는 medium으로 내려갈 뿐 닫기 시도가 일어나지 않아 핸들러가 불리지 않았다. 변경 전 코드(stash)로 같은 시뮬레이터에서 돌려도 같은 단계에서 실패했으므로 이번 변경 때문이 아니다.
    - iOS 18.5(iPhone 16): `ModalUITests` 6개가 모두 통과했다. 툴바 위치 검사를 고친 뒤 툴바 테스트만 다시 실행해 통과했다.
    - 첫 27.3 실행에서는 툴바 테스트가 위치 검사에서 실패했다. iOS 26 이상에서는 XCUITest의 툴바 요소가 떠 있는 glass 버튼을 담는 큰 영역(시트 대부분)으로 잡힌다. 테스트가 툴바 요소 대신 버튼의 위치를 보도록 고쳤다. 스크린샷에서는 툴바가 시트 아래쪽에 있었다.
  - Gradle: 예제 Android 빌드(`assembleDebug`)와 Desktop `jar`가 통과했다. 라이브러리 테스트는 실행하지 않았다(라이브러리 변경 없음).
  - 수동 확인: `run-sample.sh ios`로 iPhone 18 Pro(27.3, UI 테스트와 다른 시뮬레이터)에 최신 예제를 띄웠다. Android 에뮬레이터(emulator-5554)에서 시트를 끝까지 올리면 아래쪽에 툴바가 보이고, 도장 찍기 후 도장 빼기, 받는 사람 선택 push와 뒤로가기를 확인했다. 시트가 절반 높이일 때는 툴바가 화면 밖에 있다. `run-sample.sh android`의 `installDebug`가 "Failed to install on any devices"로 실패해 같은 APK를 `adb install`로 설치했다.
- 2026-12-17 예제 Home의 Row 5 상세에 툴바(메모 빼기, 메모 비우기)를 넣었다. iOS 26 이상에서 탭 바를 숨긴 화면의 툴바 여백을 고쳤다(architecture 6.7장, 6.12장, 7장 2026-12-17). iOS 26 이상 검증은 27.x로만 했다.
  - 처음에는 탭 바를 그대로 두었다. iOS 27.3(iPhone 17e) XCUITest에서 툴바 버튼(y 773–811)이 Home 탭(y 765–819) 안에 놓였고, 스크린샷에 툴바가 보이지 않았다. 툴바 버튼을 누르면 Home 탭이 눌려 루트로 pop했다. 18.5(iPhone 16)에서는 툴바가 탭 바 위에 놓여 통과했다.
  - 순수 UIKit 대조군(임시 iosTest, 27.3과 18.5): 27.3에서는 탭 바가 보이면 툴바 버튼 위치를 탭 바가, 탭 바를 숨기면(`setTabBarHidden`, `hidesBottomBarWhenPushed` 모두) 액세서리가 hit test로 받았다. 액세서리가 없으면 툴바가 받았다. 18.5는 모든 경우 툴바가 받았다. 27.3의 `UINavigationController.toolbar`는 창에 붙어 있지 않고 frame이 화면 전체였다.
  - 사용자와 정해 예제 Row 5가 탭 바를 숨기고, 이 화면이 맨 위에 있는 동안 액세서리를 `null`로 넘기게 했다. 그 뒤 27.3에서 FAB(y 738–794)가 툴바 버튼(y 773)을 덮었다. 라이브러리 여백이 홈 인디케이터(34pt)뿐이었다. 툴바가 창 밖이라 frame 계산이 0이었기 때문이다. iOS 26 이상에서는 화면의 안전 영역(82pt)을 쓰도록 고쳤다.
  - 라이브러리 `iosSimulatorArm64Test` 178개: iOS 27.3(iPhone 17e)과 18.5(iPhone 16)에서 모두 통과했다. 새 `TabsLayoutTest.aScreenThatHidesTheTabBarKeepsItsContentAboveItsToolbar`는 수정 전 27.3에서 여백이 34pt였다(안전 영역 82pt). 18.5의 같은 테스트에서는 여백이 132pt로 툴바 위치보다 컸다. 실제 예제(XCUITest)에서는 83pt였고 FAB가 툴바 바로 위에 놓였다.
  - XCUITest: `testDetailToolbarFollowsTheScreenAndHidesOnPop`이 탭 바와 미니 플레이어가 없는지, FAB가 툴바 위인지, 활성 여부와 버튼 동작, 스와이프 취소에 유지, pop하면 툴바가 숨겨지고 탭 바와 미니 플레이어가 돌아오는지 확인한다.
    - iOS 27.3(iPhone 17e): `NavigationUITests` 8개와 `TabBarUITests` 3개(18.5 전용 1개 건너뜀)가 통과했다. FAB y 686–742, 툴바 버튼 y 773–811.
    - iOS 27.3(iPhone 18 Pro Max): 툴바 테스트가 통과했다. 스크린샷에서 glass 툴바 버튼이 맨 아래, FAB가 그 위에 있다.
    - iOS 18.5(iPhone 16): 탭 바를 숨긴 예제로 툴바 테스트가 통과했다(라이브러리 수정은 iOS 26 이상에만 적용). 툴바 버튼 y 774–818, FAB y 697–753. 이 변경 전 예제(탭 바 표시)로는 전체 22개가 통과했다(3개는 iOS 26 전용이라 건너뜀).
    - `ScrollUITests.testTabSwitchKeepsScroll`은 iPhone 17e(27.3, 844pt)에서 두 번 실패했다. 한 번은 탭 전환 뒤, 한 번은 탭 바를 펼친 직후 "Row 12"가 없었다. 탭 바를 펼치는 스크롤이 목록을 맨 위로 되돌리면 이 화면에서는 Row 12가 탭 바 아래에 있다. 같은 테스트가 iPhone 18 Pro Max(27.3)와 18.5에서는 통과했다. 이전 27.3 기록은 iPhone 17(874pt)에서 나왔다. 테스트가 화면 크기에 의존하는 문제로 보고 고치지 않았다.
  - Gradle: 예제 Android 빌드(`assembleDebug`)와 Desktop `jar`가 통과했다. `NativeBarItems` 변경은 KDoc뿐이라 `jvmTest` 등은 실행하지 않았다.
  - 수동 확인: `run-sample.sh ios`로 iPhone 18 Pro(27.3, UI 테스트와 다른 시뮬레이터)에 최신 예제를 띄웠다. Android 에뮬레이터(emulator-5554, `adb install`)에서는 Row 5에서 툴바(메모 빼기, 메모 비우기)가 `NavigationBar` 위에 보이고 미니 플레이어가 사라진다. 뒤로 가면 미니 플레이어가 돌아온다.
- 2026-12-17 화면별 액세서리 숨김(`nativeScreen(hidesBottomAccessory)`)을 추가하고, 전환 중 바 버튼을 미룰 때도 툴바를 바로 적용하게 했다(architecture 6.7장, 6.12장, 7장 2026-12-17). 예제 Row 5는 액세서리를 `null`로 넘기는 대신 이 metadata를 쓴다. iOS 26 이상 검증은 27.x로만 했다.
  - 측정(임시 iosTest, 순수 UIKit, iPhone 18 Pro 크기 27.3): 검색 탭을 따로 보인 탭 바에서 탭 묶음 폭은 액세서리가 없으면 188pt, 있으면 290pt였다. 탭 바 최소화 값은 폭에 영향이 없었다. 이전 예제에서 Row 5를 닫을 때 탭 바가 좁았다가 넓어진 원인이다.
  - 측정(임시 iosTest, 27.3): 액세서리를 애니메이션으로 떼는 약 0.3초 동안 content view의 `tabAccessoryEnvironment`가 `None`이었다. 이때 펼친 배치로 바꾸던 코드를 고쳤다.
  - 라이브러리 `iosSimulatorArm64Test` 183개: iOS 27.3(iPhone 17)과 18.5(iPhone 16)에서 모두 통과했다. 새 `TabsLayoutTest` 3개가 화면별 숨김(위로 push, 탭 전환, pop), UIKit이 시작한 pop에서 백스택이 바뀌기 전에 액세서리가 붙는지, push 중 바 버튼이 기다리는 동안 툴바가 보이는지 확인한다. 툴바 테스트는 `applyToolbarEarly` 호출 두 곳을 막으면 27.3에서 실패했다(`toolbarHidden=true`, 안전 영역 34pt).
  - `jvmTest`, `testAndroidHostTest`, `jsTest`, `wasmJsTest`: 각 83개 통과. 예제 Android `assembleDebug`와 Desktop `jar`가 통과했다.
  - XCUITest 전체 22개
    - iOS 27.3(iPhone 17): 21개 통과, 1개(18.5 전용) 건너뜀. Row 5 pop 뒤 Home 탭 폭 141pt(넓은 탭 묶음), 스와이프 취소 뒤 미니 플레이어가 다시 빠지는 것을 확인했다.
    - iOS 18.5(iPhone 16): 19개 통과, 3개(iOS 26 전용) 건너뜀.
  - 녹화(27.3, `simctl io recordVideo` 프레임): pop을 시작할 때 미니 플레이어가 한 줄 자리로 붙고, pop이 끝난 뒤 탭 바가 처음부터 넓게 올라왔다. 취소한 스와이프에서 액세서리가 펼친 배치로 깜빡이지 않았다. Row 5 push에서 툴바가 화면과 함께 들어오고 FAB가 처음부터 툴바 위에 있었다. 수정 전 녹화에서는 push가 끝난 뒤 툴바가 나타나고 FAB가 약 48pt 튀었다.
  - `nm -u NaviteExample.debug.dylib`에 `UITabAccessory`, `UITraitTabAccessoryEnvironment` 기호가 없다.
  - 수동 확인: `run-sample.sh ios`로 iPhone 18 Pro(27.3, UI 테스트와 다른 시뮬레이터)에 최신 예제를 띄웠다.
  - 확인하지 않은 것: iPad, iOS 26.x, 전체 화면 커버를 닫을 때 숨김 화면이 맨 위인 경우, Android·Desktop·Web 예제의 실행 화면(`OtherPlatformScope`는 `commonTest`로만 확인).
- 2026-12-17 예제 Home 화면의 오른쪽 바 버튼에 미니 플레이어 끄기·켜기를 넣었다(architecture 2장 `:example:shared`). 앱 상태로 `bottomAccessory`를 `null`로 넘기거나 되돌리고, iOS 18의 Settings 대체 UI도 같이 따른다. Android·Desktop의 `TopAppBar`가 화면의 `trailing`을 그리게 했고, 이와 겹치던 Detail 화면 안의 즐겨찾기 버튼을 뺐다. 라이브러리 코드는 바꾸지 않았다. iOS 26 이상 검증은 27.x로만 했다.
  - XCUITest: 새 `testTheHomeBarButtonTurnsTheMiniPlayerOffAndOn`이 버튼 제목 전환, 끄면 미니 플레이어가 바로 빠지고 Settings에도 없는지, 켜면 다시 붙는지 확인한다. iOS 26 이상에서는 Home 탭 폭도 본다.
    - iOS 27.3(iPhone 17): 전체 23개 중 22개 통과, 1개(18.5 전용) 건너뜀. Home 탭 폭은 처음 141pt, 끄면 94pt, 켜면 141pt였다. 스크린샷에서 Home 오른쪽 버튼, 끈 뒤 검색 원형 버튼과 떨어진 좁은 탭 묶음, 켠 뒤 넓은 탭 묶음과 미니 플레이어를 확인했다.
    - iOS 18.5(iPhone 16): 전체 23개 중 20개 통과, 3개(iOS 26 전용) 건너뜀.
  - Gradle: 예제 Android `assembleDebug`와 Desktop `jar`가 통과했다.
  - 수동 확인: `run-sample.sh ios`로 iPhone 18 Pro(27.3)에 최신 예제를 띄웠다. Android·Desktop 실행 화면(`TopAppBar`의 오른쪽 버튼)은 확인하지 않았다.
- 2026-12-17 예제 Home 오른쪽 바 버튼에 검색 탭 연결·분리를 넣었다. `prominentTab`을 2와 `null` 사이에서 바꾼다(architecture 2장 `:example:shared`, 6.12장 **탭 묶음의 폭**). 라이브러리 코드는 바꾸지 않았다. iOS 26 이상 검증은 27.x로만 했다.
  - 측정(임시 iosTest, 순수 UIKit, iPhone 18 Pro 크기 27.3): 검색 탭을 강조하지 않으면 액세서리가 없을 때 세 탭 묶음이 가운데에 274pt(x 64), 있을 때 360pt(x 21)였다. `UITabBar.itemPositioning`(`.centered`, `.fill`)은 강조 여부와 상관없이 배치를 바꾸지 않았다.
  - XCUITest: 새 `testTheHomeBarButtonConnectsAndSeparatesTheSearchTab`(iOS 27 이상)이 처음 원형 버튼, 연결하면 다른 탭과 같은 폭으로 한 묶음, 연결된 검색 탭 선택, 다시 분리하면 원형 버튼인지 확인한다.
    - iOS 27.3(iPhone 17): 전체 24개 중 23개 통과, 1개(18.5 전용) 건너뜀. 검색 탭은 분리 62pt(x 319), 연결 124pt(Home과 같은 폭, 미니 플레이어가 있어 화면 폭 묶음), 다시 분리 62pt였다. 스크린샷으로 확인했다.
    - iOS 18.5(iPhone 16): 전체 24개 중 20개 통과, 4개(iOS 26·27 전용) 건너뜀.
  - Gradle: 예제 Android `assembleDebug`와 Desktop `jar`가 통과했다.
  - 수동 확인: `run-sample.sh ios`로 iPhone 18 Pro(27.3)에 최신 예제를 띄웠다. iOS 27 미만과 다른 플랫폼에서는 이 버튼이 모양을 바꾸지 않는다.
- 2026-12-17 iPhone Duo(27.3)에서 검색 탭 연결·분리 버튼을 누르면 앱이 종료되는 문제를 고쳤다(architecture 6.10장 **강조 탭 변경**, 7장 2026-12-17). iOS 26 이상 검증은 27.x로만 했다.
  - 증상: 사용자 iPhone Duo 시뮬레이터의 크래시 보고서 2건(17:31, 17:48). `setProminentTabIdentifier:animated:` 안의 `-[_UILendableViewContainer lend]`가 "View has already been loaned out"을 던졌다.
  - 재현: 새 iPhone Duo(27.3) 시뮬레이터에서 XCUITest로 재현했다. 연결 뒤 분리에서 매번 종료됐고, 천천히 눌러도 같았다. iPhone 17·18 Pro(27.3)에서는 연타, 탭 바 최소화, 미니 플레이어 끔, 검색 탭 방문·입력·push, 가로 화면, push·pop 뒤 토글 모두 재현되지 않았다. iosTest 창에서는 Duo에서도 탭 바가 아래에 놓여 재현되지 않았다.
  - 원인 확인: 애니메이션 끄기, 바 버튼 제목 고정, 같은 탭 다시 설정(`setTabs`)은 효과가 없었다. 예제 화면을 순수 UIKit `UITabBarController`(Swift, 임시)로 바꿔도 같은 예외가 났다. 탭 바를 숨긴 채 바꾸면 나지 않았다.
  - 수정: `setProminentTabIfAvailable`이 보이는 탭 바를 잠깐 숨기고 애니메이션 없이 바꾼 뒤 다시 보인다.
  - 라이브러리 `iosSimulatorArm64Test` 184개: iOS 27.3(iPhone 17)과 18.5(iPhone 16)에서 모두 통과했다. `TabsLayoutTest`가 바꾼 뒤 탭 바가 다시 보이는지, `hidesTabBar` 화면에서는 숨긴 채 남는지 확인한다.
  - XCUITest: 새 `TabBarUITests.testRepeatedSearchTabTogglesKeepTheAppRunning`이 iPhone Duo(27.3)에서 통과했다(수정 전에는 같은 동작에서 종료). iPhone 17(27.3)에서 `TabBarUITests`, `NavigationUITests`, `SearchTabUITests` 16개 중 15개 통과, 1개(18.5 전용) 건너뜀. iOS 18.5(iPhone 16)에서 `TabBarUITests` 5개 중 1개 통과, 4개(iOS 26·27 전용) 건너뜀.
  - 확인하지 않은 것: iOS 26.x, iPad, Duo 안쪽 화면.
- 2026-12-17 push·pop 중 하단 탭 바를 순수 UIKit `hidesBottomBarWhenPushed`와 같은 모양으로 바꿨다(architecture 6.1장, 6.12장 **push와 pop**, 7장 2026-12-17). 미리보기용 `UITabBarController`(`TabBarPreview.kt`)를 지웠다. iOS 26 이상 검증은 27.x로만 했다.
  - 측정(순수 Swift 프로브 앱, `/tmp`의 임시 코드, 27.3과 18.5): push·pop마다 CADisplayLink로 탭 바와 액세서리의 presentation layer를 기록하고 영상을 녹화했다. 27.3은 탭 바가 제자리에서 페이드되고 액세서리가 전환을 따라 움직였다. 18.5는 탭 바가 나가는 화면과 함께 밀려 나갔다. alongside를 `viewWillAppear` 안에서 등록하면 27.3에서 순수 UIKit과 같았고, 다음 main queue 턴에 등록하면 끝에서 점프했다(18.5는 등록되지 않음). 손을 멈춘 느린 스와이프에서 탭 바 투명도와 액세서리가 손가락을 따라갔다. 취소 뒤 완료 콜백에서 animated로 숨기면 한 프레임 다 보였다가 내려갔고, 애니메이션 없이 숨기면 나지 않았다.
  - 라이브러리 `iosSimulatorArm64Test` 183개: iOS 27.3(임시 iPhone 17)과 18.5(iPhone 16)에서 모두 통과했다. `TabsLayoutTest.theTabBarAndTheAccessoryFollowThePushAndThePop`이 push와 pop 중 탭 바 상태, 전환용 탭 바 여부(18.5만), 안전 영역 유지, 액세서리의 화면상 위치(27.3: 시작값과 끝값 사이)를 확인한다. `viewWillAppear`의 동기 등록을 막으면 27.3에서 실패했다(액세서리 push 중 735pt, pop 중 798pt).
  - `jvmTest`, `testAndroidHostTest`, `jsTest`, `wasmJsTest`: 각 83개 통과. 예제 Android `assembleDebug`와 Desktop `jar`가 통과했다.
  - XCUITest 전체 25개
    - iOS 27.3(임시 iPhone 17): 24개 통과, 1개(18.5 전용) 건너뜀. 취소 처리를 고치기 전 전체 실행에서는 `ScrollUITests.testTabSwitchKeepsScroll`이 한 번 실패했고(Row 12 위치 857pt와 859.3pt), 단독으로 3번 다시 실행해 모두 통과했다. 탭 전환은 이번 변경과 관계없는 경로다.
    - iOS 18.5(iPhone 16): 20개 통과, 5개(iOS 26·27 전용) 건너뜀.
  - 녹화(임시 XCUITest, 손을 멈춘 느린 스와이프와 스크린샷, 영상 프레임 분석)
    - 27.3 Row 4: push에서 아이콘이 사라지고 glass가 페이드되며 액세서리가 내려갔다. 스와이프 중 액세서리가 손가락을 따라 올라왔다. 취소 직후 액세서리는 809pt에서 817pt로 내려갔다. 고치기 전에는 746pt까지 튀었다가 내려갔다.
    - 27.3 Row 5(`hidesBottomAccessory`): 취소한 뒤 액세서리가 아래로 돌아간 뒤 사라졌다. 고치기 전에는 FAB 위(약 750pt)로 올라가며 사라졌다.
    - 18.5 Row 4: push에서 탭 바가 Home과 함께 왼쪽으로 나가고, 뒤로 버튼 pop에서 Home과 함께 들어왔다.
  - 이번 변경 전부터 있는 문제: 스와이프를 취소한 뒤 다시 스와이프로 Home에 돌아가면 Home의 큰 제목이 접혀 있다. `dev`(34cafe3)와 이번 변경 전 커밋(2bb0231)의 예제도 같았다(27.3). 고치지 않았다.
  - 수동 확인: `run-sample.sh ios`로 iPhone 18 Pro(27.3)에 최신 예제를 띄웠다.
  - 확인하지 않은 것: iOS 26.x, iPad(상단 탭 바 경로는 바꾸지 않음), 가로 화면의 push·pop, 18.5의 스와이프 취소 녹화.
- 2026-12-18 채팅처럼 화면 아래에 입력창을 둔 화면의 키보드 연동을 고쳤다(architecture 2장 `:example:shared`, 6.5장 **소프트웨어 키보드**, 7장 2026-12-18). 예제 Settings에 채팅 화면(`Chat.kt`, 탭 바와 미니 플레이어 숨김)을 추가했다. iOS 26 이상 검증은 27.x로만 했다.
  - 측정(XCUITest 녹화 영상, 프레임마다 입력창 위치 추적, 27.3): 고치기 전에는 키보드가 약 330ms 동안 올라오는 사이 입력창이 첫 프레임에 294pt를 한 번에 올라갔다. 내릴 때는 120ms 멈춰 있다가 한 번에 내려왔다. 고친 뒤에는 올릴 때 키보드 곡선을 따라가고(시작에서 1~2프레임 앞섬), 내릴 때는 약 65ms 늦게 출발한 뒤 따라간다.
  - 입력창에 포커스가 갈 때 내비게이션 바 위치가 그대로였다(62pt). Compose Multiplatform의 포커스 이동과 라이브러리 여백이 겹치지 않는다.
  - 고치기 전부터 있던 문제: 뒤집힌 목록(`reverseLayout = true`)에서 키보드를 내리면 목록이 약 294pt 밀려 최신 메시지가 화면 밖으로 나갔다. 변경을 stash한 예제에서도 같았다. UIKit이 `contentInset` setter 안에서 오프셋을 줄이는데, 라이브러리가 그 변화를 이전 최대 오프셋 기준으로 Compose에 옮겼다. `ScrollProxy.setBottomContentInset`이 바닥까지 거리를 유지하게 고쳤다.
  - 라이브러리 `iosSimulatorArm64Test` 186개: iOS 27.3(임시 iPhone 17)과 18.5(iPhone 16)에서 모두 통과했다. 새 `ScrollProxyTest` 2개가 뒤집힌 목록의 최신 항목 유지와 끝까지 스크롤한 일반 목록을 확인한다. 뒤집힌 목록 테스트는 이전 inset 처리로 되돌리면 실패했다.
  - `jvmTest`, `testAndroidHostTest`, `jsTest`, `wasmJsTest`: 각 83개 통과. 예제 Android `assembleDebug`와 Desktop `jar`가 통과했다.
  - `run.sh`에 `AutomaticMinimizationEnabled` 끄기를 다시 넣었다. 3f8f5b4에서 빠졌는데, 없으면 `typeText` 뒤 소프트웨어 키보드가 최소화돼 `ChatUITests`의 보내기 탭이 키보드 return 키에 눌렸다.
  - XCUITest `ChatUITests` 3개: iOS 27.3(임시 iPhone 17)과 18.5(iPhone 16)에서 통과했다. 27.3에서 입력창 보내기 버튼은 포커스 전 y 780–828, 포커스 뒤 486–534였고 XCUITest 키보드 영역은 590에서 시작했다(추천 단어 줄 44pt). 키보드를 내리면 보내기 버튼이 780으로, 최신 메시지가 726으로 돌아왔다. 18.5에서 키보드 영역까지 거리는 57pt였다.
  - XCUITest 전체 29개
    - iOS 27.3(임시 iPhone 17): 25개 통과, 1개(18.5 전용) 건너뜀, 3개 실패. `NavigationUITests`의 `testDetailToolbarFollowsTheScreenAndHidesOnPop`과 `testTheHomeBarButtonTurnsTheMiniPlayerOffAndOn`은 Home 탭 폭이 화면의 30%보다 넓기를 기대하는데 100.67pt였다. 29cec1d(#14)에서 MY 탭이 생겨 탭이 셋이 되면서 미니 플레이어가 있어도 없어도 폭이 같아졌다. 이번 변경과 관계없고, 테스트는 고치지 않았다. `ScrollUITests.testTabSwitchKeepsScroll`은 Row 12 위치가 857.7pt와 859.3pt로 2026-12-17 기록과 같은 값으로 실패했다. 키보드가 없을 때 바뀐 계산은 이전과 같은 값을 낸다.
    - iOS 18.5(iPhone 16): 24개 통과, 5개(iOS 26·27 전용) 건너뜀. 실패한 27.3의 두 폭 검사는 iOS 26 이상에서만 실행된다.
  - 수동 확인: `run-sample.sh ios`로 iPhone 18 Pro(27.3, UI 테스트와 다른 시뮬레이터)에 최신 예제를 띄웠다.
  - 확인하지 않은 것: iPad, iOS 26.x, 가로 화면의 채팅 화면, 목록을 끌어내려 키보드를 닫는 동작(제공하지 않음), Android·Desktop·Web의 채팅 화면 실행.
- 2026-12-18 화면 아래 입력창을 UIKit 바 `NativeBottomBar`로 바꿨다(architecture 6.5장 **화면 아래 입력창**, 7장 2026-12-18). 바로 위 기록의 Compose 콘텐츠 입력창을 대체한다. 바 배경은 iOS 26 이상에서 Liquid Glass, 18.x에서 시스템 바 재질이다. iOS 26 이상 검증은 27.x로만 했다.
  - 측정(XCUITest 녹화 영상, 프레임마다 보내기 버튼과 키보드 윗변 추적, 27.3): 올릴 때 바가 처음에 최대 20pt 앞섰다가 약 150ms 안에 맞춰졌다. 탭해서 내릴 때는 바로 출발하고 가장 빠른 구간에서 최대 30pt 뒤졌다. 끌어내리는 동안은 1프레임 안쪽 차이로 따라갔다. 이전 방식의 내릴 때 65ms 지연은 없어졌다.
  - 고친 문제
    - 바의 호스트를 `frameLayoutGuide`로 고정했을 때 키보드를 올리면 바가 늦었고, 끌어내려 닫은 뒤 294pt 튀었다가 내려왔다. Compose 뷰와 같은 frame으로 고정해 고쳤다(`ScrollProxy.pinnedOverlay`).
    - 키보드를 내린 뒤 바가 34pt 낮게 섰다. 스크롤 뷰 안 하위 뷰의 안전 영역이 0이라 생긴 문제로, 하단 여백을 화면이 직접 넘기게 고쳤다.
    - XCUITest가 키보드 위로 올라간 보내기 버튼을 이전 자리(y 774)에서 찾아 누르지 못했다. 바가 움직이면 semantics를 바꿔 접근성 좌표를 갱신하게 고쳤다.
    - 18.5 라이브러리 테스트(`StackCoordinatorTest`)에서 화면 뷰가 로드되기 전에 키보드 따르기가 바뀌어, 계층이 다른 뷰 사이의 제약을 켜다 `NSGenericException`으로 종료됐다. 설치 뒤에 적용하게 고치고 `BottomBarTest`에 회귀 테스트를 추가했다.
  - 라이브러리 `iosSimulatorArm64Test` 188개: iOS 27.3(임시 iPhone 17)과 18.5(iPhone 16)에서 모두 통과했다. 당시 `BottomBarTest` 2개가 바 위치와 콘텐츠 여백, 선언 위치 값 전달과 별도 포커스, 뷰 로드 전 키보드 따르기를 확인한다.
  - `jvmTest`, `testAndroidHostTest`, `jsBrowserTest`, `wasmJsBrowserTest`: 각 83개 통과. 예제 Android `assembleDebug`와 Desktop `jar`가 통과했다.
  - 예제 바이너리(`NaviteExample.debug.dylib`)의 `nm -u`에 `UIGlassEffect`, `UITabAccessory`가 없다.
  - XCUITest 전체 31개
    - iOS 27.3(임시 iPhone 17): 실행 중 시뮬레이터가 지워져 24개째(`testTabSwitchKeepsScroll`)에서 멈췄다. 남은 7개는 새 임시 iPhone 17(27.3)에서 이어 실행했다. 합쳐서 28개 통과, 1개(18.5 전용) 건너뜀, 2개 실패. 실패한 둘은 바로 위 기록과 같은 Home 탭 폭 검사(MY 탭 추가 뒤 100.67pt)다. `ChatUITests` 5개가 모두 통과했다.
    - iOS 18.5(iPhone 16): 26개 통과, 5개(iOS 26·27 전용) 건너뜀.
  - 화면 확인(테스트 스크린샷): 27.3에서는 키보드 위에 유리 캡슐 바, 18.5에서는 시스템 바 재질의 옅은 캡슐 바가 보였다.
  - 수동 확인: `run-sample.sh ios`로 iPhone 18 Pro(27.3, UI 테스트와 다른 시뮬레이터)에 최신 예제를 띄웠다.
  - 확인하지 않은 것: VoiceOver, iPad, iOS 26.x, 가로 화면, 시트 안 화면, 실제 기기, 바가 커질 때 한 프레임 잘림, 키보드를 띄운 채 push·pop, Android·Desktop·Web의 채팅 화면 실행.
  - 이어서 바 모서리 반지름(`NativeBottomBar(cornerRadius)`)을 추가했다. 예제는 한 줄 높이의 절반(28dp, 캡슐), 보내기 버튼은 기본 캡슐이다. 예제 입력 줄의 위아래 여백을 없애고 보내기 버튼을 44dp로 키워, 한 줄일 때 버튼 둘레 여백을 6dp로 맞췄다(이전에는 오른쪽 6, 아래 10, 위 14dp). 바 높이는 56pt가 됐다(27.3 스크린샷).
    - `BottomBarTest`에 반지름 테스트를 추가했다(선언값, 높이 절반 제한, 기본값). 라이브러리 `iosSimulatorArm64Test` 189개가 18.5(iPhone 16)에서 모두 통과했고, `BottomBarTest` 3개가 27.3(iPhone 18 Pro)에서 통과했다.
    - XCUITest `ChatUITests` 5개가 27.3(임시 iPhone 17)과 18.5(iPhone 16)에서 통과했다. 스크린샷에서 27.3의 유리와 18.5의 블러 모두 16pt 모서리로 그려졌다.
    - 예제 Android `assembleDebug`, Desktop `jar`가 통과했다. `run-sample.sh ios`로 iPhone 18 Pro(27.3)에 다시 띄웠다.
- 2026-12-18 탭 사이드바(`NativeTabs(sidebar)`)와 접힌 곳 정보(`currentNativeFold`, `currentNativeOcclusions`)를 추가했다(architecture 6.4장, 6.13장, 7장 2026-12-18). 예제 MY 탭 첫 화면(`Profile.kt`)에 사이드바 설정과 접힌 곳 데모를 넣고, 예제는 `Preferred`로 시작한다. iOS 26 이상 검증은 27.x로만 했다.
  - `jvmTest`, `testAndroidHostTest`, `jsBrowserTest`, `wasmJsBrowserTest`: 각 91개 통과(새 `NativeFoldTest` 7개, `NativeNavigationScopeTest.sidebarReachesTheScope` 포함). 예제 Android `assembleDebug`와 Desktop `jar`가 통과했다.
  - 라이브러리 `iosSimulatorArm64Test` 201개: iOS 27.3(임시 iPhone 17)과 18.5(iPhone 16)에서 모두 통과했다. 새 `TabsLayoutTest.sidebarFollowsTheDeclaration`, `ReservedRegionsTest`를 포함한다. 두 테스트는 임시 iPhone Duo(27.3)에서도 통과했다.
  - 예제 바이너리(`NaviteExample.debug.dylib`)의 `nm -u`에 `UIViewReservedRegion`, `UIHinge`, `UITabAccessory`, `UIGlassEffect` 기호가 없다.
  - XCUITest 전체 36개
    - iOS 27.3(임시 iPhone 17): 30개 통과, 4개(다른 기기·18.5 전용) 건너뜀, 2개 실패. 실패한 둘은 이전 기록과 같은 Home 탭 폭 검사(100.67pt)다.
    - iOS 18.5(임시 iPhone 16): 28개 통과, 8개(iOS 26·27·기기 전용) 건너뜀. 앱이 실행되고 MY 화면에 "접힌 곳 정보 없음"이 보였다.
    - `SidebarFoldUITests`: iPhone Duo(27.3, 임시)에서 `testFoldingTheInnerDisplay`, iPad Pro 11(M5, 27.3, 임시)에서 `testOnIPadTheTabsMoveToASidebarInLandscape`가 통과했다. 위치 값과 스크린샷은 architecture 6.13장에 적었다.
  - iPad 첫 실행에서 탭마다 "App animations complete notification not received"로 60초씩 기다렸다. 같은 구간에 `kAXErrorServerNotFound`가 찍혔고, 다시 실행하자 탭이 약 2초로 돌아왔다. probe가 원인인지 보려고 임시 로그로 세었더니 가로 iPad 30초 동안 probe 레이아웃은 6번이었다. 가로 iPad의 앱 CPU는 사이드바가 있든 없든 약 1%였다.
  - 임시 테스트로 iPhone 17 Pro Max(27.3) 가로를 확인했다. `Preferred`는 사이드바를, `Adaptable`은 하단 탭 바를 보였다. 테스트 파일에는 남기지 않았다.
  - 2026-12-19 임시 테스트로 일반 iPhone 가로를 확인했다(임시 시뮬레이터, 27.3, 테스트 파일에는 남기지 않음).
    - iPhone Air(912×420pt): `Preferred`는 사이드바(항목 폭 180pt)를, `Adaptable`과 `None`은 하단 탭 바를 보였다. 세로로 돌리면 `Preferred`도 탭 바였다.
    - iPhone 17(874×402pt): `Preferred`도 하단 탭 바였다. 가로 MY 화면에서 설정 칩이 화면 밖이라 `None`·`Adaptable`은 누르지 못했다. 둘은 `Preferred`보다 사이드바를 덜 쓰는 값이라 측정하지 않았다.
  - 수동 확인: `run-sample.sh ios`로 iPhone 18 Pro(27.3, UI 테스트와 다른 시뮬레이터)에 최신 예제를 띄웠다.
  - 확인하지 않은 것: 실제 기기, iOS 26.x, Stage Manager 창 크기 변화, 시트 안 화면의 접힌 곳, VoiceOver로 사이드바 사용, Android·Desktop·Web 예제 실행.
- 2026-12-19 탭과 상관없는 앱 사이드바(`NativeStack`/`NativeTabs`의 `sidebar: NativeSidebar?`)를 추가하고, 탭 사이드바 인자를 `tabSidebar`로 바꿨다(architecture 6.14장, 7장 2026-12-19). 예제 MY 화면에 앱 사이드바 켜기와 보기·숨기기 버튼, 바 버튼(`sidebar.left`)을 넣었다. 다른 플랫폼 예제는 `ModalNavigationDrawer`로 그린다. iOS 26 이상 검증은 27.x로만 했다.
  - 고친 문제: iOS 26 이상에서 split의 오른쪽 열이 사이드바 밑까지 이어져, 탭 바와 미니 플레이어가 사이드바에 가렸다. iPhone Air 가로에서는 하단 탭 바와 미니 플레이어 제목이, iPad 가로에서는 미니 플레이어 왼쪽이 사이드바 밑에 깔렸다. 프로브에서 오른쪽 열은 x=0부터 화면 폭 전체였고, 사이드바 폭(140pt)은 왼쪽 안전 영역 여백으로만 빠졌다. 계층을 사이드바 옆에만 두게 고쳤다. 고친 뒤 위치는 다음과 같다.
    - iPhone Air 가로: 사이드바 항목 끝 308pt, Home 탭 430pt, 미니 플레이어 제목 442pt
    - iPad 가로: Home 탭 624pt, 미니 플레이어 제목 356pt
    - iPad 세로: Home 탭 436pt
  - `jvmTest`, `testAndroidHostTest`, `jsBrowserTest`, `wasmJsBrowserTest`: 각 95개 통과(`NativeSidebarStateTest` 3개, `NativeNavigationScopeTest.sidebarReachesTheScope` 추가). 예제 Android `assembleDebug`와 Desktop `jar`가 통과했다.
  - 라이브러리 `iosSimulatorArm64Test` 211개: iOS 27.3(임시 iPhone 17)과 18.5(임시 iPhone 16)에서 모두 통과했다. `SidebarTest` 6개가 포함된다. 고치기 전 코드에서는 `theTabsStayBesideTheSidebar`의 위치 값이 맞지 않는다(프로브: 탭 x=0, 폭 402).
    - 18.5 첫 실행에서는 `aRegularRootShowsTheSidebarBesideTheHierarchy`가 실패했다. 18.5는 오른쪽 열을 내비게이션 컨트롤러로 감싸지 않는다(왼쪽 열만 감쌈). 단정을 "감싼 컨트롤러가 없거나 바가 숨겨짐"으로 고쳤다.
  - 예제 바이너리(`NaviteExample.debug.dylib`)의 `nm -u`에 iOS 18.2 이후에 나온 UIKit 클래스 기호가 없다. `UISplitViewController`는 iOS 14 클래스다.
  - XCUITest `SidebarFoldUITests` 6개: 임시 iPhone 17, iPhone Air, iPad Pro 11(M5)(모두 27.3)에서 기기에 맞는 테스트가 모두 통과했다. iPad 탭 사이드바 테스트는 한 번 381초 걸렸다(위 기록의 "App animations complete notification not received" 대기와 같은 현상). 처음 넣은 위치 검사는 iPad 상단 탭 바 버튼을 `app.tabBars`에서 찾지 못해 실패했고, `app.buttons`로 찾게 고쳤다.
  - XCUITest 전체 39개
    - iOS 27.3(임시 iPhone 17): 30개 통과, 5개(다른 기기·18.5 전용) 건너뜀, 4개 실패.
      - 2개는 이전 기록과 같은 Home 탭 폭 검사(100.67pt)다.
      - `ScrollUITests.testTabSwitchKeepsScroll`은 2026-12-17 기록과 같은 857.7pt와 859.3pt로 실패했다.
      - `ChatUITests.testSendingAMessageShowsItAboveTheComposer`는 `typeText` 뒤 소프트웨어 키보드가 내려가 키보드 요소를 찾지 못했다.
      - 마지막 두 테스트는 같은 시뮬레이터에서 다시 실행하자 통과했다.
    - iOS 18.5(임시 iPhone 16): 30개 통과, 9개(iPad·폴더블·iOS 26 이상 전용) 건너뜀. 앱 사이드바 iPhone 테스트 2개가 18.5에서도 통과했다.
  - 화면 확인(테스트 스크린샷)
    - iPhone 17: 손잡이가 있는 중간 높이 시트에 보관함 목록이 보였다.
    - iPhone Air 가로와 iPad 가로: 왼쪽 열에 사이드바와 UIKit 숨기기 버튼이 보였다. 오른쪽에는 앱의 사이드바 버튼, 탭 바, 미니 플레이어가 사이드바 옆에 온전히 보였다.
    - iPad: 큰 제목이 오른쪽 열 왼쪽에 놓였다. 고치기 전에는 안전 영역 때문에 가운데쯤에 있었다.
  - 수동 확인: `run-sample.sh ios`로 iPhone 18 Pro(27.3, UI 테스트와 다른 시뮬레이터)에 최신 예제를 띄웠다.
  - 확인하지 않은 것: 실제 기기, iOS 26.x, 사이드바를 보이고 숨기는 애니메이션 도중의 탭 바 위치, RTL, iPad Stage Manager·Slide Over 창 크기 변화, 시트로 연 사이드바 위의 다른 모달, VoiceOver, Android·Desktop·Web 예제의 서랍 실행.
- 2026-12-20 (커밋 a8996f3, 같은 날 아래 기록에서 뺐다) 좁은 창(일반 iPhone, 넓은 iPhone 세로, iPad Slide Over)의 앱 사이드바를 시트에서 라이브러리가 UIKit 뷰로 만든 서랍으로 바꿨다(architecture 6.14장, 7장 2026-12-20). 사이드바가 앞쪽 가장자리에서 들어오고 내비게이션 전체가 밀리며 어두워진다. `NativeSidebarState.showsAsSheet`를 `showsAsDrawer`로 바꿨다(배포 전 API). 예제 MY 화면의 상태 문구는 "서랍"과 "옆 열"이다. iOS 26 이상 검증은 27.x로만 했다.
  - 고친 문제
    - 처음에는 모델 레이어의 `sublayerTransform`으로 밀었다. 18.5에서 연 사이드바 항목의 접근성 위치가 닫힌 위치(x=-309)에 남아 XCUITest가 누르지 못했다. 프레젠테이션 레이어에서만 움직이게 바꿨다(architecture 6.14장의 서랍 실험).
    - 컨테이너(서랍, split)를 화면에 먼저 붙이고 계층을 나중에 옮기게 바꿨을 때, iPad에서 앱 사이드바를 켜면 Settings 탭이 빈 화면으로 남았다(`testOnIPadTheAppSidebarSitsBesideTheTabs` 실패). 계층을 먼저 옮기는 순서로 되돌렸다.
    - 사이드바 선언을 없애면 계층이 서랍과 함께 떨어져 루트가 비었다(`SidebarTest.removingTheSidebarTakesTheHierarchyOutOfTheDrawer` 실패). 서랍의 `content`(Kotlin에서 만든 `UIViewController`)와 UIKit이 돌려준 `parentViewController`를 `===`로 비교하면 같은 객체여도 false였다. `==`(`isEqual:`)로 바꿨다.
    - 스프링이 끝날 때 위치가 329.9pt로 330pt에 조금 못 미쳤다. 스프링 길이를 0.6초에서 자르고(남은 거리 1pt 미만) 테스트는 0.5pt 차이를 허용한다.
  - `jvmTest`, `testAndroidHostTest`, `jsBrowserTest`, `wasmJsBrowserTest`: 각 95개 통과. 예제 Android `assembleDebug`와 Desktop `jar`가 통과했다.
  - 라이브러리 `iosSimulatorArm64Test` 214개(`--rerun`): iOS 27.3(임시 iPhone 17)과 18.5(임시 iPhone 16)에서 모두 통과했다. `SidebarTest` 9개가 포함된다. 안전 영역 테스트는 계층을 `transform`으로 옮기도록 바꾸면 실패한다(왼쪽 여백 62pt → 0).
  - 예제 바이너리(`NaviteExample.debug.dylib`)의 `nm -u`에 iOS 18.2 이후에 나온 UIKit·QuartzCore 클래스 기호가 없다. 서랍이 쓰는 `CASpringAnimation`, `UIScreenEdgePanGestureRecognizer`, `UIPanGestureRecognizer`, `UITapGestureRecognizer`는 iOS 18.2 이전 클래스다.
  - XCUITest 전체 39개
    - iOS 27.3(임시 iPhone 17): 31개 통과, 5개(다른 기기·18.5 전용) 건너뜀, 3개 실패.
      - 2개는 이전 기록과 같은 Home 탭 폭 검사(100.67pt)다.
      - `ChatUITests.testSendingAMessageShowsItAboveTheComposer`는 보낸 메시지 'hello'를 찾지 못했다. 같은 시뮬레이터에서 단독으로 다시 실행하자 통과했다.
    - iOS 18.5(임시 iPhone 16): 30개 통과, 9개(iPad·폴더블·iOS 26 이상 전용) 건너뜀.
    - 위 두 수정 전의 18.5 실행에서 서랍 테스트가 한 번 실패했다. push한 화면에서 가장자리 스와이프 뒤에 Detail 3가 남았고 서랍도 열리지 않았다. 수정 뒤 18.5 단독 실행, 18.5 전체 실행, 27.3 iPhone 17과 iPhone Air 실행에서는 통과했다. 원인은 확인하지 못했다.
  - XCUITest `SidebarFoldUITests`
    - 임시 iPhone Air(27.3): iPhone 테스트 3개 통과(회전 테스트 151초).
    - 임시 iPad Pro 11(M5)(27.3): iPad 테스트 2개 통과. 앱 사이드바 테스트가 1443초 걸렸다. "App animations complete notification not received" 대기가 23번 있었다(위 기록과 같은 현상). 같은 테스트가 앞선 실행에서는 65초였다.
  - XCUITest가 읽은 위치
    - iPhone 17 세로(402pt): 사이드바 제목 x=28, 어두운 영역 x=330부터 72pt.
    - iPhone 17 가로(874pt): 사이드바 제목 x=90(가로 안전 영역 여백 안), 어두운 영역 x=360부터 514pt.
    - iPhone 16 세로(393pt, 18.5): 어두운 영역 x=321부터 72pt.
  - 화면 확인(테스트 스크린샷): 18.5 iPhone 16에서 왼쪽에 사이드바가, 오른쪽에 밀리고 어두워진 내비게이션 바, 큰 제목, 탭 바가 보였다. 27.3 iPhone 17 가로에서는 서랍이 열려도 화면의 가로 여백이 그대로였다.
  - 수동 확인: `run-sample.sh ios`로 iPhone 18 Pro(27.3, UI 테스트와 다른 시뮬레이터)에 최신 예제를 띄웠다.
  - 확인하지 않은 것: 실제 기기, iOS 26.x, VoiceOver로 서랍 열고 닫기, RTL, iPad Slide Over의 서랍, 서랍이 열린 동안 띄우는 모달, 키보드가 떠 있을 때 서랍 열기, Android·Desktop·Web 예제의 서랍 실행.
- 2026-12-20 좁은 창의 앱 사이드바(서랍)를 뺐다(architecture 6.14장, 7장 2026-12-20). 사용자가 서랍은 시스템 구성 요소가 아니고 iPhone에서 시스템이 쓰지 않는 사이드바는 하지 말자고 했다. 좁은 창(가로 크기 등급 compact)에서는 split을 떼고 계층을 루트에 두며, `NativeSidebarState.isAvailable`(false)로 알린다. `showsAsDrawer`는 `isAvailable`로 바꿨다(배포 전 API). `SidebarDrawer.kt`를 지웠다. 예제 MY 화면은 좁은 화면에서 사이드바 버튼을 빼고 "사이드바: 좁은 화면이라 없음"을 보인다. 커밋 a8996f3 위의 작업 트리 변경이다.
  - `jvmTest`, `testAndroidHostTest`, `jsBrowserTest`, `wasmJsBrowserTest`: 각 96개 통과(`NativeSidebarStateTest`에 좁은 창 테스트 1개 추가). 예제 Android `assembleDebug`와 Desktop `jar`가 통과했다.
  - 라이브러리 `iosSimulatorArm64Test` 212개(`--rerun`): iOS 27.3(임시 iPhone 17)과 18.5(임시 iPhone 16)에서 모두 통과했다. `SidebarTest`는 서랍 테스트 4개를 빼고 compact 테스트 1개를 더해 6개다.
  - 예제 바이너리(`NaviteExample.debug.dylib`)의 `nm -u`: UIKit·QuartzCore 클래스 기호가 77개에서 74개로 줄었다(`CABasicAnimation`, `CASpringAnimation`, `UITapGestureRecognizer`가 빠짐). iOS 18.2 이후에 나온 클래스는 없다.
  - XCUITest 전체 39개, iOS 27.3(임시 iPhone 17): 31개 통과, 5개(다른 기기·18.5 전용) 건너뜀, 3개 실패.
    - 2개는 이전 기록과 같은 Home 탭 폭 검사(100.67pt)다.
    - `SidebarFoldUITests.testRotatingAnIPhoneShowsTheAppSidebarOnlyWhereItFits`는 테스트 코드 문제였다. 사이드바가 없을 때 로그에서 없는 요소의 위치를 읽다가 멈췄다. 있는지 확인하고 읽게 고친 뒤 통과했다.
  - XCUITest 전체 39개, iOS 18.5(임시 iPhone 16): 끝까지 돌리지 못했다. 기기 부하(load average 최대 922, 다른 가상 머신과 시스템 프로세스)로 테스트 하나가 최대 1509초 걸렸고, 2시간 실행 한도에서 멈췄다. 멈추기 전에 끝난 12개 중 10개가 통과하고 1개(iPad 전용)는 건너뛰었다. `ChatUITests.testTheComposerRidesOnTheKeyboard`는 XCUITest가 스크린샷을 받다 시간 초과로 실패했고, 단독으로 다시 실행하자 통과했다.
  - XCUITest `SidebarFoldUITests`(테스트 코드 수정 후)
    - 임시 iPhone 17(27.3), iPhone 16(18.5), iPhone Air(27.3): iPhone 테스트 3개가 모두 통과했다.
    - iPhone Air 가로(912pt): 사이드바 제목 x=96, 사이드바 항목 끝 308pt, Home 탭 430pt, 미니 플레이어 제목 442pt. 앱 버튼으로 숨기고 세로를 거쳐 가로로 돌아와도 숨김이 유지됐다(Home 탭 140pt).
    - 임시 iPad Pro 11(M5)(27.3): iPad 테스트 2개(탭 사이드바, 앱 사이드바 옆 열)가 통과했다(79초, 74초). 앱 사이드바를 켜도 Settings 탭이 비지 않았다. 가로 Home 탭 624pt, 세로 436pt, 미니 플레이어 제목 356pt로 2026-12-19 기록과 같다.
  - 이어서 예제 MY 화면이 좁은 창에서 같은 보관함 목록을 내비게이션 바 메뉴(`NativeBarButton(menu)`, iOS `UIMenu`)로 고르게 했고, README에 좁은 창에서 사이드바 내용을 옮기는 안내를 더했다. `SidebarFoldUITests`에 메뉴로 보관함을 고르는 단계와, 옆 열이 있으면 메뉴 버튼이 없는지 확인하는 단계를 더했다.
    - 임시 iPhone 17(27.3), iPhone 16(18.5), iPhone Air(27.3): iPhone 테스트 3개가 모두 통과했다. 임시 iPad Pro 11(M5)(27.3): iPad 테스트 2개가 통과했다.
    - 스크린샷(iPhone 17): 메뉴가 왼쪽 위 버튼에서 펼쳐지고, 고른 항목("모든 항목")에 체크 표시가 있었다. 고른 뒤 "보관함: 즐겨찾기"로 바뀌었다.
    - 예제 Android `assembleDebug`와 Desktop `jar`가 통과했다. 라이브러리 코드는 바뀌지 않아 라이브러리 테스트는 다시 돌리지 않았다.
  - 확인하지 않은 것: 실제 기기, iOS 26.x, iOS 18.5 XCUITest 전체 실행(위 부하), iPad Slide Over와 Stage Manager의 좁은 창, VoiceOver, Android·Desktop·Web 예제 실행.
- 2026-12-29 강조 탭을 탭 바 앞쪽에 두는 `NativeTabs(prominentTabPlacement)`를 추가했다(architecture 6.10장 **강조 탭 왼쪽 배치**, 7장 2026-12-29).
  - `jvmTest`, `testAndroidHostTest`, `jsTest`, `wasmJsTest`: 각 96개 통과. 예제 Android `assembleDebug`와 Desktop `jar`가 통과했다.
  - 라이브러리 `iosSimulatorArm64Test` 217개(`--rerun`): iPhone 18 Pro(27.3), 임시 iPhone 17(26.5), iPhone 16(18.5)에서 모두 통과했다.
  - XCUITest(27.3 iPhone 18 Pro): `NavigationUITests`, `TabBarUITests`, `SidebarFoldUITests`에서 실행 대상 20개가 모두 통과했다. `testTheProminentTabMovesToTheLeadingEnd`는 켜고 끄기 반복, 선택 유지, 탭 이동, 액세서리 유무별 스크롤, 탭 바를 숨긴 화면 왕복, 사이드바 설정 시 무시를 확인한다.
  - XCUITest(27.3 iPhone Duo): `testAVerticalTabBarKeepsTheProminentTabLast`와 `testFoldingTheInnerDisplay`가 통과했다. 뒤쪽 테스트는 작업 중 한 번 실패했다(안쪽 화면에서 사이드바가 보이지 않음). 이후 2번 실행에서는 재현되지 않았고 원인은 모른다.
  - 이 변경 전 코드(`git archive HEAD`)에서도 같은 단계에서 실패한 것
    - 26.5 `testOnAScreenThatHidesTheTabBarTheAccessoryStaysBelowTheFloatingButton`: 탭 바를 숨긴 화면에서 FAB(아래 끝 789pt)가 액세서리(위 끝 735pt)와 겹친다.
    - Duo의 `TabBarUITests` 3개(탭 바 숨김, 최소화, 커버). 펼친 상태로 실행됐고, 테스트가 가로 탭 바를 전제로 한다.
  - 확인하지 않은 것: 실제 기기, RTL, VoiceOver의 탭 순서, iPad에서 `Leading`(iPhone에서만 켜지는 조건), Android·Desktop·Web 예제 실행.
- 위의 과거 기능 데모 테스트는 `-freshStart`로 시작했다. 현재 최소 예제는 새 프로세스에서 Home으로 시작한다.
- 2026-12-29 강조 탭을 앞쪽에 둘 때도 액세서리와 함께 탭 바가 줄어들게 했다(architecture 6.10장). 위 기록의 "액세서리가 있으면 줄지 않음"을 대체한다.
  - `jvmTest`, `testAndroidHostTest`, `macosArm64Test`, `jsTest`, `wasmJsTest` 각 96개, `iosSimulatorArm64Test` 218개(27.3, 26.5, 18.5)가 통과했다.
  - `TabBarUITests`(27.3 iPhone 18 Pro)의 실행 대상 5개가 통과했다. 줄어든 상태에서 액세서리는 두 원형 버튼 사이(x 90pt, 폭 222pt)에 놓이고, 누를 수 있고, 위로 스크롤하면 다시 펼쳐진다.
  - `OnScrollUp`을 추가했다. 역방향 목록이 있는 앱 화면에서 위로 끌면 줄고, 튕겨서 맨 아래에 닿으면 펼쳐지는 것을 XCUITest로 확인했다(27.3). 예제에는 이 값을 쓰는 화면이 없다.
  - `OnScrollUp`에서 맨 위에서 당길 때의 전환을 막았다(architecture 6.12장). 러버밴딩은 UIKit 그대로다. 같은 앱 화면에서 맨 위를 되튀는 중에 2~6번 연속으로 당기고 한 번의 드래그로 위아래로 흔들어도, 녹화(초당 20장)에서 줄어든 상태가 한 번도 바뀌지 않았다. 맨 아래로 돌아오면 펼쳐졌다(27.3, 60Hz 합성 터치). `press(thenDragTo:)`만으로는 이 전환이 재현되지 않는다. `iosSimulatorArm64Test` 219개가 27.3, 26.5, 18.5에서 통과했다.
  - 확인하지 않은 것: 실제 기기, RTL, VoiceOver.

## 8. 작업 흐름과 검증

### 작업 순서

1. 기존 Navigation 3 구조와 플랫폼별 진입점을 분석한다.
2. SwiftUI와 UIKit 방식 중 하나를 정하고 이유를 7장에 기록한다. → 완료: UIKit(6.1장, 7장)
3. 변경할 파일과 구현 구조를 정리한다.
4. Android 동작을 유지하면서 iOS 네이티브 내비게이션을 구현한다.
5. 화면 이동, 뒤로가기, 탭 전환, 딥링크, 상태 복원을 검증한다.
6. 가능한 빌드와 테스트를 실행하고 남은 제약을 보고한다.

### 검증 체크리스트

iOS 26 이상 시뮬레이터와 iOS 18.x(18.2 이상) 시뮬레이터에서 각각 확인한다. 두 환경 모두 네이티브 컨트롤러로 동작해야 한다.

결과는 2026-11-13 iOS 27.2와 iOS 18.5 시뮬레이터에서 XCUITest(실제 터치)로 확인한 것이다. 확인 방법은 앱 로그의 Kotlin 백스택과 네이티브 스택, 그리고 스크린샷이다.

- 2026-12-29 역방향 목록의 높이를 다시 계산할 때 관성이 멈추던 문제를 고쳤다(`ScrollProxy.setNativeOffset`의 `keepsDeceleration`). 역방향 목록이 있는 앱 화면에서 튕기기를 프레임마다 기록해, 높이가 바뀌는 지점을 지나도 관성이 이어지는 것을 확인했다(27.3).
- 2026-12-30 탭 바 실험 화면(`TabBarPlaygroundRoute`)을 추가하고, `OnScrollUp`에서 `OnScrollDown`으로 바꾼 직후 첫 스크롤에 탭 바가 줄지 않던 문제를 고쳤다(architecture 6.12장).
  - `jvmTest` 96개, `iosSimulatorArm64Test` 219개가 통과했다. `TabBarUITests`와 `ChatUITests`는 27.3 iPhone 18 Pro와 18.5 iPhone 16에서 실행 대상이 모두 통과했다. `testThePlaygroundMinimizesTheTabBarInBothListDirections`는 수정 전 라이브러리에서 실패했다.
  - 확인하지 않은 것: 실제 기기, iPhone Duo, iPad.
- 2026-12-30 Inline 액세서리를 확장할 때 역방향 목록이 첫 프레임에 56pt 튀던 문제를 고쳤다(architecture 6.12장 **높이**). 27.3 Release 빌드 녹화에서 목록의 한 프레임 최대 이동이 56pt에서 23pt로 줄었다(전체 168pt).
- 2026-12-30 탭 바 액세서리의 높이(`bottomAccessoryHeight`)를 추가했다(architecture 6.12장 **높이**).
  - `jvmTest`·`testAndroidHostTest` 각 96개, `iosSimulatorArm64Test` 27.3과 18.5 각 229개 통과. 27.3 `AccessoryUITests`·`ChatUITests`·`TabBarUITests`·`NavigationUITests`·`ScrollUITests`, 18.5 `AccessoryUITests`·`TabBarUITests`·`ChatUITests` 통과.
  - 확인하지 않은 것: 실제 기기, iPad, iPhone Duo, RTL, VoiceOver, 실제 터치로 움직이는 도중에 다시 누르기.
- 2026-12-30 `NativeBottomBar`에서 시작한 드래그가 뒤의 목록을 스크롤하던 문제를 고쳤다(architecture 6.5장). 원인은 터치 시작 위치 계산과, 바의 위치만 바뀔 때 제외 영역이 옛 자리에 남는 것 두 가지다.
  - `AccessoryUITests.testDraggingOnTheComposerDoesNotScrollTheList`를 추가했다. 같은 드래그를 27.3에서 재면 수정 전에는 목록이 80pt 움직였고, 첫 번째만 고치면 액세서리를 확장한 뒤에만 80pt, 둘 다 고치면 0pt였다.
  - `iosSimulatorArm64Test` 27.3과 18.5 각 229개 통과. 27.3 `AccessoryUITests`·`NavigationUITests`·`ChatUITests`·`TabBarUITests`·`ScrollUITests`, 18.5 `AccessoryUITests`·`ChatUITests`·`TabBarUITests`에서 실행 대상이 모두 통과했다.
  - 실제 기기(iPhone 16 Pro, 27.3, 2026-12-31): `testDraggingOnTheComposerDoesNotScrollTheList`를 세 번 실행했다. 첫 번째는 앱 실행 직후 Settings 버튼을 찾지 못해 드래그 전에 실패했고(원인 미확인), 다음 두 번은 통과했다.
- 2026-12-31 앱이 직접 붙인 `Modifier.nativeScrollExclusion()`을 확인하는 예제 서명 화면(`SignatureRoute`)과 `ScrollUITests.testDraggingInAnExcludedAreaDoesNotScrollThePage`를 추가하고, 이 Modifier가 필요한 경우를 문서와 KDoc에서 바로잡았다(architecture 6.5장).
  - 새 테스트는 27.3 iPhone 18 Pro와 18.5 iPhone 16에서 통과했고, 2026-12-30 수정 전의 `ScrollProxy.kt`로 빌드하면 두 OS 모두 실패했다(서명란 드래그에 화면이 42~60pt 이동).
  - 같은 두 시뮬레이터에서 `ScrollUITests`·`ChatUITests`·`ModalUITests`·`AccessoryUITests`의 실행 대상이 모두 통과했다. `jvmTest`, `testAndroidHostTest`, 예제 Android `assembleDebug`와 Desktop `jar`도 통과했다.
  - 실제 기기: iPhone 16 Pro(27.3)에서 새 테스트가 통과했다. Pixel 7a(Android 17)에서는 adb 드래그로 확인했다. 스크롤 제외를 켜면 화면이 고정되고 획이 끝까지 그어졌으며, 끄면 화면이 스크롤됐다.
  - Material 3 슬라이더(27.3과 18.5 시뮬레이터, 임시 화면, Modifier 없음): `VerticalSlider`의 세로 드래그와 `Slider`의 가로 드래그는 값만 바꾸고 화면은 그대로였다. `Slider` 위에서 세로로 드래그하면 화면이 스크롤됐다. 둘 다 `nativeScrollExclusion()`이 필요 없다.
  - 확인하지 않은 것: iOS 18.x 실제 기기, Desktop에서 서명란에 직접 긋기. 라이브러리는 KDoc만 바뀌어 `iosSimulatorArm64Test`는 다시 실행하지 않았다.
- 2026-12-30 탭 바가 액세서리와 함께 줄거나 펼쳐질 때 `NativeBottomBar`가 한 프레임에 56pt 튀던 문제를 고쳤다(architecture 6.5장).
  - 27.3 iPhone 18 Pro, presentation layer: 프레임당 최대 이동이 56pt에서 8~13pt로 줄었다. 입력창과 바 액세서리(상태 줄)의 간격은 계속 8pt다.
  - 목록의 한 프레임 최대 이동(27.3): 안전 영역 60pt 변화 때 정지한 역방향 목록은 60pt에서 3.7pt, 드래그로 탭 바를 접을 때는 78.4pt에서 33~35pt(손가락 이동 포함)로 줄었다.
  - 키보드, 회전, push·pop, 스와이프 취소, 탭 전환에서 바의 시작·끝 위치는 수정 전과 같았다.
  - `BottomBarTest.theBarMovesInTheAnimationThatChangesTheSafeArea`(수정 전 코드에서 실패), `TabBarUITests.testTheComposerFollowsTheMinimizedTabBar`를 추가했다.
  - 확인하지 않은 것: 실제 기기, iPad, iPhone Duo, VoiceOver.
- [x] push, pop, replace, popTo 후 네이티브 스택과 Kotlin 백스택이 일치한다.
- [x] 네이티브 뒤로가기 버튼과 가장자리 스와이프 모두 Kotlin 상태에 반영된다. 스와이프를 취소하면 상태가 바뀌지 않는다.
- [x] 같은 Route를 연속으로 push해도 스택이 중복되거나 엉키지 않는다. 같은 `contentKey`는 Navigation 3 의미대로 ViewModel을 공유한다.
- [x] 탭을 바꿨다가 돌아오면 각 탭의 스택과 화면 상태(스크롤, ViewModel)가 유지된다. 스택, `rememberSaveable`, ViewModel, 스크롤 위치(`ScrollUITests.testTabSwitchKeepsScroll`, 전환 전후 행 위치가 같음)를 확인했다.
- [x] 상세 화면에서 탭 바를 숨기거나 보이는 설정이 의도대로 동작한다(`hidesTabBar`).
- [x] 내비게이션 바 타이틀과 toolbar가 엔트리 메타데이터와 `NativeBarItems`대로 표시된다. 동적 타이틀, 버튼, 메뉴(destructive 포함), 툴바 표시와 숨김, 비활성 상태를 `BarItemsUITests`로 확인했다.
- [x] iOS 26 이상에서 탭 바, 내비게이션 바, toolbar에 Liquid Glass가 적용된다. 라이브러리 설정이 이를 덮어쓰지 않는다. iOS 27.2 스크린샷에서 탭 바와 뒤로 버튼이 glass로 보인다.
- [x] iOS 18.x에서 미지원 API 호출(`unrecognized selector` 등) 없이 동작한다(iOS 18.5).
- [x] 딥링크로 여러 단계의 스택을 한 번에 구성할 수 있다. 중간 화면은 보일 때 처음 만든다.
- [ ] 상태 복원 후 스택이 재구성된다.
  - iOS: 확인함(6.8장, `RestorationUITests`). 백스택, 탭, `rememberSaveable`, 스크롤 위치가 복원된다.
  - Android: 확인함(2026-11-13, 에뮬레이터). Detail 3에서 홈으로 나간 뒤 `adb shell am kill`로 프로세스를 종료하고 다시 실행하자 Detail 3이 복원됐다. Navigation 3의 `rememberNavBackStack`이 처리하며, 라이브러리는 관여하지 않는다.
- [ ] Android의 기존 동작(뒤로가기, 전환, Material 3 내비게이션)이 바뀌지 않았다.
  - 라이브러리는 Android UI를 그리지 않는다.
  - 예제를 에뮬레이터(Pixel_10_Pro AVD)에서 실행해 다음을 확인했다(2026-11-13, adb와 uiautomator).
    - Home과 Detail push
    - `NativeBarState`로 그린 Material 바 아이템, 툴바, 검색 필드
    - 시스템 뒤로가기
    - `NavigationBackHandler` 가드: 켜면 뒤로가기를 가로채고, 끄면 pop된다
  - 공통 `App()`으로 바꾼 뒤 다시 확인했다(2026-11-14, Pixel_10_Pro AVD, adb와 uiautomator). Material 바와 탭 바는 모두 `NativeTabs` 블록의 `NativeNavigationScope` 값으로 그린다.
    - 탑바 제목(metadata, 동적 제목 "Detail 3 (2)"), 뒤로 버튼, `trailing`과 `leading` 버튼, 툴바(비활성 포함), 검색 필드
    - 홀수 Detail에서 탭 바가 숨는다. 그 위로 push한 Detail 4에서도 숨겨진 채로 있다(iOS `hidesBottomBarWhenPushed`와 같은 규칙. 이전 예제는 맨 위 화면만 봤다).
    - 탭 전환: Gallery의 staggered 모드(`rememberSaveable`)와 Home의 Detail 4(ViewModel 카운트 2)가 다른 탭에 다녀와도 그대로다. pop한 Detail의 ViewModel은 정리된다.
    - 로그아웃 → 로그인 스택(탭 바 없음) → Help → 시스템 뒤로가기 → 로그인 → 탭
    - 로그아웃 상태로 Help까지 연 뒤 홈으로 나가 `am kill`로 프로세스를 종료했다. 다시 실행하자 Help 화면이 복원됐다.
  - 자동 테스트는 없다.

### 테스트 작성

- 백스택 diff, 동기화, 중복 방지 로직은 UIKit에 의존하지 않는 순수 Kotlin으로 분리하고 `commonTest`에서 테스트한다.
- UIKit에 의존하는 부분은 `iosTest`(`iosSimulatorArm64Test`)에서 가능한 범위만 테스트하고, 나머지는 예제 앱으로 수동 검증한다.
- `iosTest` 프로세스에는 앱 scene이 없어 UIKit 모달 present가 끝나지 않는다. 모달은 `ModalPresenter` 가짜(모달마다 자기 창)로 테스트한다(architecture 6.11장).
- `iosTest`에서 main queue를 처리하면(`dispatch_async` 블록이 실행되면) 그 뒤로 Kotlin/Native가 main 스레드 Objective-C 객체 해제를 main queue로 미룬다. GC로 해제를 확인하는 테스트는 GC 뒤 run loop를 돌린다(`NativeBarApplierTest.assertReleased`).
- 결과를 보고할 때 실행한 명령과 실패 출력을 그대로 남긴다. 실행하지 못한 검증은 실행하지 못했다고 쓴다.
