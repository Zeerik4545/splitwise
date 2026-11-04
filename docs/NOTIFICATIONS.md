# Push notifications

Status: built 2026-10-22, waiting for the one-time setup below. Firebase stays on the free Spark plan (no Cloud Functions); the sender is a small relay on the **Cloudflare Workers free plan**.

## How it works

```
 phone A (actor)                       relay (Cloudflare Worker)                       phone B (recipient)
 ───────────────                       ─────────────────────────                       ───────────────────
 write to Firestore ──ack──▶
 POST /notify ───────────────────────▶ verify A's Firebase ID token
   { type, ids }                       read the docs (service account, Firestore REST)
   Bearer <ID token>                   A really did it? recently? → recipients, text
                                       read users/{B}/devices ────▶ FCM v1, data-only ──▶ PushService
                                       FCM says UNREGISTERED → delete that device doc       builds the notification
```

1. **Registration.** While someone is signed in, each install keeps `users/{uid}/devices/{installationId}` = `{ token, platform: "android" | "ios", updatedAt }` (written at sign-in and app start, and when FCM rotates the token). Sign-out first deletes that doc (waiting up to 2 s for the server when online), deletes the FCM token and clears the notification shade. Owner-only rules; see "Push devices" in `FIRESTORE_SCHEMA.md`.
2. **Trigger.** Once the **server** has a write, the app calls the relay with its ID token and only *what happened* (a type and ids). It never sends recipients or text.
   - Creates (expense, payment or reversal, group, invitation, friend link) go through `PendingWrites`, which calls `onConfirmed` when the ack arrives: at once, after going back online, or, if the app was killed first, when `recheck` finds the document on the server at the next start.
   - Expense edit / delete / restore and "owner adds a member" are online-only and awaited, so their success is the ack.
   - If the app dies before the ack and only reopens after the relay's 10-minute recency window, the relay refuses the event as stale: no push, but the change itself is safe and shows in Activity (`ponytail:` in `FirestoreSplitwiseRepository`).
3. **Relay.** `relay/src/index.js` verifies the token, rate-limits, reads the documents with a service account, checks the caller is the actor and the event is recent, picks recipients (everyone involved minus the caller), writes the text, and sends a **data-only, high-priority** FCM message to each of their Android devices (iOS: see "iOS delivery").
4. **Device.** `PushService` hands the data to `Push.show`. The app picks the channel, the bundle (one summary per group), the lock-screen version and the tap target, so all of that stays under the app's control.

### Events

| App sends (`type`, ids) | Relay checks | Who hears | Push `kind` |
|---|---|---|---|
| `expense_added` `{expenseId}` | `createdBy` = caller, `createdAt` < 10 min, not deleted | payer + split members, minus the caller | `expense_added` |
| `expense_changed` `{expenseId}` | `updatedBy` = caller, `updatedAt` < 10 min, `revisions/{version}.editedBy` = caller | people in the expense before **or** after the change | `expense_edited` / `expense_deleted` / `expense_restored` (from the revision) |
| `payment_added` `{settlementId}` | `createdBy` = caller, `createdAt` < 10 min | the other party | `payment_added`, or `payment_reversed` ("Not received") |
| `group_created` `{groupId}` | `createdBy` = caller, `createdAt` < 10 min | members the creator added; registered users invited by email in the same batch | `added_to_group` / `group_invite` |
| `member_added` `{groupId, memberId}` | caller owns the group, `memberId` is a member, the group log has the caller's `MEMBER_ADDED` for them < 10 min ago | that member | `added_to_group` |
| `invitation_sent` `{invitationId}` | `invitedBy` = caller, PENDING, `createdAt` < 10 min | the account with that email, if any | `group_invite` / `friend_invite` |
| `friend_added` `{friendId}` | both `friendIds` lists hold each other | that friend | `friend_added` |

Group items reach only the group's **current members**, whatever ids the document lists. Guests (`guest_…`) never get pushes.

### On the device

| Kind | Channel | Tap opens |
|---|---|---|
| `expense_added` / `_edited` / `_restored` | Expenses | expense detail (Activity tab) |
| `expense_deleted` | Expenses | its group, or Activity for a direct expense |
| `payment_added` / `payment_reversed` | Payments | payment detail (its ⋮ menu reverses it: "Not received") |
| `added_to_group` | Groups & invites | the group |
| `group_invite` / `friend_invite` | Groups & invites | Groups & People, where invitations are answered |
| `friend_added` | Groups & invites | the friend |

