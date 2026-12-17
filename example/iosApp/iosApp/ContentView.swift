import SwiftUI
import UIKit
import Shared

// TEMP PROBE: pure UIKit control for the prominent-tab crash on iPhone Duo.
struct ContentView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        ProbeTabs.make()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

final class ProbeTabs: NSObject {
    static var holder: ProbeTabs?
    weak var tabs: UITabBarController?
    var search: UISearchTab?

    static func make() -> UIViewController {
        let probe = ProbeTabs()
        holder = probe
        let tabs = UITabBarController()
        let homeRoot = UIViewController()
        homeRoot.view.backgroundColor = .systemBackground
        homeRoot.title = "Home"
        let toggle = UIBarButtonItem(title: "검색 탭 전환", image: UIImage(systemName: "link"), primaryAction: UIAction { _ in probe.toggle() })
        homeRoot.navigationItem.rightBarButtonItems = [toggle]
        let homeNav = UINavigationController(rootViewController: homeRoot)
        homeNav.navigationBar.prefersLargeTitles = true
        let home = UITab(title: "Home", image: UIImage(systemName: "house"), identifier: "home") { _ in homeNav }
        let settings = UITab(title: "Settings", image: UIImage(systemName: "gearshape"), identifier: "settings") { _ in
            UINavigationController(rootViewController: UIViewController())
        }
        let search = UISearchTab { _ in UINavigationController(rootViewController: UIViewController()) }
        search.preferredPlacement = .pinned
        tabs.tabs = [home, settings, search]
        if #available(iOS 27.0, *) { tabs.prominentTabIdentifier = search.identifier }
        let label = UILabel()
        label.text = "Morning Glass"
        if #available(iOS 26.0, *) {
            tabs.tabBarMinimizeBehavior = .onScrollDown
            tabs.bottomAccessory = UITabAccessory(contentView: label)
        }
        probe.tabs = tabs
        probe.search = search
        return tabs
    }

    func toggle() {
        guard let tabs, let search else { return }
        if #available(iOS 27.0, *) {
            let next = tabs.prominentTabIdentifier == nil ? search.identifier : nil
            NSLog("PROBE toggle to \(next ?? "nil")")
            // V2: re-set the same tabs before the change.
            let current = tabs.tabs
            tabs.setTabs(current, animated: false)
            tabs.setProminentTabIdentifier(next, animated: true)
        }
    }
}
