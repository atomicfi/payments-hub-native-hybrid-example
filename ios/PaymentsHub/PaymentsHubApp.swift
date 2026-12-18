import SwiftUI
import UIKit

/// The app starts in UIKit so that its root controller can set the status bar: light over the
/// app's green header, and dark over Transact's white account pages. SwiftUI has no way to set it while
/// a screen hides the navigation bar.
@main
final class AppDelegate: UIResponder, UIApplicationDelegate {}

/// Info.plist names this class as the window's scene delegate.
final class SceneDelegate: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options: UIScene.ConnectionOptions) {
        guard let scene = scene as? UIWindowScene else { return }
        let window = UIWindow(windowScene: scene)
        window.rootViewController = RootController(rootView: AccountsView())
        window.makeKeyAndVisible()
        self.window = window
    }
}

/// Hosts the app's screens, and shows the status bar each one asks for with `statusBarStyle(_:)`.
final class RootController: UIHostingController<AccountsView> {
    fileprivate static weak var current: RootController?

    fileprivate var statusBarStyle = UIStatusBarStyle.lightContent {
        didSet { setNeedsStatusBarAppearanceUpdate() }
    }

    override var preferredStatusBarStyle: UIStatusBarStyle { statusBarStyle }

    /// Keeps the style here, rather than with the navigation controller inside NavigationStack.
    override var childForStatusBarStyle: UIViewController? { nil }

    override init(rootView: AccountsView) {
        super.init(rootView: rootView)
        RootController.current = self
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("RootController isn't made from a storyboard") }
}

extension View {
    /// Shows the status bar in `style` while this screen is on top.
    func statusBarStyle(_ style: UIStatusBarStyle) -> some View {
        onAppear { RootController.current?.statusBarStyle = style }
    }
}
