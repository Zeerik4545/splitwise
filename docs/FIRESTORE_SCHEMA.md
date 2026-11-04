# Firestore Schema v2

Status: target for M3. The app, security rules and tests must all agree with this document.

**Prototype data (v1) is reset, not migrated** (decision 2026-10-20). Documents without `schemaVersion: 2` are legacy: the app ignores them (it logs the doc ID and never shows or sums them). Rules keep them readable by their participants but don't allow creating new ones.

## Conventions

- **Money** is always a pair: an integer `…Minor` field (minor units, e.g. cents) plus a `currency` (ISO 4217 code). Never a floating-point number.
- **Supported currencies:** `USD`, `EUR`, `GBP`, `PKR`, `INR`, `AED`, `SAR`. All use 2 minor digits.
- **Maximum amount:** `100_000_000_000` minor units per field.
- **IDs are client-generated** UUID-based strings (1–128 chars), created when a draft is opened. The ID doubles as the **idempotency key**: retrying the same write targets the same document.
- `createdAt` is the server time (`request.time` in rules). `createdBy` is the authenticated UID.
- `timestamp` on expenses and settlements is the **user-selected** event date in epoch millis. It is separate from `createdAt`.
- `schemaVersion` is the integer `2` on every v2 document.

## users/{uid} (unchanged from v1)

| Field | Type | Notes |
|---|---|---|
| id | string | == document ID |
| name | string | 1–100 chars |
| email | string | ≤ 100 chars, lowercased |
| avatarColorHex | number | |
| friendIds | list<string> | ≤ 200 |
| createdAt | number | optional |
| creatorId | string | optional, for placeholder people created by another user (replaced by invitations in M4) |

## groups/{groupId}

| Field | Type | Notes |
|---|---|---|
| id | string | == document ID |
| name | string | 1–100 chars |
| category | string | a preset code (`TRIP`, `HOME`, `COUPLE`, `OTHER`) or a custom name, 1–30 chars |
| currency | string | one of the supported codes; fixed after creation |
| memberIds | list<string> | 1–50, must include `createdBy` |
| createdBy | string | == auth UID on create; immutable |
| createdAt | timestamp | == `request.time` on create; immutable |
| schemaVersion | int | 2 |

## expenses/{expenseId}

