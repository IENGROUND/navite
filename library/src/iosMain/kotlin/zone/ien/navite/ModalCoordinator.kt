@file:Suppress("DEPRECATION")

package zone.ien.navite

import androidx.compose.runtime.State
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.SystemTheme
import androidx.navigation3.runtime.NavEntry
import platform.Foundation.NSLog
import platform.UIKit.UIAdaptivePresentationControllerDelegateProtocol
import platform.UIKit.UIColor
import platform.UIKit.UIModalPresentationFullScreen
import platform.UIKit.UIModalPresentationPageSheet
import platform.UIKit.UINavigationController
import platform.UIKit.UIPresentationController
import platform.UIKit.UISheetPresentationControllerDetent
import platform.UIKit.UIViewController
import platform.UIKit.presentationController
import platform.UIKit.sheetPresentationController
import platform.UIKit.transitionCoordinator
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * One stack of the app's navigation ([NativeStack], or one tab of [NativeTabs]) together with the
 * modals its entries present (docs/architecture.md 6.11).
 *
 * The target entries are split where an entry has a [NativePresentation] ([modalStarts]): the
 * first part is [base], every later part a modal with its own `UINavigationController`, presented
 * over the part before it. Each part is a [StackCoordinator], so pushes and pops inside a modal
 * follow the usual rules (6.6).
 *
 * - Kotlin → UIKit: modals whose first entry and kind stay are kept ([keptModals]); the others
 *   are dismissed first, then new ones are presented. One UIKit transition runs at a time: what
 *   arrives meanwhile is applied when it ends. Stacks a new modal covers change without animation.
 *   An app-driven dismissal is not reported back.
 * - UIKit → Kotlin: a sheet swiped down reports one callback per screen of the sheet, top first,
 *   once dismissed (`presentationControllerDidDismiss`). A cancelled swipe reports nothing. When
 *   the app's back stack changed in the meantime, the newer state wins ([nativeRemovals]).
 * - Only a visible chain presents: an unselected tab keeps its modals as entries and presents
 *   them again (without animation) once selected.
 */
