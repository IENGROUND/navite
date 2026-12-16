package zone.ien.navite

import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.get
import androidx.navigation3.runtime.metadata

/**
 * How an entry is shown when it is not pushed: as a modal over the screens before it. Declared in
 * the entry's metadata with [nativeSheet] or [nativeFullScreenCover], read with
 * [NavEntry.nativePresentation].
 *
 * A presented entry starts a modal with its own navigation stack: the entries after it (without a
 * presentation) are pushed inside that modal, and the next presented entry is a modal over it.
 * For `[Home, Detail, Compose (sheet), Recipient]`, Home and Detail are in the stack and Compose
 * and Recipient in the sheet. A presentation on the first entry of a stack is ignored.
 */
public sealed class NativePresentation {
    /**
     * A sheet (iOS: `UIModalPresentationPageSheet` with `UISheetPresentationController`). The user
     * can swipe it down to close it, reported as one `onBack` per entry of the sheet.
     *
     * @property detents heights the sheet can rest at, smallest first. It opens at the first one.
     */
    public class Sheet internal constructor(public val detents: List<NativeSheetDetent>) : NativePresentation() {
        override fun equals(other: Any?): Boolean = other is Sheet && other.detents == detents
        override fun hashCode(): Int = detents.hashCode()
        override fun toString(): String = "Sheet(detents=$detents)"
    }

    /**
     * A full-screen cover (iOS: `UIModalPresentationFullScreen`). It cannot be swiped away: the
     * screen offers its own way out, e.g. a close button in [NativeBarItems] that pops the entry.
     */
    public data object FullScreenCover : NativePresentation()
}

/** A height a [NativePresentation.Sheet] can rest at. */
public enum class NativeSheetDetent {
    /** About half the screen height (iOS: `UISheetPresentationControllerDetent.mediumDetent`). */
    Medium,

    /** The full sheet height (iOS: `UISheetPresentationControllerDetent.largeDetent`). */
    Large,
}

/**
 * Shows the entry as a sheet over the screens before it instead of pushing it ([NativePresentation]).
 * Combine it with [nativeScreen]: `metadata = nativeScreen(title = "New Message") + nativeSheet()`.
 *
 * - **iOS**: a page sheet with its own `UINavigationController`. Swiping it down pops its entries
 *   (cancelling the swipe keeps them); removing the entry from the back stack dismisses it. While
 *   the top screen of the sheet has a back handler (`NavigationBackHandler` with back enabled),
 *   swiping it down is held back and the handler receives back instead.
 * - **Other platforms**: [NavEntry.nativePresentation] hands it to the app, e.g. to a `SceneStrategy`
 *   of its `NavDisplay` that shows the entry in a bottom sheet. The library draws nothing.
 *
 * @param detents heights the sheet can rest at (at least one). It opens at the smallest.
 */
public fun nativeSheet(detents: List<NativeSheetDetent> = listOf(NativeSheetDetent.Large)): Map<String, Any> {
    require(detents.isNotEmpty()) { "nativeSheet needs at least one detent" }
    return metadata { put(NativePresentationKey, NativePresentation.Sheet(detents.distinct().sorted())) }
}

/**
 * Shows the entry as a full-screen cover over the screens before it instead of pushing it
 * ([NativePresentation]). Combine it with [nativeScreen]:
 * `metadata = nativeScreen(title = "Welcome") + nativeFullScreenCover()`.
 *
 * - **iOS**: a full-screen modal with its own `UINavigationController`. It cannot be swiped away:
 *   remove the entry from the back stack to dismiss it (e.g. from a close button).
 * - **Other platforms**: [NavEntry.nativePresentation] hands it to the app's own UI.
 */
public fun nativeFullScreenCover(): Map<String, Any> =
    metadata { put(NativePresentationKey, NativePresentation.FullScreenCover) }

/** How the entry is presented ([nativeSheet], [nativeFullScreenCover]), or `null` when it is pushed. */
public val NavEntry<*>.nativePresentation: NativePresentation? get() = metadata[NativePresentationKey]

// Metadata maps are keyed by toString(): keep the name namespaced.
private object NativePresentationKey : NavMetadataKey<NativePresentation> {
    override fun toString(): String = "zone.ien.navite.presentation"
}
