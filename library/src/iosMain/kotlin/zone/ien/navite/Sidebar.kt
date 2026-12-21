package zone.ien.navite

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeUIView
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRect
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIColor
import platform.UIKit.UISplitViewController
import platform.UIKit.UISplitViewControllerColumn
import platform.UIKit.UISplitViewControllerDelegateProtocol
import platform.UIKit.UISplitViewControllerDisplayMode
import platform.UIKit.UISplitViewControllerDisplayModeOneBesideSecondary
import platform.UIKit.UISplitViewControllerDisplayModeSecondaryOnly
import platform.UIKit.UISplitViewControllerSplitBehavior
import platform.UIKit.UISplitViewControllerStyle
import platform.UIKit.UITraitCollection
import platform.UIKit.UIUserInterfaceSizeClassRegular
import platform.UIKit.UIView
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth
import platform.UIKit.UIViewController
import platform.UIKit.addChildViewController
import platform.UIKit.childViewControllers
import platform.UIKit.didMoveToParentViewController
import platform.UIKit.navigationController
import platform.UIKit.removeFromParentViewController
import platform.UIKit.splitViewController
import platform.UIKit.willMoveToParentViewController
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** [NativeSidebar] as the root host composition declares it. */
internal data class SidebarContent(
    val state: NativeSidebarState,
    val content: @Composable () -> Unit,
    val frame: NativeScreenFrame?,
    val stateHolder: SaveableStateHolder,
)

/**
 * Where [NativeNavigationRootController] shows its navigation hierarchy (docs/architecture.md
 * 6.14): directly in the root, or in the secondary column of a `UISplitViewController` whose
 * primary column is the app's [NativeSidebar].
 *
 * Only a regular-width root shows the split. A compact one shows no sidebar: UIKit has no sidebar
 * beside the navigation there (it would collapse the split into one navigation stack with the
 * sidebar under the app's screens, a back button to it). [NativeSidebarState.isAvailable] tells
 * the app.
 *
 * The hierarchy moves into the split's column before the split is on screen, and back into the
 * root before the split leaves (the same controllers: screens, back stacks and compositions stay).
 *
 * The sidebar's content view lives in the column. Its composition goes when the column leaves the
 * window and comes back with it; its `rememberSaveable` state is kept in
 * [SidebarContent.stateHolder].
 */
@OptIn(ExperimentalForeignApi::class)
internal class RootContent(private val root: UIViewController) : NativeSidebarPresenter {
    private var hierarchy: UIViewController? = null
    private val declared = mutableStateOf<SidebarContent?>(null)
    private var attachedState: NativeSidebarState? = null

    private val visible = mutableStateOf(false)
    private val wide = mutableStateOf(false)
    override val isVisible: Boolean get() = visible.value
    override val isAvailable: Boolean get() = wide.value

    private val sidebarView: UIView by lazy { sidebarComposeView(declared) }
    private var split: SidebarSplitController? = null

    /** The split while a sidebar is shown beside the hierarchy, for tests. */
    val splitController: UISplitViewController? get() = split

    /** The split's secondary column, which holds the hierarchy, for tests. */
    val splitContent: UIViewController? get() = split?.content

    /** The controller that holds the hierarchy: the split's column, else the root. */
    private val host: UIViewController get() = split?.content ?: root

    /** Shows [child] (the navigation hierarchy) in place of the previous one. */
    fun setHierarchy(child: UIViewController?) {
        if (hierarchy === child) return
        hierarchy?.let(::uninstall)
        hierarchy = child
        child?.let { install(it, host) }
    }

    fun setSidebar(content: SidebarContent?) {
        val state = content?.state
        if (attachedState !== state) {
            attachedState?.presenter = null
            state?.presenter = this
            attachedState = state
        }
        declared.value = content
        update()
    }

    /** The window is about to become compact: the split leaves before UIKit collapses it. */
    fun willBecomeCompact() = place(wide = false)

    /** Puts the hierarchy and the sidebar where the declaration and the size class ask. */
    fun update() = place(wide = root.traitCollection.horizontalSizeClass == UIUserInterfaceSizeClassRegular)

    private fun place(wide: Boolean) {
        val sidebar = declared.value
        this.wide.value = wide
        if (sidebar != null && wide) {
            (split ?: installSplit()).applyOpen(sidebar.state.isOpen, animated = false)
        } else {
            removeSplit()
        }
        updateVisible()
    }

