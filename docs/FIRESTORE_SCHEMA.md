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
| category | string | `TRIP`, `HOME`, `COUPLE` or `OTHER` |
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
| category | string | `FOOD_AND_DRINKS`, `GROCERIES`, `TRANSPORT`, `ENTERTAINMENT`, `RENT_AND_UTILITIES`, `SHOPPING` or `OTHER` |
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
