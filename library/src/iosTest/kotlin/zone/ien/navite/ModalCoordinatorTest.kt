package zone.ien.navite

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.navigation3.runtime.NavEntry
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventHandler
import androidx.navigationevent.NavigationEventInfo
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSDate
import platform.Foundation.NSRunLoop
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.runUntilDate
import platform.UIKit.UIColor
import platform.UIKit.UIModalPresentationFullScreen
import platform.UIKit.UIModalPresentationPageSheet
import platform.UIKit.UINavigationController
import platform.UIKit.UIScreen
import platform.UIKit.UISheetPresentationControllerDetent
import platform.UIKit.UISheetPresentationControllerDetentIdentifierLarge
import platform.UIKit.UISheetPresentationControllerDetentIdentifierMedium
import platform.UIKit.UITabBarController
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.childViewControllers
import platform.UIKit.presentationController
import platform.UIKit.sheetPresentationController
import platform.UIKit.transitionCoordinator
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * Modals presented by back stack entries ([nativeSheet], [nativeFullScreenCover]).
 *
 * A test process has no app scene, so a UIKit presentation never finishes there: [WindowPresenter]
 * shows each modal in a window of its own instead. What UIKit does itself (the sheet transition,
 * the swipe, `presentedViewController`) is checked by the example's XCUITests (ModalUITests).
 * UIKit objects are compared with `assertEquals` (`isEqual:`).
 */
@OptIn(ExperimentalForeignApi::class)
class ModalCoordinatorTest {
    private val windows = mutableListOf<UIWindow>()
    private val chains = mutableListOf<ModalCoordinator>()
    private val presenter = WindowPresenter { window(it) }

    @AfterTest
    fun tearDown() {
        chains.forEach { it.dispose() }
        chains.clear()
        presenter.release()
        windows.forEach {
            it.hidden = true
            it.rootViewController = null
        }
        windows.clear()
        spin(5)
    }

    private fun spin(times: Int = 10) = repeat(times) {
        NSRunLoop.mainRunLoop.runUntilDate(NSDate.dateWithTimeIntervalSinceNow(0.02))
    }

    private fun awaitUIKit(message: String, condition: () -> Boolean) {
        val deadline = TimeSource.Monotonic.markNow() + 5.seconds
        while (!condition() && deadline.hasNotPassedNow()) {
            NSRunLoop.mainRunLoop.runUntilDate(NSDate.dateWithTimeIntervalSinceNow(0.01))
        }
        assertTrue(condition(), message)
    }

    private fun window(root: UIViewController) = UIWindow(frame = UIScreen.mainScreen.bounds).apply {
        rootViewController = root
        makeKeyAndVisible()
        windows += this
    }

    /**
     * Shows each presented modal in a window of its own and runs completions on the next main
     * queue turn, as UIKit runs them once a transition ends. [holding] keeps them back (a
     * presentation still running) until [release].
     */
    private class WindowPresenter(private val show: (UIViewController) -> UIWindow) : ModalPresenter {
        /** Presented modals, bottom first, with the controller each was presented from. */
        val presented = mutableListOf<Pair<UIViewController, UIViewController>>()
        val log = mutableListOf<String>()
        var holding = false
        private val held = mutableListOf<() -> Unit>()
        private val shown = mutableMapOf<UIViewController, UIWindow>()

        val top: UINavigationController? get() = presented.lastOrNull()?.second as UINavigationController?

        override fun canPresent(from: UIViewController): Boolean = from.viewIfLoaded?.window != null

        override fun present(from: UIViewController, modal: UIViewController, animated: Boolean, completion: () -> Unit): Boolean {
            // UIKit refuses to present twice from the same controller.
            if (presented.any { it.first == from }) return false
            presented += from to modal
            shown[modal] = show(modal)
            log += if (animated) "present" else "present without animation"
            finish(completion)
            return true
        }

        override fun dismiss(modal: UIViewController, animated: Boolean, completion: () -> Unit): Boolean {
            val index = presented.indexOfFirst { it.second == modal }
            if (index < 0) return false
            remove(index)
            log += if (animated) "dismiss" else "dismiss without animation"
            finish(completion)
            return true
        }

        /** What UIKit does when the user swipes the top sheet down: dismiss it, then tell its delegate. */
        fun swipeDownTop() {
            val modal = assertNotNull(top)
            val presentation = assertNotNull(modal.presentationController)
            val delegate = assertNotNull(presentation.delegate)
            assertEquals(true, delegate.presentationControllerShouldDismiss(presentation))
            delegate.presentationControllerWillDismiss(presentation)
            remove(presented.lastIndex)
            delegate.presentationControllerDidDismiss(presentation)
        }

