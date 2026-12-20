package zone.ien.navite

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * A sidebar of the app's own content beside the navigation, apart from the tabs (e.g. folders, a
 * library or filters). Declare it with [NativeStack]'s or [NativeTabs]' `sidebar`.
 *
 * - **iOS, wide window** (horizontal size class regular: iPad, a Pro Max or an iPhone Air in
 *   landscape, the inner display of a foldable iPhone): the primary column of a
 *   `UISplitViewController`, beside the navigation. Its navigation bar has UIKit's button that
 *   hides it. [NativeSidebarState.show] brings it back, e.g. from a [NativeBarItems] button.
 * - **iOS, narrow window** (other iPhones, iPad Slide Over): UIKit has no sidebar beside the
 *   navigation there, so the library slides one in from the leading edge, as a drawer: the whole
 *   navigation (bars, tab bar, screens) moves aside with it and dims. It opens with
 *   [NativeSidebarState.show] or a swipe from the leading edge (on a stack's first screen, where the
 *   swipe goes back to nothing), and closes with [NativeSidebarState.hide], a tap on the dimmed
 *   navigation or a swipe back. It starts closed.
 * - **Other platforms**: the library draws nothing. [NativeNavigationScope.sidebar] hands the
 *   declaration to the app's UI, e.g. a Material 3 `ModalNavigationDrawer` that follows
 *   [NativeSidebarState.isVisible].
 *
 * The content runs in its own composition inside [NativeNavigationFrame]'s `providers`, not its
 * `frame`: wrap it in the app's theme if it needs one. That composition is created again when the
 * sidebar moves between the column and the drawer: `rememberSaveable` values survive it, `remember`
 * values do not. The column and the drawer draw the background behind it (UIKit's sidebar
 * background, `secondarySystemBackground` in the drawer), so it draws none of its own. It pads
 * itself for the bars around it, e.g. with `WindowInsets.safeDrawing`.
 *
 * With [NativeTabs], it replaces the tab sidebar: its `tabSidebar` is ignored while a sidebar is
 * declared, so only one sidebar shows.
 *
 * @property state whether the sidebar is shown; see [rememberNativeSidebarState].
 * @property content the sidebar's content.
 */
public class NativeSidebar(
    public val state: NativeSidebarState,
    public val content: @Composable () -> Unit,
)

/**
 * Whether a [NativeSidebar] is shown, and the requests to show or hide it. Create it with
 * [rememberNativeSidebarState].
 *
 * On iOS the app asks and UIKit shows: in a wide window the column follows the latest request
 * (also across rotations), and the user can hide it with UIKit's button, which [isVisible] then
 * reports. In a narrow window the drawer opens with [show] or the user's swipe and closes with
 * [hide] or the user's tap or swipe; [isVisible] follows both.
 */
@Stable
public class NativeSidebarState(initiallyVisible: Boolean = true) {
    /** The latest request, saved: whether a wide window shows the column. */
    internal var isOpen: Boolean by mutableStateOf(initiallyVisible)

    /** The iOS root while it shows this sidebar; `null` elsewhere. */
    internal var presenter: NativeSidebarPresenter? by mutableStateOf(null)

    /**
     * Whether the sidebar is on screen (or opening). iOS: the column in a wide window, the drawer in
     * a narrow one. Other platforms: the latest [show] or [hide] (initially `initiallyVisible`), for
     * the app's own sidebar to follow.
     */
    public val isVisible: Boolean get() = presenter?.isVisible ?: isOpen

    /**
     * Whether the sidebar is a drawer over the navigation: on iOS in a narrow window. `false` in a
     * wide window and on other platforms. E.g. to hide the sidebar after the user picks an item
     * there.
     */
    public val showsAsDrawer: Boolean get() = presenter?.showsAsDrawer ?: false

    /** Shows the sidebar: the column in a wide window, the drawer in a narrow one (iOS). */
    public fun show() {
        isOpen = true
        presenter?.show()
    }

    /** Hides the sidebar. */
    public fun hide() {
        isOpen = false
        presenter?.hide()
    }

    /** [hide] if [isVisible], else [show]. */
    public fun toggle() {
        if (isVisible) hide() else show()
    }

    public companion object {
        /** Saves the latest request (whether a wide window shows the column). */
        public val Saver: Saver<NativeSidebarState, Boolean> = Saver(
            save = { it.isOpen },
            restore = { NativeSidebarState(it) },
        )
    }
}

/**
 * A [NativeSidebarState] that survives configuration changes and state restoration.
 *
 * @param initiallyVisible whether a wide window shows the sidebar at first. The drawer of a narrow
 *   window (iOS) starts closed.
 */
@Composable
public fun rememberNativeSidebarState(initiallyVisible: Boolean = true): NativeSidebarState =
    rememberSaveable(saver = NativeSidebarState.Saver) { NativeSidebarState(initiallyVisible) }

/** The platform's sidebar (iOS root), which [NativeSidebarState] forwards its requests to. */
internal interface NativeSidebarPresenter {
    /** Snapshot state: whether the column or the drawer is on screen (or opening). */
    val isVisible: Boolean

    /** Snapshot state: whether the window is narrow, so the sidebar is a drawer. */
    val showsAsDrawer: Boolean

    fun show()

    fun hide()
}
