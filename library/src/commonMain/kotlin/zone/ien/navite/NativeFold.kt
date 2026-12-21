package zone.ien.navite

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity

/**
 * A fold of the display the current screen is on, e.g. between the halves of the inner display of
 * a foldable iPhone. Positions are in pixels of the screen's Compose root, like
 * `LayoutCoordinates.positionInRoot()`. Read it with [currentNativeFold].
 *
 * @property bounds the fold itself. It has no width (or no height for a [NativeFoldOrientation.Horizontal]
 *   fold) where the display folds without a gap.
 * @property keepClearBounds the area around the fold that content should stay out of, which
 *   contains [bounds]. A layout split at the fold puts its panes on either side of it.
 * @property orientation which way the fold runs.
 * @property isSeparating whether the fold divides the display into two areas now: the device is
 *   half open. While the display is flat it is `false` and content can span the fold.
 */
@Immutable
public class NativeFold(
    public val bounds: Rect,
    public val keepClearBounds: Rect,
    public val orientation: NativeFoldOrientation,
    public val isSeparating: Boolean,
) {
    override fun equals(other: Any?): Boolean = other is NativeFold &&
        bounds == other.bounds &&
        keepClearBounds == other.keepClearBounds &&
        orientation == other.orientation &&
        isSeparating == other.isSeparating

    override fun hashCode(): Int {
        var result = bounds.hashCode()
        result = 31 * result + keepClearBounds.hashCode()
        result = 31 * result + orientation.hashCode()
        result = 31 * result + isSeparating.hashCode()
        return result
    }

    override fun toString(): String =
        "NativeFold(bounds=$bounds, keepClearBounds=$keepClearBounds, orientation=$orientation, isSeparating=$isSeparating)"
}

/** Which way a [NativeFold] runs. */
public enum class NativeFoldOrientation {
    /** From top to bottom: the fold divides the display into a left and a right area. */
    Vertical,

    /** From side to side: the fold divides the display into a top and a bottom area. */
    Horizontal,
}

/**
 * The fold of the display under the current screen, or `null` where there is none (a display that
 * does not fold, or the outer display of a folded device). iOS 27.1 and later only: UIKit's
 * division region of the screen's view (`UIView.reservedRegions(ofKind: .division)`), which UIKit
 * reports only to apps built with the iOS 27.1 SDK or later. Elsewhere it is `null`
 * ([isNativeFoldAvailable] is `false`): on Android, material3-adaptive's `currentWindowAdaptiveInfo()`
 * reports the hinge.
 *
 * Read it in a screen's content (an entry of [NativeStack] or [NativeTabs], or [NativeNavigationFrame]'s
 * `frame`); elsewhere it is `null`. The value follows the device as it folds and unfolds, and
 * the composition reading it recomposes then.
 */
@Composable
public fun currentNativeFold(): NativeFold? {
    val regions = LocalNativeReservedRegions.current?.value ?: return null
    return regions.fold(LocalDensity.current.density)
}

/**
 * Areas of the current screen that hardware covers, e.g. a camera housing, in pixels of the
 * screen's Compose root (like [NativeFold]). Only the areas that cover the display now. Empty where
 * there are none or where they are not known ([isNativeFoldAvailable]). iOS 27.1 and later only:
 * UIKit's occlusion regions of the screen's view (`UIView.reservedRegions(ofKind: .occlusion)`).
 *
 * The safe area already keeps content clear of these areas: use them to place content closer to
 * them than the safe area allows. Read them in a screen's content, like [currentNativeFold].
 */
@Composable
public fun currentNativeOcclusions(): List<Rect> {
    val regions = LocalNativeReservedRegions.current?.value ?: return emptyList()
    return regions.occlusions(LocalDensity.current.density)
}

/**
 * Whether [currentNativeFold] and [currentNativeOcclusions] can report anything: iOS 27.1 and
 * later. On other platforms and below iOS 27.1 they are `null` and empty. UIKit reports the
 * regions only to apps built with the iOS 27.1 SDK or later.
 */
public val isNativeFoldAvailable: Boolean get() = nativeFoldAvailable

internal expect val nativeFoldAvailable: Boolean

/**
 * An area UIKit reserves on a screen's view, in points of that view. [left], [top], [right] and
 * [bottom] include the margins, which UIKit counts as part of the area to keep clear.
 */
internal data class ReservedRegion(
    val left: Double,
    val top: Double,
    val right: Double,
    val bottom: Double,
    val marginLeft: Double = 0.0,
    val marginTop: Double = 0.0,
    val marginRight: Double = 0.0,
    val marginBottom: Double = 0.0,
    val isActive: Boolean,
)

/** The reserved regions of a screen's view: [divisions] where the display folds, [occlusions] where hardware covers it. */
internal data class ReservedRegions(
    val divisions: List<ReservedRegion> = emptyList(),
    val occlusions: List<ReservedRegion> = emptyList(),
)

/** The fold of these regions, in pixels: the active division region if one is, else the first. */
internal fun ReservedRegions.fold(density: Float): NativeFold? {
    val region = divisions.firstOrNull { it.isActive } ?: divisions.firstOrNull() ?: return null
    val keepClear = region.toRect(density)
    val left = region.left + region.marginLeft
    val top = region.top + region.marginTop
    val bounds = Rect(
        left = (left * density).toFloat(),
        top = (top * density).toFloat(),
        right = (maxOf(left, region.right - region.marginRight) * density).toFloat(),
        bottom = (maxOf(top, region.bottom - region.marginBottom) * density).toFloat(),
    )
    val orientation = if (keepClear.height >= keepClear.width) NativeFoldOrientation.Vertical else NativeFoldOrientation.Horizontal
    return NativeFold(bounds, keepClear, orientation, isSeparating = region.isActive)
}

/** The active occlusion regions, in pixels. */
internal fun ReservedRegions.occlusions(density: Float): List<Rect> =
    occlusions.filter { it.isActive }.map { it.toRect(density) }

private fun ReservedRegion.toRect(density: Float) = Rect(
    left = (left * density).toFloat(),
    top = (top * density).toFloat(),
    right = (right * density).toFloat(),
    bottom = (bottom * density).toFloat(),
)

/** The reserved regions of the screen's view, provided by each iOS screen on iOS 27.1 and later. */
internal val LocalNativeReservedRegions = staticCompositionLocalOf<State<ReservedRegions>?> { null }
