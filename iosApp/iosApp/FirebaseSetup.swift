import FirebaseCore
import Foundation
import Shared

/// Firebase for the shared Kotlin layer (GitLive wraps these SDKs). Debug builds talk to the local emulators, so they
/// need no GoogleService-Info.plist: the options only have to name the emulators' project. Release gets the real plist
/// and `FirebaseApp.configure()` in Phase 5.
enum FirebaseSetup {
    static func configure() {
        #if DEBUG
        let options = FirebaseOptions(googleAppID: "1:000000000000:ios:0000000000000000", gcmSenderID: "000000000000")
        options.projectID = "splitwise-9d8c08" // = .firebaserc, so the emulators serve the same data as the Android app
        options.apiKey = "AIzaSyA00000000000000000000000000000000"
        FirebaseApp.configure(options: options)

        // Phase 3 smoke: `-firebaseSmoke <email> <password>` runs the shared Firebase layer against the emulators.
        let args = ProcessInfo.processInfo.arguments
        if let i = args.firstIndex(of: "-firebaseSmoke"), i + 2 < args.count {
            FirebaseSmokeKt.runFirebaseSmoke(email: args[i + 1], password: args[i + 2])
        }
        #endif
    }
}
