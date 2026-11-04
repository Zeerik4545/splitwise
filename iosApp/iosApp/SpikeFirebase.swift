import FirebaseCore

/// Phase 0 spike: Firebase without a GoogleService-Info.plist, for the local emulators only
/// (iosApp/spike-emulator). Phase 5 replaces this with the real plist and `FirebaseApp.configure()`.
enum SpikeFirebase {
    static func configure() {
        let options = FirebaseOptions(googleAppID: "1:000000000000:ios:0000000000000000", gcmSenderID: "000000000000")
        options.projectID = "demo-spike"
        options.apiKey = "AIzaSyA00000000000000000000000000000000"
        FirebaseApp.configure(options: options)
    }
}
