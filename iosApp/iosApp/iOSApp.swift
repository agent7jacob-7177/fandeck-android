import Shared
import SwiftUI
import UIKit

/// Starts the shared app and registers the daily background refresh before launch finishes
/// (BGTaskScheduler requires it; a tapped pinned-card alert is seen from here too).
final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        IosApp.shared.registerBackgroundTasks()
        IosApp.shared.start()
        return true
    }
}

/// The iOS shell around the shared Compose app (`MainViewController()` in `:shared`).
@main
struct IOSApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate

    var body: some Scene {
        WindowGroup {
            ComposeView()
                .ignoresSafeArea()
        }
    }
}

/// Hosts the Compose UI full-screen; Compose applies the safe-area insets itself.
struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        IosAppKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
