package zone.ien.navite

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSBundle
import platform.Foundation.NSNumber
import platform.Foundation.NSSelectorFromString
import platform.Foundation.NSValue
import platform.Foundation.numberWithDouble
import platform.QuartzCore.CABasicAnimation
import platform.QuartzCore.CALayer
import platform.QuartzCore.CASpringAnimation
import platform.QuartzCore.CATransaction
import platform.QuartzCore.CATransform3D
import platform.QuartzCore.CATransform3DMakeTranslation
import platform.QuartzCore.kCAFillModeForwards
import platform.QuartzCore.valueWithCATransform3D
import platform.UIKit.UIAccessibilityConvertFrameToScreenCoordinates
import platform.UIKit.UIAccessibilityPostNotification
import platform.UIKit.UIAccessibilityScreenChangedNotification
import platform.UIKit.UIAccessibilityTraitButton
import platform.UIKit.UIApplication
import platform.UIKit.UIColor
import platform.UIKit.UIGestureRecognizer
import platform.UIKit.UIGestureRecognizerDelegateProtocol
import platform.UIKit.UIGestureRecognizerStateBegan
import platform.UIKit.UIGestureRecognizerStateChanged
import platform.UIKit.UIGestureRecognizerStateEnded
import platform.UIKit.UINavigationController
import platform.UIKit.UIPanGestureRecognizer
import platform.UIKit.UIRectEdgeLeft
import platform.UIKit.UIRectEdgeRight
import platform.UIKit.UIScreenEdgePanGestureRecognizer
import platform.UIKit.UITabBarController
import platform.UIKit.UITapGestureRecognizer
import platform.UIKit.UIUserInterfaceLayoutDirection
import platform.UIKit.UIView
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth
import platform.UIKit.UIViewController
import platform.UIKit.accessibilityElementsHidden
import platform.UIKit.accessibilityFrame
import platform.UIKit.accessibilityLabel
import platform.UIKit.accessibilityTraits
import platform.UIKit.addChildViewController
import platform.UIKit.childViewControllers
import platform.UIKit.didMoveToParentViewController
import platform.UIKit.endEditing
import platform.UIKit.secondarySystemBackgroundColor
import platform.UIKit.isAccessibilityElement
import platform.UIKit.transitionCoordinator
import platform.darwin.NSObject
import kotlin.experimental.ExperimentalNativeApi
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.native.ref.WeakReference

/**
 * The app's [NativeSidebar] in a compact root (docs/architecture.md 6.14). UIKit shows no sidebar
 * beside the navigation there, so this drawer slides the sidebar in from the leading edge and the
 * navigation hierarchy ([content]) aside by the sidebar's width, and dims the hierarchy.
 *
 * Only what Core Animation draws moves: the sliders' `sublayerTransform` changes on their
 * presentation layers (animations that stay after they end), never on the model. UIKit and Compose
 * read the model, and both would go wrong if it moved:
 * - UIKit computes safe areas from the model geometry: a moved hierarchy would lose the inset of
 *   the edge it leaves (e.g. the sensor housing in landscape) and lay its bars out again.
 * - Compose stores its accessibility frames (VoiceOver, UI tests) in window coordinates when it
 *   lays out, and does not lay out when an ancestor moves: the frames would stay where the view was.
 * So the model always shows the sidebar open (hidden while the drawer is closed) and the hierarchy
 * in place. Touches follow the model: while open the dim, above the hierarchy, takes those outside
 * the sidebar.
 *
 * It opens with [setOpen], or a swipe from the leading edge while the visible stack is on its first
 * screen (otherwise the swipe goes back). It closes with [setOpen], a tap on the dimmed hierarchy,
 * or a swipe towards the leading edge. [onUserChange] reports what the user's gestures settle on.
 */
