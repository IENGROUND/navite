package zone.ien.navite

/*
 * Pure rules behind modal presentation on iOS (docs/architecture.md 6.11), kept free of UIKit so
 * commonTest covers them.
 */

/**
 * Where each native stack of a back stack starts: index 0 (the stack itself), then every later
 * entry with a [NativePresentation], which starts a modal. A presentation on the first entry is
 * ignored: nothing is under it. Empty for an empty back stack.
 */
internal fun modalStarts(presentations: List<NativePresentation?>): List<Int> {
    if (presentations.isEmpty()) return emptyList()
    return listOf(0) + presentations.indices.filter { it > 0 && presentations[it] != null }
}

/**
 * Identity of a presented modal: the content key of its first entry and whether it covers the
 * full screen. Equal keys keep the modal on screen (its stack is then diffed like any other);
 * only the sheet's detents may change in place.
 */
internal data class ModalKey(val contentKey: Any, val fullScreen: Boolean)

internal fun modalKey(contentKey: Any, presentation: NativePresentation): ModalKey =
    ModalKey(contentKey, presentation is NativePresentation.FullScreenCover)

/** How many of the [current] modals (bottom first) stay on screen to show [target]. */
internal fun keptModals(current: List<ModalKey>, target: List<ModalKey>): Int {
    var keep = 0
    while (keep < current.size && keep < target.size && current[keep] == target[keep]) keep++
    return keep
}

/** A screen as shown or targeted: its content key, and whether it is one of [NativeTabs]' shared screens. */
internal data class ScreenKey(val contentKey: Any, val shared: Boolean)

/**
 * UIKit removed the screens of [shown] after the first [remaining] by itself (back button, edge
 * swipe, tab re-tap, a sheet swiped down). Returns the app callbacks to call, top first: `true`
 * for `onSharedBack`, `false` for the stack's `onBack`.
 *
 * Empty when the app's back stack changed since UIKit showed those screens ([target] differs from
 * [shown]): the newer Kotlin state wins, and the UIKit removal must not cut it again.
 */
internal fun nativeRemovals(shown: List<ScreenKey>, target: List<ScreenKey>, remaining: Int): List<Boolean> {
    if (shown != target || remaining >= shown.size) return emptyList()
    return shown.drop(remaining).asReversed().map { it.shared }
}
