# Google Play launch packet — OweOrbit

This is the working launch checklist for the public Android release. The public app name is **OweOrbit** and the permanent package is `app.oweorbit.android`.

## Current evidence

- `./gradlew :app:testDebugUnitTest :shared:testAndroidHostTest :app:bundleRelease` passes. The domain tests (money, split, ledger, activity, email) live in `:shared` since the iOS port's Phase 1, so `:app:testDebugUnitTest` alone no longer runs them.
- Release gate, before every Play upload: with `firebase emulators:start` (Auth 9099, Firestore 8080) running, `./gradlew :app:connectedDebugAndroidTest` passes on the emulator. This is the full device suite (all of `app/src/androidTest`, 240 tests, including the 13 `*RulesTest` classes). It runs only before a release, not after each rules or code change.
- `tools/build_play_bundle.sh` produces an upload-signed `app/build/outputs/bundle/release/app-release.aab`.
- Release target SDK is 36, matching the current Google Play new-app requirement for Android 16 / API 36.
- The release bundle is 18 MB and contains 64-bit plus 32-bit native `androidx.graphics.path` libraries; APK zip alignment was checked for 16 KB pages.
- Public policy pages are live:
  - `https://splitwise-9d8c08.web.app/privacy/`
  - `https://splitwise-9d8c08.web.app/delete-account/`
  - `https://splitwise-9d8c08.web.app/terms/`
- The app's Account → Privacy & data screen links to the privacy page and deletes the account in the app (Delete account: re-authenticate, then the account is deleted straight away once every balance is settled). The deletion page describes that path and the email fallback.
- A 512×512 PNG store icon is available at `app/src/main/res/drawable-nodpi/app_logo_azure.png`.
- 1080×2400 phone screenshots are available under `docs/screenshots/2026-10-29/`; recommended listing images are `overview__light.png`, `group_detail__light.png`, `expense_detail__light.png`, and `account_privacy__light.png`.
- The name **OweOrbit** passed exact web/App Store/Google Play search checks on October 29, 2026; this is an availability screen, not legal trademark clearance.

## Play Console values

- App name: `OweOrbit`
- Package name: `app.oweorbit.android` (permanent Play identity)
- Default language: English (United States)
- App type: App
- Suggested category: Finance
- Ads: No
- Target audience: Adults / not designed for children
- Privacy policy: `https://splitwise-9d8c08.web.app/privacy/`
- Account deletion URL: `https://splitwise-9d8c08.web.app/delete-account/`
- Support email: `tahirniacci@gmail.com`

## Store listing draft

Short description (under 80 characters):

> Track shared expenses, split bills, and settle up clearly.

Full description:

> OweOrbit keeps shared money simple. Record who paid, see who owes whom, and settle up with a clear trail that everyone in the group can understand.
>
> Use OweOrbit for flatmates, trips, dinners, utilities, rent, and everyday shared expenses.
>
> • Create groups or track a one-to-one balance
> • Split expenses equally, by exact amounts, percentages, or shares
> • Record payments and see what remains per currency
> • Invite people by email, link, or as guests without an account
> • Keep working offline and sync when you reconnect
> • Review activity, corrections, and deleted-expense history
> • Use email/password or Google sign-in
> • No ads and no in-app money transfers — OweOrbit is a ledger, not a wallet
>
> OweOrbit never silently converts currencies or hides the math. Every balance is connected to the expenses, shares, settlements, and corrections behind it.

## Data Safety working draft

Complete the Play Console form from the actual implementation and privacy policy. The likely disclosures are:

| Data type | Collected? | Shared? | Purpose | Optional? | Deletion request |
|---|---:|---:|---|---:|---:|
| Name | Yes | No | App functionality / account management | No | Yes |
| Email address | Yes | No | Account management / app functionality | No | Yes |
| Phone number | Optional | No | Friend lookup | Yes | Yes |
| Financial information / other | Yes | No | Shared expense ledger | User-provided | Yes, subject to shared-history retention |
| User-generated content | Yes | No | Groups, expenses, notes, settlements | User-provided | Yes, subject to shared-history retention |
| Device or other IDs / notification token | Yes when push is enabled | Service provider only | App functionality / notifications | Yes | Yes |
| Contacts | No server collection | No | On-device invite picker only | Yes | N/A |

All server traffic uses encrypted transport. The app does not use advertising IDs or analytics. Firebase Authentication, Cloud Firestore, Firebase Cloud Messaging, and the notification relay are service providers needed to operate the app.

## Testing and review

1. Create the Play app only after the public name and permanent package are confirmed.
2. Upload the AAB from `tools/build_play_bundle.sh` to Internal testing first.
3. Add a dedicated reviewer/test account with non-sensitive demo data and prepare the Play Console App access instructions.
4. Run the core journeys: sign-up, email verification, Google sign-in, create group, invite, add expense, edit/delete/restore, settle up, offline/reconnect, notification permission, and in-app account deletion (Account → Privacy & data → Delete account).
5. If this personal developer account was created after November 13, 2023, run a Closed test with at least 12 testers continuously opted in for 14 days before applying for production access.
6. Before production submission, add the Play App Signing certificate SHA-1 to Firebase Authentication and update `hosting/public/.well-known/assetlinks.json` with the Play signing SHA-256. The current asset link is for the debug certificate and is not sufficient for the Play-installed app.

## Known blockers

- Play app has not been created yet.
- Play App Signing certificate is not available until the app is created and the first bundle is configured.
- The current checkout has unrelated uncommitted user changes; they must be preserved while final release changes are reviewed.
- Store icon and phone screenshots are prepared locally; they still need to be uploaded in Play Console after the app is created.
