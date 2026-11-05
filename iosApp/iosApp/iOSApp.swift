import GoogleSignIn
import Shared
import SwiftUI

@main
struct iOSApp: App {
    init() {
        FirebaseSetup.configure()
    }

    var body: some Scene {
        WindowGroup {
            ComposeView().ignoresSafeArea()
                // Google sign-in returns through the reversed client id URL scheme (project.yml CFBundleURLTypes).
                .onOpenURL { GIDSignIn.sharedInstance.handle($0) }
        }
    }
}

/// Hosts the shared Compose UI (shared/src/iosMain/.../MainViewController.kt).
struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController(bridges: Bridges())
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