- **Channels:** "Expenses", "Payments", "Groups & invites", created at app start so they're listed in system settings right away. Muting a kind is the system's per-channel switch; the app has no toggles of its own. The Account hub's **Notifications** row shows On/Off and opens the system settings.
- **Lock screen:** `VISIBILITY_PRIVATE`. The public version is the app name plus a line without names or amounts ("New expense in Weekend Trip").
- **Grouping:** one bundle and summary per group (`direct` and `people` for the rest). Each item has its own tag, so an edit or delete replaces the earlier notification and alerts only once.
- **Wrong account:** each push names its recipient. A phone that has since signed out or switched accounts drops it.
- **Permission (Android 13+):** asked once, never at launch. The ask comes right after the user's circle grows past what the server first reported (they create or join a group, add a friend, or are added), with a short explanation first. The system dialog follows only "Turn on". After that, the Account row is the way back in.
- **Deep links:** the notification's intent carries `DeepLinks.EXTRA`. `MainActivity` turns it into a `NavKey` and passes it down like a join link (`MainNavigation` → `AppShell`), and `ShellNavState.open` puts it on the right tab.

### iOS delivery

iOS can't run app code to build a notification when the app is killed, so for an iOS device the relay sends a visible alert instead of a data-only message. Android is unchanged.

- **Device doc:** `platform: "ios"` (the rules accept `android` or `ios`). A doc with no or an unknown platform is treated as Android, which is what every older doc holds.
- **Message:** the same `data` keys (FCM delivers them as custom APNs payload keys) plus an `apns` block:
  - headers `apns-priority: 10`, `apns-push-type: alert`, `apns-expiration` = now + 24 h (Android's `ttl`), and `apns-collapse-id` = the item's tag (`expense:<id>`, `payment:<id>`, …), left out if it would pass APNs' 64-byte limit or there is none (a kind `PushMessage.parse` doesn't know, or its id is missing: the alert still goes);
  - `aps.alert {title, body}`, `sound: default`, and `thread-id` = the bundle (the group id, else `direct` or `people`).
  The tag and bundle are ported from `PushMessage.parse` in `PushModel.kt` (`relay/src/apns.js`), so both platforms replace and group the same way.
- **The iOS app must:** register for remote notifications (APNs), give the FCM registration token from `MessagingDelegate` to the shared registration code, which writes the doc with `platform: "ios"`; on tap (`didReceive`), pass `userInfo` (the data keys) to the shared code, which checks `recipient` and opens the deep link like Android; in the foreground (`willPresent`), show a banner.
- **Known gap:** iOS shows the alert before the app can drop a push meant for an account that has since signed out. It is rare, because sign-out deletes the device doc and the token.
- **One-time setup (you):** create an APNs auth key (.p8) in the Apple Developer account and upload it in Firebase console → Project settings → Cloud Messaging → Apple app configuration. Without it, FCM can't reach iOS devices.

### Security (relay)

- **ID token:** RS256 against Google's securetoken keys (`jose`, keys cached per isolate), with `iss` = `https://securetoken.google.com/splitwise-9d8c08`, `aud` = `splitwise-9d8c08`, and `exp` / `iat` / `sub` required. Unsigned tokens are accepted only when `EMULATOR=true` **and** the request arrives on a local host name (`localhost`, `127.0.0.1`, `10.0.2.2`). `npm run dev` sets that flag; a deployed Worker is never reached that way.
- **Caller:** must be the actor recorded by the rules-validated document (`createdBy`, `updatedBy` + revision `editedBy`, `invitedBy`, the group owner plus their `MEMBER_ADDED` log entry), and the event must be under 10 minutes old (server timestamps).
- **Request:** recipients and text are never taken from the client. Unknown types get 400 (no prototype lookups). Ids containing `/` are refused (no path injection). Bodies are capped at 4 KB.
- **Abuse:** 30 calls per minute per caller, and the same event is sent once. Both are per isolate (`ponytail:` notes). The client only learns "ok", never who was notified.
- **Privacy:** no emails, phone numbers, tokens or document paths in logs (invitation ids contain emails). Invocation logs are off because they could carry the `Authorization` header.
- **Token hygiene:** a token FCM reports as `UNREGISTERED` / `NOT_FOUND` has its device doc deleted.

### Limits (free plans)

