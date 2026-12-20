package zone.ien.navite

import androidx.compose.runtime.saveable.SaverScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NativeSidebarStateTest {

    /** Stands in for the iOS root: a wide window shows what it is asked, a narrow one nothing. */
    private class FakePresenter(override val isAvailable: Boolean) : NativeSidebarPresenter {
        val requests = mutableListOf<String>()
        override var isVisible: Boolean = false

        override fun show() {
            requests += "show"
            isVisible = isAvailable
        }

        override fun hide() {
            requests += "hide"
            isVisible = false
        }
    }

    @Test
    fun withoutANativeSidebarTheRequestsAreTheState() {
        val state = NativeSidebarState()
        assertTrue(state.isVisible, "visible at first by default")
        assertTrue(state.isAvailable, "the app draws its own sidebar")
        state.hide()
        assertFalse(state.isVisible)
        state.toggle()
        assertTrue(state.isVisible)
        assertFalse(NativeSidebarState(initiallyVisible = false).isVisible)
    }

    @Test
    fun theNativeSidebarShowsTheRequestsAndReportsWhatIsOnScreen() {
        val state = NativeSidebarState(initiallyVisible = false)
        val column = FakePresenter(isAvailable = true)
        state.presenter = column
        assertTrue(state.isAvailable)
        state.toggle()
        assertEquals(listOf("show"), column.requests)
        assertTrue(state.isVisible)
        assertTrue(state.isOpen)
        state.toggle()
        assertEquals(listOf("show", "hide"), column.requests)
        assertFalse(state.isVisible)
        assertFalse(state.isOpen)
    }

    @Test
    fun aNarrowWindowShowsNothingButKeepsTheRequest() {
        val state = NativeSidebarState(initiallyVisible = false)
        state.presenter = FakePresenter(isAvailable = false)
        assertFalse(state.isAvailable)
        state.show()
        assertFalse(state.isVisible)
        assertTrue(state.isOpen, "kept for the next wide window")
    }

    @Test
    fun theSaverKeepsTheLatestRequest() {
        val scope = SaverScope { true }
        val state = NativeSidebarState(initiallyVisible = true)
        state.hide()
        val saved = with(NativeSidebarState.Saver) { scope.save(state) }
        assertEquals(false, saved)
        assertFalse(NativeSidebarState.Saver.restore(false)!!.isVisible)
        assertTrue(NativeSidebarState.Saver.restore(true)!!.isVisible)
    }
}