        fun release() {
            holding = false
            val completions = held.toList()
            held.clear()
            completions.forEach { it() }
        }

        private fun remove(from: Int) {
            presented.drop(from).forEach { (_, modal) ->
                shown.remove(modal)?.let {
                    it.hidden = true
                    it.rootViewController = null
                }
            }
            while (presented.size > from) presented.removeLast()
        }

        private fun finish(completion: () -> Unit) {
            if (holding) held += completion else dispatch_async(dispatch_get_main_queue()) { completion() }
        }
    }

    private val sheet = nativeSheet(listOf(NativeSheetDetent.Medium, NativeSheetDetent.Large))

    private fun entry(key: String): NavEntry<String> = NavEntry(
        key,
        metadata = when {
            key.startsWith("sheet") -> sheet
            key.startsWith("cover") -> nativeFullScreenCover()
            else -> nativeScreen(title = key)
        },
    ) {}

    /** The app's back stacks: [own] (a tab or stack) and [shared] (NativeTabs' shared screens). */
    private val own = mutableListOf<String>()
    private val shared = mutableListOf<String>()
    private val calls = mutableListOf<String>()

    private fun ModalCoordinator.show(animated: Boolean = true, visible: Boolean = true) = update(
        entries = own.map(::entry),
        onBack = {
            calls += "own"
            own.removeLast()
        },
        shared = shared.map(::entry),
        onSharedBack = {
            calls += "shared"
            shared.removeLast()
        },
        animated = animated,
        visible = visible,
    )

    private fun chain(transitioning: () -> Boolean = { false }): ModalCoordinator =
        ModalCoordinator(UINavigationController(), ContentLeases(), isTransitioning = transitioning, presenter = presenter)
            .also { chain ->
                chains += chain
                window(chain.base.navigationController)
                awaitUIKit("the base stack must be on screen") { chain.base.navigationController.viewIfLoaded?.window != null }
            }

    /** Waits until no transition runs in the chain and the queued completions ran. */
    private fun ModalCoordinator.awaitIdle() {
        awaitUIKit("the chain must settle") { navigationControllers.all { it.transitionCoordinator == null } }
        spin(3)
        awaitUIKit("the chain must settle") { navigationControllers.all { it.transitionCoordinator == null } }
    }

    @Test
    fun aPresentedEntryOpensASheetWithItsOwnStackAndTheSameInputChangesNothing() {
        val chain = chain()
        own += "home"
        chain.show()
        chain.awaitIdle()
        own += listOf("sheet", "recipient")
        chain.show()
        chain.awaitIdle()

        val modal = assertIs<ModalNavigationController>(presenter.top)
        assertEquals(chain.base.navigationController, presenter.presented.single().first)
        assertEquals(UIModalPresentationPageSheet, modal.modalPresentationStyle)
        assertEquals(
            listOf(UISheetPresentationControllerDetentIdentifierMedium, UISheetPresentationControllerDetentIdentifierLarge),
            modal.sheetPresentationController!!.detents.map { (it as UISheetPresentationControllerDetent).identifier },
        )
        assertEquals(1, chain.base.navigationController.viewControllers.size)
        assertEquals(2, modal.viewControllers.size, "the entry after the sheet is pushed inside it")
        assertEquals(listOf("present"), presenter.log, "a sheet the app opens animates")

        chain.show()
        chain.awaitIdle()
        assertEquals(modal, presenter.top, "same input: the sheet stays")
        assertEquals(2, modal.viewControllers.size)
        assertEquals(listOf("present"), presenter.log)
        assertEquals(emptyList(), calls)
    }

    @Test
    fun aFullScreenCoverIsPresentedFullScreen() {
        val chain = chain()
        own += listOf("home", "cover")
        chain.show()
        chain.awaitIdle()
        assertEquals(UIModalPresentationFullScreen, assertIs<ModalNavigationController>(presenter.top).modalPresentationStyle)
        assertEquals(listOf("present without animation"), presenter.log, "the first pass (e.g. restored) does not animate")
    }

    @Test
    fun changedDetentsUpdateTheSheetInPlace() {
        val chain = chain()
        own += listOf("home", "sheet")
        chain.show()
        chain.awaitIdle()
        val modal = assertIs<ModalNavigationController>(presenter.top)

        chain.update(
            entries = listOf(entry("home"), NavEntry("sheet", metadata = nativeSheet()) {}),
            onBack = { calls += "own" },
        )
        chain.awaitIdle()
        assertEquals(modal, presenter.top, "only the detents changed: the sheet stays")
        assertEquals(
            listOf(UISheetPresentationControllerDetentIdentifierLarge),
            modal.sheetPresentationController!!.detents.map { (it as UISheetPresentationControllerDetent).identifier },
        )
        assertEquals(listOf("present without animation"), presenter.log)
    }

