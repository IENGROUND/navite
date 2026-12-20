package zone.ien.navite

import androidx.compose.runtime.saveable.SaverScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NativeSidebarStateTest {

    /** Stands in for the iOS root: it shows what it is asked, as a column or a drawer. */
    private class FakePresenter(override val showsAsDrawer: Boolean) : NativeSidebarPresenter {
        val requests = mutableListOf<String>()
        override var isVisible: Boolean = false

        override fun show() {
            requests += "show"
            isVisible = true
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
        assertFalse(state.showsAsDrawer)
        state.hide()
        assertFalse(state.isVisible)
        state.toggle()
        assertTrue(state.isVisible)
        assertFalse(NativeSidebarState(initiallyVisible = false).isVisible)
    }

    @Test
    fun theNativeSidebarShowsTheRequestsAndReportsWhatIsOnScreen() {
        val state = NativeSidebarState(initiallyVisible = true)
        val drawer = FakePresenter(showsAsDrawer = true)
        state.presenter = drawer
        // A narrow window starts with the drawer closed, though the request is kept.
        assertFalse(state.isVisible)
        assertTrue(state.showsAsDrawer)
        assertTrue(state.isOpen)
        state.toggle()
        assertEquals(listOf("show"), drawer.requests)
        assertTrue(state.isVisible)
        state.toggle()
        assertEquals(listOf("show", "hide"), drawer.requests)
        assertFalse(state.isVisible)
        assertFalse(state.isOpen)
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