@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
internal class SidebarDrawerController(
    private val sidebar: UIView,
    private val onUserChange: (Boolean) -> Unit,
) : UIViewController(nibName = null, bundle = null) {
    /** Holds the navigation hierarchy. */
    val content = UIViewController(nibName = null, bundle = null)

    /** Slides [content] towards the trailing edge. */
    private val contentSlider = UIView()

    /** Dims the hierarchy and takes the taps that close the drawer. */
    private val dim = UIView()

    /** Slides the sidebar in from the leading edge. */
    private val sidebarSlider = UIView()

    private val fromRight = UIApplication.sharedApplication.userInterfaceLayoutDirection ==
        UIUserInterfaceLayoutDirection.UIUserInterfaceLayoutDirectionRightToLeft

    /** Towards the trailing edge. */
    private val direction = if (fromRight) -1.0 else 1.0

    // The recognizers keep neither their target nor their delegate: this controller keeps them.
    private val gestures = DrawerGestures(WeakReference(this))
    private val edgePan = UIScreenEdgePanGestureRecognizer(target = gestures, action = NSSelectorFromString("onPan:"))
    private val closingPan = UIPanGestureRecognizer(target = gestures, action = NSSelectorFromString("onPan:"))
    private val tap = UITapGestureRecognizer(target = gestures, action = NSSelectorFromString("onTap:"))

    private var open = false

    /** Whether a pan moves the drawer. */
    private var tracking = false
    private var panStart = 0.0

    /** How far the hierarchy is drawn aside, from 0 to [width], once the running animation ends. */
    private var offset = 0.0

    /** The sidebar's width for the current size. */
    private var width = 0.0

    /** Whether the drawer is open or opening. */
    val isOpen: Boolean get() = open

    /** How far the hierarchy is drawn aside once the running animation ends, for tests. */
    val contentOffset: Double get() = offset

    /** How far the hierarchy is drawn aside now (its presentation layer), for tests. */
    val drawnContentOffset: Double get() = shownOffset()

    /** The open sidebar's width, for tests. */
    val sidebarWidth: Double get() = width

    /** Whether the sidebar is in the view hierarchy and not hidden, for tests. */
    val showsSidebar: Boolean get() = sidebar.superview == sidebarSlider && !sidebarSlider.hidden

    override fun viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor.clearColor
        for (slider in listOf(contentSlider, dim, sidebarSlider)) {
            slider.setFrame(view.bounds)
            view.addSubview(slider)
        }
        addChildViewController(content)
        content.view.setFrame(contentSlider.bounds)
        content.view.autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
        contentSlider.addSubview(content.view)
        content.didMoveToParentViewController(this)

        dim.backgroundColor = UIColor.blackColor.colorWithAlphaComponent(DimAlpha)
        dim.isAccessibilityElement = true
        dim.accessibilityTraits = UIAccessibilityTraitButton
        dim.accessibilityLabel = hideSidebarLabel()
        dim.addGestureRecognizer(tap)
        sidebarSlider.backgroundColor = UIColor.secondarySystemBackgroundColor

        edgePan.edges = if (fromRight) UIRectEdgeRight else UIRectEdgeLeft
        for (recognizer in listOf(edgePan, closingPan)) {
            recognizer.delegate = gestures
            view.addGestureRecognizer(recognizer)
        }
        conceal()
    }

    override fun viewWillAppear(animated: Boolean) {
        super.viewWillAppear(animated)
        sidebarSlider.adoptSidebar(sidebar)
        // Core Animation may drop a layer's animations while it is off screen.
        if (!tracking && open) place(width)
    }

    override fun viewWillLayoutSubviews() {
        super.viewWillLayoutSubviews()
        val bounds = view.bounds
        val (available, height) = bounds.useContents { size.width to size.height }
        contentSlider.setFrame(bounds)
        dim.setFrame(bounds)
        val sidebarWidth = drawerWidth(available)
        sidebarSlider.setFrame(CGRectMake(if (fromRight) available - sidebarWidth else 0.0, 0.0, sidebarWidth, height))
        if (sidebar.superview == sidebarSlider) sidebar.setFrame(sidebarSlider.bounds)
        if (width != sidebarWidth) {
            width = sidebarWidth
            if (!tracking) place(if (open) width else 0.0)
        }
        updateAccessibility()
    }

    /** Opens or closes the drawer for the app. */
    fun setOpen(open: Boolean, animated: Boolean) {
        if (this.open == open) return
        this.open = open
        if (open) view.endEditing(true)
        if (tracking) {
            // Cancel the user's pan: it then settles where the app asks.
            for (recognizer in listOf(edgePan, closingPan)) {
                recognizer.enabled = false
                recognizer.enabled = true
            }
        } else {
            settle(animated = animated && view.window != null, velocity = 0.0)
        }
        updateAccessibility()
        UIAccessibilityPostNotification(UIAccessibilityScreenChangedNotification, null)
    }

    internal fun shouldBegin(recognizer: UIGestureRecognizer): Boolean = when (recognizer) {
        edgePan -> !open && width > 0.0 && stackIsOnItsFirstScreen()
        closingPan -> open && isClosingSwipe()
        else -> true
    }

    internal fun onPan(recognizer: UIPanGestureRecognizer) {
        when (recognizer.state) {
            UIGestureRecognizerStateBegan -> {
                tracking = true
                panStart = freeze()
                if (!open) view.endEditing(true)
                reveal()
            }
            UIGestureRecognizerStateChanged -> {
                val moved = recognizer.translationInView(view).useContents { x } * direction
                place((panStart + moved).coerceIn(0.0, width))
            }
            else -> {
                if (!tracking) return
                tracking = false
                val velocity = recognizer.velocityInView(view).useContents { x } * direction
                val target = when {
                    recognizer.state != UIGestureRecognizerStateEnded -> open
                    velocity > FlickVelocity -> true
                    velocity < -FlickVelocity -> false
                    else -> offset > width / 2
                }
                val changed = target != open
                open = target
                settle(animated = true, velocity = velocity)
                updateAccessibility()
                if (changed) {
                    UIAccessibilityPostNotification(UIAccessibilityScreenChangedNotification, null)
                    onUserChange(target)
                }
            }
        }
    }

    internal fun onTap() {
        if (!open || tracking) return
        setOpen(open = false, animated = true)
        onUserChange(false)
    }

    /** Swipe back is the stack's own on any screen but the first. */
    internal fun stackIsOnItsFirstScreen(): Boolean {
        val hierarchy = content.childViewControllers.firstOrNull() as? UIViewController ?: return true
        val navigation = when (hierarchy) {
            is UINavigationController -> hierarchy
            is UITabBarController -> hierarchy.selectedViewController as? UINavigationController
            else -> null
        } ?: return true
        return navigation.viewControllers.size < 2 && navigation.transitionCoordinator == null
    }

    private fun isClosingSwipe(): Boolean = closingPan.velocityInView(view).useContents {
        x * direction < 0.0 && abs(x) > abs(y)
    }

    /** Moves to [open]'s offset; [velocity] (points per second towards open) carries a pan on. */
    private fun settle(animated: Boolean, velocity: Double) {
        val target = if (open) width else 0.0
        val from = freeze()
        if (!animated || from == target) {
            place(target)
            if (!open) conceal()
            return
        }
        reveal()
        // The spring's initial velocity is in distances (from `from` to `target`) per second.
        val springVelocity = velocity / (target - from)
        offset = target
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        CATransaction.setCompletionBlock {
            if (!tracking && !open && offset == 0.0) conceal()
        }
        contentSlider.layer.draw(spring(value(contentTransform(from)), value(contentTransform(target)), springVelocity))
        sidebarSlider.layer.draw(spring(value(sidebarTransform(from)), value(sidebarTransform(target)), springVelocity))
        dim.layer.addAnimation(
            spring(NSNumber.numberWithDouble(dimOpacity(from)), NSNumber.numberWithDouble(dimOpacity(target)), springVelocity)
                .also { it.keyPath = Opacity },
            forKey = Opacity,
        )
        dim.layer.opacity = dimOpacity(target).toFloat()
        CATransaction.commit()
    }

    /** Stops the running animations where they are drawn and returns that offset. */
    private fun freeze(): Double {
        place(shownOffset())
        return offset
    }

    /** The offset the hierarchy is drawn at now. */
    private fun shownOffset(): Double {
        val drawn = contentSlider.layer.presentationLayer()?.sublayerTransform?.useContents { m41 } ?: 0.0
        return (drawn * direction).coerceIn(0.0, width)
    }

    /** Draws the drawer at [value] without animation; the model does not move (see the class doc). */
    private fun place(value: Double) {
        offset = value
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        contentSlider.layer.draw(hold(value(contentTransform(value))))
        sidebarSlider.layer.draw(hold(value(sidebarTransform(value))))
        dim.layer.removeAnimationForKey(Opacity)
        dim.layer.opacity = dimOpacity(value).toFloat()
        CATransaction.commit()
    }

    /** Draws [animation] of the `sublayerTransform`, replacing the previous one. */
    private fun CALayer.draw(animation: CABasicAnimation) {
        animation.keyPath = SublayerTransform
        addAnimation(animation, forKey = SublayerTransform)
    }

    private fun contentTransform(offset: Double): CValue<CATransform3D> =
        CATransform3DMakeTranslation(direction * offset, 0.0, 0.0)

    private fun sidebarTransform(offset: Double): CValue<CATransform3D> =
        CATransform3DMakeTranslation(-direction * (width - offset), 0.0, 0.0)

    private fun dimOpacity(offset: Double): Double = if (width > 0.0) offset / width else 0.0

    private fun reveal() {
        sidebarSlider.hidden = false
        dim.hidden = false
    }

    /** Hides the closed drawer; the model already shows the hierarchy in place. */
    private fun conceal() {
        sidebarSlider.hidden = true
        dim.hidden = true
        contentSlider.layer.removeAnimationForKey(SublayerTransform)
        sidebarSlider.layer.removeAnimationForKey(SublayerTransform)
    }

    /**
     * While open, VoiceOver reads the sidebar and the dimmed part, a button that closes the drawer,
     * not the hierarchy under it.
     */
    private fun updateAccessibility() {
        content.view.accessibilityElementsHidden = open
        val (available, height) = view.bounds.useContents { size.width to size.height }
        val visible = CGRectMake(if (fromRight) 0.0 else width, 0.0, (available - width).coerceAtLeast(0.0), height)
        dim.accessibilityFrame = UIAccessibilityConvertFrameToScreenCoordinates(visible, view)
    }

    /** A spring that stays drawn at [to] when it ends. */
    private fun spring(from: Any, to: Any, velocity: Double): CASpringAnimation {
        val animation = CASpringAnimation()
        animation.mass = 1.0
        animation.stiffness = SpringStiffness
        // Critically damped: no overshoot past the sidebar's edge.
        animation.damping = 2.0 * sqrt(SpringStiffness)
        animation.initialVelocity = velocity
        animation.fromValue = from
        animation.toValue = to
        // The critically damped tail is under a point after 0.5s; ending there lets the closed
        // drawer hide sooner.
        animation.duration = minOf(animation.settlingDuration, MaxSpringDuration)
        animation.stays()
        return animation
    }

    /** Draws [value] until replaced. */
    private fun hold(value: Any): CABasicAnimation {
        val animation = CABasicAnimation()
        animation.fromValue = value
        animation.toValue = value
        animation.stays()
        return animation
    }

    private fun CABasicAnimation.stays() {
        fillMode = kCAFillModeForwards
        removedOnCompletion = false
    }

    private fun value(transform: CValue<CATransform3D>): NSValue = NSValue.valueWithCATransform3D(transform)
}