    @Test
    fun theAppRemovingTheSheetDismissesItWithoutCallbacks() {
        val chain = chain()
        own += listOf("home", "sheet")
        chain.show()
        chain.awaitIdle()

        own.removeLast()
        chain.show()
        chain.awaitIdle()
        assertNull(presenter.top)
        assertEquals(listOf("present without animation", "dismiss"), presenter.log)
        assertEquals(emptyList(), calls)
        assertEquals(listOf(chain.base.navigationController), chain.navigationControllers)
    }

    @Test
    fun aSheetSwipedDownReportsEachOfItsScreensTopFirst() {
        val chain = chain()
        own += listOf("home", "detail")
        shared += listOf("sheet", "recipient")
        chain.show()
        chain.awaitIdle()
        assertEquals(1, presenter.presented.size)

        presenter.swipeDownTop()
        assertEquals(listOf("shared", "shared"), calls)
        assertEquals(listOf("home", "detail"), own)
        assertEquals(emptyList(), shared)

        chain.show()
        chain.awaitIdle()
        assertNull(presenter.top, "the app's new back stack matches: nothing is presented again")
        assertEquals(2, chain.base.navigationController.viewControllers.size)
        assertEquals(listOf("present without animation"), presenter.log)
    }

    @Test
    fun aNativePopInsideTheSheetIsReportedOnce() {
        val chain = chain()
        own += listOf("home", "sheet", "recipient")
        chain.show()
        chain.awaitIdle()
        val modal = assertNotNull(presenter.top)

        modal.popViewControllerAnimated(false)
        modal.delegate!!.navigationController(modal, didShowViewController = modal.topViewController!!, animated = false)
        assertEquals(listOf("own"), calls)
        assertEquals(listOf("home", "sheet"), own)
        chain.show()
        chain.awaitIdle()
        assertEquals(1, modal.viewControllers.size, "the popped screen is not pushed again")
        assertEquals(modal, presenter.top)
    }

    @Test
    fun aNewerBackStackDuringTheSwipeWinsAndPresentsTheSheetAgain() {
        var transitioning = false
        val chain = chain { transitioning }
        own += listOf("home", "sheet")
        chain.show()
        chain.awaitIdle()

        // The app pushes inside the sheet while the user swipes it down.
        transitioning = true
        own += "recipient"
        chain.show()
        transitioning = false
        presenter.swipeDownTop()

        assertEquals(emptyList(), calls, "the UIKit dismissal must not cut the newer back stack")
        assertEquals(listOf("home", "sheet", "recipient"), own)
        chain.awaitIdle()
        val modal = assertIs<ModalNavigationController>(presenter.top)
        assertEquals(2, modal.viewControllers.size)
    }

    @Test
    fun aCoverReplacingTheSheetDuringTheSwipeKeepsTheSameEntry() {
        var transitioning = false
        val chain = chain { transitioning }
        own += listOf("home", "sheet")
        chain.show()
        chain.awaitIdle()

        transitioning = true
        chain.update(
            entries = listOf(entry("home"), NavEntry("sheet", metadata = nativeFullScreenCover()) {}),
            onBack = { calls += "own" },
        )
        transitioning = false
        presenter.swipeDownTop()
        chain.awaitIdle()

        assertEquals(emptyList(), calls)
        val cover = assertIs<ModalNavigationController>(presenter.top)
        assertEquals(UIModalPresentationFullScreen, cover.modalPresentationStyle)
    }

    @Test
    fun anUpdateDuringAPresentationWaitsForItsEnd() {
        val chain = chain()
        own += "home"
        chain.show()
        chain.awaitIdle()
        presenter.holding = true
        own += "sheet"
        chain.show()
        assertEquals(1, presenter.presented.size)

        // The app closes the sheet before it finished appearing.
        own.removeLast()
        chain.show()
        assertEquals(1, presenter.presented.size, "nothing starts while the presentation runs")
        presenter.release()
        chain.awaitIdle()
        assertNull(presenter.top)
        assertEquals(listOf("present", "dismiss"), presenter.log)
        assertEquals(emptyList(), calls)
    }