internal class ModalCoordinator(
    navigationController: UINavigationController,
    private val leases: ContentLeases,
    private val titleImages: TitleImages = TitleImages(),
    private val systemTheme: State<SystemTheme>? = null,
    /** Called for each new modal's navigation controller (e.g. to apply the navigation tint). */
    private val onModalCreated: (ModalNavigationController) -> Unit = {},
    /** Another transition to wait for (tests); the chain's own are always waited for. */
    private val isTransitioning: () -> Boolean = { false },
    private val presenter: ModalPresenter = UIKitModalPresenter,
) {
    val base = StackCoordinator(navigationController, leases, titleImages, systemTheme = systemTheme)

    /** Presented modals, bottom first. */
    private var modals: List<Modal> = emptyList()

    private var target: List<NavEntry<*>> = emptyList()

    /** Index in [target] where [NativeTabs]' shared screens start. */
    private var sharedFrom = 0
    private var onBack: () -> Unit = {}
    private var onSharedBack: () -> Unit = {}
    private var animated = true
    private var visible = true

    /** A first pass completed: later presentations animate (the first one, e.g. restored, does not). */
    private var initialized = false

    /** The last target applied completely, including how each screen was presented. */
    private var applied: TargetState? = null

    /** A present or dismiss this coordinator started is running. */
    private var presentationInFlight = false

    /** The user is swiping a sheet down (between `willDismiss` and its end). */
    private var nativeDismissal = false
    private var waitingForTransition = false
    private var applying = false
    private var applyAgain = false
    private var disposed = false

    /** The base stack, then every presented modal's. */
    val navigationControllers: List<UINavigationController>
        get() = listOf(base.navigationController) + modals.map { it.navigation }

    private val stacks: List<StackCoordinator> get() = listOf(base) + modals.map { it.stack }

    private val presentationDelegate = object : NSObject(), UIAdaptivePresentationControllerDelegateProtocol {
        override fun presentationControllerShouldDismiss(presentationController: UIPresentationController): Boolean {
            val top = modalOf(presentationController)?.navigation?.topViewController as? ComposeScreenController
            return top?.backHandling?.takesDismissal() != true
        }

        override fun presentationControllerDidAttemptToDismiss(presentationController: UIPresentationController) {
            val top = modalOf(presentationController)?.navigation?.topViewController as? ComposeScreenController
            top?.backHandling?.dispatchBack()
        }

        override fun presentationControllerWillDismiss(presentationController: UIPresentationController) {
            if (modalOf(presentationController) == null) return
            nativeDismissal = true
            val coordinator = presentationController.presentedViewController.transitionCoordinator
            val observed = coordinator?.animateAlongsideTransition(animation = null) { context ->
                // A completed dismissal is handled by presentationControllerDidDismiss.
                if (context?.isCancelled() == true) {
                    nativeDismissal = false
                    scheduleApply()
                }
            } == true
            if (!observed) nativeDismissal = false
        }

        override fun presentationControllerDidDismiss(presentationController: UIPresentationController) {
            nativeDismissal = false
            val index = modals.indexOfFirst { it.navigation == presentationController.presentedViewController }
            if (index >= 0) onNativeDismissal(index)
        }
    }

    init {
        wire(base)
    }

    private fun wire(stack: StackCoordinator) {
        // Only the top stack of the target can pop by itself, and only while no newer target waits.
        stack.hasPendingElsewhere = {
            targetState() != applied || stack !== stacks.last() || segments().size != stacks.size
        }
        stack.onNativePop = { remaining -> trimAfterNativePop(stack, remaining) }
        stack.onSettled = { apply() }
    }

    /**
     * Shows [entries] followed by [shared], split into the base stack and the modals they present.
     * [animated] is `false` for a stack that is not on screen; [visible] is `false` for an
     * unselected tab, whose modals are then not presented.
     */
    fun update(
        entries: List<NavEntry<*>>,
        onBack: () -> Unit,
        shared: List<NavEntry<*>> = emptyList(),
        onSharedBack: () -> Unit = {},
        animated: Boolean = true,
        visible: Boolean = true,
    ) {
        target = entries + shared // a copy: the stacks keep views of it
        sharedFrom = entries.size
        this.onBack = onBack
        this.onSharedBack = onSharedBack
        this.animated = animated
        // A chain shown again (its tab selected) shows its modals as they were: without animation.
        if (visible && !this.visible) initialized = false
        this.visible = visible
        apply()
    }

    /** Applies the target again, e.g. once the base stack is on screen and can present. */
    fun reapply() = apply()

    /**
     * The chain left the app's navigation (replaced root, rebuilt tabs): its modals are dismissed
     * without animation and every screen's content leaves composition. Nothing is reported.
     */
    fun dispose() {
        disposed = true
        modals.firstOrNull()?.let { presenter.dismiss(it.navigation, animated = false) {} }
        modals.forEach { it.stack.dispose() }
        modals = emptyList()
        base.dispose()
    }

    private fun apply() {
        if (applying) {
            applyAgain = true
            return
        }
        applying = true
        try {
            do {
                applyAgain = false
                applyOnce()
            } while (applyAgain && !disposed)
        } finally {
            applying = false
        }
    }

    private fun scheduleApply() {
        dispatch_async(dispatch_get_main_queue()) { apply() }
    }

    private fun applyOnce() {
        if (disposed || target.isEmpty() || isBusy()) return
        val segments = segments()
        val wanted = if (visible) segments.drop(1) else emptyList()
        val wantedKeys = wanted.map { modalKey(target[it.start].contentKey, it.presentation!!) }
        val animate = initialized && animated
        val keep = keptModals(modals.map { it.key }, wantedKeys)
        if (keep < modals.size) {
            // Everything else follows once the dismissal ends.
            dismiss(from = keep, animated = animate)
            return
        }
        val presenting = wanted.size > modals.size
        forward(base, segments.first(), animated = animate && !presenting && modals.isEmpty())
        modals.forEachIndexed { index, modal ->
            modal.update(wanted[index].presentation!!, animate)
            forward(modal.stack, wanted[index], animated = animate && !presenting && index == modals.lastIndex)
        }
        if (presenting) {
            val from: UIViewController = modals.lastOrNull()?.navigation ?: base.navigationController
            // Presented once the stack is on screen (reapply).
            if (!presenter.canPresent(from)) return
            val segment = wanted[modals.size]
            val modal = Modal(wantedKeys[modals.size], segment.presentation!!)
            forward(modal.stack, segment, animated = false)
            present(modal, from, animated = animate && modals.size + 1 == wanted.size)
            return
        }
        applied = targetState()
        initialized = true
    }

    /**
     * Whether a transition runs in the chain. Its end applies the target again: a stack's `didShow`,
     * a present or dismiss completion, or the transition coordinator's completion.
     */
    private fun isBusy(): Boolean {
        if (presentationInFlight || nativeDismissal || isTransitioning()) return true
        val coordinator = stacks.firstNotNullOfOrNull { it.navigationController.transitionCoordinator } ?: return false
        if (!waitingForTransition) {
            waitingForTransition = true
            val queued = coordinator.animateAlongsideTransition(animation = null) { _ ->
                waitingForTransition = false
                scheduleApply()
            }
            if (!queued) {
                waitingForTransition = false
                scheduleApply()
            }
        }
        return true
    }

    private fun present(modal: Modal, from: UIViewController, animated: Boolean) {
        modals = modals + modal
        presentationInFlight = true
        val started = presenter.present(from, modal.navigation, animated) {
            presentationInFlight = false
            scheduleApply()
        }
        if (!started) {
            // UIKit refused (e.g. the presenter is already presenting something else). The next
            // update tries again.
            NSLog("zone.ien.navite: could not present ${modal.key.contentKey}".replace("%", "%%"))
            presentationInFlight = false
            modals = modals - modal
            modal.stack.dispose()
        }
    }

    /** Dismisses [modals] from [from] up. App-driven: nothing is reported. */
    private fun dismiss(from: Int, animated: Boolean) {
        val removed = modals.drop(from)
        modals = modals.take(from)
        presentationInFlight = true
        val started = presenter.dismiss(removed.first().navigation, animated) {
            presentationInFlight = false
            // Their content stays during the animation, then leaves composition.
            removed.forEach { it.stack.dispose() }
            scheduleApply()
        }
        if (!started) {
            presentationInFlight = false
            removed.forEach { it.stack.dispose() }
            applyAgain = true
        }
    }

    /** UIKit dismissed the modal at [index] by itself (a sheet swiped down). */
    private fun onNativeDismissal(index: Int) {
        val shown = stacks.flatMap { it.shownKeys }
        val remaining = stacks.take(index + 1).sumOf { it.size }
        val current = targetState()
        val removals = if (current == applied) nativeRemovals(shown, current.screens, remaining) else emptyList()
        val removed = modals.drop(index)
        modals = modals.take(index)
        removed.forEach { it.stack.dispose() }
        if (removals.isNotEmpty()) {
            target = target.take(remaining)
            sharedFrom = minOf(sharedFrom, remaining)
            applied = targetState()
            removals.forEach { shared -> if (shared) onSharedBack() else onBack() }
            Snapshot.sendApplyNotifications()
        }
        // Apply the newer back stack (e.g. present the sheet again) if the removal was not reported.
        apply()
    }

    /** [stack] reports a UIKit pop: the back stack ends [remaining] screens into that stack. */
    private fun trimAfterNativePop(stack: StackCoordinator, remaining: Int) {
        val index = stacks.indexOf(stack)
        if (index < 0) return
        val size = stacks.take(index).sumOf { it.size } + remaining
        target = target.take(size)
        sharedFrom = minOf(sharedFrom, size)
        applied = targetState()
    }

    private data class TargetState(val screens: List<ScreenKey>, val presentations: List<NativePresentation?>)

    private fun targetState(): TargetState = TargetState(
        screens = target.mapIndexed { index, entry -> ScreenKey(entry.contentKey, index >= sharedFrom) },
        presentations = target.drop(1).map { it.nativePresentation },
    )

    private class Segment(val start: Int, val end: Int, val presentation: NativePresentation?)

    private fun segments(): List<Segment> {
        val starts = modalStarts(target.map { it.nativePresentation })
        return starts.mapIndexed { index, start ->
            Segment(start, starts.getOrElse(index + 1) { target.size }, target[start].nativePresentation.takeIf { index > 0 })
        }
    }

    private fun forward(stack: StackCoordinator, segment: Segment, animated: Boolean) {
        val sharedStart = sharedFrom.coerceIn(segment.start, segment.end)
        stack.update(
            entries = target.subList(segment.start, sharedStart),
            onBack = onBack,
            shared = target.subList(sharedStart, segment.end),
            onSharedBack = onSharedBack,
            animated = animated,
        )
    }

    private fun modalOf(presentationController: UIPresentationController): Modal? =
        modals.firstOrNull { it.navigation == presentationController.presentedViewController }

    /** One presented modal: its own navigation controller and stack. */
    private inner class Modal(val key: ModalKey, private var presentation: NativePresentation) {
        val navigation = ModalNavigationController()
        val stack = StackCoordinator(navigation, leases, titleImages, systemTheme = systemTheme)

        init {
            wire(stack)
            navigation.modalPresentationStyle = when (presentation) {
                is NativePresentation.Sheet -> UIModalPresentationPageSheet
                NativePresentation.FullScreenCover -> UIModalPresentationFullScreen
            }
            (presentation as? NativePresentation.Sheet)?.let { sheet ->
                navigation.sheetPresentationController?.detents = sheet.detents.map(::uiDetent)
            }
            // Set after the style: the presentation controller is made for it. Weak: this
            // coordinator keeps the delegate.
            navigation.presentationController?.delegate = presentationDelegate
            onModalCreated(navigation)
        }

        /** Only a sheet's detents change in place (other changes make another [ModalKey]). */
        fun update(next: NativePresentation, animated: Boolean) {
            if (next == presentation) return
            presentation = next
            val sheet = next as? NativePresentation.Sheet ?: return
            val controller = navigation.sheetPresentationController ?: return
            val detents = sheet.detents.map(::uiDetent)
            if (animated) controller.animateChanges { controller.detents = detents } else controller.detents = detents
        }
    }
}

