# Google Sign-In: Console Setup

The code side (Credential Manager → Firebase `GoogleAuthProvider`) ships in M1. These steps happen in Firebase / Google Cloud and must be done by a project owner. Until they're done, the "Continue with Google" button shows *"Google sign-in isn't set up yet"* instead of crashing.

| | |
|---|---|
| Firebase project | `splitwise-9d8c08` |
| Android package | `app.oweorbit.android` |
| Debug SHA-1 (this Mac's `~/.android/debug.keystore`) | `EB:5D:61:86:58:59:77:F9:1B:F2:10:66:A6:96:CF:F7:85:DC:C8:BE` |
| Debug SHA-256 | `95:66:F8:03:7E:06:2C:C7:C7:5D:B7:F6:01:66:7F:81:62:1C:92:BD:C2:71:D9:C6:7E:3E:79:D7:D9:AB:95:4A` |

Each developer machine has its own debug keystore. Run `./gradlew signingReport` on every machine that builds the app and register its SHA-1 too.

## Steps

1. **Enable the provider.** Firebase Console → Authentication → Sign-in method → **Google** → Enable. Set a project support email, then Save. PPublic facing name project-53410438047
2. **Register fingerprints.** Firebase Console → Project settings → Your apps → Android `app.oweorbit.android` → **Add fingerprint**. Add the SHA-1 and SHA-256 above. Do the same later for the release / Play App Signing keys.
3. **OAuth consent screen.** Google Cloud Console (same project) → Google Auth Platform → Branding / Audience. Set the app name and support email. **Done (2026-10-20): External, In production.** Sign-In with Google only requests the non-sensitive `openid`/`email`/`profile` scopes, so any Google account can sign in. No test-user list or verification review is needed, and the 100-user cap doesn't apply. (In *Testing* mode, only listed test users could sign in.)
4. **Download the config again.** Project settings → download `google-services.json` → replace `app/google-services.json`.
   - Check: the file's `oauth_client` list must now contain an entry with `"client_type": 3` (the web client). The app reads it as `R.string.default_web_client_id`.
   - Quick check: `grep -c '"client_type": 3' app/google-services.json` should print `1` or more.
5. **Rebuild** (`./gradlew :app:assembleDebug`).

## Emulator vs. real Firebase

`DefaultAppContainer` connects to the local Firebase emulators by default (`connectEmulators = true`). The Auth emulator accepts Google ID tokens without verifying them against Google. That's fine for UI testing, but a real end-to-end check needs `connectEmulators = false` and the steps above.

## Account-linking behaviour to know about

Firebase is set to *one account per email address* (the default). If someone signed up with email/password and later taps "Continue with Google" with the same Gmail address, Firebase signs them into the **same UID**. If their email/password account was **unverified**, Firebase removes the password provider, since Google is the trusted owner of that address. They can set a password again later through "Forgot password". The app keeps the same `users/{uid}` profile in both cases.

Known gap (scheduled for M4): an email someone was "added as a friend" with before signing up has a placeholder `users` doc under a different ID. It isn't merged on Google sign-in.

## iOS: Google sign-in (Phase 5)

The code is in `iosApp/iosApp/Bridges.swift` (`GIDSignIn`, GoogleSignIn-iOS 8.0 via SwiftPM). It reads `CLIENT_ID` from the bundled `GoogleService-Info.plist`. Without the plist, or while the plist's `REVERSED_CLIENT_ID` isn't one of the app's URL schemes yet (step 3), "Continue with Google" shows *"Google sign-in isn't set up yet"*. Without that check GIDSignIn would raise an exception that crashes the app. Firebase's iOS Google credential needs the access token as well as the ID token, so the iOS bridge passes both; Android still passes only the ID token.

1. **Enable Google first** (step 1 above), then Firebase Console → Project settings → Add app → **iOS**, bundle id `app.oweorbit.ios`. Download `GoogleService-Info.plist`. Because Google is enabled, it contains `CLIENT_ID` and `REVERSED_CLIENT_ID` (an iOS OAuth client is created for you). If it lacks them, download it again after enabling Google.
2. Put the file at `iosApp/iosApp/GoogleService-Info.plist`. It is git-ignored (`iosApp/.gitignore`).
3. Add the redirect URL scheme. In `iosApp/project.yml`, under `targets.iosApp.info.properties`, replace the commented example with the plist's `REVERSED_CLIENT_ID`:
   ```yaml
           CFBundleURLTypes:
             - CFBundleURLSchemes: [com.googleusercontent.apps.<the REVERSED_CLIENT_ID's number-and-hash>]
   ```
   Then run `cd iosApp && xcodegen`. `iOSApp.swift` already passes `onOpenURL` to `GIDSignIn.sharedInstance.handle`.

## Sign in with Apple (Phase 5, both platforms)

Code: `AppleSignInProvider` (`shared/.../data/auth/AppleSignIn.kt`).
- iOS: `ASAuthorizationController` in `Bridges.swift`, with the SHA-256 of a Kotlin nonce, then `OAuthProvider.credential("apple.com", idToken, rawNonce)` (`SignInBridges.ios.kt`).
- Android: Firebase's web flow (`WebFlowAppleSignInProvider`, a Custom Tab).

Until the steps below are done:
- iOS: the button shows *"Sign in with Apple isn't set up yet"* while `DEVELOPMENT_TEAM` is empty.
- Android: there is no Apple button. `BuildConfig.APPLE_SIGN_IN` (`app/build.gradle.kts`) is `false`, which makes `AppleSignInProvider.available` false. After steps 1-4, set it to `"true"` and try the web flow on a device against the real project before a Play release. Nobody has yet seen what the web flow shows for a disabled provider; the code assumes `ERROR_OPERATION_NOT_ALLOWED`, which maps to "isn't set up yet". Also check, for both sign-in and Delete account: rotate the phone while the Custom Tab is open, and repeat with Developer options → "Don't keep activities" on. The flow should finish, or a second tap should pick up `pendingAuthResult`, and the screen must not stay stuck on its progress indicator.

| | |
|---|---|
| Firebase project | `splitwise-9d8c08` |
| iOS bundle id / App ID | `app.oweorbit.ios` |
| Android package | `app.oweorbit.android` |
| Return URL (Firebase handler) | `https://splitwise-9d8c08.firebaseapp.com/__/auth/handler` |
| Domain | `splitwise-9d8c08.firebaseapp.com` |

1. **Apple Developer → Certificates, Identifiers & Profiles → Identifiers → App IDs:** register `app.oweorbit.ios` (explicit) with the **Sign in with Apple** capability ("Enable as a primary App ID").
2. **Identifiers → Services IDs:** create one, e.g. `app.oweorbit.signin` (any unused reverse-DNS id; Android's web flow uses it). Enable Sign in with Apple → Configure:
   - Primary App ID: `app.oweorbit.ios`.
   - Domains: `splitwise-9d8c08.firebaseapp.com`.
   - Return URL: `https://splitwise-9d8c08.firebaseapp.com/__/auth/handler`.
3. **Keys:** create a key with **Sign in with Apple** (primary App ID `app.oweorbit.ios`). Download the `.p8` (only once). Note the **Key ID** and your **Team ID** (top right of the developer portal).
4. **Firebase Console → Authentication → Sign-in method → Apple → Enable**:
   - Services ID: the one from step 2.
   - OAuth code flow configuration: Apple team ID, Key ID and the `.p8` contents.
   - Save. (iOS uses the bundle id. The Services ID and key let Firebase finish Android's web flow and revoke tokens when an account is deleted.)
5. **Private email relay:** Apple Developer → Services → Sign in with Apple for Email Communication → add the sender `noreply@splitwise-9d8c08.firebaseapp.com` (Firebase Auth's emails) and its domain. Otherwise verification and reset emails to `@privaterelay.appleid.com` addresses aren't delivered.
6. **Xcode project:** set `DEVELOPMENT_TEAM: <Team ID>` under `targets.iosApp.settings.base` in `iosApp/project.yml`, then `cd iosApp && xcodegen`. The `com.apple.developer.applesignin` entitlement (`iosApp/iosApp.entitlements`) is already there. The team also turns on the button (`OweOrbitAppleTeam` in the Info.plist).

**Account linking.** Firebase uses *one account per email address* here too. An Apple ID can share its real email with an existing email/password account. What happens then (`AppleSignInTest` covers each case against the Auth emulator):
- If Firebase answers "account exists with a different credential", the app shows the collision message ("…exists with a different sign-in method"), nobody is signed in, and the password account is unchanged.
- If Firebase links the two (the Auth emulator always does when both emails are verified), it is the same uid. The profile keeps its own name and the password still works. Apple's name is ignored.
- If the password account's email is unverified, the Apple ID gets that account and Firebase removes the password, as with Google. The profile keeps its name.

Production may choose between the first two cases differently from the emulator. Check it once the provider is on. **"Hide My Email"** users sign in with an `@privaterelay.appleid.com` address. Email invitations sent to their real address won't match them, but a phone number lookup still finds them. No work is planned for this.

**Name.** Apple shares the name only on the first authorization:
- iOS passes it into the new profile and the Auth display name.
- On Android, Firebase stores it as the Auth display name, and the profile takes it from there.

An existing profile keeps its name.

**Deleting an Apple account:** re-authenticate with Apple, then the deletion batch, then the token revoke, then `user.delete()`.
- The revoke is `revokeTokenWithAuthorizationCode(authorizationCode)` on iOS and `revokeAccessToken(<web flow credential's accessToken>)` on Android (firebase-auth 24.2.0 has it), as Firebase's Android guide says.
- A failed revoke is logged and the deletion goes on.
- The Auth emulator has no revoke endpoint (404), so against the emulator it always fails, harmlessly.