| Field | Type | Notes |
|---|---|---|
| id | string | == document ID (idempotency key) |
| groupId | string | `""` for a direct (person-to-person) expense |
| title | string | 1–100 chars |
| currency | string | supported code; equals the group's currency for group expenses (enforced by the app; rules can't read the group cheaply) |
| totalMinor | int | > 0, ≤ max |
| paidById | string | 1–128 chars |
| splits | list<map> | 1–100 items of `{ memberId: string, amountMinor: int ≥ 0 }`. They sum exactly to `totalMinor` (enforced by the domain layer; rules can't sum lists) |
| participantIds | list<string> | payer + every split member (deduplicated), ≤ 101 |
| category | string | a preset code (`FOOD_AND_DRINKS`, `GROCERIES`, `TRANSPORT`, `ENTERTAINMENT`, `RENT_AND_UTILITIES`, `SHOPPING`, `OTHER`) or a custom name, 1–30 chars |
| timestamp | number | user-selected date (epoch millis) |
| notes | string | ≤ 1000 chars |
| createdBy | string | == auth UID on create; immutable; must be in `participantIds` |
| createdAt | timestamp | == `request.time` on create; immutable |
| schemaVersion | int | 2 |

## settlements/{settlementId}

| Field | Type | Notes |
|---|---|---|
| id | string | == document ID (idempotency key) |
| groupId | string | `""` for direct |
| currency | string | supported code |
| amountMinor | int | > 0, ≤ max |
| fromMemberId | string | payer; != `toMemberId` |
| toMemberId | string | recipient |
| participantIds | list<string> | exactly `[fromMemberId, toMemberId]` in any order |
| timestamp | number | user-selected date (epoch millis) |
| createdBy | string | == auth UID on create; must be a participant; immutable |
| createdAt | timestamp | == `request.time` on create; immutable |
| schemaVersion | int | 2 |

## Access (summary; the rules file is authoritative)

- Every read and write requires authentication.
- **groups:** members may get and list (`request.auth.uid in resource.data.memberIds`).
- **expenses / settlements:**
  - Participants may `get`.
  - `list` is allowed for queries constrained by `participantIds array-contains uid`.
  - Create needs a valid v2 document with `createdBy == uid`.
  - Update and delete are limited to participants. Soft delete and revisions arrive in M5; until then, delete stays as it is.
- **Idempotent retries:** a second `set()` on an existing ID is an update. It must keep every immutable field (`id`, `createdBy`, `createdAt`, `currency`, `schemaVersion`), so a blind retry is denied. The app (`DocumentReference.createOnce`) writes, and on PERMISSION_DENIED reads the document from the server: if it exists, the write was already done. (A `runTransaction { get → set }` doesn't work: `get` on a missing document is denied because the read rules dereference `resource.data`.)

---

# M4 additions (schema v2, still `schemaVersion: 2`)

Decided 2026-10-20 for M4. These rules are authoritative alongside the sections above.

## People model

| Kind | Where it lives | Identity |
|---|---|---|
| **Registered user** | `users/{uid}` | Firebase Auth UID |
| **Guest** | inside `groups/{id}.guests` | `guest_<uuid>`. Group-scoped, never a user doc, never signs in. Expenses can include guests in splits and as payer. |
| **Invitation** | `invitations/{id}` | an email address that has no account yet, or hasn't accepted yet |

**No more placeholder user documents.** `users` docs with `creatorId` are legacy (from the old "add new person" and unknown-email friend flows). New code never creates them; an unknown email becomes an invitation instead.

## groups/{groupId}: new field

| Field | Type | Notes |
|---|---|---|
| guests | list<map> | 0–50 items of `{ id: string ("guest_" prefix), name: string 1–100 }`. Optional on read (missing = empty); always written by new code. |

Membership changes (all by `update`; immutables unchanged; the result must still be a valid v2 group):
- **Owner** (`createdBy`): may add or remove any member or guest, and rename or recategorize. Can't remove themselves.
- **Member:** may rename or recategorize, add guests, and **leave**, meaning remove only their own UID from `memberIds` and change nothing else.
- **Invitee joining:** a non-member may add **only their own UID** to `memberIds` when `invitations/{groupId}__{their verified email}` exists with `status == "PENDING"`, in the same batch that sets it to `ACCEPTED` (`getAfter`).
- Balance checks ("can't leave or be removed with a non-zero balance") are enforced in the app and domain layer; rules can't compute balances.

## invitations/{invitationId}

Deterministic IDs so rules can find them:
- Group invite: `{groupId}__{email}`
- Friend invite: `friend__{inviterUid}__{email}`

`email` is trimmed and lowercased everywhere.

| Field | Type | Notes |
|---|---|---|
| id | string | == document ID, built from the patterns above |
| email | string | invitee, lowercased, ≤ 100 |
| groupId | string | `""` for a friend invite |
| groupName | string | snapshot for display, ≤ 100 (`""` for friend invites) |
| invitedBy | string | == auth UID on create; immutable |
| inviterName | string | snapshot for display, 1–100 |
| status | string | `PENDING`, `ACCEPTED`, `DECLINED` or `CANCELLED` |
| createdAt | timestamp | == `request.time` on create; immutable |
| schemaVersion | int | 2 |

Access:
- **Create:** by `invitedBy`. For group invites, the inviter must be a member of the group (`get` the group). Self-invite (own email) is denied.
- **Read (get, and list by `email == token.email`):** the invitee, when `request.auth.token.email == resource.data.email && request.auth.token.email_verified == true`.
- **Read (list by `invitedBy == uid`):** the inviter.
- **Status transitions:**
  - The invitee may set `PENDING → ACCEPTED | DECLINED`.
  - The inviter may set `PENDING → CANCELLED`. (The app no longer cancels; it deletes. Older `CANCELLED` docs still show their status and can be deleted.)
  - No other field may change.
- **Re-inviting after DECLINED/CANCELLED:** the inviter may update the same doc back to `PENDING`, keeping immutables.
- **Delete:** the inviter only (`invitedBy == auth.uid`), in any status. A deleted `PENDING` invitation is gone for the invitee too, and can no longer be used to join (the invitee join `get`s it). Nothing reads an `ACCEPTED`, `DECLINED` or `CANCELLED` one, so deleting it only removes history; inviting the same email again creates a fresh doc. The invitee can't delete (an answered invitation already leaves their list). Deleting a missing doc is denied.

## users/{uid}: friend links

`friendIds` stays the friend list. An authenticated user may update **another** user's doc only to add or remove **their own UID** in that user's `friendIds`, with nothing else changed and no duplicate padding. This keeps friendship mutual: both sides are updated in one batch, when adding (accepting a friend invitation does exactly this) and when unfriending. The app blocks unfriending while a direct (non-group) balance between the two is open.

## Group ledger visibility

Every **member** of a group can read all of that group's expenses and settlements, not just the ones they're part of. Otherwise group balances and debts would be incomplete.

- **get:** participant (as before) **or** `request.auth.uid in get(/groups/$(resource.data.groupId)).data.memberIds` for a non-empty `groupId`.
- **list:** besides the `participantIds` query, a query constrained by `groupId == G`, allowed when the user is a member of `G`.
- **Writes:** unchanged. The creator must be a participant. For group expenses, the app also requires payer and split members to be the group's members or guests.

---

# M5 additions: expense corrections (still `schemaVersion: 2`)

Decided 2026-10-20. Policy (docs/PLAN.md §1):
- The **creator, or the owner of the expense's group**, may edit, delete or restore an expense.
- Every change is versioned and leaves a revision.
- Deletion is **soft**, with undo. Clients can never hard-delete.

## expenses/{expenseId}: new fields

| Field | Type | On create | On update |
|---|---|---|---|
| splitMethod | string | `EQUAL`, `EXACT`, `PERCENTAGE` or `SHARES` | may change (edit) |
| splitInputs | map<string, int> | `{}` for EQUAL; else per-member minor units / basis points / weights, ≤ 100 keys | may change (edit) |
| version | int | `1` | **must be exactly `resource.version + 1`** (optimistic concurrency; a stale edit is denied) |
| deleted | bool | `false` | flips only through a DELETED / RESTORED revision |
| updatedBy | string | absent | == auth UID |
| updatedAt | timestamp | absent | == `request.time` |

The immutables are unchanged: `id`, `groupId`, `currency`, `createdBy`, `createdAt`, `schemaVersion`. On edit, content fields (`title`, `totalMinor`, `paidById`, `splits`, `participantIds`, `category`, `timestamp`, `notes`, `splitMethod`, `splitInputs`) stay valid exactly as on create.

**Delete:** a `delete` operation is denied for everyone. "Delete" means `deleted: false → true` with a DELETED revision. "Restore" means `true → false` with a RESTORED revision. Deleted expenses stay readable (same get/list access), and the app hides them from lists and balances.

## expenses/{expenseId}/revisions/{version}

Document ID = the new version number as a string (e.g. `"2"`). It is written in the **same transaction** as the expense update.

| Field | Type | Notes |
|---|---|---|
| expenseId | string | == parent ID |
| version | int | == parent's new `version` (`getAfter(parent).data.version`) |
| kind | string | `EDITED`, `DELETED` or `RESTORED`. It must match the change: EDITED keeps `deleted` false; DELETED sets it true; RESTORED sets it false. |
| editedBy | string | == auth UID; must be the creator or group owner |
| editedAt | timestamp | == `request.time` |
| reason | string | 1–200 chars for EDITED; may be `""` for DELETED/RESTORED |
| before | map | the parent's content fields **before** the change (title, totalMinor, currency, paidById, splits, category, timestamp, notes, splitMethod, splitInputs, deleted) |
| schemaVersion | int | 2 |

**Linking:** an expense update requires `existsAfter(.../revisions/$(newVersion))`, and a revision create requires `getAfter(parent).data.version == version`. One can't be written without the other.

**Access:** read (get/list) with the same access as the parent expense (participant or group member). No updates or deletes.

**Client flow** (single Firestore transaction):
1. Read the expense.
2. If `version != expected`, abort and report a conflict with the current data.
3. Otherwise `update` the expense (with `version + 1`, `updatedBy`, `updatedAt`) and `set` the revision doc.

**Clarifications (from the M5 rules work):**
- `createdBy in participantIds` is required on **create only**. An edit by the group owner may remove the creator from the split.
- Pre-M5 v2 docs may keep lacking `splitMethod`/`splitInputs`/`deleted` after an update. Missing `deleted` means false and missing `version` means 1. Re-`set()`ting an existing expense is denied; edits must use the transaction flow.

## M9: account & privacy

`users/{uid}` gains one optional field:

| Field | Type | Notes |
|---|---|---|
| defaultCurrency | string | optional; one of the supported codes (`USD`, `EUR`, `GBP`, `PKR`, `INR`, `AED`, `SAR`). Missing means USD. Preselects the currency for new direct expenses and new groups. |

Rules: `isValidUser` allows the field and requires a supported code when present. Only the owner can change it (the friend-link exception still permits changing `friendIds` alone). Reminder for the privacy copy: **any signed-in user can read every `users` doc** (name, email, avatar colour, default currency, friend list). That is why the phone number lives elsewhere ("Phone lookup" below).

**Account deletion tombstone** (docs/PLAN.md M9 "Account deletion"). The owner's deletion batch merges this over `users/{uid}`:

| Field | Value |
|---|---|
| name | `"Deleted user"` |
| email | `""` |
| avatarColorHex | grey (`0xFF757575`) |
| friendIds | `[]` |
| defaultCurrency | removed |
| deleted | `true` (the only allowed value) |

`id` and `createdAt` stay. Rules: `isValidUser` accepts `deleted` only in exactly this shape (`isTombstone`); a tombstone can't be revived, renamed or befriended; every signed-in user can still read it, so shared history keeps a name. A group update may not add a UID whose `users` doc is a tombstone (`addsNoDeletedMember`). The app maps `deleted` to `Member.deleted` and leaves such people out of the New group and Add people pickers.

Device-local only (never in Firestore): theme preference (SharedPreferences `settings` / `theme_mode`).

---

# M6 additions: settlements (still `schemaVersion: 2`)

Decided 2026-10-21. Policy (docs/PLAN.md §1): overpayment is blocked; a settlement correction is a **linked reversal**; history is never rewritten.

## settlements/{settlementId}: new fields

| Field | Type | Notes |
|---|---|---|
| note | string | ≤ 500 chars. **Required on create** (`""` when empty). Pre-M6 docs lack it: read as `""`. |
| reversalOf | string | Only on a reversal: the original settlement's id. |
| reason | string | Only on a reversal, and then required: 1–200 chars. |

## Reversal

A reversal is a **new** settlement document; the original is never updated or deleted.

- Document ID: `reversal__{originalId}` (deterministic, so a payment can only be reversed once: a second create on that id is an update, which is denied). A plain payment may not use an id starting with `reversal__`.
- Same `currency`, `amountMinor` and `groupId` as the original; `fromMemberId`/`toMemberId` swapped; `participantIds` = the same two people.
- The original must be a v2 document that is not itself a reversal (no reversal of a reversal), and the caller must be one of its participants (payer or recipient; a group member who isn't in the payment can't).
- `timestamp` is when the reversal was recorded; `createdBy` is the caller.
- Ledger: a reversal is an ordinary payment the other way, so it nets the original to zero. Both stay visible ("Reversed" / "Reversal").

Rules check the invariants with `get(/settlements/$(reversalOf))`.

## Access

- Read (get / list): unchanged (participants, plus group members for group settlements).
- **Create:** a plain payment or a valid reversal (above), `note` present.
- **No update, no delete** for anyone: settlements are immutable. An idempotent retry of a create is therefore always a denied update; `DocumentReference.createOnce` reads the doc back and treats "it exists" as success.
- Overpayment (amount ≤ what the payer owes the recipient in that group, or directly) is enforced in the domain layer (`SettlementPolicy.requireWithinDebt`) before any write; rules can't compute balances.

---

# Join links (still `schemaVersion: 2`)

Decided 2026-10-21. A member shares a link; **anyone with the link can join** (like WhatsApp group links). The group owner can **reset** the link so earlier links stop working. Links are `https://splitwise-9d8c08.web.app/join/<token>` (also `splitwise-9d8c08.firebaseapp.com`) on Firebase Hosting: the app opens them as App Links; without the app the page offers the Play Store.

**Token:** the `groupLinks` document ID. A Firestore auto-ID (20 chars, `SecureRandom`) or longer: `[A-Za-z0-9]{20,64}`. Knowing it is the capability, so it's never listable.

## groups/{groupId}: new field

| Field | Type | Notes |
|---|---|---|
| joinToken | string | Optional; the current link's token. Absent until a member creates the first link. Members can read it (they can read the group). |

- **Any member** may set it when the group has none yet: only `joinToken` changes, and `groupLinks/{token}` is created in the same batch (`existsAfter`).
- **Only the owner** may replace (reset) or remove it. Reset = one batch: new `joinToken`, create the new `groupLinks` doc, delete the old one.

## groupLinks/{token}

| Field | Type | Notes |
|---|---|---|
| groupId | string | the group |
| groupName | string | snapshot for the join preview; must equal the group's name when created |
| createdBy | string | == auth UID |
| createdAt | timestamp | == `request.time` |
| schemaVersion | int | 2 |

Access:
- **get:** any signed-in user. **list:** never.
- **create:** a member of the group (`getAfter`), in the batch that sets the group's `joinToken` to this token (`getAfter(group).joinToken == token`).
- **delete:** the group owner (on reset). No updates.

## groups/{groupId}/joins/{uid}

Who joined with which link: `{ token: string, joinedAt: timestamp (request.time) }`, nothing else.

**Joining** (signed-in non-member) is one batch:
1. update the group, adding **exactly their own UID** to `memberIds` and changing nothing else (list grows by exactly one, so no duplicate padding);
2. set `joins/{uid}` with the token.

Rules:
- The group update requires a non-empty `joinToken` and `getAfter(joins/{uid}).token == resource.data.joinToken`. The usual group invariants still hold (`isValidGroupV2`: 50-member cap, owner stays a member).
- The `joins` write (create, or update when rejoining after leaving) requires `uid == auth UID`, that the caller **wasn't** a member before the batch, `token == get(group).joinToken`, and `uid in getAfter(group).memberIds`. So an already-member can't "join", and an old (reset) token fails.
- Members can read `joins`; no deletes.

Removed members can rejoin with a link they still have, until the owner resets it.

The app reads `groupLinks/{token}` from the server for the "Join <group>?" preview. Creating, resetting, previewing and joining need a connection; sharing an existing link works offline.

---

# Group activity (still `schemaVersion: 2`)

Decided 2026-10-21. Every member sees the group's own history, not just its expenses: who created it, who joined (link or invitation), who left or was removed, guests added, renames. Invitations sent are not logged (emails are private), nor are link resets.

## groups/{groupId}/activity/{eventId}

Immutable. Written **in the same batch** as the change it records, on every path: create group, add guest, owner adds a member, rename/recategorize, leave, remove (member or guest), accept a group invitation, join by link. Event ids are client UUIDs, except GROUP_CREATED, whose id is the group id (one per group).

| Field | Type | Notes |
|---|---|---|
| type | string | `GROUP_CREATED`, `MEMBER_JOINED`, `MEMBER_LEFT`, `MEMBER_REMOVED`, `GUEST_ADDED`, `GROUP_UPDATED`, `MEMBER_ADDED` (2026-10-22; older apps skip types they don't know) |
| actorId | string | == auth UID |
| actorName | string | snapshot of the actor's name, 1–100 |
| subjectId | string | optional: the person joined (== actorId), added by the owner, or removed (member UID or guest id), the guest added |
| subjectName | string | optional snapshot, 1–100; for a guest it equals the guest's name |
| details | map<string, string> | `{}` or only these keys (values 1–100 chars): `oldName`/`newName`, `oldCategory`/`newCategory` (GROUP_UPDATED, only what changed), `via`: `LINK` \| `INVITE` (MEMBER_JOINED) |
| createdAt | timestamp | == `request.time` |
| schemaVersion | int | 2 |

Access:
- **Read (get, list):** current members of the group. The app listens to the newest 100 per group, ordered by `createdAt` desc.
- **Create:** by the actor, consistent with the batch (`get` = before, `getAfter` = after):
  - GROUP_CREATED: the group didn't exist and the caller is its `createdBy`.
  - MEMBER_JOINED: `subjectId` is the caller, who wasn't a member before and is after.
  - MEMBER_LEFT: the caller was a member before and isn't after.
  - MEMBER_REMOVED: the caller is the owner; the subject member left `memberIds`, or the guest `{subjectId, subjectName}` left `guests`.
  - GUEST_ADDED: the caller is a member after, and the guest `{subjectId, subjectName}` is new in `guests`.
  - GROUP_UPDATED: the caller is a member after, the name and/or category changed, and `newName`/`newCategory` (at least one present) equal the new values.
  - MEMBER_ADDED: the caller is the owner; `subjectId` wasn't in `memberIds` before and is after (Add people adds a friend or co-member directly).
- **No update, no delete.** The group rules don't require an event, so older clients keep working.

Groups created before the log have no GROUP_CREATED entry: the app shows one built from the group's `createdAt` / `createdBy` (same id as a real one).

---

# Phone lookup

Decided 2026-10-22. A registered user can be found by **email** (matched on the device against the synced `users` docs, as before) or by **phone number**, then added as a friend, to a group, and split with like anyone else.

**Why not a field on `users/{uid}`:** every signed-in user can read every `users` doc, so a phone there would publish everyone's number. Instead the number sits in an owner-only doc, and a lookup index keyed by its hash says only *which uid* has it. You can find someone only by typing (or picking from your contacts) their exact number.

## users/{uid}/private/profile

| Field | Type | Notes |
|---|---|---|
| phone | string | E.164 (`+923001234567`): `[+][1-9][0-9]{6,14}`. The only field. |

Access: **only the owner** reads or writes it; the doc id must be `profile`.
- **Create / update:** the new number's lookup doc exists and is the caller's after the batch (`getAfter`), and on update the old number's lookup doc is gone after it (`!existsAfter`). So the private phone and the lookup doc always move together, and an account holds at most one number.
- **Delete:** the number's lookup doc is gone after the batch.

## userLookup/{key}

`key = "p_" + lowercase hex SHA-256 of the E.164 number`. The rules compute it as `'p_' + hashing.sha256(phone).toHexString().lower()` (`toHexString()` is **uppercase**; checked on the emulator); the app as `PhoneNumbers.lookupKey`.

| Field | Type | Notes |
|---|---|---|
| uid | string | == auth UID of the creator. The only field. |

Access:
- **get:** any signed-in user. **list:** never (no enumerating who has a number).
- **create:** `uid == request.auth.uid`, and `key` equals the hash of the phone in the caller's own private doc after the batch (`getAfter`). Saving a number is one batch: set the private doc, delete the old number's lookup doc, create the new one.
- **One number, one account:** a `set()` on an existing key is an update, and there is no update rule, so a claimed number can't be taken. The app reads the key first and says "This number is already used by another account."
- **delete:** the owner (`resource.data.uid == request.auth.uid`), when changing or removing their number.

## Normalisation

Typed and contact numbers go to E.164 with Android's `PhoneNumberUtils.formatNumberToE164(raw, country)`, where country is the mobile network's, then the SIM's, then the language region's (`PhoneNumbers.country`, set in `SplitwiseApp`). A number typed with a leading `+` is kept as is (digits only).

## Limits and privacy notes

- **No SMS verification** (Spark plan). Anyone can save a number that isn't theirs, which also blocks its real owner from saving it. Mitigation: the app always shows the found account's name and masked email (`s•••@test.dev`) before adding, so the searcher confirms who it is.
- **A hash doesn't hide a phone number.** Phone numbers are a small space: someone could hash every number in a range and `get` each key (each a billed read) to map numbers to uids, and so to names and emails via `users`. Only rate limiting (App Check, quotas) would slow that; there's none today.
- Phone contacts are **not** matched in the background: the contacts disclosure promises they aren't uploaded, and 200 `get`s per screen would add up on Spark. A number is looked up only when the user types it or picks that one contact.
- Numbers are never logged or sent to analytics.
- No phone record is left for someone not on Splitwise: invitations are keyed by email, so "Let them know" sends the app link by WhatsApp or text instead.

---

# Push devices

Decided 2026-10-22 (docs/NOTIFICATIONS.md). One document per signed-in install, so the notification relay can reach a user's phones.

## users/{uid}/devices/{deviceId}

`deviceId` is the install's Firebase installation id (stable per install, never backed up or shared between phones).

| Field | Type | Notes |
|---|---|---|
| token | string | the FCM registration token, 1–4096 chars |
| platform | string | `android` or `ios` |
| updatedAt | timestamp | == `request.time` (written at every sign-in / app start and when FCM rotates the token) |

Access:
- **Owner only** (`request.auth.uid == uid`): read, create, update (exact shape above), delete. The app deletes its doc before signing out.
- The relay reads every device of a recipient and deletes a doc whose token FCM reports `UNREGISTERED`, with a service account, which bypasses the rules. Nobody else can see a token.