    @Test
    fun aModalOverAModalAndRemovingTheLowerOneDismissesBoth() {
        val chain = chain()
        own += "home"
        chain.show()
        chain.awaitIdle()
        own += listOf("sheet", "detail", "cover")
        chain.show()
        chain.awaitIdle()
        assertEquals(2, presenter.presented.size)
        val (lower, upper) = presenter.presented
        assertEquals(chain.base.navigationController, lower.first)
        assertEquals(lower.second, upper.first, "the cover is presented over the sheet")
        assertEquals(2, (lower.second as UINavigationController).viewControllers.size)
        assertEquals(UIModalPresentationFullScreen, upper.second.modalPresentationStyle)
        assertEquals(
            listOf("present without animation", "present"),
            presenter.log,
            "the covered sheet appears without animation, the top modal animates",
        )

        own.removeAll(listOf("sheet", "detail", "cover"))
        chain.show()
        chain.awaitIdle()
        assertNull(presenter.top)
        assertEquals("dismiss", presenter.log.last())
        assertEquals(3, presenter.log.size, "one dismissal removes both")
        assertEquals(emptyList(), calls)
    }

    @Test
    fun replacingTheSheetDismissesItThenPresentsTheNewOne() {
        val chain = chain()
        own += listOf("home", "sheet-a")
        chain.show()
        chain.awaitIdle()
        val first = presenter.top

        own[1] = "sheet-b"
        chain.show()
        chain.awaitIdle()
        val second = assertIs<ModalNavigationController>(presenter.top)
        assertTrue(first != second)
        assertEquals(1, second.viewControllers.size)
        assertEquals(listOf("present without animation", "dismiss", "present"), presenter.log)
        assertEquals(emptyList(), calls)
    }

    @Test
    fun anInvisibleChainKeepsItsModalsAsEntriesAndPresentsThemOnceVisible() {
        val chain = chain()
        own += listOf("home", "sheet")
        chain.show()
        chain.awaitIdle()

        // Another tab is selected: the sheet leaves without a callback.
        chain.show(animated = false, visible = false)
        chain.awaitIdle()
        assertNull(presenter.top)

        chain.show(animated = false, visible = true)
        chain.awaitIdle()
        assertNotNull(presenter.top)
        assertEquals(
            listOf("present without animation", "dismiss without animation", "present without animation"),
            presenter.log,
        )
        assertEquals(emptyList(), calls)
    }

    @Test
    fun disposeDismissesWithoutCallbacks() {
        val chain = chain()
        own += listOf("home", "sheet")
        chain.show()
        chain.awaitIdle()
        chain.dispose()
        spin(3)
        assertNull(presenter.top)
        assertEquals("dismiss without animation", presenter.log.last())
        assertEquals(emptyList(), calls)
    }

    private class BackHandler(back: Boolean, forward: Boolean = false) :
        NavigationEventHandler<NavigationEventInfo>(NavigationEventInfo.None, back, forward) {
        val events = mutableListOf<String>()

        override fun onBackStarted(event: NavigationEvent) { events += "started" }
        override fun onBackCancelled() { events += "cancelled" }
        override fun onBackCompleted() { events += "completed" }
    }

    @Test
    fun aBackHandlerHoldsTheSheetAndReceivesBack() {
        val chain = chain()
        own += listOf("home", "sheet")
        chain.show()
        chain.awaitIdle()
        val modal = assertNotNull(presenter.top)
        val top = assertIs<ComposeScreenController>(modal.topViewController)
        val presentation = assertNotNull(modal.presentationController)
        val delegate = assertNotNull(presentation.delegate)

        assertEquals(true, delegate.presentationControllerShouldDismiss(presentation), "no handler: the sheet may close")

        val forwardOnly = BackHandler(back = false, forward = true)
        top.backHandling.dispatcher.addHandler(forwardOnly)
        assertEquals(true, delegate.presentationControllerShouldDismiss(presentation), "a forward-only handler does not hold the sheet")
        assertEquals(emptyList(), forwardOnly.events)

        val guard = BackHandler(back = true)
        top.backHandling.dispatcher.addHandler(guard)
        assertEquals(false, delegate.presentationControllerShouldDismiss(presentation))
        delegate.presentationControllerDidAttemptToDismiss(presentation)
        assertEquals(listOf("started", "cancelled", "completed"), guard.events)
        assertEquals(modal, presenter.top)
        assertEquals(emptyList(), calls)
    }

