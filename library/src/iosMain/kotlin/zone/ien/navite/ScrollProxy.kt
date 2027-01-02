package zone.ien.navite

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.readValue
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Job
import platform.CoreGraphics.CGPointMake
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGRectZero
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSRunLoop
import platform.Foundation.NSRunLoopCommonModes
import platform.QuartzCore.CADisplayLink
import platform.UIKit.UIAction
import platform.UIKit.UIColor
import platform.UIKit.UIControlEventValueChanged
import platform.UIKit.UIEdgeInsetsMake
import platform.UIKit.UIRefreshControl
import platform.UIKit.UIGestureRecognizer
import platform.UIKit.UIGestureRecognizerDelegateProtocol
import platform.UIKit.UIPanGestureRecognizer
import platform.UIKit.UIScrollView
import platform.UIKit.UIScrollViewContentInsetAdjustmentBehavior
import platform.UIKit.UIScrollViewDelegateProtocol
import platform.UIKit.UITouch
import platform.UIKit.UITouchPhase
import platform.UIKit.UIView
import platform.UIKit.systemBackgroundColor
import platform.darwin.NSObject
import platform.objc.sel_registerName
import kotlin.experimental.ExperimentalNativeApi
import kotlin.math.abs
import kotlin.native.ref.WeakReference

/**
 * The UIScrollView UIKit tracks as the screen's content scroll view.
 *
 * UIKit drives the interactive large title collapse, the scroll edge appearance and the
 * iOS 26 scroll edge effect only from a scroll view that is actually panned, so while a
 * Compose container is attached ([attach]) this view owns the vertical gesture and physics
 * and Compose follows its offset. The Compose view is a subview pinned to the viewport.
 * See AGENTS.md 6.5.
 */