    override fun show() {
        split?.applyOpen(open = true, animated = true)
        updateVisible()
    }

    override fun hide() {
        split?.applyOpen(open = false, animated = true)
        updateVisible()
    }

    private fun updateVisible() {
        val shown = split?.isColumnShown ?: false
        if (visible.value != shown) visible.value = shown
        Snapshot.sendApplyNotifications()
    }

    /** The user showed or hid the column (UIKit's button, a size change). */
    private fun userChanged(shown: Boolean) {
        attachedState?.let { if (it.isOpen != shown) it.isOpen = shown }
        updateVisible()
    }

    private fun installSplit(): SidebarSplitController {
        val column = SidebarColumnController(sidebarView)
        val created = SidebarSplitController(column, SidebarContentController(), ::userChanged)
        created.applyOpen(declared.value?.state?.isOpen ?: true, animated = false)
        split = created
        // Into the split before it is on screen: the hierarchy then appears with it. Putting the
        // split on screen first left a tab bar controller's other tabs blank on iPad.
        moveHierarchy(created.content)
        install(created, root)
        return created
    }

    private fun removeSplit() {
        val current = split ?: return
        split = null
        if (hierarchy?.parentViewController == current.content) moveHierarchy(host)
        uninstall(current)
    }

    private fun moveHierarchy(target: UIViewController) {
        val child = hierarchy ?: return
        // `==` (isEqual:), not `===`: Kotlin/Native gives a plain UIKit object read back from
        // UIKit (here a parent) a reference that is not identical to the one Kotlin created.
        if (child.parentViewController == target) return
        uninstall(child)
        install(child, target)
    }

    private fun install(child: UIViewController, parent: UIViewController) {
        parent.addChildViewController(child)
        child.view.setFrame(parent.view.bounds)
        child.view.autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
        parent.view.addSubview(child.view)
        child.didMoveToParentViewController(parent)
    }

    private fun uninstall(child: UIViewController) {
        child.willMoveToParentViewController(null)
        child.view.removeFromSuperview()
        child.removeFromParentViewController()
    }
}

private const val SidebarStateKey = "zone.ien.navite.sidebar"

/**
 * The sidebar's composition. It captures the declaration's state only, not a controller: the view
 * retains its composition, and a reference back would keep both alive.
 */
@OptIn(ExperimentalComposeUiApi::class)
private fun sidebarComposeView(declared: State<SidebarContent?>): UIView = ComposeUIView(configure = { opaque = false }) {
    val sidebar = declared.value
    if (sidebar != null) {
        val content: @Composable () -> Unit = {
            sidebar.stateHolder.SaveableStateProvider(SidebarStateKey) { sidebar.content() }
        }
        sidebar.frame?.Provide(content) ?: content()
    }
}

/** Moves the sidebar's content view into this view. */
@OptIn(ExperimentalForeignApi::class)
private fun UIView.adoptSidebar(content: UIView) {
    if (content.superview == this) return
    content.removeFromSuperview()
    content.setFrame(bounds)
    content.autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
    addSubview(content)
}

/** The split's primary column: the sidebar under UIKit's navigation bar with its hide button. */
private class SidebarColumnController(private val content: UIView) : UIViewController(nibName = null, bundle = null) {
    override fun viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor.clearColor
    }

    override fun viewWillAppear(animated: Boolean) {
        super.viewWillAppear(animated)
        view.adoptSidebar(content)
    }
}

/**
 * The split's secondary column, which holds the navigation hierarchy. UIKit wraps a column's
 * controller in a navigation controller; its bar is hidden, since the hierarchy has its own.
 *
 * UIKit이 오른쪽 열을 사이드바 밑까지 배치할 수 있다. 탭 바와 액세서리가 사이드바에
 * 가리지 않도록 두 열의 실제 프레임을 기준으로 내비게이션 계층을 배치한다.
 */
@OptIn(ExperimentalForeignApi::class)
private class SidebarContentController : UIViewController(nibName = null, bundle = null) {
    override fun viewDidLoad() {
        super.viewDidLoad()
        hideWrapperBar()
    }

    override fun viewWillAppear(animated: Boolean) {
        super.viewWillAppear(animated)
        hideWrapperBar()
    }