/**
 * How [ModalCoordinator] presents and dismisses: [UIKitModalPresenter], or a fake in tests (a test
 * process without an app scene never finishes a UIKit presentation).
 */
internal interface ModalPresenter {
    /** Whether [from] can present now (it is on screen). */
    fun canPresent(from: UIViewController): Boolean

    /** Presents [modal] over [from]. Returns false when UIKit refused; [completion] then never runs. */
    fun present(from: UIViewController, modal: UIViewController, animated: Boolean, completion: () -> Unit): Boolean

    /** Dismisses [modal] and every modal above it. Returns false when [modal] is not presented. */
    fun dismiss(modal: UIViewController, animated: Boolean, completion: () -> Unit): Boolean
}

internal object UIKitModalPresenter : ModalPresenter {
    override fun canPresent(from: UIViewController): Boolean = from.viewIfLoaded?.window != null

    override fun present(from: UIViewController, modal: UIViewController, animated: Boolean, completion: () -> Unit): Boolean {
        from.presentViewController(modal, animated) { completion() }
        return modal.presentingViewController != null
    }

    override fun dismiss(modal: UIViewController, animated: Boolean, completion: () -> Unit): Boolean {
        // The presenting controller dismisses the modal and every modal above it (the modal itself
        // would only dismiss what it presents).
        val presenting = modal.presentingViewController ?: return false
        presenting.dismissViewControllerAnimated(animated) { completion() }
        return true
    }
}

