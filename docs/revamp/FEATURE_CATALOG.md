# Feature Catalog

Status describes the repository on 2026-10-20. “Partial” means existing code cannot yet satisfy the target product promise.

## Capability map

| ID | Capability | Release | Status | Depends on |
|---|---|---|---|---|
| F-001 | Secure account creation, sign-in, verification, reset, logout | Foundation | Partial | Firebase Auth, error model |
| F-002 | Authorization and tenant isolation | Foundation | Not implemented | Auth identity, rules tests |
| F-003 | Exact money and split engine | Foundation | Not implemented | Currency model, property tests |
| F-004 | Reliable idempotent write lifecycle | Foundation | Not implemented | Operation state, backend transactions |
| F-005 | Audit history and recoverable corrections | Foundation | Not implemented | Event/revision model, permissions |
| F-006 | Overview dashboard | Private beta | Partial | Scoped balances, navigation |
| F-007 | Groups & People hub | Private beta | Partial | Search, invitations, pagination |
| F-008 | Group creation and lifecycle | Private beta | Partial | Roles, guest/invite model |
| F-009 | Direct relationship ledger | Private beta | Partial | Identity graph, scoped queries |
| F-010 | Add expense | Private beta | Partial | Split engine, drafts, reliable writes |
| F-011 | Equal/exact/percentage/shares split | Private beta | Partial | F-003 |
| F-012 | Expense detail and explanation | Private beta | Not implemented | Routes, audit history |
| F-013 | Edit, correct, delete, and undo expense | Private beta | Partial | Permissions, revisions, soft delete |
| F-014 | Settle up and remaining-balance preview | Private beta | Partial | Scoped debt, reliable writes |
| F-015 | Settlement correction/reversal | Private beta | Not implemented | Audit history |
| F-016 | Activity timeline | Private beta | Partial | Pagination, event model |
| F-017 | Search, filter, and date grouping | Private beta | Not implemented | Indexed authorized queries |
| F-018 | Offline, sync, and retry UX | Private beta | Not implemented | Cache/write policy |
| F-019 | Profile, preferences, privacy, and session management | Private beta | Partial | Auth, settings store |
| F-020 | Accessibility and localization | Private beta | Partial | String resources, semantic QA |
| F-021 | Notifications and deep links | Public beta | Not implemented | Real routes, preferences |
| F-022 | Receipt attachments | Public beta | Not implemented | Storage rules, upload lifecycle |
| F-023 | Statements and export | Public beta | Not implemented | Authorized paginated data |
| F-024 | Data export and account deletion | Public beta | Not implemented | Retention and ownership policy |
| F-025 | Recurring expenses | Post-beta | Not implemented | Scheduling, timezone semantics |
| F-026 | Comments and correction requests | Post-beta | Not implemented | Notifications, moderation policy |
| F-027 | Category customization and insights | Post-beta | Not implemented | Correct normalized ledger |

## Foundation capabilities

### F-001 Secure identity

Includes email/password or approved provider sign-in, email verification, password reset, disabled/rate-limited states, token refresh, reauthentication for sensitive operations, and secure logout. A typed local session must never substitute for server identity.

Acceptance summary:

- Wrong credentials, duplicate signup, unverified email, disabled user, rate limit, and offline startup have distinct actions.
- Session restoration shows a launch state, not a flash of signed-out or empty content.
- Sensitive changes require recent authentication.

### F-002 Authorization and tenant isolation

Every query and write is scoped by authenticated UID, group membership, relationship, role, and record type. The client UI is not the permission boundary.

Acceptance summary:

- Unauthenticated and unrelated users cannot read document existence or content.
- Membership/role changes take effect without relying on app restart.
- Firestore emulator tests include positive and denial matrices.

### F-003 Exact money and split engine

Supports equal, exact amount, percentage, and weighted shares using minor units and deterministic rounding.

Acceptance summary:

- Participant shares sum exactly to total.
- Remainders are previewed and stable across devices.
- Invalid scale, overflow, negative values, duplicates, and currency mismatch fail before write.

### F-004 Reliable write lifecycle

Every mutation returns a typed result and exposes pending, confirmed, rejected, retryable failure, and conflict states. Financial writes use client-generated idempotency keys.

Acceptance summary:

- Double taps and safe retries produce one logical event.
- Dialog/screen closes only on confirmed local/remote policy.
- Failed writes preserve drafts and never display final success.

### F-005 Audit and recovery

Financial history records creator, actor, creation/update server timestamps, revision reason, and reversal/deletion events.

Acceptance summary:

- Balance-changing history is not silently overwritten.
- Users can see who changed what and when.
- Undo and reversal produce deterministic recalculation.

## Core product capabilities

### F-006 Overview

- Net position by currency, without summing unlike currencies.
- “You owe,” “you are owed,” and settled states in words and signs.
- Priority debts/credits with direct settle or reminder action.
- Recent activity and pending-sync banner.
- Empty state that starts a group or direct expense.

### F-007 Groups & People hub

- One destination with `Groups` and `People` views.
- Search, sort, filter, archived view, and pending invitations.
- Each row shows relationship/group status, balance, currency, and sync/error state.
- Large collections use pagination and authorized backend queries.

### F-008 Group lifecycle

- Create with name, currency, category, members/guests, and optional cover color.
- Invite, resend, cancel, add guest, edit group, manage roles, archive, leave, and delete.
- Safe removal policy for balances and historical identity snapshots.

### F-010/F-011 Add and split expense

- Full-screen workflow rather than a dense dialog.
- Required: description, amount, currency/scope, payer, participants, split method.
- Optional: category, date, notes, receipt.
- Review screen shows payer, each share, current-user effect, and final total before save.
- Recent templates/defaults accelerate common cases without hiding values.

### F-012/F-013 Expense detail and correction

- Explain calculation, scope, creator, payer, shares, date, notes, receipt, sync state, and history.
- Authorized edit recalculates balances in preview.
- Delete shows affected balances, uses soft delete, and offers undo.

### F-014/F-015 Settlement

- Starts from a specific debt whenever possible.
- Shows payer, recipient, currency, outstanding amount, remaining amount, date, and note.
- Blocks accidental overpayment and duplicate submission.
- Correction creates a linked reversal or replacement event.

### F-016/F-017 Activity and discovery

- Unified chronological event model for expense, settlement, invitation, edit, reversal, and sync state.
- Date grouping, filters by group/person/type/currency, text search, and pagination.
- Notification/deep link opens the exact detail revision safely.

### F-018 Offline and sync

- Cached data is labeled with last successful sync time.
- Offline-capable mutations are queued with visible pending state and idempotency key.
- Server rejection surfaces a repair action and keeps the draft/event context.
- Conflicts show the current server version and let the user reapply or discard changes.

## Public-beta capabilities

### F-021 Notifications

Invite, added expense, edited expense, settlement, correction, and optional reminder notifications. Preferences are per category; financial content is minimized on lock screens.

### F-022 Receipts

Camera/file attachment with permission education, compression, upload progress, retry, authorized access, removal, retention, and accessible description. OCR may prefill a draft but never commits it.

### F-023 Statements

Filter by date, group/person, event type, and currency. Export includes timezone, currency, revision status, and generated-at timestamp. CSV and accessible PDF are separate formats.

### F-024 Account data lifecycle

Download data, revoke sessions, delete account, and explain what shared history remains as a tombstoned identity. Destructive account actions require recent authentication and a cooling/undo policy where legally appropriate.

