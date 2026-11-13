# Release: Bill Buddy on Google Play

Package `com.nexanod.bill_buddy`, Firebase project `splitwise-9d8c08`. Code namespace stays `com.example.splitwise`;
users and Play never see it.

## One time

1. **Register the app in Firebase.** Console → Project settings → Add app → Android → package `com.nexanod.bill_buddy`,
   nickname "Bill Buddy". Download `google-services.json` and replace `app/google-services.json`. The build fails with
   *No matching client found for package name* until this is done.
2. **Create the upload key** (keep it and its passwords backed up somewhere safe; losing it means a Play support ticket):
   ```
   keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
   ```
   Then `keystore.properties` at the repo root (both are gitignored):
   ```
   storeFile=upload.jks
   storePassword=...
   keyAlias=upload
   keyPassword=...
   ```
3. **Register the SHAs** (`./gradlew signingReport`) on the new Firebase Android app: debug, upload key, and, after the
   first Play upload, the **Play App Signing** key (Play Console → Test and release → App integrity). Without the Play
   signing SHA, Google sign-in fails on installs from Play. Re-download `google-services.json` afterwards.
4. **App Links.** Add the upload and Play signing SHA-256 values to `hosting/public/.well-known/assetlinks.json`, then
   `firebase deploy --only hosting`.

## Every release

1. Bump `versionCode` (and `versionName`) in `app/build.gradle.kts`.
2. `./gradlew :app:bundleRelease` → upload `app/build/outputs/bundle/release/app-release.aab`.

## Before the first public release

Blockers (Play rejects or the app misbehaves without them):
- [ ] **Deploy rules and pages**: `firebase deploy --only firestore:rules,hosting`. Account deletion needs the new
      `deleted` field in the rules; hosting serves the privacy policy and deletion pages.
- [x] Account deletion: in the app (Account → Privacy & data) and on the web,
      `https://splitwise-9d8c08.web.app/delete-account/` (Play Console → App content → Data deletion).
- [x] Privacy policy: `https://splitwise-9d8c08.web.app/privacy/` (Play Console → App content → Privacy policy),
      linked from Privacy & data in the app. Have it read over before launch; requests by email go to
      ask2zeerik@gmail.com and must be answered within 30 days, as the page promises.
- [ ] **Firebase public-facing name.** Firebase → Authentication → Templates / Project settings → set to "Bill Buddy".
      It is `project-53410438047` today, and users see it in password-reset emails and on the Google sign-in sheet.
      Same for Google Cloud → Google Auth Platform → Branding (app name, logo, privacy policy link).
- [ ] Steps 1–4 above (Firebase app, upload key, SHAs, assetlinks).

Should do:
- [ ] Landing page (`hosting/public/index.html`): swap the APK link for the Play link at launch.
- [ ] Feature graphic and screenshots (docs/PLAY_LISTING.md).
- [ ] Crash reporting (none today; Firebase Crashlytics or Sentry).
- [ ] R8 (`isMinifyEnabled = true`) with keep rules for the Firestore DTOs; test a release build end to end first.
- [ ] `res/xml/data_extraction_rules.xml` is the template; decide what cloud backup may restore (sign-in session,
      offline cache).