private fun uiDetent(detent: NativeSheetDetent): UISheetPresentationControllerDetent = when (detent) {
    NativeSheetDetent.Medium -> UISheetPresentationControllerDetent.mediumDetent()
    NativeSheetDetent.Large -> UISheetPresentationControllerDetent.largeDetent()
}

/**
 * The navigation controller of a modal [ModalCoordinator] presents. Screens below one are covered
 * ([isCoveredByModal]). Presented controllers do not inherit the root's tint, so it carries the
 * navigation tint itself.
 */
internal class ModalNavigationController : UINavigationController(nibName = null, bundle = null) {
    var navigationTint: UIColor? = null
        set(value) {
            field = value
            applyTint()
        }

    override fun viewDidLoad() {
        super.viewDidLoad()
        applyTint()
    }

    private fun applyTint() {
        val tint = navigationTint ?: return
        viewIfLoaded?.let { if (it.tintColor != tint) it.tintColor = tint }
        if (navigationBar.tintColor != tint) navigationBar.tintColor = tint
        if (toolbar.tintColor != tint) toolbar.tintColor = tint
    }
}

/**
 * Whether a modal of [ModalCoordinator] is presented over this controller (by it or one of its
 * ancestors). A search controller the screen presents does not count.
 */
internal val UIViewController.isCoveredByModal: Boolean
    get() {
        var presented = presentedViewController
        while (presented != null) {
            if (presented is ModalNavigationController && !presented.isBeingDismissed()) return true
            presented = presented.presentedViewController
        }
        return false
    }