    @Test
    fun theRootTintReachesModals() {
        val backStack = mutableStateListOf("home")
        val root = NativeNavigationRootController(
            content = {
                NativeNavigationTint(Color.Red) {
                    NativeStack(backStack, {}, emptyList(), ::entry) {}
                }
            },
            restoredState = null,
            stateVersion = 0,
            modalPresenter = presenter,
        )
        window(root)
        spin()
        backStack += "sheet"
        Snapshot.sendApplyNotifications()
        awaitUIKit("the sheet must be presented") { presenter.top != null }
        val modal = assertIs<ModalNavigationController>(presenter.top)
        val red = UIColor(red = 1.0, green = 0.0, blue = 0.0, alpha = 1.0)
        assertEquals(red, modal.view.tintColor)
        assertEquals(red, modal.navigationBar.tintColor)
    }

    @Test
    fun aRestoredSheetIsPresentedOnceTheRootIsOnScreen() {
        val root = NativeNavigationRootController(
            content = { NativeStack(listOf("home", "sheet", "recipient"), entryProvider = ::entry) {} },
            restoredState = null,
            stateVersion = 0,
            modalPresenter = presenter,
        )
        root.loadViewIfNeeded()
        val base = assertIs<UINavigationController>(root.childViewControllers.single())
        spin(3)
        assertNull(presenter.top, "nothing can be presented off screen")
        window(root)
        awaitUIKit("the sheet must be presented once on screen") { presenter.top != null }
        assertEquals(2, assertNotNull(presenter.top).viewControllers.size)
        assertEquals(1, base.viewControllers.size)
        assertEquals(listOf("present without animation"), presenter.log)
    }

    @Test
    fun onlyTheSelectedTabPresentsItsSheet() {
        val selected = mutableIntStateOf(0)
        val home = mutableStateListOf("home", "hidden")
        val root = NativeNavigationRootController(
            content = {
                NativeTabs(
                    tabs = listOf(NativeTab("Home", "house", home), NativeTab("Settings", "gearshape", listOf("settings"))),
                    selectedTab = selected.intValue,
                    onTabSelected = { selected.intValue = it },
                    entryProvider = { key ->
                        if (key == "hidden") NavEntry(key, metadata = nativeScreen(title = key, hidesTabBar = true)) {}
                        else entry(key)
                    },
                ) {}
            },
            restoredState = null,
            stateVersion = 0,
            modalPresenter = presenter,
        )
        window(root)
        val tabs = assertIs<UITabBarController>(root.childViewControllers.single())
        awaitUIKit("the pushed screen hides the tab bar") { tabs.tabBarHidden }
        home += "sheet"
        Snapshot.sendApplyNotifications()
        val base = assertIs<UINavigationController>(tabs.selectedViewController)
        awaitUIKit("the sheet must be presented") { presenter.top != null }
        assertEquals(base, presenter.presented.single().first)
        spin()
        assertTrue(tabs.tabBarHidden, "the sheet's screen must not show the tab bar again")

        // Selecting another tab dismisses the sheet; selecting this one presents it again.
        selected.intValue = 1
        Snapshot.sendApplyNotifications()
        awaitUIKit("the sheet must leave with its tab") { presenter.top == null }
        selected.intValue = 0
        Snapshot.sendApplyNotifications()
        awaitUIKit("the sheet must come back with its tab") { presenter.top != null }
        assertEquals(listOf("present", "dismiss without animation", "present without animation"), presenter.log)
        assertEquals(listOf("home", "hidden", "sheet"), home.toList())
    }

    @Test
    fun aSheetComesBackWithoutAnimationWhenTheUserSelectsItsTab() {
        val selected = mutableIntStateOf(0)
        val home = mutableStateListOf("home")
        val root = NativeNavigationRootController(
            content = {
                NativeTabs(
                    tabs = listOf(NativeTab("Home", "house", home), NativeTab("Settings", "gearshape", listOf("settings"))),
                    selectedTab = selected.intValue,
                    onTabSelected = { selected.intValue = it },
                    entryProvider = ::entry,
                ) {}
            },
            restoredState = null,
            stateVersion = 0,
            modalPresenter = presenter,
        )
        window(root)
        val tabs = assertIs<UITabBarController>(root.childViewControllers.single())
        spin()
        home += "sheet"
        Snapshot.sendApplyNotifications()
        val base = assertIs<UINavigationController>(tabs.selectedViewController)
        awaitUIKit("the sheet must be presented") { presenter.top != null }
        selected.intValue = 1
        Snapshot.sendApplyNotifications()
        awaitUIKit("the sheet must leave with its tab") { presenter.top == null }
        spin()

        // A user's tap: UIKit selects the tab first, then the app's state follows (onTabSelected).
        tabs.selectedViewController = base
        selected.intValue = 0
        Snapshot.sendApplyNotifications()
        awaitUIKit("the sheet must come back with its tab") { presenter.top != null }
        assertEquals(listOf("present", "dismiss without animation", "present without animation"), presenter.log)
    }
}