- **Workers free:** 100k requests a day, 10 ms CPU and 50 subrequests per request. One event costs about 3–6 Firestore reads, plus one device list per recipient and one FCM call per device. A group of more than about 20 people, each with several devices, loses the tail (`ponytail:` in `deliver`).
- **Firestore (Spark):** 50k reads a day. Each push event costs roughly 5 + recipients reads.
- **Re-invites:** a re-invite (DECLINED / CANCELLED → PENDING) keeps the original `createdAt`, so it doesn't push. Friend links have no timestamp, so `friend_added` can't be checked for recency; de-duplication and the rate limit bound repeats.
- **Language:** the text is English, written by the relay.

## One-time setup (you)

You need the Firebase console (project `splitwise-9d8c08`) and a free Cloudflare account. Run the commands from `relay/`.

1. **Enable the FCM v1 API.** Firebase console → ⚙ Project settings → **Cloud Messaging**. Under "Firebase Cloud Messaging API (V1)", make sure it says **Enabled**. If it doesn't, open the ⋮ menu → "Manage API in Google Cloud Console" → **Enable**.
2. **Create a service-account key.** Project settings → **Service accounts** → "Firebase Admin SDK" → **Generate new private key** → Generate. Save the file as `relay/key.json` (git ignores it). The default `firebase-adminsdk-…` account can already send FCM and read and write Firestore.
3. **Install and log in:** `npm ci`, then `npx wrangler login` (opens the browser; free plan is fine).
4. **Deploy:** `npx wrangler deploy`. The first time, it asks you to pick a `workers.dev` subdomain. It prints the URL, e.g. `https://splitwise-relay.<you>.workers.dev`.
5. **Add the key as a secret, then delete the file:**
   ```
   npx wrangler secret put FIREBASE_SERVICE_ACCOUNT < key.json
   rm key.json
   ```
   Adding a secret redeploys the Worker with it. This step comes after the deploy so the secret has a Worker to attach to; otherwise wrangler asks whether to create one, and it can't ask while it reads the key from a file.
6. **Point release builds at it:** in `app/build.gradle.kts`, under `release`, set `buildConfigField("String", "RELAY_URL", "\"https://splitwise-relay.<you>.workers.dev\"")` (no trailing slash) and rebuild. Until then, release builds register for push but never trigger one.
7. **Deploy the rules** with the new `users/{uid}/devices` block: `firebase deploy --only firestore:rules`.

Check it: `npx wrangler tail` streams the Worker's logs. A request with no token answers `401`:

```
curl -X POST https://splitwise-relay.<you>.workers.dev/notify
```

To rotate the key, generate a new one in the console, run step 5 again, then delete the old key in Google Cloud → IAM → Service accounts → Keys.

## Local testing (debug builds)

Debug builds use the local Auth/Firestore emulators and `RELAY_URL = http://10.0.2.2:8787` (the host machine, as the Android emulator sees it).

1. `firebase emulators:start` (Auth 9099, Firestore 8080).
2. In `relay/`, run `npm run dev`. This is `wrangler dev --ip 0.0.0.0 --var EMULATOR:true`: it accepts the Auth emulator's unsigned tokens and reads the Firestore emulator (`FIRESTORE_EMULATOR_HOST`, default `127.0.0.1:8080`) with its rule-bypassing `owner` token.
3. Without credentials, the relay logs `{"dryRun":"<kind>"}` for each push it would send, which is enough to check recipients and wording.
4. To get real pushes on the emulator's phone, which has a real FCM token, give the dev relay the key on one line:
   ```
   echo "FIREBASE_SERVICE_ACCOUNT='$(jq -c . key.json)'" > .dev.vars
   ```
   `.dev.vars` is git-ignored.
5. Run the relay's tests with `npm test` (`node --test`; Google's keys, OAuth, Firestore and FCM are faked).

## Files

- **App, notifications:** `app/src/main/java/com/example/splitwise/notifications/`
  - `PushModel.kt`: relay events, push parsing, deep links, `ShellNavState.open`. Pure; tested by `PushModelTest`.
  - `Push.kt`: registration, the relay call and notification building.
  - `PushService.kt`
  - `NotificationPermission.kt`: the pre-prompt, the settings intent.
- **App, hooks:**
  - `PendingWrites.onConfirmed`
  - `FirestoreSplitwiseRepository`: push wiring, sign-out, expense change and member-add hooks.
  - `MainActivity`, `Navigation.kt` and `AppShell`: deep links.
  - The Account hub row.
- **Relay:** `relay/src/index.js`, `relay/test/relay.test.js`, `relay/wrangler.jsonc`.
- **Rules:** the `users/{userId}/devices/{deviceId}` block in `firestore.rules`, and `DeviceRulesTest` (androidTest).
