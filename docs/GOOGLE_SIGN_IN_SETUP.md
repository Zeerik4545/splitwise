# Google Sign-In: Console Setup

The code side (Credential Manager → Firebase `GoogleAuthProvider`) ships in M1. These steps happen in Firebase / Google Cloud and must be done by a project owner. Until they're done, the "Continue with Google" button shows *"Google sign-in isn't set up yet"* instead of crashing.

| | |
|---|---|
| Firebase project | `splitwise-9d8c08` |
| Android package | `com.nexanod.bill_buddy` |
| Debug SHA-1 (this Mac's `~/.android/debug.keystore`) | `EB:5D:61:86:58:59:77:F9:1B:F2:10:66:A6:96:CF:F7:85:DC:C8:BE` |
| Debug SHA-256 | `95:66:F8:03:7E:06:2C:C7:C7:5D:B7:F6:01:66:7F:81:62:1C:92:BD:C2:71:D9:C6:7E:3E:79:D7:D9:AB:95:4A` |

Each developer machine has its own debug keystore. Run `./gradlew signingReport` on every machine that builds the app and register its SHA-1 too.

## Steps

1. **Enable the provider.** Firebase Console → Authentication → Sign-in method → **Google** → Enable. Set a project support email, then Save. PPublic facing name project-53410438047
2. **Register fingerprints.** Firebase Console → Project settings → Your apps → Android `com.nexanod.bill_buddy` → **Add fingerprint**. Add the SHA-1 and SHA-256 above. Do the same later for the release / Play App Signing keys.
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
