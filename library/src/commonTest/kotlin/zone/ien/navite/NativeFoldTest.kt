package zone.ien.navite

import androidx.compose.ui.geometry.Rect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NativeFoldTest {

    /** The division region of the iPhone Duo's inner display (27.3), in points. */
    private fun duoFold(active: Boolean) = ReservedRegion(
        left = 455.5, top = 0.0, right = 495.5, bottom = 669.0,
        marginLeft = 20.0, marginRight = 20.0,
        isActive = active,
    )

    @Test
    fun aDivisionRegionIsTheFoldInPixels() {
        val fold = ReservedRegions(divisions = listOf(duoFold(active = true))).fold(density = 3f)!!
        assertEquals(Rect(1366.5f, 0f, 1486.5f, 2007f), fold.keepClearBounds)
        // Without its margins the fold has no width.
        assertEquals(Rect(1426.5f, 0f, 1426.5f, 2007f), fold.bounds)
        assertEquals(NativeFoldOrientation.Vertical, fold.orientation)
        assertTrue(fold.isSeparating)
    }

    @Test
    fun aFlatDisplayStillHasItsFoldWithoutSeparating() {
        val fold = ReservedRegions(divisions = listOf(duoFold(active = false))).fold(density = 1f)!!
        assertFalse(fold.isSeparating)
        assertEquals(Rect(475.5f, 0f, 475.5f, 669f), fold.bounds)
    }

    @Test
    fun noDivisionRegionIsNoFold() {
        assertNull(ReservedRegions().fold(density = 3f))
        val occluded = ReservedRegions(occlusions = listOf(ReservedRegion(0.0, 0.0, 10.0, 10.0, isActive = true)))
        assertNull(occluded.fold(density = 3f))
    }

    @Test
    fun anActiveDivisionRegionWinsOverAnInactiveOne() {
        val stale = ReservedRegion(left = 0.0, top = 300.0, right = 600.0, bottom = 340.0, isActive = false)
        val fold = ReservedRegions(divisions = listOf(stale, duoFold(active = true))).fold(density = 1f)!!
        assertEquals(NativeFoldOrientation.Vertical, fold.orientation)
        assertTrue(fold.isSeparating)
        // Wider than high: the fold runs from side to side.
        val horizontal = ReservedRegions(divisions = listOf(stale)).fold(density = 1f)!!
        assertEquals(NativeFoldOrientation.Horizontal, horizontal.orientation)
        assertEquals(Rect(0f, 300f, 600f, 340f), horizontal.bounds)
    }

    @Test
    fun marginsWiderThanTheRegionLeaveAnEmptyFold() {
        val region = ReservedRegion(left = 10.0, top = 0.0, right = 20.0, bottom = 100.0, marginLeft = 8.0, marginRight = 8.0, isActive = true)
        val bounds = ReservedRegions(divisions = listOf(region)).fold(density = 1f)!!.bounds
        assertEquals(18f, bounds.left)
        assertEquals(18f, bounds.right)
    }

    @Test
    fun onlyActiveOcclusionsCount() {
        val camera = ReservedRegion(left = 867.0, top = 0.0, right = 951.0, bottom = 124.0, isActive = true)
        val inactive = ReservedRegion(left = 677.3, top = 21.0, right = 735.3, bottom = 58.0, isActive = false)
        val occlusions = ReservedRegions(occlusions = listOf(inactive, camera)).occlusions(density = 2f)
        assertEquals(listOf(Rect(1734f, 0f, 1902f, 248f)), occlusions)
        assertEquals(emptyList(), ReservedRegions().occlusions(density = 2f))
    }

    @Test
    fun foldsWithTheSameValuesAreEqual() {
        val regions = ReservedRegions(divisions = listOf(duoFold(active = true)))
        assertEquals(regions.fold(density = 3f), regions.fold(density = 3f))
        assertEquals(regions.fold(density = 3f).hashCode(), regions.fold(density = 3f).hashCode())
        assertFalse(regions.fold(density = 3f) == ReservedRegions(divisions = listOf(duoFold(active = false))).fold(density = 3f))
    }
}
