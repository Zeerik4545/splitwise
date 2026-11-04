# Splitwise Android: Product & Engineering Plan

Status: single source of truth, replacing `revamp/`, `architecture/` and `product-audit/` (all three are still in git history at `75f0642`)
Last updated: 2026-10-20

**Visual design: Metro Line** (chosen 2026-10-21; rules in [`design/METRO_UI_GUIDE.md`](design/METRO_UI_GUIDE.md), direction in `.impeccable/surfaces/`). The team lead's sign-off is still pending.

---

## 1. Product

> A trustworthy shared-money ledger: record, understand, and settle everyday expenses without accounting knowledge.

Four promises drive every decision:

1. **Capture it quickly.** A common equal-split expense takes under 45 seconds.
2. **Explain every number.** Every balance traces back to the expenses, shares, settlements and corrections behind it.
3. **Never fake success.** Pending, offline, failed and completed operations look different.
4. **Protect the relationship.** Corrections are recoverable, and shared history is permissioned and auditable.

### Scope

| In (private beta) | Later (public beta) | Out (not this repo / not v1) |
|---|---|---|
| Email/password + Google sign-in, verification, reset | Notifications + deep links | Holding or moving money, wallets, lending |
| Member-scoped Firestore rules with denial tests | Receipt attachments | Automatic FX conversion |
| Minor-unit money with currency; equal/exact/percent/shares splits | Statements / CSV export | OCR that silently creates records |
| Groups, people, guests, invitations | Account data export + deletion | Social feed, gamification, AI advice |
| Expense composer, detail, edit history, soft delete + undo | Group roles, archive, leave | iOS / web clients |
| Settle up, settlement detail, reversal | Recurring expenses, comments, custom categories, insights (only with evidence) | |
| Activity with search, filters, pagination | | |
| Loading / offline / pending / failed / retry states | | |
| Accessible, localizable UI | | |

### Policy decisions (settled)