@OptIn(ExperimentalForeignApi::class)
internal class ScrollProxy(
    /** The tab bar minimizes when scrolling up and expands at the bottom ([updateTabBarScrollView]). */
    private val tabBarExpandsAtBottom: () -> Boolean = { false },
    /** Sets the scroll view the tab bar follows. */
    private val setTabBarScrollView: (UIScrollView) -> Unit = {},
    /**
     * UIKit changed the adjusted content inset: the safe area, or the scroll view's own inset.
     * Returns whether the content's bottom padding follows the safe area in the running UIKit
     * animation ([bottomInsetAnimation]) instead of changing at once.
     */
    private val onAdjustedInsetChange: () -> Boolean = { false },
    private val screenBottomInset: (Double) -> Double = { it },
) : NativeScrollHost {

    /** Areas (dp == pt, in the Compose view's coordinates) where the pan must not start. */
    private val exclusions = mutableMapOf<Any, Rect>()

    val scrollView: UIScrollView = ProxyScrollView(::allowsPanAt).apply {
        scrollEnabled = false
        delaysContentTouches = false
        canCancelContentTouches = true
        showsVerticalScrollIndicator = false
        showsHorizontalScrollIndicator = false
        backgroundColor = UIColor.systemBackgroundColor
        contentInsetAdjustmentBehavior =
            UIScrollViewContentInsetAdjustmentBehavior.UIScrollViewContentInsetAdjustmentAlways
    }

    /** Never scrolls. The tab bar follows it to stay as it is. */
    private val idleScrollView by lazy {
        UIScrollView(frame = scrollView.bounds).also {
            it.hidden = true
            scrollView.addSubview(it)
        }
    }
    private var tabBarFollows = true

    private val refreshActions = linkedMapOf<Any, () -> Unit>()
    private var previousRefreshControl: UIRefreshControl? = null
    private val refreshControl by lazy {
        val actions = refreshActions
        UIRefreshControl().apply {
            addAction(
                UIAction.actionWithTitle("", image = null, identifier = null) {
                    actions.values.lastOrNull()?.invoke()
                },
                forControlEvents = UIControlEventValueChanged,
            )
        }
    }

    override fun attachRefresh(owner: Any, onRefresh: () -> Unit) {
        if (refreshActions.isEmpty()) {
            previousRefreshControl = scrollView.refreshControl
            scrollView.refreshControl = refreshControl
        }
        refreshActions[owner] = onRefresh
    }

    override fun endRefresh(owner: Any) {
        if (refreshActions.keys.lastOrNull() == owner) refreshControl.endRefreshing()
    }

    override fun detachRefresh(owner: Any) {
        val wasActive = refreshActions.keys.lastOrNull() == owner
        if (refreshActions.remove(owner) == null) return
        if (wasActive) refreshControl.endRefreshing()
        if (refreshActions.isNotEmpty()) return
        if (scrollView.refreshControl == refreshControl) scrollView.refreshControl = previousRefreshControl
        previousRefreshControl = null
    }

    /** The Compose view, kept on the viewport. */
    var pinnedView: UIView? = null

    /**
     * A view over the Compose view, kept on the viewport with it ([NativeBottomBar]). Set with the
     * Compose view's frame, so an offset UIKit animates (the keyboard's inset) moves both alike.
     */
    var pinnedOverlay: UIView? = null

    override var overscrollOffset by mutableDoubleStateOf(0.0)
        private set

    private var insetTop by mutableDoubleStateOf(0.0)
    private var insetBottom by mutableDoubleStateOf(0.0)
    private var insetLeft by mutableDoubleStateOf(0.0)
    private var insetRight by mutableDoubleStateOf(0.0)

    override val contentPadding: PaddingValues = object : PaddingValues {
        override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp = insetLeft.dp
        override fun calculateTopPadding(): Dp = insetTop.dp
        override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp = insetRight.dp
        override fun calculateBottomPadding(): Dp = screenBottomInset(insetBottom + bottomInsetAnimation.remaining).dp
    }

    /** The safe area's part of the bottom inset, on its way to the value [insetBottom] already has. */
    private val bottomInsetAnimation = BottomInsetAnimation(scrollView)

    private val sync = ScrollSync()
    private var scrollContent: ((Double) -> Double)? = null
    private var attachment: Attachment? = null
    private var reverseMaxOffsetY: Double? = null

    /** Set while we change the offset/size ourselves, so the change is not fed back to Compose. */
    private var adjusting = false

    /** Runs [change] with [adjusting] set, restoring the previous value (calls nest). */
    private inline fun whileAdjusting(change: () -> Unit) {
        val previous = adjusting
        adjusting = true
        try {
            change()
        } finally {
            adjusting = previous
        }
    }

    /** Set while [layoutTopBarAtTop] holds the content size: inset changes do not resize it. */
    private var holdingContentSize = false

    /** A reversed list's distance from the bottom, kept while [setBottomContentInset] changes the inset. */
    private var heldDistanceFromBottom: Double? = null

    /** A UIKit-driven animation (status bar scroll-to-top) is running. */
    private var nativeAnimating = false

    private val delegate = object : NSObject(), UIScrollViewDelegateProtocol {
        override fun scrollViewDidScroll(scrollView: UIScrollView) {
            if (!adjusting) followNativeOffset()
            pinToViewport()
        }

        override fun scrollViewDidChangeAdjustedContentInset(scrollView: UIScrollView) {
            if (followingInsets) updateInsets() else followInsets(::updateInsets)
        }

        override fun scrollViewWillBeginDragging(scrollView: UIScrollView) {
            attachment?.cancelScrollToEnd()
        }

        override fun scrollViewShouldScrollToTop(scrollView: UIScrollView): Boolean {
            if (attachment?.startScrollToEnd() == true) return false
            nativeAnimating = true
            return true
        }

        override fun scrollViewDidScrollToTop(scrollView: UIScrollView) {
            nativeAnimating = false
        }

        override fun scrollViewDidEndScrollingAnimation(scrollView: UIScrollView) {
            nativeAnimating = false
        }
    }

    init {
        scrollView.delegate = delegate
    }

    private val nativeOffsetY: Double get() = scrollView.contentOffset.useContents { y }
    private val viewportHeight: Double get() = scrollView.bounds.useContents { size.height }
    private val contentHeight: Double get() = scrollView.contentSize.useContents { height }

    override fun setExclusion(owner: Any, area: Rect?) {
        if (area == null) exclusions.remove(owner) else exclusions[owner] = area
    }

    /** False when the pan started inside an area excluded with `Modifier.nativeScrollExclusion()`. */
    private fun allowsPanAt(touch: UITouch): Boolean {
        if (exclusions.isEmpty()) return true
        val composeView = pinnedView ?: return true
        val start = touch.locationInView(composeView).useContents { Offset(x.toFloat(), y.toFloat()) }
        return exclusions.values.none { it.contains(start) }
    }

    override fun attach(
        background: Color,
        reverseLayout: Boolean,
        scrollToEnd: (() -> Job)?,
        scrollBy: (Double) -> Double,
    ): NativeScrollAttachment {
        attachment?.detach()
        scrollView.backgroundColor = background.toUIColor()
        val newAttachment = Attachment(reverseLayout, scrollToEnd)
        attachment = newAttachment
        scrollContent = scrollBy
        sync.reset()
        scrollView.scrollEnabled = true
        scrollView.alwaysBounceVertical = true
        updateContentSize()
        return newAttachment
    }

    private inner class Attachment(
        val reverseLayout: Boolean,
        private val scrollToEnd: (() -> Job)?,
    ) : NativeScrollAttachment {
        private var scrollToEndJob: Job? = null

        fun startScrollToEnd(): Boolean {
            val start = scrollToEnd ?: return false
            if (scrollToEndJob?.isActive != true) {
                if (scrollView.isDecelerating()) scrollView.stopScrollingAndZooming()
                scrollToEndJob = start()
            }
            return true
        }

        fun cancelScrollToEnd() {
            scrollToEndJob?.cancel()
            scrollToEndJob = null
        }

        override fun onContentLayout(layout: ContentLayout) {
            if (attachment !== this) return
            val nativeIdle = !scrollView.isDragging() && !scrollView.isDecelerating() &&
                !scrollView.isTracking() && !nativeAnimating
            val offset = sync.onContentLayout(layout, nativeIdle, insetTop)
            if (reverseLayout) {
                updateContentSize(logicalOffset = offset?.plus(insetTop))
            } else {
                offset?.let(::setNativeOffset)
                updateContentSize()
            }
            pinToViewport()
        }

        override fun detach() {
            if (attachment !== this) return
            attachment = null
            cancelScrollToEnd()
            reverseMaxOffsetY = null
            scrollContent = null
            sync.reset()
            scrollView.scrollEnabled = false
            scrollView.alwaysBounceVertical = false
            scrollView.backgroundColor = UIColor.systemBackgroundColor
            setNativeOffset(-insetTop)
            updateContentSize()
            pinToViewport()
        }
    }

    /**
     * Sets the scroll view's own bottom content inset (the keyboard's part, [KeyboardInset]).
     *
     * When the inset shrinks, UIKit moves an offset that is now past the end back into range from
     * inside the setter, before it reports the new adjusted inset. A list follows that move as
     * UIKit's content does. A reversed list keeps its distance from the bottom instead (its newest
     * item stays above the bar or keyboard below it), so the move is not sent to Compose and the
     * offset is set again from the distance held before the change.
     */
    fun setBottomContentInset(bottom: Double) {
        if (scrollView.contentInset.useContents { this.bottom } == bottom) return
        val reversed = attachment?.reverseLayout == true
        heldDistanceFromBottom = reverseMaxOffsetY?.takeIf { reversed }?.let { it - nativeOffsetY }
        try {
            val change = {
                scrollView.contentInset = UIEdgeInsetsMake(0.0, 0.0, bottom, 0.0)
                updateInsets()
            }
            if (reversed) whileAdjusting(change) else change()
        } finally {
            heldDistanceFromBottom = null
        }
    }

    /**
     * The end of a list that is not reversed is laid out. More bottom padding does not move such a
     * list, only its end: added at once, a pull or bounce there goes on as it is.
     */
    private val isNearEnd: Boolean get() = attachment?.reverseLayout == false && sync.remaining != null

    /** The adjusted bottom inset without the scroll view's own ([setBottomContentInset]), as of [updateInsets]. */
    private var safeAreaBottom = 0.0

    /** Set while [followInsets] runs: it moves the padding by the whole change at its end. */
    private var followingInsets = false

    /**
     * Runs [change], which changes the safe area. The content's bottom padding follows it in the
     * UIKit animation this is called in, if any, also when UIKit makes the change without one.
     */
    fun followInsets(change: () -> Unit) {
        val before = safeAreaBottom
        followingInsets = true
        try {
            change()
        } finally {
            followingInsets = false
        }
        val distance = safeAreaBottom - before
        val animates = onAdjustedInsetChange()
        if (distance == 0.0) return
        if (animates && !(distance > 0.0 && isNearEnd)) {
            bottomInsetAnimation.move(distance)
        } else {
            bottomInsetAnimation.finish()
        }
    }

    /** Called on layout and when UIKit changes the adjusted content inset. */
    fun updateInsets() {
        scrollView.adjustedContentInset.useContents {
            insetTop = top
            insetBottom = bottom
            insetLeft = left
            insetRight = right
            safeAreaBottom = bottom - scrollView.contentInset.useContents { this.bottom }
        }
        updateContentSize()
        pinToViewport()
    }

    /** Nothing is scrolled under the top bar. */
    val isAtTop: Boolean
        get() = nativeOffsetY <= -scrollView.adjustedContentInset.useContents { top } + OFFSET_TOLERANCE

    /**
     * Lays the top bar out ([layout]) as for content that does not scroll, then restores the content
     * size at the new top. UIKit then shows a search bar just added below the title, instead of
     * leaving it scrolled away as it does for scrollable content (iOS 18). Call it while [isAtTop];
     * Compose does not follow these offset changes.
     */
    fun layoutTopBarAtTop(layout: () -> Unit) {
        val size = scrollView.contentSize
        holdingContentSize = true
        whileAdjusting {
            try {
                scrollView.setContentSize(CGSizeMake(size.useContents { width }, 0.0))
                layout()
                scrollView.setContentSize(size)
            } finally {
                holdingContentSize = false
            }
        }
        updateInsets()
        setNativeOffset(-insetTop)
        pinToViewport()
    }

    /** UIKit (pan, deceleration, bounce, scroll-to-top) moved: make Compose follow. */
    private fun followNativeOffset() {
        val scrollBy = scrollContent ?: return
        val offset = reverseMaxOffsetY?.let { it - nativeOffsetY - insetTop } ?: nativeOffsetY
        val delta = sync.deltaForNativeOffset(offset, insetTop)
        if (delta == 0.0) return
        scrollBy(delta)
        sync.onDispatched(delta)
    }

    /** [keepsDeceleration]: `setContentOffset(_:animated:)` stops a running deceleration, the property does not. */
    private fun setNativeOffset(y: Double, keepsDeceleration: Boolean = false) {
        if (abs(y - nativeOffsetY) <= OFFSET_TOLERANCE) return
        whileAdjusting {
            val offset = CGPointMake(0.0, y)
            if (keepsDeceleration) scrollView.setContentOffset(offset) else scrollView.setContentOffset(offset, animated = false)
        }
    }

    private fun updateContentSize(logicalOffset: Double? = null) {
        if (holdingContentSize) return
        val viewport = viewportHeight
        if (viewport <= 0.0) return
        val reverseLayout = attachment?.reverseLayout == true
        val height = if (attachment == null) {
            // Nothing scrolls: content exactly fills the area between the bars.
            maxOf(0.0, viewport - insetTop - insetBottom)
        } else {
            sync.contentHeight(viewport, insetTop, insetBottom, contentHeight, growInChunks = reverseLayout)
        }
        // Preserve the distance from the bottom when a reversed list discovers its full height.
        val oldMaxY = reverseMaxOffsetY
        val distanceFromBottom = logicalOffset ?: heldDistanceFromBottom ?: oldMaxY?.let { it - nativeOffsetY } ?: 0.0
        val sizeChanged = abs(height - contentHeight) > OFFSET_TOLERANCE
        if (sizeChanged) {
            val width = scrollView.bounds.useContents { size.width }
            whileAdjusting { scrollView.setContentSize(CGSizeMake(width, height)) }
        }
        if (reverseLayout) {
            val maxY = ScrollSync.maxOffsetY(contentHeight, viewport, insetTop, insetBottom)
            reverseMaxOffsetY = maxY
            if (logicalOffset != null || oldMaxY != maxY || sizeChanged) {
                // Without a new position from Compose only the coordinates move, not the content.
                setNativeOffset(maxY - distanceFromBottom, keepsDeceleration = logicalOffset == null)
            }
        }
    }

    /**
     * Keeps the tab bar from following this scroll view near the top while it minimizes on scroll up.
     * UIKit toggles such a tab bar on every pull that starts at the top, though it should expand only
     * at the bottom. The bounce stays UIKit's own.
     */
    private fun updateTabBarScrollView(maxOffsetY: Double) {
        val follows = attachment == null || !tabBarExpandsAtBottom() ||
            nativeOffsetY + insetTop >= minOf(TOP_WITHOUT_TAB_BAR, (maxOffsetY + insetTop) / 2)
        if (follows == tabBarFollows) return
        tabBarFollows = follows
        setTabBarScrollView(if (follows) scrollView else idleScrollView)
    }

    private fun pinToViewport() {
        val view = pinnedView ?: return
        val maxOffsetY = ScrollSync.maxOffsetY(contentHeight, viewportHeight, insetTop, insetBottom)
        overscrollOffset = ScrollSync.overscrollOffsetY(nativeOffsetY, insetTop, maxOffsetY)
        updateTabBarScrollView(maxOffsetY)
        scrollView.bounds.useContents {
            val frame = CGRectMake(origin.x, origin.y, size.width, size.height)
            view.setFrame(frame)
            pinnedOverlay?.setFrame(frame)
        }
    }

    private companion object {
        const val OFFSET_TOLERANCE = 0.5

        /** The part at the top, in points, where [updateTabBarScrollView] stops the tab bar. */
        const val TOP_WITHOUT_TAB_BAR = 150.0
    }
}

