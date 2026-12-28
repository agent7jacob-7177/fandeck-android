import Shared
import UIKit

/// Starts the shared app and registers the daily background refresh before launch finishes
/// (BGTaskScheduler requires it; a tapped pinned-card alert is seen from here too).
/// The shell is UIKit, not a SwiftUI `App`: SwiftUI's host does not let the app set the status bar style.
@main
final class AppDelegate: UIResponder, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        IosApp.shared.registerBackgroundTasks()
        IosApp.shared.start()
        return true
    }

    func application(
        _ application: UIApplication,
        configurationForConnecting connectingSceneSession: UISceneSession,
        options: UIScene.ConnectionOptions
    ) -> UISceneConfiguration {
        let configuration = UISceneConfiguration(name: nil, sessionRole: connectingSceneSession.role)
        configuration.delegateClass = SceneDelegate.self
        return configuration
    }
}

final class SceneDelegate: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options: UIScene.ConnectionOptions) {
        guard let windowScene = scene as? UIWindowScene else { return }
        let window = UIWindow(windowScene: windowScene)
        window.backgroundColor = UIColor(named: "LaunchBackground")
        window.rootViewController = RootViewController()
        window.makeKeyAndVisible()
        self.window = window
    }
}

/// Hosts the shared Compose app (`MainViewController()` in `:shared`) full-screen; Compose applies the
/// safe-area insets itself. It has the status bar style the shared app asks for (`IosStatusBar`).
final class RootViewController: UIViewController {
    override var preferredStatusBarStyle: UIStatusBarStyle {
        // `.default` leaves the choice to iOS, as on the table.
        IosStatusBar.shared.light ? .lightContent : .default
    }

    override func viewDidLoad() {
        super.viewDidLoad()
        IosStatusBar.shared.onChange = { [weak self] in
            MainActor.assumeIsolated { self?.setNeedsStatusBarAppearanceUpdate() }
        }
        let content = IosAppKt.MainViewController()
        addChild(content)
        content.view.frame = view.bounds
        content.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(content.view)
        content.didMove(toParent: self)
    }
}