    override fun viewWillLayoutSubviews() {
        super.viewWillLayoutSubviews()
        layoutHierarchy()
    }

    fun layoutHierarchy() {
        val frame = hierarchyFrame()
        childViewControllers.forEach { (it as UIViewController).view.setFrame(frame) }
    }

    private fun hierarchyFrame(): CValue<CGRect> {
        val split = splitViewController ?: return view.bounds
        if (split.displayMode == UISplitViewControllerDisplayModeSecondaryOnly) return view.bounds
        val primary = split.viewControllerForColumn(UISplitViewControllerColumn.UISplitViewControllerColumnPrimary)
        val sidebar = (primary?.navigationController ?: primary)?.viewIfLoaded ?: return view.bounds
        val window = view.window ?: return view.bounds
        if (sidebar.window != window) return view.bounds
        val (sidebarLeft, sidebarRight) = view.convertRect(sidebar.bounds, fromView = sidebar).useContents {
            origin.x to (origin.x + size.width)
        }
        return view.bounds.useContents {
            val right = origin.x + size.width
            if ((sidebarLeft + sidebarRight) / 2 < origin.x + size.width / 2) {
                val left = sidebarRight.coerceIn(origin.x, right)
                CGRectMake(left, origin.y, right - left, size.height)
            } else {
                val end = sidebarLeft.coerceIn(origin.x, right)
                CGRectMake(origin.x, origin.y, end - origin.x, size.height)
            }
        }
    }

    private fun hideWrapperBar() {
        val wrapper = navigationController ?: return
        if (!wrapper.navigationBarHidden) wrapper.setNavigationBarHidden(true, animated = false)
    }
}

/**
 * The split for a wide window. Tile: the column sits beside the hierarchy rather than over it.
 * [onColumnShownChange] reports the column UIKit shows or hides on its own. It is its own delegate
 * (held weakly), so no delegate object refers back to it.
 */
private class SidebarSplitController(
    column: UIViewController,
    val content: SidebarContentController,
    private val onColumnShownChange: (Boolean) -> Unit,
) : UISplitViewController(style = UISplitViewControllerStyle.UISplitViewControllerStyleDoubleColumn),
    UISplitViewControllerDelegateProtocol {
    private var columnShown = true

    /** Whether the primary column is shown (or is being shown). */
    val isColumnShown: Boolean get() = columnShown

    init {
        delegate = this
        preferredSplitBehavior = UISplitViewControllerSplitBehavior.UISplitViewControllerSplitBehaviorTile
        setViewController(column, forColumn = UISplitViewControllerColumn.UISplitViewControllerColumnPrimary)
        setViewController(content, forColumn = UISplitViewControllerColumn.UISplitViewControllerColumnSecondary)
    }

    override fun viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        content.layoutHierarchy()
    }

    fun applyOpen(open: Boolean, animated: Boolean) {
        columnShown = open
        val mode = displayMode(open)
        if (preferredDisplayMode != mode) preferredDisplayMode = mode
        if (!animated || viewIfLoaded?.window == null) return
        if (open) {
            showColumn(UISplitViewControllerColumn.UISplitViewControllerColumnPrimary)
        } else {
            hideColumn(UISplitViewControllerColumn.UISplitViewControllerColumnPrimary)
        }
    }

    override fun splitViewController(svc: UISplitViewController, willChangeToDisplayMode: UISplitViewControllerDisplayMode) {
        val shown = willChangeToDisplayMode != UISplitViewControllerDisplayModeSecondaryOnly
        if (columnShown == shown) return
        columnShown = shown
        // Keep the preference, so a later size change shows what the user chose. Not while
        // UIKit is changing the mode.
        dispatch_async(dispatch_get_main_queue()) {
            val mode = displayMode(columnShown)
            if (preferredDisplayMode != mode) preferredDisplayMode = mode
        }
        onColumnShownChange(shown)
    }

    private fun displayMode(open: Boolean): UISplitViewControllerDisplayMode =
        if (open) UISplitViewControllerDisplayModeOneBesideSecondary else UISplitViewControllerDisplayModeSecondaryOnly
}

/** Whether [traits] make the root compact, so the split leaves before UIKit collapses it. */
internal fun becomesCompact(traits: UITraitCollection): Boolean =
    traits.horizontalSizeClass != UIUserInterfaceSizeClassRegular