| Topic | Policy |
|---|---|
| Money | Integer minor units plus ISO 4217 currency. Never binary floating point. |
| Group currency | Chosen at creation; locked after the first financial event. |
| Mixed currency | Separate balances per currency; never summed or converted silently. |
| Rounding | Leftover minor units go to participants in stable order (`SplitEngine`: one each to the lowest memberIds). Shown before save. |
| Overpayment | Blocked in settle-up. |
| Expense edits | The creator (later: also group admin) may correct. Each revision keeps actor, reason and timestamp. |
| Deletion | Soft delete, 30-second undo, audit event retained. |
| Guests | Group-scoped participants, never fake user accounts. Claiming one needs a verified email plus explicit consent. |
| Member removal | Blocked while the member's group balance is non-zero. |
| Group deletion | Owner-only, needs zero balances, gone for everyone (with its join link and the owner's invitations); its expenses and payments stay in each participant's history. Archive is still later. |
| Unfriending | Either friend, both sides at once; blocked while a direct balance between them is open. Shared groups and history stay. |
| Settlement correction | A linked reversal event; history is never rewritten. |
| Auth providers | **Email/password and Google.** |
| Analytics | Outcome classes only: no names, emails, titles, notes, amounts or tokens. |

---

## 2. Architecture

**Modular monolith, one app module, manual DI** (ADR-001, accepted). There isn't enough team or domain size yet to justify extra Gradle modules or Hilt.

```text
MainActivity → AppContainer (composition root) → Navigation → ViewModels
                     │ creates                                  │ depend on
                     ▼                                          ▼
              Firebase adapters ── implement ──►  repository contracts  ◄── fakes (tests)
                                                        │
                                                 pure domain (money, ledger)
```

Rules:

- Composables never construct Firebase, repositories or service locators.
- Domain code (`domain/`) depends only on Kotlin. No Android, no Firebase, no global state.
- Firebase adapters hold no UI state; Firestore DTOs are mapped to domain models at the adapter edge.
- Identity comes from `FirebaseAuth.currentUser.uid`, never from local IDs or UI state.
- Every write is a `suspend` function returning a typed result.
- Tests inject fakes. Production Firebase is only used in explicit emulator tests.

Target packages (create them as each milestone needs them, not ahead of time):

```text
com.example.splitwise
├── di/            composition root
├── domain/        auth, money, ledger, group policies, repository contracts
├── data/firebase/ adapters + DTO mapping, split by identity / groups / expenses / settlements
├── data/fake/     deterministic fakes for tests and previews
├── ui/<feature>/  auth, overview, groups, expense, settlement, activity, account
└── theme/
```

---

## 3. Where we are

Verified on the `Medium_Phone` emulator and in unit tests (former audit milestones M1–M7):

| Done | Evidence | Caveat carried forward |
|---|---|---|
| Real Firebase email/password auth, password toggle, typed auth errors, mock bypasses removed | `AuthScreenTest` 7/7 | No Google sign-in, email verification, reset or launch/session screen yet |
| Firestore rules with participant isolation; scoped `whereArrayContains` queries | `FirestoreSecurityRulesTest` 5/5 (emulator) | Rules key on `participantIds` / `memberIds` only; no roles yet |
| `Money` end to end, per-currency zero-sum `LedgerCalculator`, Firestore schema v2 | `LedgerCalculatorTest`, `DtoMappersTest`, `FirestoreLedgerWritesTest` (emulator) | Split method isn't stored; composer only offers equal / full-amount splits |
| Suspend `Result<T>` writes, in-flight spinners, dialogs stay open on failure | `SplitwiseRepositoryTest`, `MainScreenViewModelTest` | No idempotency keys, no transactions, no offline/pending state |
| Delete confirmation + Undo snackbar | `MainScreenTest` | Hard delete, and Undo re-creates the expense with a new ID and timestamp |
| Context-scoped settle-up with balance preview and overpayment warning | `MainScreenTest` | Warns but doesn't block; dialog rather than composer + review |
| Inline field errors, dropdown pickers, local group drafts, empty-group guard | `MainScreenTest` 7/7 | Dropdowns aren't searchable; drafts are lost on rotation |

Still structurally wrong, and fixed by the milestones below rather than patched:

- Navigation is selected-ID conditionals inside `MainScreen`, not real routes.
- Forms are dense dialogs, not full-screen resumable composers.
- `FirestoreSplitwiseRepository` is 650 lines covering all concerns.
- About 130 hard-coded strings and `$` / `Locale.US` formatting.
- Unknown-email friends become real `users` documents instead of invitations.

---

## 4. Roadmap (fresh start)

Milestones run in order. Each one ships behind its own tests and meets the [definition of done](#6-definition-of-done) before the next starts. UI uses stock Material 3 until the new design direction arrives, then gets restyled in place.

### M1: Identity: sign in, sign up, Google ⬅ **code complete; waiting on console setup**

Status (2026-10-20, branch `m1-identity`):
- Session gate, sign in, create account, forgot password, verify email, Google sign-in (Credential Manager) and the Firebase repository methods are done.
- Tests: 48 unit tests, 32 instrumented tests (13 auth screen, 3 auth navigation, 4 auth repository against the emulator), and the existing 5 rules and 7 main-screen tests all pass.
- Remaining: the console steps below, then a manual Google sign-in check on a Play-services emulator or device with `connectEmulators = false`.

| Scope | Acceptance |
|---|---|
| Launch/session screen | Never flashes signed-out or empty UI while auth restores. A valid cached session opens offline. A deleted or disabled account clears the session and explains why. |
| Sign in / Create account as separate routes | Field-attached, announced errors. Wrong password never authenticates. Duplicate email offers sign in or reset and never mutates the existing account. |
| **Sign in with Google** (Credential Manager → `GoogleAuthProvider` → Firebase) | Works for first-time and returning users. On first sign-in, creates `users/{uid}` from the Google profile. Cancel returns quietly; no error shown. |
| Same email on both providers | Signing in with Google on an existing email/password account links to the same UID with no duplicate profile. The behaviour on unverified-password accounts is documented. |
| Email verification + password reset | Resend has a cooldown. Expired links explain themselves. Unverified users can't reach shared data. |
| Sign out | Clears listeners and cached user data. |

**Console setup (owner: you):** see [GOOGLE_SIGN_IN_SETUP.md](GOOGLE_SIGN_IN_SETUP.md). Summary: The current `app/google-services.json` has an empty `oauth_client` list.
1. Enable the Google provider in Firebase Console → Authentication.
2. Add the debug (and later release) SHA-1 to the Android app in project settings.
3. Download `google-services.json` again; it must contain a `client_type: 3` (web) client ID.

Tests: an auth ViewModel unit test with a fake auth contract; Compose tests for both routes. Google sign-in is checked manually on the emulator (Credential Manager can't be driven from instrumented tests).

### M2: App shell & navigation

Status (2026-10-20, branch `m2-shell`): **done.**
- Shell: four tabs, each with its own back stack, plus real `GroupDetail`/`PersonDetail` routes and an Account screen.
- Shared states: `SyncState` from the four Firestore listeners, and `SyncStateContainer` for loading / empty / offline banner / error with retry / permission lost.
- `Formatters`: locale-aware money and dates.
- Found and fixed: Firestore rules rejected the app's own expense and settlement list queries. They now have separate `get` and `list` rules, with regression tests. Deployed to production 2026-10-20, together with the M3 schema v2 rules.
- Tests: 66 unit tests and 50 device tests pass.

- Real Navigation routes: Overview, Groups & People, Activity, Account, plus detail routes with stable IDs and restoration.
- A shared state template for every screen: loading, empty, offline-with-cache, offline-no-cache, failed + retry, permission lost.
- Strings in resources from day one; one locale-aware money/date formatter.

### M3: Ledger foundation

Status (2026-10-20, on `main`): **done.** Unit tests: 101. Device tests: 71 (including `FirestoreLedgerWritesTest` against the v2 rules). Rules deployed to production. Models, ledger, DTOs (schema v2), repositories, ViewModel and UI use `Money`; no `Double` in money paths. Balances, debts and Overview cards are per currency. Creates take a client id and are idempotent (write; on a rules denial, an existing doc means the earlier attempt succeeded: a transactional read can't be used because the rules deny `get` on a missing doc). Moved out of M3: the roles rules go to M4 (member management, which also needs a rule change so members can leave a group). Soft-delete and revision rules go to M5 (edit history). The split-method editor and date picker belong to M5's expense composer.

- A `Money(minorUnits: Long, currency)` domain type that replaces every `Double`.
- Split engine for equal, exact, percentage and shares. Results sum exactly, and the remainder is shown in a preview.
- Writes carry a client-generated idempotency key; multi-document changes use batches or transactions.
- Split the Firebase adapter into identity / groups / expenses / settlements, with versioned DTO mappers.
- Rules extended for roles, soft-delete fields and revision docs, with the emulator allow/deny matrix extended to match.
- Decide whether to reset prototype data or migrate it (see [open decisions](#7-open-decisions)).

### M4: Groups & people

Status (2026-10-20, on `main`): **done.**
- Guests, email invitations (group and friend), atomic group + invite creation, invitee join, owner remove, member leave. Leave and remove are blocked while a balance is open, and the owner can't leave.
- Every group member can see the whole group ledger. Full-screen group composer, member management, a Groups & People hub with search and invitations, searchable pickers. Overview settle-up now records the group.
- Fixed during integration: group ledger listeners were permanently dropped right after creating or joining a group; leaving briefly showed "No access" and could lose its result.
- Tests: 136 unit tests and 98 device tests pass.
- M4 rules deployed to production 2026-10-20.
- Deferred: claiming a guest when that person joins (UC-11); roles beyond owner/member; archive group. (Delete group and unfriend shipped 2026-10-23; the unfriend `friendIds` rule deployed to production the same day. Full device suite: 240 run, 5 skipped, 5 `ExpenseComposerTest` failures that fail the same way without this change.)

- Group composer: name, currency, category, members, guests and email invitations, committed atomically. Cancel leaves nothing behind.
- Invitations are separate from accounts. An unknown email becomes an invitation, not a user document.
- Groups & People hub with search; group detail; person detail; searchable pickers everywhere.

### M5: Expenses

Status (2026-10-21, on `main`): **done.**
- Full-screen composer (equal / exact / percent / shares with live remainder, date, notes; saves straight from the form, description optional). Edit with reason, before → after, and conflict handling.
- Expense detail (shares, "how this affects you", revision history). Soft delete with a 30-second undo that restores the same expense.
- Versioned edits with revisions enforced by the rules; no hard deletes.
- Tests: 175 unit tests and 123 device tests pass. Rules deployed to production 2026-10-21.

- Full-screen composer: context, description + amount, payer, participants + split method, date, category, notes. No review step: "Add expense" saves (a blank description saves the category name).
- Expense detail: a "how this affects balances" section, participant shares, and a revision timeline.
- Edit with a before/after preview and a reason; stale edits are rejected as conflicts.
- Soft delete from the detail overflow menu (not a row icon), with a 30-second undo that restores the same logical event.

### M6: Settlements

Status (2026-10-21, on `main`): **done.** Integrated with M7 (payments open SettlementDetail; Reversed / Reversal labels) and M8 (payments and reversals queue offline).
- Full-screen Record payment composer (replaces SettleUpDialog): starts from a debt, defaults to it, blocks overpayment with the maximum shown, date + note, saves straight from the form, draft survives process death.
- Settlement detail with status/links; Reverse payment (payer or recipient, reason required) creates `reversal__{id}`; rows label "Reversed" / "Reversal". Overview direct debts are now pairwise (match what a payment may settle).
- Rules: settlements create-only (no update/delete), `note` required on create, reversal invariants checked against the original. Deployed to production 2026-10-21.
- Tests: unit (SettlementPolicy, PaymentDraft, fake repo, DTOs); emulator SettlementRulesTest 7, FirestoreSettlementsTest 3; Compose SettlementFlowTest 6.

- Starts from a specific debt. Amount defaults to the outstanding debt and can't exceed it. No review step. "Record payment" wording.
- Settlement detail and linked reversal.

### M7: Activity & search

Status (2026-10-21, on `main`): **done; device tests pass.** `ActivityEvent` model in `domain/activity`, Activity screen in `ui/activity`, global search in `ui/search`, `LedgerRepository.deletedExpenses`. Paging windows the in-memory list (backend cursors deferred). Reversed payments show "Reversed" and reversal records show "Reversal" (M6 integrated).

- Date-grouped timeline over all event types, with filters (type, group/person, currency, date range), text search over authorized metadata, and cursor pagination.
- Reversed and deleted records show their status instead of disappearing.

### M8: Offline & sync

Status (2026-10-21, on `main`): **done; device tests pass** (including `FirestoreOfflineTest` and `OfflineUiTest`).
- **Connectivity:** `data/sync/ConnectivityMonitor` (default-network callback) → `LedgerRepository.isOnline`, created in `DefaultAppContainer`.
- **Last sync:** persisted per user in SharedPreferences (`SyncStore`), restored into `SyncTracker` at sign-in, cleared on sign-out. The offline banner shows "Last synced …" or "Waiting for first sync".
- **Queued creates** (expense, settlement, group + invites, invitation, friend link) go through `PendingWrites`: the write is applied to Firestore's local cache at once; the caller waits for the server ack up to 3 s (not at all while offline), then gets `WriteOutcome.Pending` and the ack is awaited app-scoped. The id stays the idempotency key. Firestore persists its mutation queue on disk (Android default; this app doesn't change the cache settings) and resends it after a restart, so a queued create survives process death. Not covered by an automated test: instrumentation can't restart the process mid-test.
- **Pending indicator:** `LedgerListeners` collects `metadata.hasPendingWrites()` per document into `pendingIds` (doc ids are unique app-wide). Rows read it through `LocalPendingIds` and show "Waiting to sync" (`PendingLabel`): expense rows and detail, friend-detail settlement rows.
- **Online-only:** expense edit/delete/restore (transactions), group detail/guest/membership changes and invitation answers fail at once with `OfflineException` ("You're offline. Editing needs a connection." etc.). Expense detail disables Edit/Delete offline and says why.
- **Rejections:** a queued create the server rejects becomes a persisted `QueuedWrite` with an error, shown in the shell's "Couldn't sync" banner. Expenses keep their draft: **Edit and retry** reopens the composer with the same id; every kind can be **Discarded**. A write left waiting by an earlier run is rechecked once online (`waitForPendingWrites`, then a server read: missing = rejected).
- **Conflicts:** only online edits can conflict; M5's dialog already offers "Review their version" (reapply on top) or "Discard my changes".
- **Drafts:** the expense composer (`rememberSerializable`) and group composer (`rememberSaveable` + `GroupDraft.Saver`) survive process death; the add-friend dialog doesn't (one field).
- Tests: `PendingWritesTest`, `SyncStoreTest`, `OfflineFakeTest` (unit); `FirestoreOfflineTest` (emulator), `OfflineUiTest` (Compose).

- Cached reads labelled with last-sync time. Queued writes show as pending and keep their idempotency key across restarts.
- Server rejection restores a repairable draft. Conflicts offer "reapply" or "discard".
- Drafts survive process death.

### M9: Account & privacy

Status (2026-10-21, on `main`): **done; device tests pass; `defaultCurrency` users rule deployed to production.** See `ui/account/**` and `data/settings/**`. Language: no AppCompat dependency, so the setting shows "Follows your device language" with a link to the system per-app language screen (API 33+).

- Profile edit, default currency, theme, language, active sessions, password change / re-auth.
- Privacy copy that matches actual rules and storage.

#### Account deletion (design note, 2026-11-05)

Status (2026-11-05, on `ios-port`): **built; review fixes in (groups left or handed over; server-confirmed balance gate; deleted accounts can't be picked or added to a group; the result survives rotation; deletion survives process death). Unit tests pass; all 13 `*RulesTest` classes, `DeleteAccountFlowTest` and `AccountScreensTest` pass on the emulator. Rules deployed to production 2026-11-05, together with the devices rule accepting `platform: 'ios'`. Not yet released in an app build; the updated `delete-account` web page is not deployed to Hosting.** Code: `deleteAccount` in `data/SplitwiseRepository.kt` (both repositories), `UsersSource.eraseAccount`, `ui/account/DeleteAccountScreen.kt`.

In-app deletion is required by App Store guideline 5.1.1(v). The project is on the Spark plan (no Cloud Functions), so the client does all the writes, and the rules allow exactly these.
- **Evidence.** Every signed-in user reads every `users` doc. Groups, expenses, settlements and friend lists show a person by looking up `users/{uid}` by id. Group activity and invitations also keep a name snapshot. Expenses, revisions, settlements and activity have no delete rule, because history is immutable (promises 2 and 4).
- **Deleted:**
  - the phone number: `users/{uid}/private/profile` and its `userLookup/p_<hash>`. There is no email lookup doc; email search matches `users` docs.
  - `users/{uid}/devices/*`;
  - every invitation the user sent, in any status;
  - the user's uid in their friends' `friendIds`;
  - the user's uid in every group's `memberIds`, in the same batch. A group they own passes to its first other member
    (`createdBy`, rule `isGroupOwnerHandover`). A group with nobody else in it keeps them; nobody else sees it. So no
    group is left without an owner, and a deleted account is never a default participant or payer.
    There is no MEMBER_LEFT activity entry: each one's rule reads its group twice, and a batch may read only 20 documents.
  - `isGroupOwnerHandover` lets any owner hand over and leave, not only a deleting one. That's intended and safe: it
    only removes the caller and names an existing member, which is less than the owner can already do (rewrite
    `memberIds`, delete the group). No screen offers it outside deletion. Tying it to the tombstone (a `getAfter` of the
    user's doc) would add a read to every group write for no safety gain.
  - the Firebase Auth user.
- **Tombstoned:** `users/{uid}` becomes `{ name: "Deleted user", email: "", grey colour, friendIds: [], deleted: true }`, with no `defaultCurrency`; `id` and `createdAt` stay.
  - The rules accept `deleted` only in that shape, and only from the owner.
  - A tombstone is final: it can't be revived, renamed or befriended.
  - Everyone signed in can still read it, so shared history keeps a name.
  - Nobody can pick it again: `Member.deleted` keeps it out of the New group and Add people pickers, and its person
    screen (still reachable from search, since it stays in `uiState.members` as a direct-expense partner, for names) has
    no "+" to add an expense. A group update can't add a tombstoned uid (`addsNoDeletedMember`, one read), so every
    member add is one uid per write, which is the only shape the app writes. Ceiling: group create isn't checked
    (up to 50 uids, past the read budget).
- **Kept, because it's other people's history:**
  - expenses, settlements, revisions and activity (with their name snapshots);
  - `joins` docs, and `groupLinks` the user made;
  - invitations others sent to the user's email, which their inviters can still delete.
- **Blocked while any balance is open**, in any group or direct (`accountDeletionGate`). The balances count only once the
  server has confirmed the whole ledger (`SyncState.Synced(fromCache = false)` and no pending write); until then the
  result is `NotSynced` ("still syncing, try again"). The screen lists the open balances and offers no way on.
- **Order:**
  1. Online check, the sync check, then the balance gate.
  2. Re-authenticate: the password, or a Google ID token from `GoogleIdTokenProvider`. Apple joins as `Reauthentication.Apple` on iOS.
  3. One atomic batch: the tombstone, the deletes, the unfriends and the group exits.
  4. `Push.unregister`.
  5. `user.delete()`, then the session ends with a "Your account was deleted" toast.
- **Partial failure:**
  - Before the batch, nothing changed (`NeedsReauth`, or `Failed(dataRemoved = false)`).
  - If `user.delete()` fails after the batch, the result is `Failed(dataRemoved = true)`. The screen says the data is gone but the sign-in isn't, and a retry re-runs the batch (idempotent: a tombstone may be rewritten as a tombstone) and the delete.
  - Steps 3-5 run under `NonCancellable`: rotating or leaving the screen mid-way doesn't stop them.
  - The deletion runs in `SplitwiseViewModel`'s scope and its result is held there, so a rotation mid-way still shows it.
    `Failed(dataRemoved = true)` stays until a retry; the "deleted" toast uses the application context.
  - A user who leaves instead stays signed in as "Deleted user" after being told; opening Delete account again finishes it, and so does the next app start (below).
  - If the app dies between 3 and 5, the restored session reads `deleted: true` on its own profile: it unregisters push,
    tries `user.delete()` and signs out. If the delete needed a recent sign-in, the next sign-in finishes it and says
    "This account was deleted."
  - Ceiling: one batch is at most 500 writes (friends are capped at 200; groups aren't).

### M10: Beta gate

Runs as a final certification pass; the per-milestone DoD should already have covered most of it.

Status (2026-10-21, on `main`): **automated work done; human/device gates open.** Full suite after merge: 191 device tests, 2 emulator-timeout flakes that pass on re-run; unit tests green. Gate tracker: `docs/beta/BETA_GATE_CHECKLIST.md`.
- Usability kit + debug-only demo seeder ("Demo data" launcher in debug builds): `docs/beta/USABILITY_TEST_KIT.md`.
- A11y: `ui/a11y/**` tours (default, 200% font, RTL) check labels, 48dp targets, headings, clipping, RTL signs; found issues fixed; `app/lint.xml`.
- Screenshots: `tools/screenshots.sh` (opt-in suite, galleries gitignored), `docs/screenshots/README.md`.
- Performance: `:benchmark` (startup, scroll), baseline profile, debug StrictMode: `docs/PERFORMANCE.md`. Emulator numbers aren't usable; budgets there are proposals pending team-lead sign-off.
- Open: sessions with 5–8 people, TalkBack on a real device, benchmarks on a physical mid-tier phone, Google sign-in end to end on a device, new UI direction.
- Five-task usability test with 5–8 people: at least 80% unassisted completion.
- TalkBack, 200% font, RTL, dark theme and smallest-width audit with zero blockers.
- Crash, ANR, startup and frame baselines on a mid-tier device.

Public beta (after M10): notifications + deep links, receipts, statements/export, account export/deletion, group roles/archive/leave.

### Post-M10 additions (2026-10-21, on `main`)

Status: **done; full device suite green (203 run, 5 skipped; 4 failures fixed and re-run); rules deployed to production 2026-10-21; Hosting deployed.**
- Liquid Glass UI (Kyant `backdrop` 1.0.6): tab pill, "+" FAB, Groups & People search and segments, top-bar buttons and menus, Add expense redesign (ink hero, capsule rows, floating glass dock). Rules in `docs/design/METRO_UI_GUIDE.md`.
- Location-based default currency (network, then SIM, then locale country; PKR fallback).
- Custom group and expense categories with auto-assigned icons (rules: any 1–30 char string).
- Contacts picker (READ_CONTACTS), email checker (offline + DNS MX), join links (`groupLinks/{token}`, App Links verified on `splitwise-9d8c08.web.app`), group activity log (`groups/{id}/activity`), zero balance panel on Overview.
- Invites are sent from the user's own apps ("Let them know": email, WhatsApp, SMS); the project has no server to email them (Spark plan). Expense and payment composers save directly, with no review step.
- Release builds use the live Firebase project and are signed with the debug key for testers; a Play upload key (and its SHAs in Firebase and `assetlinks.json`) and a non-`com.example` application id are needed before publishing.

---

## 5. Validation rules (target behaviour)

Validation runs in four layers: UI (guidance), domain (invariants), backend transaction (authorization, versioning, atomicity), and storage rules (reject malformed or unauthorized access). **A UI check is never a security boundary.**

### Money

- Positive, finite totals within a documented maximum, at the currency's scale. Locale-aware parsing that rejects ambiguous separators.
- Shares are non-negative, unique per participant, and sum exactly to the total in minor units.
- Percentages total exactly 100%. Shares need at least one positive weight.
- Unlike currencies are never combined, settled against each other, or aggregated.

### Identity

- Wrong, empty or weak password: typed error, no authentication, credentials never logged.
- Duplicate signup returns `EmailAlreadyInUse`. Emails are canonicalized once.
- Google cancel is silent; a Google account without an email is rejected with a message.
- Token expiry mid-edit keeps the draft, re-authenticates, then resumes.
- Disabled or deleted account revokes the session and clears the sensitive cache.

### Groups, people, guests

- Names: trimmed, length-limited, safe with RTL and emoji. Duplicate names are allowed but visually distinguished.
- Every active group has an owner and at least one other participant.
- Inviting yourself is rejected. Duplicate invites show the existing state. Adding the same person on two devices is idempotent.
- No member removal while they have a balance. The last owner can't leave.

### Expenses

- Requires a context (group or person). Payer and participants must belong to it; no duplicates, no empty participant list.
- The payer may be excluded from the split; review makes this visible.
- Reasonable backdating is allowed. The user-selected date is stored separately from server creation time.
- Double submit creates one event. A stale edit is a conflict, never last-write-wins.

### Settlements

- Payer and recipient must differ and belong to the context. The amount is positive and no more than the outstanding debt.
- A second reversal is rejected. Debt simplification is deterministic and traceable to the original events.

### Sync & privacy

- A listener or query failure shows a typed error with retry, never an empty list.
- Malformed documents are reported by ID, not silently dropped.
- History shows a stored name snapshot for deleted members, never "Someone".
- Unauthenticated or unrelated access is denied. Former members can't read future data.
- Analytics and crash reports exclude personal and financial content.

---

## 6. Definition of done

Every milestone, every feature:

- Acceptance criteria and all error states implemented.
- Domain validation plus a server rule for every write; an emulator denial test for every new rule.
- Unit tests for domain logic, a Compose test for the main path, and the failure path tested.
- Loading / empty / offline / failed states present.
- Strings in resources. TalkBack labels name the object and action ("Delete Dinner expense"). 48dp targets. No clipping at 200% font.
- This document's status updated.

---

## 7. Open decisions

| Decision | Owner | Needed before |
|---|---|---|
| New UI direction / design system | Team lead | Restyle pass (doesn't block M1–M3 logic) |
| ~~Reset prototype Firestore data or migrate it~~ | **Decided 2026-10-20: reset.** v1 docs are ignored by the app (see FIRESTORE_SCHEMA.md) | M3 |
| ~~Initial currencies and locales~~ | **Decided 2026-10-20:** USD, EUR, GBP, PKR, INR, AED, SAR; locale follows the device | M3 |
| History access after a member leaves | Product | M4 rules |
| Retention / purge window for soft deletes | Product + eng | M5 |
| Group admin permissions | Product | M5 edit rules |
| Minimum Android version / device class (currently minSdk 24) | Eng | M10 baselines |

---

## 8. Removed in the merge

Dropped or folded in, so nobody plans against them again:

| Removed | Why |
|---|---|
| Audit file:line evidence and the "release HOLD" verdict | Describes the pre-M1 prototype; the P0s have since been closed (§3). |
| The separate audit delivery order and remediation milestones M8–M10 | Duplicated the revamp roadmap; replaced by §4. M8 "expense detail dialog" is superseded by the full-screen composer and detail in M5. |
| Two validation documents (current gaps vs. target) | Merged into the target-only rules in §5. |
| Five ID schemes (MF-, UX-, F-, UC-, S-) | Milestones plus acceptance tables cover the same ground. |
| iOS / Liquid Glass direction | No iOS client in this repo. |
| Azure illustration backlog and generation prompts | Waiting on the new design direction. |
| Web performance budgets (LCP/INP/CLS) | Don't apply to a native Android app; Android baselines are in M10. |
| North-star metric, staged rollout percentages, research track | Revisit at the beta gate; nothing to measure yet. |
| Polishing the existing dialogs (Milestone 8 work in progress) | Those screens are being replaced. |
