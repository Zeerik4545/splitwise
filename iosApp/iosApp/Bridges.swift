import Foundation
import PhoneNumberKit
import Shared

/// The Swift-only SDKs the shared Kotlin code needs (shared/src/iosMain/.../MainViewController.kt `IosBridges`).
final class Bridges: NSObject, IosBridges {
    private let phones = PhoneNumberUtility()

    /// Android: PhoneNumberUtils.formatNumberToE164, which returns null for a number that can't exist in the country.
    func nationalToE164(number: String, countryIso: String) -> String? {
        guard let parsed = try? phones.parse(number, withRegion: countryIso) else { return nil }
        return phones.format(parsed, toType: .e164)
    }

    /// Android: PhoneNumberUtils.formatNumber, which keeps the number's original format (international when typed
    /// with "+", else national) and doesn't require a valid number.
    func formatPhone(phone: String, countryIso: String) -> String? {
        guard let parsed = try? phones.parse(phone, withRegion: countryIso, ignoreType: true) else { return nil }
        return phones.format(parsed, toType: phone.trimmingCharacters(in: .whitespaces).hasPrefix("+") ? .international : .national)
    }

    /// Phase 5 step B: GIDSignIn.
    let googleIdTokenProvider: GoogleIdTokenProvider = NotConfiguredGoogleIdTokenProvider.shared
}
