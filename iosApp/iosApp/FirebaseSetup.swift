import FirebaseCore
import Foundation

/// Firebase for the shared Kotlin layer (GitLive wraps these SDKs). Debug builds talk to the local emulators (the Kotlin
/// side points Auth and Firestore at them), so they need no GoogleService-Info.plist: the options only have to name the
/// emulators' project. Release reads the bundled GoogleService-Info.plist; without one, Firebase stays unconfigured and
/// the app shows a "no Firebase configuration" screen instead of crashing (MainViewController.kt).
enum FirebaseSetup {
    static func configure() {
        #if DEBUG
        let options = FirebaseOptions(googleAppID: "1:000000000000:ios:0000000000000000", gcmSenderID: "000000000000")
        options.projectID = "splitwise-9d8c08" // = .firebaserc, so the emulators serve the same data as the Android app
        options.apiKey = "AIzaSyA00000000000000000000000000000000"
        FirebaseApp.configure(options: options)
        #else
        if Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") != nil {
            FirebaseApp.configure()
        } else {
            print("E/FirebaseSetup: no GoogleService-Info.plist in the bundle; Firebase is not configured")
        }
        #endif
    }
}
