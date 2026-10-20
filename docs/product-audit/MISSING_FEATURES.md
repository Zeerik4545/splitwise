# Missing Features

This backlog is prioritized against a minimum credible shared-expense product. Items are “missing” when the current repository has no usable end-to-end implementation, even if a model field or dependency hints at the feature.

## P0 — Required before real users or real money

| ID | Capability | Current evidence | Minimum acceptance |
|---|---|---|---|
| MF-01 | Real authentication | Firebase Auth is a dependency, but repository auth is email lookup and local SharedPreferences (`FirestoreSplitwiseRepository.kt:27-47`, `209-274`). | Verified Firebase user identity, secure session lifecycle, email verification, password reset or chosen provider flow, rate-limit/error states. |
| MF-02 | Server-enforced authorization and tenant isolation | Rules are `allow read, write: if true`; all collections are globally observed. | Rules restrict reads/writes by `request.auth.uid`, group membership, and record ownership; emulator tests prove denial cases. |
| MF-03 | Reliable write lifecycle | Create/update/delete Firestore tasks are not awaited or surfaced. | Typed pending/success/failure results, retry, idempotency, transactional multi-document writes, and UI reconciliation. |
| MF-04 | Financial domain integrity | Money uses `Double`; repository methods accept unchecked models; global balance simplification spans all tenants. | Integer minor units or decimal money type, server/domain invariants, scoped calculations, deterministic rounding, property tests. |
| MF-05 | Auditability and recovery | Expenses delete permanently; no change history. | Actor/timestamps, soft delete or undo window, authorization, change history for shared financial records. |

## P1 — Core product completeness for public beta

| ID | Capability | Gap | Minimum acceptance |
|---|---|---|---|
| MF-06 | Expense detail and editing | Rows cannot open details; only delete is available. | View participants/shares/date/notes/group/creator; edit with recalculated balances and visible history. |
| MF-07 | Flexible splits | `SplitType.EXACT` exists but is unused (`Expense.kt:16-20`); UI supports equal group shares and three 1:1 presets only. | Equal, exact amount, percentage, and shares; live remainder; deterministic last-cent allocation. |
| MF-08 | Expense date and notes entry | Model contains `timestamp` and `notes`, but creation always uses “now” and passes empty notes (`AddExpenseDialog.kt:382-417`). | Editable transaction date/time, notes, validation, display in detail/activity. |
| MF-09 | Currency model | Every amount is hard-coded as USD. | Group/account currency, locale-aware input/output, explicit policy for mixed currency; no silent cross-currency arithmetic. |
| MF-10 | Settlement correction | Payments can be created but not edited, deleted, or reversed. | Payment detail, correction/reversal with audit history and authorization. |
| MF-11 | Group lifecycle | Create exists; edit name/category, invite/add/remove members, leave/archive/delete do not. | Role-aware member management, safe removal with outstanding balances, archive/delete policy. |
| MF-12 | Invitation/contact lifecycle | Unknown emails become full user records immediately. | Pending invitation separate from authenticated user, resend/cancel/accept states, no account pre-creation collision. |
| MF-13 | Offline and sync experience | No user-visible state. | Cached reads, pending-write indicator, offline-safe creation or explicit blocking, retry and conflict behavior. |
| MF-14 | Context-safe settlement flow | Dialog is not scoped to friend/group membership and accepts overpayment. | Context-bound payer/recipient choices, amount defaults/caps, remaining balance preview, review confirmation. |
| MF-15 | Search/filter/history scale | Activity and pickers are unbounded lists/chips. | Search people/groups/expenses, filters, date grouping, pagination, authorized backend queries. |
| MF-16 | Profile/account management | Profile is read-only except logout. | Edit display name, account email through verified flow, notification/privacy settings, account deletion/export. |
| MF-17 | Robust navigation | Only one navigation destination exists. | Restorable routes for group, friend, expense, and edit screens; deep-link/notification routing. |

## P2 — Important usability and retention features

| ID | Capability | Product value |
|---|---|---|
| MF-18 | Receipt attachments | Makes expenses verifiable; include upload progress, permission/privacy policy, and deletion lifecycle. |
| MF-19 | Recurring expenses | Useful for rent/utilities; require clear schedule, timezone, edit-series semantics, and reminders. |
| MF-20 | Notifications and reminders | Invite, expense-change, payment, and overdue reminders with granular opt-in settings. |
| MF-21 | Export and statements | CSV/PDF or shareable group statement with date/currency metadata. |
| MF-22 | Category management | Custom categories and reporting instead of a fixed enum only. |
| MF-23 | Expense comments/activity provenance | Collaborative clarification and a human-readable record of who changed what. |
| MF-24 | Dashboard insights | Group/person spend summaries after correctness and pagination are solved. |
| MF-25 | Accessibility preferences | Respect system font/contrast/motion, with tested TalkBack order and alternative cues. |

## Features implied by code but not actually implemented

| Signal | Why it is incomplete |
|---|---|
| Password field | Value is never passed out of `AuthScreen`; it provides no protection. |
| Firebase Auth dependency | No `FirebaseAuth` usage appears in the source. |
| `SplitType.EXACT` | No split type is stored on `Expense`, and no exact-split UI exists. |
| `notes` on `Expense` | Creation UI always sends an empty string and rows/details do not display notes. |
| Navigation 3 | The back stack contains only `Main`; details are local conditionals. |
| Backup rule XML files | Android lint reports them unused; the manifest does not reference them. |

## Explicitly defer until foundations are fixed

Do not prioritize analytics dashboards, gamification, social feeds, or sophisticated recommendations before authentication, authorization, financial invariants, error recovery, and edit/correction workflows. Those foundations determine whether the displayed balances can be trusted.