/**
 * How far the content's bottom padding still is from a new safe area while UIKit animates the
 * change. A hidden view in [container] moves in UIKit's animation, whatever its duration and curve,
 * and [remaining] reads it every frame: Compose lays the content out along with the UIKit views.
 */
@OptIn(ExperimentalForeignApi::class)
private class BottomInsetAnimation(container: UIView) {
    /** In pt, 0 when no animation runs. */
    var remaining by mutableDoubleStateOf(0.0)
        private set

    /** Added up front: a view added in an animation does not move in it. */
    private val follower = UIView(frame = CGRectZero.readValue()).also {
        it.hidden = true
        container.addSubview(it)
    }
    private var displayLink: CADisplayLink? = null

    /** The inset changed by [distance] in the UIKit animation this is called in, also during another one. */
    fun move(distance: Double) {
        if (distance == 0.0) return
        val y = follower.frame.useContents { origin.y }
        follower.setFrame(CGRectMake(0.0, y + distance, 0.0, 0.0))
        remaining -= distance
        if (displayLink != null) return
        displayLink = CADisplayLink.displayLinkWithTarget(FrameTarget(::update), sel_registerName("onFrame")).also {
            it.addToRunLoop(NSRunLoop.mainRunLoop, NSRunLoopCommonModes)
        }
    }

