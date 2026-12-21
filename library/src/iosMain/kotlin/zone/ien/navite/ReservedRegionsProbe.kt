package zone.ien.navite

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.CoreGraphics.CGRectZero
import platform.UIKit.UIView
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth

/**
 * An empty view behind a screen's Compose view that reads UIKit's reserved regions of that view
 * as it lays out, for [currentNativeFold] and [currentNativeOcclusions]. It covers the Compose
 * view, so the regions are in the coordinates of the Compose root.
 *
 * UIKit lays a view out again when the reserved regions it read in `layoutSubviews` change (27.3:
 * as the iPhone Duo folds half open and flat, without a size change). Off the window the view
 * keeps the last regions it read and reads them again once it is back.
 */
@OptIn(ExperimentalForeignApi::class)
internal class ReservedRegionsProbe : UIView(frame = CGRectZero.readValue()) {
    private val state = mutableStateOf(ReservedRegions())
    val regions: State<ReservedRegions> get() = state

    init {
        userInteractionEnabled = false
        autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
    }

    /** Puts the probe behind the content of [view], over all of it. */
    fun install(view: UIView) {
        setFrame(view.bounds)
        view.insertSubview(this, atIndex = 0)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        if (window == null) return
        val regions = reservedRegionsIfAvailable() ?: return
        if (state.value != regions) state.value = regions
    }

    override fun didMoveToWindow() {
        super.didMoveToWindow()
        if (window != null) setNeedsLayout()
    }
}
