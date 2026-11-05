import AuthenticationServices
import Foundation
import GoogleSignIn
import PhoneNumberKit
import Shared
import UIKit

/// The Swift-only SDKs the shared Kotlin code needs (shared/src/iosMain/.../MainViewController.kt `IosBridges`).
final class Bridges: NSObject, IosBridges {
    private let phones = PhoneNumberUtility()

    /// Android: PhoneNumberUtils.formatNumberToE164, which returns null for a number that can't exist in the country.
    func nationalToE164(number: String, countryIso: String) -> String? {
        guard let parsed = try? phones.parse(number, withRegion: countryIso) else { return nil }
        return phones.format(parsed, toType: .e164)
    }

    /// Android: PhoneNumberUtils.formatNumber, which keeps the number's original format (international when typed
    /// with "+" or an IDD such as "00", else national) and doesn't require a valid number. PhoneNumberKit strips the
    /// IDD, so a number from another country ("0092 300 1234567" in AE) is shown international to keep its code.
    func formatPhone(phone: String, countryIso: String) -> String? {
        guard let parsed = try? phones.parse(phone, withRegion: countryIso, ignoreType: true) else { return nil }
        let national = !phone.trimmingCharacters(in: .whitespaces).hasPrefix("+")
            && parsed.countryCode == phones.countryCode(for: countryIso)
        return phones.format(parsed, toType: national ? .national : .international)
    }

    // MARK: Google (GIDSignIn). The redirect comes back through iOSApp's onOpenURL.

    /// The iOS OAuth client id from the bundled GoogleService-Info.plist, as Firebase's iOS setup reads it. Nil also
    /// while the plist's REVERSED_CLIENT_ID isn't a URL scheme of the app yet (the project.yml step in
    /// docs/GOOGLE_SIGN_IN_SETUP.md): GIDSignIn.signIn raises an uncatchable NSInvalidArgumentException then.
    private static var googleClientID: String? {
        guard let path = Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist"),
              let plist = NSDictionary(contentsOfFile: path),
              let id = plist["CLIENT_ID"] as? String, !id.isEmpty,
              let reversed = plist["REVERSED_CLIENT_ID"] as? String else { return nil }
        let urlTypes = Bundle.main.object(forInfoDictionaryKey: "CFBundleURLTypes") as? [[String: Any]] ?? []
        let schemes = urlTypes.flatMap { $0["CFBundleURLSchemes"] as? [String] ?? [] }
        return schemes.contains { $0.caseInsensitiveCompare(reversed) == .orderedSame } ? id : nil
    }

    func signInWithGoogle(onResult: @escaping (GoogleTokenResult) -> Void) {
        // The same words as Android's CredentialManagerGoogleIdTokenProvider.
        let failed = GoogleTokenResultError(message: "Google sign-in didn't finish. Check your connection and try again.")
        guard let clientID = Bridges.googleClientID else { return onResult(GoogleTokenResultNotConfigured.shared) }
        guard let presenter = Bridges.topViewController() else { return onResult(failed) }
        GIDSignIn.sharedInstance.configuration = GIDConfiguration(clientID: clientID)
        GIDSignIn.sharedInstance.signIn(withPresenting: presenter) { result, error in
            if let error = error as NSError? {
                let cancelled = error.domain == kGIDSignInErrorDomain && error.code == GIDSignInError.canceled.rawValue
                return onResult(cancelled ? GoogleTokenResultCancelled.shared : failed)
            }
            guard let user = result?.user, let idToken = user.idToken?.tokenString else { return onResult(failed) }
            // Firebase's iOS Google credential needs the access token too.
            onResult(GoogleTokenResultSuccess(idToken: idToken, accessToken: user.accessToken.tokenString))
        }
    }

    // MARK: Sign in with Apple (ASAuthorizationController)

    /// Set from DEVELOPMENT_TEAM (project.yml): without an Apple team the app has no Sign in with Apple App ID, and
    /// Apple would only answer error 1000.
    var appleSignInAvailable: Bool {
        !((Bundle.main.object(forInfoDictionaryKey: "OweOrbitAppleTeam") as? String) ?? "").isEmpty
    }

    private var appleFlow: AppleFlow? // the controller holds its delegate weakly

    /// Sign-in and re-authentication both come here. A request still pending when the next one starts ends as
    /// cancelled, so its caller isn't left waiting (its controller drops the released delegate and never answers).
    func signInWithApple(hashedNonce: String, onResult: @escaping (String?, String?, String?, Error?) -> Void) {
        appleFlow?.finish(nil, nil, nil, ASAuthorizationError(.canceled))
        let request = ASAuthorizationAppleIDProvider().createRequest()
        request.requestedScopes = [.fullName, .email]
        request.nonce = hashedNonce
        let flow = AppleFlow(done: onResult)
        appleFlow = flow
        let controller = ASAuthorizationController(authorizationRequests: [request])
        controller.delegate = flow
        controller.presentationContextProvider = flow
        controller.performRequests()
    }

    // MARK: Presentation

    static var keyWindow: UIWindow? {
        UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.flatMap(\.windows).first { $0.isKeyWindow }
    }

    static func topViewController() -> UIViewController? {
        var top = keyWindow?.rootViewController
        while let presented = top?.presentedViewController { top = presented }
        return top
    }
}

/// One Apple request: Apple's ID token, authorization code and (first time only) name, or the error, to Kotlin.
/// It answers once: whichever of Apple or a newer request finishes it first.
private final class AppleFlow: NSObject, ASAuthorizationControllerDelegate, ASAuthorizationControllerPresentationContextProviding {
    private var done: ((String?, String?, String?, Error?) -> Void)?

    init(done: @escaping (String?, String?, String?, Error?) -> Void) {
        self.done = done
    }

    func finish(_ idToken: String?, _ code: String?, _ name: String?, _ error: Error?) {
        let done = self.done
        self.done = nil
        done?(idToken, code, name, error)
    }

    func authorizationController(controller: ASAuthorizationController, didCompleteWithAuthorization authorization: ASAuthorization) {
        let credential = authorization.credential as? ASAuthorizationAppleIDCredential
        let idToken = credential?.identityToken.flatMap { String(data: $0, encoding: .utf8) }
        let code = credential?.authorizationCode.flatMap { String(data: $0, encoding: .utf8) }
        let name = credential?.fullName.map { PersonNameComponentsFormatter().string(from: $0) }
        finish(idToken, code, name, nil)
    }

    func authorizationController(controller: ASAuthorizationController, didCompleteWithError error: Error) {
        finish(nil, nil, nil, error)
    }

    func presentationAnchor(for controller: ASAuthorizationController) -> ASPresentationAnchor {
        Bridges.keyWindow ?? ASPresentationAnchor()
    }
}