    private fun update() {
        val shown = follower.layer.presentationLayer()?.takeUnless { follower.layer.animationKeys().isNullOrEmpty() }
        if (shown == null) {
            finish()
            return
        }
        remaining = shown.frame.useContents { origin.y } - follower.frame.useContents { origin.y }
    }

    fun finish() {
        follower.layer.removeAllAnimations()
        displayLink?.invalidate()
        displayLink = null
        remaining = 0.0
    }

    private class FrameTarget(private val onFrame: () -> Unit) : NSObject() {
        @OptIn(BetaInteropApi::class)
        @ObjCAction
        fun onFrame() = onFrame.invoke()
    }
}

internal fun Color.toUIColor(): UIColor {
    if (this == Color.Unspecified) return UIColor.systemBackgroundColor
    val srgb = convert(ColorSpaces.Srgb)
    return UIColor(
        red = srgb.red.toDouble(),
        green = srgb.green.toDouble(),
        blue = srgb.blue.toDouble(),
        alpha = srgb.alpha.toDouble(),
    )
}

/**
 * Vertical-only: horizontal pans are left to Compose (pagers, carousels, sliders), and so are
 * pans starting in areas excluded with `Modifier.nativeScrollExclusion()`.
 */
@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
private class ProxyScrollView(
    allowsPan: (UITouch) -> Boolean,
) : UIScrollView(frame = CGRectZero.readValue()) {
    private val panStart = PanStartObserver(allowsPan)

    init {
        addGestureRecognizer(UIGestureRecognizer(target = null, action = null).apply { delegate = panStart })
    }

    override fun gestureRecognizerShouldBegin(gestureRecognizer: UIGestureRecognizer): Boolean {
        if (gestureRecognizer == panGestureRecognizer && gestureRecognizer is UIPanGestureRecognizer) {
            val horizontal = gestureRecognizer.velocityInView(this).useContents { abs(x) > abs(y) }
            if (horizontal || !panStart.allowsPan) return false
        }
        return super.gestureRecognizerShouldBegin(gestureRecognizer)
    }
}

/** Records the touch before the pan passes its movement threshold. Never recognizes a gesture. */
@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
private class PanStartObserver(private val acceptsTouch: (UITouch) -> Boolean) :
    NSObject(), UIGestureRecognizerDelegateProtocol {
    private var firstTouch: WeakReference<UITouch>? = null
    private var accepted = true

    val allowsPan: Boolean
        get() = firstTouch?.get()?.let {
            accepted || it.phase == UITouchPhase.UITouchPhaseEnded || it.phase == UITouchPhase.UITouchPhaseCancelled
        } ?: true

    override fun gestureRecognizer(gestureRecognizer: UIGestureRecognizer, shouldReceiveTouch: UITouch): Boolean {
        val phase = firstTouch?.get()?.phase
        if (phase == null || phase == UITouchPhase.UITouchPhaseEnded || phase == UITouchPhase.UITouchPhaseCancelled) {
            firstTouch = WeakReference(shouldReceiveTouch)
            accepted = acceptsTouch(shouldReceiveTouch)
        }
        return false
    }
}