/** The dimmed navigation left in view beside the open drawer, in points. */
private const val DrawerPeek = 72.0
private const val DrawerMaxWidth = 360.0
private const val DimAlpha = 0.25

/** Points per second: a faster swipe opens or closes the drawer wherever it ends. */
private const val FlickVelocity = 400.0
private const val SpringStiffness = 320.0
private const val MaxSpringDuration = 0.6
private const val SublayerTransform = "sublayerTransform"
private const val Opacity = "opacity"

private fun drawerWidth(available: Double): Double = minOf(available - DrawerPeek, DrawerMaxWidth).coerceAtLeast(0.0)

/** UIKit's own localized "Hide Sidebar": the library has no strings of its own. */
private fun hideSidebarLabel(): String =
    NSBundle.bundleWithIdentifier("com.apple.UIKitCore")
        ?.localizedStringForKey("Hide Sidebar", value = "Hide Sidebar", table = null)
        ?: "Hide Sidebar"

/**
 * The drawer's gesture target and delegate. UIKit keeps neither: the drawer keeps this object,
 * which refers back weakly.
 */
@OptIn(ExperimentalNativeApi::class)
private class DrawerGestures(private val drawer: WeakReference<SidebarDrawerController>) :
    NSObject(),
    UIGestureRecognizerDelegateProtocol {
    override fun gestureRecognizerShouldBegin(gestureRecognizer: UIGestureRecognizer): Boolean =
        drawer.get()?.shouldBegin(gestureRecognizer) ?: false

    @OptIn(BetaInteropApi::class)
    @ObjCAction
    fun onPan(sender: UIPanGestureRecognizer) {
        drawer.get()?.onPan(sender)
    }

    @OptIn(BetaInteropApi::class)
    @ObjCAction
    fun onTap(sender: UITapGestureRecognizer) {
        drawer.get()?.onTap()
    }
}
