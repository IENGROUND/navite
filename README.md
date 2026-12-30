<p align="center">
  <img src="images/navite.png" width="128" height="128" alt="Navite icon">
</p>

# Navite

**Navigate natively.**

Native navigation for Compose Multiplatform.

**English** | [한국어](README_ko.md)

Navite (나바이트) combines Navigation and Native. It rearranges the letters of Native to begin with `Nav`, the opening of Navigation.

Keep one Kotlin **Navigation 3** structure while each platform uses its own navigation UI. On iOS, Navite connects Kotlin back stacks directly to real UIKit `UITabBarController` and `UINavigationController` instances through Kotlin/Native. Android, desktop, and web run your app's `NavDisplay` and navigation UI through the `otherPlatforms` block.

Routes, back stacks, entry providers, screens, ViewModels, and the root `App()` stay in common code.

<a id="toc"></a>

## Table of contents

- [Features](#features)
- [Installation](#installation)
  - [Migrating to Navite](#navite-migration)
- [Quick start](#quick-start)
- [Migrating an existing Navigation 3 app](#migration)
  - [Adding the library to a basic Material 3 app](#material3-integration)
- [API](#api)
  - [Tab bar minimization and accessory](#tab-bar-accessory)
  - [Sidebars and folds](#sidebar-fold)
  - [Navigation and tab tint](#navigation-tint)
  - [Modals: sheets and full-screen covers](#modals)
  - [Input bar pinned above the keyboard (chat)](#bottom-input)
  - [Menu items and bar buttons](#bars)
  - [Menu-item properties](#menu-items)
- [Compatibility and limitations](#compatibility)
- [Example apps](#examples)
- [Build and test](#testing)
- [Project structure](#structure)
- [Contributing and references](#contributing)
- [License](#license)

<a id="전체-구조"></a>
<a id="앱이-하지-않아도-되는-것"></a>
<a id="features"></a>

## Features

- Native push/pop transitions, back buttons, cancellable edge-swipe back, back-button history menus, and tab reselection.
- Independent tab stacks with retained screen state; shared screens can be pushed above any selected tab.
- Navigation bar titles, collapsing large titles, image bar buttons, badges and primary actions, menu items with enabled state and badges, bottom toolbars, `UISearchController` search, and a tab bar search tab (`UISearchTab`).
- Tab bar minimization and an accessory above the tab bar (e.g. a mini player, declared in Compose) on iOS 26+.
- A tab sidebar on iPad and foldable iPhones, an app sidebar beside the navigation in wide windows, and where the display folds on iOS 27.1+.
- Compose image tab icons, navigation tint, and selected-tab tint.
- Vertical scrolling backed by UIKit physics, bounce, scroll-to-top, and keyboard insets.
- Navigation 3 decorators for saveable state and per-entry ViewModels; optional iOS scene restoration.
- Sheets (medium and large) and full-screen covers declared in entry metadata, with pushes inside a modal and modals over modals.
- Root switching between `NativeStack` and `NativeTabs`, such as sign-in and main flows.
- System Liquid Glass on iOS 26+ when built with iOS 26 SDK or later, unless the app opts out with `UIDesignRequiresCompatibility`. Earlier supported iOS versions use their native system appearance.

Kotlin owns the back stack. Native pops call the app's back callback once per removed entry; cancelled gestures leave the Kotlin stack unchanged. A new Kotlin back stack received during a transition takes precedence; the earlier native pop is not applied again to that new stack.

<a id="설치"></a>
<a id="installation"></a>

## Installation

Add the dependencies to `commonMain` in your existing Compose Multiplatform shared module. Set the iOS deployment target to 18.2 or newer. Use a published Navite version for `<version>` when the first release is available, or build locally as shown below.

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

The library exposes `androidx.navigation3:navigation3-runtime:1.2.2` transitively. The example uses `navigation3-ui` to render `NavDisplay` outside iOS. To run the examples below, apply the serialization plugin matching your app's Kotlin version and add Compose Material 3. If you use per-entry ViewModels, also add `org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-navigation3:2.11.0`. [Project version catalog](gradle/libs.versions.toml)

To test a local source build, run `./gradlew :library:publishToMavenLocal` from the repository root and put `mavenLocal()` before `mavenCentral()` in the app's repositories. For this checkout, use the `lib-version-name` from the version catalog as `<version>`. You can also use a project dependency when the library module is part of the same build. [Example dependency configuration](example/shared/build.gradle.kts)


<a id="navite-migration"></a>

### Migrating to Navite

`compose-swift-navigation3` is now Navite. Switch the Gradle dependency or version catalog entry from `zone.ien.navigation:navigation` to `zone.ien.navite:navite` and update Kotlin imports from `zone.ien.navigation` to `zone.ien.navite`. Public class and function names remain the same. Rebuild every module that depends on the library.

Earlier releases, including `1.0.0-alpha04`, remain available under the original coordinates. Use a version published under the new coordinates when switching to Maven Central. Local source builds use the version in this checkout. [Legacy Maven Central releases](https://repo.maven.apache.org/maven2/zone/ien/navigation/navigation/maven-metadata.xml)

### Automated publishing

The [publishing workflow](.github/workflows/publish.yml) runs when a GitHub Release or prerelease is published. Its tag must match `lib-version-name` in `gradle/libs.versions.toml`. After the full CI passes for the same release commit, it signs all library targets, uploads them to Maven Central, and automatically releases them.

Configure the same Actions Secrets as compose-hig: `SONATYPE_USERNAME`, `SONATYPE_PASSWORD` (Central Portal token), `GPG_KEY` (ASCII-armored private key), and `GPG_PASSWORD` (key passphrase). The Central Portal account must have permission to publish `zone.ien.navite`, and the signing public key must be available on a key server. The workflow does not print secret values.

<a id="3단계-navdisplay를-nativestack으로-감쌉니다"></a>
<a id="4단계-ios-진입점을-한-줄로-바꿉니다"></a>
<a id="quick-start"></a>

## Quick start

Use `NativeStack` for an app without tabs. Put the following `App.kt` in the shared module's `commonMain`. Register the `NavKey` subtypes in `SavedStateConfiguration` so the back stack can be saved across platforms. Apply the app theme to each screen through `NativeNavigationFrame.frame`.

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

Android calls `setContent { App() }` and Desktop calls `App()` inside its window. In the shared module's `iosMain/MainViewController.kt`, replace the existing `ComposeUIViewController { App() }` with the following.

```kotlin
import platform.UIKit.UIViewController
import zone.ien.navite.NativeNavigationViewController

fun MainViewController(): UIViewController = NativeNavigationViewController { App() }
```

Return this controller from your existing SwiftUI `UIViewControllerRepresentable`. `Shared` is the example's Kotlin framework name. Use your own framework's `baseName` in the import.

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

Place `ComposeView().ignoresSafeArea()` in the SwiftUI `WindowGroup` so UIKit manages the screen insets. A UIKit app can assign the result to `window.rootViewController`. Tap **Open detail**, then go back. iOS uses the system navigation controller, while Android and Desktop use the Material bar above. To try the complete repository example, run `example/run-sample.sh ios` or `example/run-sample.sh android` from the repository root.

<a id="도입-체크리스트"></a>
<a id="반드시-할-일"></a>
<a id="앱-구조에-따라-할-일"></a>
<a id="마지막-확인"></a>
<a id="기존-navigation-3-앱에서-옮기기"></a>
<a id="한눈에-보기"></a>
<a id="2단계-화면에서-탑바를-빼고-선언으로-바꿉니다"></a>
<a id="옮긴-뒤-확인할-것"></a>
<a id="migration"></a>

## Migrating an existing Navigation 3 app

Keep your routes, navigator, back stacks, entry provider, ViewModels, and screen back handlers. Make these scoped changes:

| Existing code | Change |
| --- | --- |
| `NavDisplay(backStack, entryProvider, entryDecorators, ...)` | Wrap it with `NativeStack` or `NativeTabs`; pass the decorated `entries` and `onBack` from its receiver to `NavDisplay` |
| Material `Scaffold`, top and bottom bars | Keep them in `otherPlatforms`; render `title`, bar items, search, and tabs from `NativeNavigationScope` |
| Screen titles | Declare static titles in `nativeScreen`; dynamic titles in `NativeBarItems` |
| Per-screen `TopAppBar` and back button | Move to the app chrome, or hide existing screen chrome with `if (!LocalNativeScreen.current)` |
| Theme, DI, root scaffold, snackbar host | Put DI locals in `NativeNavigationFrame.providers`; theme and screen UI wrappers in `frame` |
| Screen `innerPadding` | Use `rememberNativeScroll(state)` for scrolling screens or `nativeContentPadding()` otherwise |
| Outer stack over the tabs | Pass its detail entries to `NativeTabs(sharedBackStack = ...)`, excluding the entry that represented the tabs |
| iOS `ComposeUIViewController { App() }` | Use `NativeNavigationViewController { App() }`; embed with `.ignoresSafeArea()` |

Check Android behavior after moving the chrome. On iOS, test push, native back, edge swipe and cancellation, large-title scrolling, tab state retention, shared screens, and optional restoration on both iOS 18.x (18.2+) and iOS 26+.

<a id="material3-integration"></a>

### Adding the library to a basic Material 3 app

This walkthrough follows the Home and Settings tabs in [App.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/App.kt). Complete [installation](#installation) first. If your Material 3 app does not use Navigation 3 yet, add `NavKey` routes, `rememberNavBackStack`, and an `entryProvider` as shown in [Quick Start](#quick-start). The library does not inspect Material 3 screens automatically; declare the navigation structure and titles explicitly.

#### 1. Identify the existing Material layout

This fragment is the UI portion of an existing `App()`. `stacks` contains the per-tab back stacks, `selectedTab` is the selection state, and `provider` is the existing entry provider.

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

Keep the routes, per-tab back stacks, and navigation calls such as `backStack.add(...)`. The sample's route and serialization declarations are in [AppNavigation.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/AppNavigation.kt).

#### 2. Move the existing Scaffold into NativeTabs

The sample's `App()` declares both tab stacks and the native metadata for each route. Use the sample's screen implementations and routes to run this code. [App.kt and imports](example/shared/src/commonMain/kotlin/zone/ien/navite/example/App.kt) · [Screens.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/Screens.kt)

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

- Move the existing `MaterialTheme` or app theme to `NativeNavigationFrame.frame`. `NativeScrollContent` applies iOS scroll bounce to the screen content.
- Pass the existing back stacks and tab selection state to `NativeTabs`, and add `nativeScreen` titles to entries. `house` and `gearshape` are iOS SF Symbols names; keep rendering Material icons in the existing `NavigationBarItem`.
- The trailing block is `otherPlatforms`. Android, Desktop, and other non-iOS platforms run the existing `Scaffold` there. Use the block's `entries`, `onBack`, `title`, `canGoBack`, `tabs`, and `onTabSelected`, and pass `entries` to `NavDisplay` instead of `backStack` and `entryProvider`.
- iOS uses real UIKit tab and navigation bars instead of running that block. If a screen also has its own `TopAppBar`, wrap it in `if (!LocalNativeScreen.current)` to avoid duplicate chrome.
- For an app without tabs, use `NativeStack(backStack, entryProvider = provider) { ... }` from [Quick Start](#quick-start). If you already use a per-entry ViewModel decorator, move it to `entryDecorators` on `NativeTabs` or `NativeStack`.

#### 3. Connect screen scrolling and padding

Reuse the existing `LazyColumn` state and connect both returned values. This fragment shows the scroll integration. The full `HomeScreen` includes pull-to-refresh and a bar subtitle. [Screens.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/Screens.kt)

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

For a non-scrolling screen, apply `Modifier.padding(nativeContentPadding())`. On Android and other non-native platforms this native padding is zero, so keep using the `Scaffold` padding above. On iOS it supplies native bar and keyboard insets; do not add system-bar insets or `imePadding()` again. See [Scrolling and content insets](#scroll) for details.

#### 4. Change the iOS entry point

Replace the existing `ComposeUIViewController { App() }` with the following. Android and Desktop entry points continue calling `App()`.

```kotlin
import zone.ien.navite.NativeNavigationViewController

fun MainViewController() = NativeNavigationViewController { App() }
```

The existing SwiftUI `UIViewControllerRepresentable` uses this return value and is embedded with `.ignoresSafeArea()` ([Quick Start bridge](#quick-start)). After migration, check the Material bars and back navigation on Android, plus tab switching, detail push, the back button, edge swipe, and scrolling on iOS.

<a id="지켜야-할-규칙"></a>
<a id="테마와-앱-전역-compositionlocal"></a>
<a id="composition"></a>

### Themes, locals, and state ownership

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

This fragment uses your existing `LocalAppGraph`, `graph`, `AppTheme`, and `RootScaffold`.

- Outside iOS, `providers { frame { content() } }` wraps the app once. On iOS, every entry has its own controller and composition: `providers` wraps both the UI-free navigation host and each screen; `frame` wraps each screen.
- Emit no UI in `providers` or outside `frame`/the navigation declaration's `otherPlatforms` block. The iOS host rejects UI nodes. Move app-level dialogs into screens, or use an implementation backed by a system alert on iOS.
- The host supplies lifecycle, ViewModel, saved-state owners, `LocalUIViewController`, and `LocalDensity`, so shared resource lookups and native alert integrations can work there. UI-dependent themes belong in `frame`.
- Read `LocalNativeScreen.current` inside screen content/frame to hide Compose chrome and apply `imePadding()` only outside native screens. Do not add system-bar insets again; native content padding already includes them.
- Native bars follow the system light/dark appearance, not a forced Compose theme. Use a system-following theme to keep them aligned. You may also wrap entry content with an existing `NavEntryDecorator` instead of `NativeNavigationFrame`.
- Entry providers can retain captured ordinary values because entries are recreated on back-stack changes. Read changing values through State, `rememberUpdatedState`, or a ViewModel.
- State holders should own the `MutableState` returned by `rememberSaveable` directly. Copying to a saved value in `SideEffect` misses changes when the caller does not recompose.

<a id="api"></a>

## API

Public APIs live in `zone.ien.navite`. The [common source](library/src/commonMain/kotlin/zone/ien/navite) and [iOS source](library/src/iosMain/kotlin/zone/ien/navite) contain their declarations and KDoc.

| API | Purpose |
| --- | --- |
| `NativeStack`, `NativeTabs`, `NativeTab`, `NativeSearchTab`, `NativeTabRole` | Common declarations for a stack, tabs, each tab's stack, and the search tab |
| `NativeNavigationScope<T>` | Decorated entries and chrome data passed to `otherPlatforms` |
| `NativeNavigationFrame`, `LocalNativeScreen` | App-wide providers/frame and native-screen detection |
| `nativeScreen`, `NavEntry.nativeTitle`, `nativeLargeTitle`, `nativeHidesTabBar`, `nativeTitleImage` | Entry metadata and accessors |
| `nativeSheet`, `nativeFullScreenCover`, `NativeSheetDetent`, `NativePresentation`, `NavEntry.nativePresentation` | Present an entry as a sheet or full-screen cover |
| `rememberNativeScroll`, `NativeScroll`, `NativeScrollContent`, `nativeContentPadding`, `Modifier.nativeScrollExclusion()` | Native vertical scroll, content bounce, and insets |
| `NativeNavigationTint`, `NativeTabBarTint` | Navigation action and selected-tab tint |
| `NativeTabSidebar` | `NativeTabs` option to show the tabs in a sidebar |
| `NativeSidebar`, `NativeSidebarState`, `rememberNativeSidebarState` | The app's own sidebar beside the navigation (iOS: split view column in wide windows) |
| `currentNativeFold`, `NativeFold`, `NativeFoldOrientation`, `currentNativeOcclusions`, `isNativeFoldAvailable` | Where the display folds and what hardware covers (iOS 27.1+) |
| `NativeBarItems`, `NativeBarButton`, `NativeMenuAction`, `NativeBarContent` | Bar declarations and data |
| `NativeSearchBar`, `NativeSearch` | Search declaration and data |
| `NativeBarState`, `ProvideNativeBarState` | Collect declarations around a plain `NavDisplay` without `NativeStack`/`NativeTabs` |
| `NativeNavigationViewController`, `saveNativeNavigationState` | iOS navigation host and optional state serialization |
| `ComposeScreenViewController` | iOS standalone Compose screen for an app-owned `UINavigationController` |

<a id="1-라우트와-백스택-공통"></a>
<a id="5-ios"></a>
<a id="탭-위의-공유-화면"></a>
<a id="딥링크"></a>
<a id="stack"></a>

### Stacks, tabs, and shared screens

Use observable back stacks (`rememberNavBackStack` or a snapshot state list). Navigation is ordinary list mutation:

```kotlin
backStack.add(Detail(3))
backStack.removeLastOrNull()
backStack[backStack.lastIndex] = Detail(103)
while (backStack.size > 1) backStack.removeLastOrNull()
```

These are push, pop, replace, and pop-to-root respectively. For tabs, register every tab/shared route in your provider and serializer configuration, then declare:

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

This fragment extends the quick start with your `Settings` route, provider, and `NativeNavigationScope<NavKey>.MaterialChrome()` renderer. The bundled sample puts the Material `Scaffold` and `NavDisplay` directly inside the block. [App.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/App.kt)

- iOS creates a `UITabBarController` with one `UINavigationController` per tab. Each tab's decorated entries retain saveable state and ViewModels on other platforms too.
- `sharedBackStack` may be empty. Its screens always hide the tab bar and push above the selected tab. `onSharedBack` removes one shared entry. If the app changes `selectedTab` while a shared screen is visible, the shared screens move to the new tab without animation.
- `NativeStack` and `NativeTab` default `onBack` to removing the last entry when the supplied list is mutable. Custom callbacks, including `onSharedBack`, must pop exactly one entry. Otherwise UIKit and Kotlin diverge, and a subsequent stack change can push the screen again.
- `NativeStack`/`NativeTabs` default to the saveable-state decorator. Add `rememberViewModelStoreNavEntryDecorator()` when using per-entry ViewModels. Do not redecorate the `entries` passed to `NavDisplay`.
- Declare one root at a time. Switch between `NativeTabs` and `NativeStack` with `if (signedIn)`. iOS cross-fades between hierarchies and disposes the old screens; creating decorators inside each branch clears the departing flow's ViewModels and saveable state.
- Deep links are parsed by your app. Select the tab and replace/extend its Kotlin stack with all destinations; controllers below the top are created when first shown.

<a id="4-android와-desktop"></a>
Tab icons can also use Compose `Painter` values: `NativeTab(title = "Home", backStack = home, image = homePainter, selectedImage = selectedHomePainter)`. The host renders both images before the tab appears, fits them within 25×25pt, and uses UIKit template tint by default. Set `preservesImageColors = true` to keep the original colors of both images on iOS. `image` takes precedence over `systemImage`; omitting `selectedImage` uses the default tab image. The existing SF Symbols constructor and trailing `onBack` lambda remain supported. On iOS, pass `selectionAnimation = NativeTabIconAnimation(frames)` to play a sequence of `Painter` frames once when the tab becomes selected. After playback the tab uses its selected-state image. Reduce Motion skips playback.

Wrap `NativeTabs` in `NativeTabBarTint(color) { ... }` to set the selected tab icon and label tint. Color changes update the existing tab bar; `Color.Unspecified` restores the system tint. Unselected tab colors and bar appearance remain controlled by UIKit.

#### Search tab

`NativeSearchTab(backStack)` is a search tab with its own back stack. Its root screen declares the search field with `NativeSearchBar`.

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

- On iOS it is a `UISearchTab`, with the system's localized title and magnifying glass icon. `title` and `systemImage` are used on other platforms only.
- `NativeTabs` accepts at most one search tab. Declare it last.
- `prominentTab` is the index of the tab the tab bar emphasizes. On iOS 27+ an emphasized search tab is shown apart from the other tabs as a round button. It is ignored below iOS 27.
- `prominentTabPlacement = NativeProminentTabPlacement.Leading` shows the prominent tab before the other tabs (on the left in a left-to-right app). The default, `Trailing`, shows it after them. The order and indices of `tabs` stay the same.
  - It applies on iPhone with iOS 27+ only. It is ignored with a `NativeSearchTab`, when `tabSidebar` is not `None`, and while the tab bar is vertical (iPhone Duo).
  - UIKit has no API for this placement, so the library reverses the tab bar's direction and the tab order it hands UIKit. Assistive technologies may therefore read the tabs in reverse.
- `NativeSearchTab(search, automaticallyActivatesSearch = true)` activates the search field as soon as the tab is selected on iOS 26+. Closing the search returns UIKit to the previous tab and calls `onTabSelected`. With `prominentTab = null`, iOS 27+ then emphasizes this search tab. It is ignored below iOS 26.
- On Android, Desktop, and Web, the app draws it from `NativeNavigationScope.tabs` (`role` is `NativeTabRole.Search`) and `prominentTab`.

<a id="tab-bar-accessory"></a>

#### Tab bar minimization and accessory

On iOS 26+, the tab bar can minimize as the user scrolls down, and an accessory such as a mini player can sit above it. Both are ignored below iOS 26.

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

- `tabBarMinimizeBehavior` is UIKit's `tabBarMinimizeBehavior`: `Automatic` (the default, the system behavior), `OnScrollDown` (minimizes when scrolling down, expands when scrolling up), or `OnScrollUp` (the other way around, for content that starts at its bottom, such as a chat). It applies to all tabs, so change it with the shown screen if they differ. The tab bar follows the scroll of screens connected with `rememberNativeScroll`.
- `bottomAccessory` is UIKit's `bottomAccessory`. `null` removes the accessory; a lambda again brings the same accessory back, animated.
- `bottomAccessoryHeight` is the accessory's height (iOS 26 and later). The default, `NativeAccessoryHeight.System`, is the system's height (48 pt). `Content` follows the content's own height as it changes, and `Fixed(160.dp)` is a height you choose. With `Content`, the content is measured without a maximum height: it must not fill the height, or scroll vertically without a height of its own. It is measured in the `Inline` placement too, so draw the higher layout there as well while you want it: that is what expands a minimized tab bar. Above the system's height, the accessory grows upwards from its place above the tab bar, and the screens' safe area grows with it. Values below the system's height or beyond the safe area are limited to that range. The tab bar does not minimize meanwhile, and a minimized one expands first. Screens that hide the tab bar show the accessory at the system's height. Align the content to the top so it does not jump while the height changes. UIKit has no API for the height: this relies on the system glass following the view's size (checked on iOS 27.3). Other platforms receive it as `NativeNavigationScope.bottomAccessoryHeight`.
  - It gets `NativeAccessoryPlacement.Inline` while the tab bar is minimized and `Expanded` otherwise. The inline placement is narrow, so draw fewer controls.
  - UIKit sizes it (48pt high). The system glass draws its background, so the accessory draws none.
  - The accessory is not a screen: it runs inside `NativeNavigationFrame`'s `providers`, not its `frame` (theme, Scaffold). Wrap it in the theme it needs.
  - Its composition is created again when the accessory comes back on screen (after a full-screen cover, or after `null`). `rememberSaveable` values survive this and `remember` values do not, so keep state such as playback in the app.
  - On `hidesTabBar` screens and shared screens, UIKit keeps the accessory at the bottom (`Inline`), and the native scroll padding and FAB move above it. Sheets appear above the accessory; full-screen covers hide it.
  - To take the accessory off a screen, declare `nativeScreen(hidesBottomAccessory = true)` on its entry. It is off only while that screen is on top. A back button or swipe pop attaches it again as the transition starts, so the tab bar comes back laid out for it; a cancelled swipe takes it off again.
  - `NativeStack` has no tab bar and no accessory.
- To draw the same UI inside a screen below iOS 26, check that `isNativeBottomAccessoryAvailable` is `false`. The library draws no replacement.
- On Android, Desktop, and Web, the app reads `NativeNavigationScope.tabBarMinimizeBehavior` and `bottomAccessory` and draws them itself, e.g. `bottomAccessory?.invoke(NativeAccessoryPlacement.Expanded)` above its `NavigationBar`. `bottomAccessory` is `null` while the last entry declares `hidesBottomAccessory`.

<a id="sidebar-fold"></a>

#### Sidebars and folds

On wide displays such as iPad and foldable iPhones, the tabs can show in a sidebar, or the app can show a sidebar of its own beside the navigation. On iOS 27.1+ a screen can also read where the display folds.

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
        // Two panes on either side of fold.keepClearBounds, in pixels of the screen's Compose root.
        TwoPane(splitAt = fold.keepClearBounds)
    } else {
        SinglePane()
    }
}
```

- `tabSidebar` is UIKit `UITabBarController`'s `mode` and sidebar placement. The default is `None` (a tab bar only).
  - `Adaptable`: on iPad, a sidebar in a wide window (landscape), and otherwise the tab bar with a button that opens the sidebar. iPhone keeps the tab bar.
  - `Preferred`: `Adaptable`, and on iOS 27+ UIKit prefers the sidebar. It also shows on a wide iPhone, such as a Pro Max or an iPhone Air in landscape, and on the inner display of a foldable iPhone (an iPhone 17 keeps the tab bar even in landscape); half open, UIKit puts the sidebar and the screens on either side of the fold. On iPad it looks like `Adaptable`. Below iOS 27 it is `Adaptable`.
  - The sidebar uses the tabs' titles, images, and badges. UIKit adds the sidebar's width to the screens' safe area, so screens that use `rememberNativeScroll` and `nativeContentPadding()` need no change.
  - The sidebar's Edit button opens UIKit's editing mode. Navite tabs cannot be hidden or reordered there.
- `currentNativeFold()` returns the fold of the display under the screen (`NativeFold`), or `null`. The value follows the device as it folds and unfolds, and what reads it recomposes.
  - `bounds` is the fold itself, `keepClearBounds` the area content should stay out of, `orientation` its direction, and `isSeparating` whether the device is half open. Positions are pixels of the screen's Compose root, like `positionInRoot()`.
  - `currentNativeOcclusions()` returns the areas that hardware such as a camera covers. The safe area already avoids them; use them only to draw closer than the safe area allows.
  - Values exist on iOS 27.1+ only (`isNativeFoldAvailable`), for apps built with the iOS 27.1 SDK or later. Outside screen content (entries and `NativeNavigationFrame`'s `frame`) they are `null`.
  - On Android, Desktop, and Web they are `null`. Android apps read the hinge with material3-adaptive's `currentWindowAdaptiveInfo().windowPosture`.
- On other platforms the app reads `NativeNavigationScope.tabSidebar`, e.g. to choose a `NavigationRail` in a wide window. The library draws nothing.

A sidebar of the app's own content, apart from the tabs (folders, a library, filters), goes in `NativeStack`'s or `NativeTabs`' `sidebar`:

```kotlin
val sidebarState = rememberNativeSidebarState()
NativeTabs(
    tabs = tabs,
    selectedTab = selectedTab,
    onTabSelected = { selectedTab = it },
    sidebar = NativeSidebar(sidebarState) { LibrarySidebar(sidebarState) },
    entryProvider = entryProvider,
) { MaterialChrome() }   // other platforms: draw `sidebar`, e.g. in a ModalNavigationDrawer

// A button that shows or hides it, e.g. in a screen's navigation bar.
if (sidebarState.isAvailable) {   // no sidebar in a narrow iOS window: leave the button out
    NativeBarItems(
        leading = listOf(NativeBarButton("Sidebar", systemImage = "sidebar.left", onClick = sidebarState::toggle)),
    )
}
```

- In a wide iOS window (horizontal size class regular: iPad, a Pro Max or an iPhone Air in landscape, the inner display of a foldable iPhone) it is the primary column of a `UISplitViewController`, beside the navigation. UIKit's button in its navigation bar hides it.
  - The navigation sits beside the column rather than under it. From iOS 26 the split extends the content under the sidebar, but the tab bar and the bottom accessory don't follow that inset and would lie partly under it.
- A narrow window (other iPhones, a wide iPhone in portrait, iPad Slide Over) has no app sidebar. UIKit has no sidebar beside the navigation there, and the library draws no substitute. `isAvailable` is `false`: leave out the sidebar button and, if needed, put the content elsewhere (a sheet, a menu, a screen). When rotation or resizing makes the window wide again, the column follows the latest request.
- `NativeSidebarState` has `show()`, `hide()`, `toggle()`, `isVisible`, and `isAvailable`. In a wide window the column follows the latest request across rotations, and hiding it with UIKit's button updates the state. On other platforms `isAvailable` is always `true`.
- The content runs in its own composition inside `NativeNavigationFrame`'s `providers`, not its `frame`: wrap it in your theme. UIKit draws the background, so draw none; pad with `WindowInsets.safeDrawing`. When a narrow window removes the column the composition goes, but `rememberSaveable` values survive.
- With `NativeTabs`, `tabSidebar` is ignored while `sidebar` is set, so only one sidebar shows.
- On other platforms the app reads `NativeNavigationScope.sidebar` and draws it, e.g. a `ModalNavigationDrawer` that follows `isVisible`. The library draws nothing.
  - Keep the drawer whether or not `sidebar` is `null`, and change only `gesturesEnabled` and the drawer content. If turning the sidebar on or off moves `NavDisplay`, its screens are created again, and on Android the saved-state key of the same entry is registered twice and the app crashes (`Key ... was used multiple times`). See the example's `SidebarDrawer`.
- An app sidebar in narrow windows, list–detail split views, an overlay style, a custom width, tab groups (`UITabGroup`), and hinge angles are not supported.

**Sidebar content in a narrow window (iPhone)**

iPhone has no system sidebar, but what the sidebar offers still has to be reachable somewhere else. Apple's apps do the same: Mail and Notes show the mailbox or folder list from the iPad sidebar as the first screen on iPhone, and Files shows its locations as the first screen of a tab. Move the content by what it is:

| Sidebar content | Narrow window | How |
| --- | --- | --- |
| The app's main sections (home, search, library) | Tab bar | `NativeTabs(tabSidebar = NativeTabSidebar.Adaptable)` instead of an app sidebar: a sidebar on iPad, a tab bar on iPhone. |
| A long list that changes the content (folders, accounts) | First screen of the stack | While `isAvailable` is `false`, put a list screen at the start of the back stack. Add or remove it when rotation or resizing changes the value. |
| A choice among a few views or filters | Navigation bar menu | `NativeBarButton(menu = ...)`, a `UIMenu` on iOS. |
| Content that needs explanation or input | Sheet | A [modal](#modals) entry |

Switch between the sidebar button and the substitute with `isAvailable`. The example's MY screen picks the same folders from a menu in a narrow window.

```kotlin
if (sidebarState.isAvailable) {
    NativeBarItems(
        leading = listOf(NativeBarButton("Sidebar", systemImage = "sidebar.left", onClick = sidebarState::toggle)),
    )
} else {
    // Narrow iOS window: pick from the same list in a navigation bar menu.
    NativeBarItems(
        leading = listOf(
            NativeBarButton(
                title = "Folders",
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

- Keep the selection (`selected` above) outside both, so the sidebar and the substitute share it and it survives rotation between the column and the menu.
- `show()` in a narrow window shows nothing. The request is kept for the next wide window.
- On Android, Desktop, and Web `isAvailable` is always `true`, so the app keeps drawing its own sidebar (e.g. a `ModalNavigationDrawer`).

<a id="navigation-tint"></a>

### Native navigation and tab tint

`NativeNavigationTint` supplies the iOS back-button, bar-action, and toolbar tint; `NativeTabBarTint` sets the selected tab icon and label tint. This fragment uses your existing `appAccent`, `AppTheme`, `backStack`, and `provider`.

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

For a tabbed app, replace `NativeStack` with the existing `NativeTabs` declaration. Pass a `Color`; `Color.Unspecified` restores each host's default tint. These providers do not change UI on other platforms; use the app's theme there. Unselected tab colors and system-bar backgrounds/appearance are not overridden.

Do not place these providers only inside the screen `frame`. iOS navigation is declared in a UI-free host composition, so put them in `providers` as above or wrap `NativeStack`/`NativeTabs` directly. Rather than reading screen-theme values such as `MaterialTheme.colorScheme` in the host, pass the app's chosen accent through State or a UI-free color-token provider.

<a id="scope"></a>

### Rendering on Android, desktop, and web

The library draws no UI on these platforms. Read these `NativeNavigationScope` values in the block and render your existing components:

| Value | Meaning |
| --- | --- |
| `entries` | Selected tab/stack entries followed by shared entries, already decorated |
| `tabEntries`, `sharedEntries` | The two lists separately, for an outer `NavDisplay` above the tabs |
| `onBack`, `canGoBack` | Pop the visible stack, and whether another entry is below the top |
| `title`, `largeTitle`, `titleImage` | Dynamic title or metadata fallback, large-title flag, and optional painter lambda |
| `leading`, `trailing`, `toolbar`, `search` | Collected bar and search declarations |
| `tabs`, `selectedTab`, `onTabSelected` | Tab configuration and selection; no tabs for `NativeStack` |
| `tabBarVisible` | Tabs exist, no shared screen is shown, and no pushed tab entry hides the bar |

For an outer stack that covers the tab chrome, use `listOf(NavEntry<NavKey>(TabsKey) { TabsChrome(tabEntries) }) + sharedEntries` as its entries. `TabsKey` and `TabsChrome` belong to your app.

The most recently registered, still-composed screen's bar/search declarations win. An outgoing screen's declarations can remain temporarily when the incoming screen declares none. `systemImage` names are iOS SF Symbols; choose Android icons in your renderer. See [App.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/App.kt) for the minimal integration. The Row 5 detail screen on Home ([Screens.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/Screens.kt)) and the note sheet ([Modals.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/Modals.kt)) show toolbars, and the search tab shows search. Optional menus are omitted from the sample.

<a id="1단계-엔트리에-화면-정보를-더합니다"></a>
<a id="2-엔트리와-화면-메타데이터-공통"></a>
<a id="metadata"></a>

### Screen metadata and title images

```kotlin
entry<Detail>(metadata = { key -> nativeScreen(title = "Detail ${key.id}", hidesTabBar = true) }) { key ->
    DetailScreen(key.id)
}
```

`DetailScreen` is your screen composable.

| Parameter | Default | iOS behavior |
| --- | --- | --- |
| `title` | `null` | `navigationItem.title`; set static titles before push starts |
| `largeTitle` | `false` | A large title that collapses with scrolling; prefer it only on stack roots |
| `hidesNavigationBar` | Omitted | Set to `true` to hide the native navigation bar. Once a stack uses this option, screens that omit it show the bar. |
| `initialTrailing` | Omitted | Supplies trailing buttons at the start of a push. Use `nativeBarTransitionPlaceholder` for a disabled placeholder. `NativeBarItems` replaces these buttons after the transition. |
| `hidesTabBar` | `false` | Uses `UITabBarController`; screens pushed above it also keep the bar hidden |
| `hidesBottomAccessory` | Omitted | Set to `true` to hide `NativeTabs`' `bottomAccessory` while this screen is on top (iOS 26 and later). It leaves as the push starts and comes back as a pop starts, before the back stack changes. Screens pushed above it show it again. |
| `titleImage` | `null` | A `@Composable () -> Painter` rendered as a 28pt-high `titleView` with its aspect ratio |

For a logo, use `nativeScreen(title = "Home", titleImage = { painterResource(Res.drawable.logo) })` with your existing Compose resource. Keep `title` for VoiceOver and the next screen's back button. On iOS the painter runs in the host before push, outside the screen's theme; screen theme colors and dark-mode resources are not applied. Other platforms render `titleImage` themselves, for example `Image(image(), contentDescription = title, modifier = Modifier.height(28.dp))` after checking the lambda is non-null. Title images are an experimental feature in this project.

<a id="modals"></a>

### Modals: sheets and full-screen covers

Add `nativeSheet()` or `nativeFullScreenCover()` to an entry's metadata and the entry is presented over the screens before it instead of being pushed. The back stack stays the same, so opening and closing a modal is a list change.

```kotlin
entry<NewMessage>(
    metadata = nativeScreen(title = "New Message") +
        nativeSheet(listOf(NativeSheetDetent.Medium, NativeSheetDetent.Large)),
) { NewMessageScreen() }
entry<Welcome>(metadata = nativeScreen(title = "Welcome") + nativeFullScreenCover()) { WelcomeScreen() }

backStack.add(NewMessage) // opens the sheet
```

- A modal entry starts a new modal. Later entries without a modal declaration are pushed inside that modal, and the next modal entry opens another modal over it. For `[Home, Detail, NewMessage (sheet), Recipient]`, Home and Detail are in the stack and NewMessage and Recipient in the sheet. A modal declared on the first entry of a stack is ignored.
- On iOS each modal has its own `UINavigationController`, presented as a page sheet (`nativeSheet`) or full screen (`nativeFullScreenCover`). Sheets support the `NativeSheetDetent.Medium` and `Large` heights and open at the lowest one. The default is `Large`.
- When the user swipes a sheet down, `onBack` (`onSharedBack` for shared screens) is called once per entry in the sheet, top first. A cancelled swipe leaves the back stack unchanged. Full-screen covers cannot be swiped away; remove the entry from a close button.
- Removing a modal entry dismisses the modal without callbacks. If screens were pushed inside the modal, remove the modal entry together with the entries above it.
- While the sheet's top screen has an enabled [back handler](#back-handlers), swiping the sheet down does not close it; the handler receives back instead. Use it to confirm discarding unsaved input.
- With tabs, only the selected tab's modals are shown. Selecting another tab dismisses them without animation or callbacks, and they are shown again when the tab is selected again. Screens in a modal have no tab bar, so `hidesTabBar` is ignored. Switching roots dismisses the previous root's modals without callbacks.
- Bar items, search, FABs, native scrolling, keyboard insets, and state restoration work the same inside modals. A restored modal is presented without animation once the root is on screen.

On Android, desktop, and web the library does not draw modals. Read `NavEntry.nativePresentation` (`NativePresentation.Sheet`, `NativePresentation.FullScreenCover`) in a `SceneStrategy` of your `NavDisplay`. The example's [`NativeSheetSceneStrategy`](example/shared/src/commonMain/kotlin/zone/ien/navite/example/Modals.kt) shows the top sheet entry in a Material 3 `ModalBottomSheet` and collects the sheet's bar declarations in its own `NativeBarState` for the sheet header. With this simple strategy, entries pushed after a sheet are shown full screen.

```kotlin
NavDisplay(
    entries = entries,
    onBack = onBack,
    sceneStrategies = remember { listOf(NativeSheetSceneStrategy(), SinglePaneSceneStrategy()) },
)
```

The first version only offers the two sheet heights and full-screen covers. Custom heights, selected-height state, grabbers, corner radius, `formSheet`, popovers, custom transitions, and iPad-specific sizing are not available yet.

<a id="3-화면-작성-공통"></a>
<a id="스크롤하는-화면"></a>
<a id="스크롤하지-않는-화면"></a>
<a id="scroll"></a>

### Scrolling and content padding

Connect the screen's primary vertical container. UIKit owns pan, deceleration, bounce, scroll-to-top, and keyboard insets; Compose follows its offset. Pass both returned values to the container:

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

- The overloads accept `LazyListState`, `LazyGridState`, `LazyStaggeredGridState`, or `ScrollState`. Use the same `userScrollEnabled`/`contentPadding` wiring for vertical grids.
- On iOS, disable the container's user scrolling with the returned flag. Otherwise Compose captures the drag and the large title may fail to expand again. Containers that cannot disable their own scrolling need to be replaced or configured with a controllable outer container.
- Outside native screens, the flag is `true` and padding is zero. Your existing Scaffold still supplies its usual insets.
- `background` fills the area exposed by overscroll; omitting it uses iOS `systemBackgroundColor`.
- Connect one vertical container per screen. Leave horizontal lists/grids unconnected. Use `Modifier.nativeScrollExclusion()` on content that follows vertical drags without consuming pointer events, such as a drawing area, so drags starting there go to Compose. Gestures that consume the drag, such as `detectVerticalDragGestures`, do not need it.
- A non-scrolling screen uses `Modifier.padding(nativeContentPadding())`. Native bar insets are already included; avoid duplicate `WindowInsets` or native-screen `imePadding()`.
- Programmatic Compose scrolling, such as `animateScrollToItem` or `bringIntoView`, is synchronized back to the native bar.

<a id="content-bounce"></a>

#### Content bounce and fixed elements

`rememberNativeScroll` connects scroll position to the native bars, while `NativeScrollContent` marks the content that moves when pulled past an edge. With no fixed elements, wrap screen content once in `NativeNavigationFrame.frame`, as the current sample does.

When a screen's own Scaffold has fixed buttons or bars, wrap **only its content slot**. `FixedActions` and `ScreenBody` below are existing app composables.

```kotlin
Scaffold(bottomBar = { FixedActions() }) { padding ->
    NativeScrollContent(modifier = Modifier.padding(padding)) {
        ScreenBody()
    }
}
```

With nested `NativeScrollContent` wrappers, the inner content owns the bounce so the outer frame and fixed buttons do not move with it. The wrapper is not inserted automatically and does not replace the scroll state, `userScrollEnabled`, or content-inset connections. Outside native iOS screens it behaves as a regular `Box`.

<a id="bottom-input"></a>

#### Input bar pinned above the keyboard (chat)

Declare a bar that sits at the bottom of the screen and follows the keyboard, such as a message field, with `NativeBottomBar`. On iOS it is drawn in a UIKit bar.

- **Background:** Liquid Glass on iOS 26 and later, and the system bar material on earlier versions. The content scrolls behind the bar and shows through its background.
- **Keyboard:** UIKit moves the bar with the keyboard. When the user drags the list into the keyboard, the keyboard follows the finger and closes.

The native toolbar (it takes `NativeBarButton`s only) and the tab bar's `bottomAccessory` (it does not follow the keyboard) cannot serve as an input bar. `ChatComposer` and `MessageBubble` below are the app's composables.

```kotlin
entry<ChatRoute>(metadata = nativeScreen(title = "Chat", hidesTabBar = true, hidesBottomAccessory = true)) {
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
                reverseLayout = true, // index 0 = newest message, at the bottom
                userScrollEnabled = scroll.userScrollEnabled,
                // iOS: the native bottom padding includes the bar's height.
                contentPadding = if (native) scroll.contentPadding else PaddingValues(),
            ) { items(messages) { MessageBubble(it) } }
        }
        if (!native) ChatComposer(Modifier.navigationBarsPadding().imePadding())
    }
    NativeBottomBar { ChatComposer() } // drawn without a background
}
```

- Do not paint a background behind the input row: on iOS it is drawn on the bar's background. Make the text field's container color transparent as well.
- Set the corners of the bar's background with `NativeBottomBar(cornerRadius = 16.dp)`. The radius is at most half the bar's height. Without it, the radius is half the height up to 24 dp (a capsule while the bar is at most 48 dp tall). A button in the bar looks best with the bar's radius minus its distance from the bar's edge.
- To place a separate strip above the input row, such as a status line, pass it as `NativeBottomBar(accessory = { StatusLine() }) { ... }`. It is drawn on its own background 8 dp above the bar, moves with it on the keyboard, and is part of the screen's native padding. Its corners are the default ones, whatever `cornerRadius` is.
- The bar's content runs in a composition separate from the screen's.
  - It keeps the theme and CompositionLocals of the place where it is declared, and the entry's ViewModels, lifecycle, `rememberSaveable` state, and back handlers.
  - Focus is the bar's own. Calling `LocalFocusManager.current.clearFocus()` on the screen also ends editing in the bar and dismisses the keyboard.
- The screen's native padding (`rememberNativeScroll`, `nativeContentPadding()`) includes the bar's height, so the list's last item stops above the bar. A reversed list keeps its newest message above the bar while the keyboard moves.
- Hide the tab bar and the bottom accessory on this screen. Otherwise, without the keyboard, the bar sits above them.
- Declare one `NativeBottomBar` per screen. On platforms other than iOS (`isNativeBottomBarAvailable == false`) it draws nothing, so the app places its own input row.
- The example's Settings tab opens such a screen ([Chat.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/Chat.kt)).

<a id="바-버튼-메뉴-툴바"></a>
<a id="검색"></a>
<a id="bars"></a>

### Bar items, menus, and search

Declare `NativeBarItems` inside screen content. The following `EditorBar` takes screen state and callbacks and declares bar buttons, menu items, and a toolbar together. See the detail screen's actions in the bundled example. [Screens.kt](example/shared/src/commonMain/kotlin/zone/ien/navite/example/Screens.kt)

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

`leading` and `trailing` are ordered left to right and keep the native back button. The example puts Save last so it appears at the right edge. The `toolbar` appears only while this screen is on top. In `NativeTabs` on iOS 26 and later, the floating tab bar covers the toolbar, and on a screen that hides the tab bar the bottom accessory does; hide both on such a screen with `nativeScreen(hidesTabBar = true, hidesBottomAccessory = true)`, as the Row 5 detail in the example does. Override a dynamic title with `NativeBarItems(title = ...)`; declare static titles needed at the start of a push in `nativeScreen(title = ...)`.

Use `NativeBarItems(toolbar = actions, toolbarSharesBackground = true)` to give standard toolbar buttons a shared Liquid Glass background on iOS 26 and later while keeping their spacing. Separate backgrounds remain the default. Use the toolbar background control in the Row 5 detail to switch between shared and separate backgrounds.

<a id="bar-button-options"></a>

#### Bar buttons: NativeBarButton

| Property | Default | Behavior |
| --- | --- | --- |
| `title` | Required | Text, or accessibility label when an image is present |
| `systemImage` | `null` | iOS SF Symbol name |
| `image` | `null` | Compose `Painter`; takes precedence over `systemImage` |
| `enabled` | `true` | Button enabled state |
| `badge` | `0` | `0`: hidden, positive: number, negative: dot |
| `isPrimary` | `false` | UIKit `UIBarButtonItemStyleDone` emphasis; adds spacing when placed after a regular trailing button |
| `menu` | Empty list | A non-empty list opens a menu instead of invoking `onClick` |
| `onClick` | No-op | Invoked by an enabled button without a menu |

On iOS, a badged bar item contains a system `UIButton` and a badge view. `isPrimary` sets the UIKit bar-item style; it does not guarantee the same emphasized background for a button using a badge `customView`. The example keeps the primary action and badged button separate.

Native items are rebuilt only when their shape changes, including titles, images, enabled state, badges, or menus. Callback-only changes keep the existing items and invoke the latest action.

<a id="menu-items"></a>

#### Menu items: NativeMenuAction

Declare each menu item as `NativeMenuAction` and the list as `NativeBarButton(menu = listOf(...))`. On iOS each item becomes a `UIAction` inside a `UIMenu`.

| Property | Default | Behavior |
| --- | --- | --- |
| `title` | Required | Menu-item title |
| `systemImage` | `null` | iOS SF Symbol name |
| `image` | `null` | Compose `Painter`; takes precedence over `systemImage` |
| `destructive` | `false` | System styling for destructive actions such as deletion |
| `enabled` | `true` | When `false`, displays disabled and prevents callback execution |
| `badge` | `0` | `0`: hidden, positive: number, negative: `•`; shown as an iOS menu **subtitle**, not a badge overlay |
| `onClick` | Required | Invoked when an enabled item is selected |

Menus are flat lists; there are no submenu, separator, or selection-state APIs. Disabling the parent button also prevents menu actions from executing.

<a id="bar-images"></a>

#### Button and menu images

For `NativeBarButton.image` and `NativeMenuAction.image`, pass `painterResource(...)` for PNG/vector resources or `rememberVectorPainter(...)` for an `ImageVector`. iOS fits the image within 22×22pt, preserves its aspect ratio, and applies native tint to its alpha mask. Existing constructors and trailing click lambdas remain supported.

```kotlin
NativeBarButton(
    title = "Custom action",
    image = painterResource(Res.drawable.my_icon),
) { performAction() }

NativeMenuAction(
    title = "Vector action",
    image = rememberVectorPainter(myImageVector),
) { performAction() }
```

Use your app's resource, icon, and action for `Res.drawable.my_icon`, `myImageVector`, and `performAction`.

#### Rendering outside iOS

The library draws no bar UI there. Render buttons from `NativeNavigationScope.leading`, `trailing`, and `toolbar`, plus items in `button.menu`, using the app's existing design system. Reflect `enabled`, `badge`, `image`, `destructive`, and `isPrimary` as appropriate in that renderer. A menu button opens its menu; selecting an item invokes that `NativeMenuAction.onClick`. SF Symbols are iOS-specific, so the app supplies icons for other platforms.

The current sample's Material `TopAppBar` renders only the title and back button. Adding `NativeBarItems` to a screen alone does not add an Android menu. Material 3 apps can connect `DropdownMenu` and `DropdownMenuItem` to the existing bar's action slot; other UI systems use their own menu components.

<a id="search-field"></a>

#### Search

Your app owns the query and filtering:

```kotlin
var query by rememberSaveable { mutableStateOf("") }
NativeSearchBar(query = query, onQueryChange = { query = it }, placeholder = "Search")
```

iOS uses a `UISearchController` below the large title, hides it while scrolling down, and supplies clear/cancel controls. Outside iOS, render `scope.search` yourself. To collect declarations around a plain `NavDisplay`, remember a `NativeBarState` and wrap content with `ProvideNativeBarState(state) { ... }`.

<a id="뒤로가기-핸들러"></a>
<a id="back-handlers"></a>

### Screen back handlers

Existing `NavigationBackHandler`, `NavigationEventHandler`, and legacy `BackHandler` work inside native screens. Enabled back handlers receive the native button and edge swipe instead of popping; forward-only handlers do not block native back.

```kotlin
NavigationBackHandler(
    state = rememberNavigationEventState(NavigationEventInfo.None),
    isBackEnabled = hasUnsavedChanges,
    onBackCompleted = { showDiscardDialog = true },
)
```

Use your existing unsaved-state and dialog state. Back-button history menus that pop multiple screens bypass handlers. Handler-owned swipes receive progress/completion/cancellation but have no UIKit transition animation; the screen must render progress itself.

<a id="6-상태-복원-ios-선택"></a>
<a id="restoration"></a>

### Optional iOS state restoration

The library serializes navigation and entry `rememberSaveable` state (including scroll positions) to `NSData`; the app owns storage. Expose these wrappers from `iosMain`:

```kotlin
fun MainViewController(restoredState: NSData?): UIViewController =
    NativeNavigationViewController(restoredState, stateVersion = 1) { App() }

fun saveNavigationState(controller: UIViewController): NSData? =
    saveNativeNavigationState(controller)
```

Use `platform.Foundation.NSData`, `platform.UIKit.UIViewController`, and the two `zone.ien.navite` APIs above. Replace the quick start's no-argument Swift bridge with this scene-storage bridge:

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
                // Save on .inactive: iOS records scene state before .background.
                if phase != .active, let controller = holder.controller {
                    navigationState = MainViewControllerKt.saveNavigationState(controller: controller)
                }
            }
    }
}
```

- Save when the scene becomes `.inactive`; saving only at `.background` is too late for scene-state capture. `@SceneStorage` restores after system termination, discards state after user force-quit, and keeps each scene separate. UIKit apps can use `UIScene.stateRestorationActivity`.
- Increment `stateVersion` (default `0`) when route serialization or the number/order of `rememberSaveable`/`rememberNavBackStack` calls changes. Mismatched versions are ignored. A failed initial host restoration retries without saved data, but matching types at the wrong call site and later screen-composition failures are not caught by that safeguard.
- Unsupported saveable values, such as arbitrary objects or enums without a suitable saver, are omitted and logged; those values restart with defaults. ViewModels and per-screen `SavedStateHandle` are not serialized.
- Shared screens use the same restoration mechanism; they always sit over the selected tab.

<a id="요구-사항"></a>
<a id="ios에서-쓰지-않는-것"></a>
<a id="동작-규칙과-한계"></a>
<a id="compatibility"></a>

## Compatibility and limitations

These are the repository's configured versions, not a claim that every version combination is supported:

| Component | Configuration |
| --- | --- |
| Kotlin / Compose Multiplatform | 2.5.0 / 1.13.0 |
| Navigation 3 runtime / UI | 1.2.2 / 1.2.0 |
| Lifecycle / Material 3 (example) | 2.11.0 / 1.13.0 |
| AGP / Gradle | 9.4.1 / 9.7.0 |
| Gradle daemon / compilation | JetBrains Runtime 25 / JDK 17 toolchain |
| Android | minSdk 29, compileSdk/targetSdk 37 |
| iOS | 18.2+, `iosArm64` and `iosSimulatorArm64`; Liquid Glass requires an iOS 26+ SDK build |
| Other library targets | `jvm`, browser-only `js` and `wasmJs` |

CI runs JVM, Android host, iOS simulator, JS, and Wasm tests and builds the Android/desktop examples. It does not build the iOS app or run XCUITest. The repository records XCUITest runs on iOS 18.5 and 27.2 and manual Android checks in [the verification history](docs/verification.md); these are prior results, not a guarantee for every current change. The latest record (2026-12-20, app sidebar removed from narrow windows) ran 39 UI tests on iOS 27.3 (iPhone 17): 31 passed and 3 failed. Two were a tab-width check that already failed before the change, and the third passed after a fix to the test code. The rest were skipped as specific to other devices or OS versions. The full iOS 18.5 run did not finish because the machine was overloaded; only the sidebar UI tests were confirmed there.

Known boundaries:

- Behavior that only exists on iOS 26+ is ignored or falls back to the earlier appearance below iOS 26. The native FAB is a glass button on iOS 26+ and a filled button below. `NativeBarSubtitle` is the navigation bar subtitle on iOS 26+ and the `prompt` below. `NativeSearchTab`'s `automaticallyActivatesSearch` and `NativeTabs`' `tabBarMinimizeBehavior` and `bottomAccessory` apply on iOS 26+ only, and `prominentTab`, `prominentTabPlacement`, and `tabSidebar`'s `Preferred` on iOS 27+ only. `currentNativeFold` has values on iOS 27.1+ only.
- Explicit glass effects (`UIGlassEffect`) are not available yet. Tab bar minimization and the accessory were checked on iPhone only, not on iPad.
- Tabs are root-only. Switch root declarations for login/main flows; nested tabs are not supported.
- The tab sidebar was checked on the iPad Pro 11, iPhone 17 Pro Max, iPhone Air, iPhone 17, and iPhone Duo simulators (iOS 27.3), and folds on the iPhone Duo simulator. The app sidebar was checked on the iPad Pro 11, iPhone Air, and iPhone 17 simulators (iOS 27.3) and the iPhone 16 simulator (iOS 18.5). Real devices and Stage Manager window resizing were not checked. List–detail split views and tab groups are not supported.
- iOS never calls `otherPlatforms`, so its `NavDisplay` transition settings and `sceneStrategy` do not apply. Entries not declared as [modals](#modals) are pushed full screens. Present dialogs within screen content instead of making them navigation entries.
- Swiping a sheet down only consults the back handlers of the sheet's top screen. If a screen was pushed inside the sheet, the whole sheet closes without the handlers of the screens below. Modals were checked on iPhone only; sheet heights and placement in iPad regular width are not verified.
- Large titles on pushed screens can overlap inline titles during interactive back when the previous large title is collapsed, as in UIKit. Prefer large titles only on stack roots.
- Equal content keys share Navigation 3 state. Duplicate routes work, but are not independent state instances merely because they were pushed twice.
- One vertical scroll container per screen; nested vertical containers are not synchronized. Lazy layouts have no native scroll indicator. Containers must allow user scrolling to be disabled.
- Custom Compose views in native bar buttons, search scopes/tokens, and separate search-results controllers are not supported.
- Physical devices, iPad, VoiceOver, hardware-keyboard back delivery, Compose text-field focus/keyboard interactions, and scroll performance have not been fully verified. Full-screen gesture overlays and fine landscape safe-area behavior also need further validation.

<a id="예제-앱"></a>
<a id="examples"></a>

## Example apps

The [Navite Example](example) shares one `App()` across Android, Desktop, and iOS. On iOS, open Row 4 in Home to see the tab bar fade out on push and fade back in after pop. Pull to refresh in Home to update the Settings tab badge. The detail screen shows a disabled button during the transition and a favorite action. Open Preview from Settings to see the native navigation bar hidden. The MY tab changes the tab sidebar setting, turns on an app sidebar (a column on iPad and on wide iPhones in landscape), and, on a half-open foldable iPhone, splits its screen at the fold.

```bash
example/run-sample.sh
example/run-sample.sh ios
example/run-sample.sh android
./gradlew :example:desktopApp:run
```

Run from the repository root. The script builds, installs, and launches the app. Use `IOS_SIM_UDID` to select an iOS simulator; `ANDROID_SERIAL` selects an Android device, and `ANDROID_AVD` selects an emulator to start if needed. The iOS viewer is DeviceHub on Xcode 27; the script opens the available viewer. There is no web example app.

<a id="테스트"></a>
<a id="testing"></a>

## Build and test

Run these commands from the repository root; iOS tasks require macOS and Xcode. The Gradle daemon uses the pinned JetBrains Runtime 25; compilation uses JDK 17, automatically provisioned when absent.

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

- Pick an available simulator name/OS or UDID. Use a separate simulator for UI tests because they terminate/relaunch the app.
- The `example.iosApp` scheme currently lives in ignored `xcuserdata`; a fresh clone may need a scheme created in Xcode before the command above works.
- The UI harness builds/installs the example and tests it from a separate Xcode project. Results, app logs, and periodic screenshots go to `build/ui-tests/<UDID>/`.
- Web tests run in a headless browser, not Node.js. After changing web dependencies, run `./gradlew kotlinUpgradeYarnLock kotlinWasmUpgradeYarnLock`.
- If restoration tests report `RESTORE none` on a reused simulator, check scene-session logs and retry on a fresh supported simulator; the repository records simulator scene-state failures. Search tests have also shown simulator keyboard-dependent failures; see [the verification history](docs/verification.md).

<a id="프로젝트-구조"></a>
<a id="structure"></a>

## Project structure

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

`library` is the publishable KMP module. `example/shared` owns the common app and the static `Shared` framework; the other app folders are platform entry points. `iosApp` and `iosUITests` are Xcode projects, not Gradle modules. CI is in `gradle.yml`; `publish.yml` publishes the library to Maven Central when a GitHub Release is created.

<a id="기여"></a>
<a id="contributing"></a>

## Contributing and references

Keep library code in `library` and demo/test-only behavior in `example`. [Contributor instructions](AGENTS.md) · [Architecture and decisions](docs/architecture.md) · [Build and verification history](docs/verification.md)

Related official work:

- [JetBrains: Liquid Glass in a Compose Multiplatform app](https://kotlinlang.org/docs/multiplatform/ios-liquid-glass.html)
- [KotlinConf app, `lg-nav` branch](https://github.com/JetBrains/kotlinconf-app/tree/lg-nav)
- [KotlinConf native-navigation comparison](https://github.com/JetBrains/kotlinconf-app/compare/main...lg-nav)

These are references, not dependencies or an identical architecture: this library uses UIKit from Kotlin/Native, keeps Kotlin back stacks authoritative, and uses native controllers on all supported iOS versions.

<a id="라이선스"></a>
<a id="license"></a>

## License

[Apache License 2.0](LICENSE)
