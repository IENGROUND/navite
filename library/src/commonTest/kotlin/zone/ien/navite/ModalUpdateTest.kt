package zone.ien.navite

import androidx.navigation3.runtime.NavEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ModalUpdateTest {
    private val sheet = NativePresentation.Sheet(listOf(NativeSheetDetent.Large))
    private val cover = NativePresentation.FullScreenCover

    @Test
    fun presentedEntriesStartModalsAndLaterEntriesArePushedInside() {
        // [Home, Detail, Compose (sheet), Recipient, Pick (cover)]
        assertEquals(listOf(0, 2, 4), modalStarts(listOf(null, null, sheet, null, cover)))
    }

    @Test
    fun aPresentationOnTheFirstEntryIsIgnored() {
        assertEquals(listOf(0), modalStarts(listOf(sheet, null)))
        assertEquals(listOf(0, 1), modalStarts(listOf(cover, sheet)))
    }

    @Test
    fun anEmptyBackStackHasNoStack() {
        assertEquals(emptyList(), modalStarts(emptyList()))
    }

    @Test
    fun modalsStayWhileTheirFirstEntryAndKindStay() {
        val compose = modalKey("compose", sheet)
        val pick = modalKey("pick", cover)
        assertEquals(2, keptModals(listOf(compose, pick), listOf(compose, pick)))
        assertEquals(1, keptModals(listOf(compose, pick), listOf(compose)))
        assertEquals(1, keptModals(listOf(compose), listOf(compose, pick)))
        assertEquals(0, keptModals(listOf(compose), listOf(modalKey("other", sheet))))
        assertEquals(0, keptModals(emptyList(), listOf(compose)))
    }

    @Test
    fun detentsChangeInPlaceButSheetAndCoverAreDifferentModals() {
        val medium = NativePresentation.Sheet(listOf(NativeSheetDetent.Medium, NativeSheetDetent.Large))
        assertEquals(modalKey("compose", sheet), modalKey("compose", medium))
        assertEquals(0, keptModals(listOf(modalKey("compose", sheet)), listOf(modalKey("compose", cover))))
    }

    private fun keys(vararg keys: String, sharedFrom: Int = keys.size) =
        keys.mapIndexed { index, key -> ScreenKey(key, index >= sharedFrom) }

    @Test
    fun nativeRemovalsAreReportedTopFirstToTheirStack() {
        val shown = keys("home", "detail", "profile", "edit", sharedFrom = 2)
        assertEquals(listOf(true, true, false), nativeRemovals(shown, shown, remaining = 1))
        assertEquals(listOf(true), nativeRemovals(shown, shown, remaining = 3))
    }

    @Test
    fun aNewerKotlinBackStackWinsOverTheNativeRemoval() {
        val shown = keys("home", "compose", "recipient")
        // The app pushed while the sheet was being swiped down.
        assertEquals(emptyList(), nativeRemovals(shown, keys("home", "compose", "recipient", "more"), remaining = 1))
        // The app already removed the sheet itself.
        assertEquals(emptyList(), nativeRemovals(shown, keys("home"), remaining = 1))
        // The shared boundary moved.
        assertEquals(emptyList(), nativeRemovals(shown, keys("home", "compose", "recipient", sharedFrom = 1), remaining = 1))
    }

    @Test
    fun nothingRemovedReportsNothing() {
        val shown = keys("home", "compose")
        assertEquals(emptyList(), nativeRemovals(shown, shown, remaining = 2))
    }

    @Test
    fun presentationMetadataIsReadableEverywhere() {
        val compose = NavEntry("compose", metadata = nativeScreen(title = "New") + nativeSheet(
            listOf(NativeSheetDetent.Large, NativeSheetDetent.Medium, NativeSheetDetent.Large),
        )) {}
        // Smallest first, without duplicates, as UIKit expects.
        assertEquals(NativePresentation.Sheet(listOf(NativeSheetDetent.Medium, NativeSheetDetent.Large)), compose.nativePresentation)
        assertEquals("New", compose.nativeTitle)
        assertEquals(listOf(NativeSheetDetent.Large), (NavEntry("a", metadata = nativeSheet()) {}.nativePresentation as NativePresentation.Sheet).detents)
        assertEquals(NativePresentation.FullScreenCover, NavEntry("b", metadata = nativeFullScreenCover()) {}.nativePresentation)
        assertNull(NavEntry("c", metadata = nativeScreen(title = "Pushed")) {}.nativePresentation)
        assertFailsWith<IllegalArgumentException> { nativeSheet(emptyList()) }
    }
}
