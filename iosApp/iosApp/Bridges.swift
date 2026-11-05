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
    /// with "+" or an IDD such as "00", else national) and doesn't require a valid number. PhoneNumberKit strips the
    /// IDD, so a number from another country ("0092 300 1234567" in AE) is shown international to keep its code.
    func formatPhone(phone: String, countryIso: String) -> String? {
        guard let parsed = try? phones.parse(phone, withRegion: countryIso, ignoreType: true) else { return nil }
        let national = !phone.trimmingCharacters(in: .whitespaces).hasPrefix("+")
            && parsed.countryCode == phones.countryCode(for: countryIso)
        return phones.format(parsed, toType: national ? .national : .international)
    }

    /// Phase 5 step B: GIDSignIn.
    let googleIdTokenProvider: GoogleIdTokenProvider = NotConfiguredGoogleIdTokenProvider.shared
}
