package zone.ien.navite

import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRect
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIColor
import platform.UIKit.UISearchTab
import platform.UIKit.UITab
import platform.UIKit.UITabBarController
import platform.UIKit.UIViewController
import platform.UIKit.UIEdgeInsetsMake
import platform.UIKit.accessibilityElementsHidden
import platform.UIKit.additionalSafeAreaInsets
import kotlin.math.abs

/**
 * A tab bar controller that only draws [source]'s tab bar, for a returning screen to carry while
 * the tab bar is hidden during a pop. Its screens are empty and transparent, and it takes no
 * touches. Unlike a standalone `UITabBar` of copied items, it lays the tabs out as [source] does,
 * including a tab shown apart (iOS 26 and later). [frame] is the tab bar's frame in the returning
 * screen; the controller's view ends at its bottom.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun tabBarPreview(source: UITabBarController, frame: CValue<CGRect>): UITabBarController? {
    val sourceTabs = source.tabs.filterIsInstance<UITab>()
    if (sourceTabs.isEmpty()) return null
    val preview = TabBarPreviewController()
    val tabs = sourceTabs.map { tab ->
        val screen = UIViewController()
        val copy = if (tab is UISearchTab) {
            UISearchTab(viewControllerProvider = { screen }).apply { copySearchActivation(tab) }
        } else {
            UITab(title = tab.title, image = tab.image, identifier = tab.identifier, viewControllerProvider = { screen })
                .apply { copySelectedImage(tab, screen) }
        }
        copy.preferredPlacement = tab.preferredPlacement
        copy.badgeValue = tab.badgeValue
        copy
    }
    preview.setTabs(tabs, animated = false)
    sourceTabs.indexOfFirst { it == source.selectedTab }.takeIf { it >= 0 }?.let { preview.selectedTab = tabs[it] }
    preview.copyProminentTab(source)
    preview.tabBar.tintColor = source.tabBar.tintColor
    preview.tabBar.unselectedItemTintColor = source.tabBar.unselectedItemTintColor
    preview.view.apply {
        backgroundColor = UIColor.clearColor
        userInteractionEnabled = false
        accessibilityElementsHidden = true
        setFrame(frame.useContents { CGRectMake(0.0, 0.0, size.width, origin.y + size.height) })
    }
    return preview
}

/**
 * Lays its tab bar out with the window's bottom safe area. The returning screen adds the tab bar's
 * height to its own safe area during the pop (so its content keeps its place), which this view
 * would otherwise inherit and add to the bar's height.
 */
@OptIn(ExperimentalForeignApi::class)
private class TabBarPreviewController : UITabBarController(nibName = null, bundle = null) {
    override fun viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        val window = view.window ?: return
        val additional = additionalSafeAreaInsets.useContents { bottom }
        val inherited = view.safeAreaInsets.useContents { bottom } - additional
        val wanted = window.safeAreaInsets.useContents { bottom } - inherited
        if (abs(wanted - additional) > SAFE_AREA_TOLERANCE) {
            additionalSafeAreaInsets = UIEdgeInsetsMake(0.0, 0.0, wanted, 0.0)
        }
    }
}

private const val SAFE_AREA_TOLERANCE = 0.5
