# Revamp Validation and Edge Cases

This document defines the desired behavior of the rebuilt product. The current implementation gaps remain documented separately in [`../product-audit/VALIDATION_AND_EDGE_CASES.md`](../product-audit/VALIDATION_AND_EDGE_CASES.md).

Validation occurs at four layers:

1. **UI:** timely, field-specific guidance and accessible focus/announcements.
2. **Domain:** authoritative invariants independent of presentation.
3. **Backend transaction:** authorization, current-version, uniqueness, and atomicity.
4. **Storage rules:** reject malformed or unauthorized direct access.

No UI check is treated as a security boundary.

## Money and currency invariants

| Case | Target behavior |
|---|---|
| Representation | Integer minor units plus ISO currency; currency metadata defines permitted scale. |
| Parsing | Locale-aware input; reject ambiguous separators rather than guessing. |
| Zero/negative | Expense and settlement totals must be positive; individual exact shares may be zero only for explicitly excluded/zero-share participants. |
| Precision | Reject unsupported decimal scale or visibly normalize before review; never round only after save. |
| Overflow | Bound parsed value and arithmetic; show a field error without crashing or wrapping. |
| NaN/infinity | Impossible in money domain and rejected at serialization boundary. |
| Split total | Participant shares equal expense total exactly in minor units. |
| Equal remainder | Deterministic stable-order allocation, visible in preview. |
| Percentage | Total exactly 100% under defined percentage precision; computed money still reconciles exactly. |
| Shares | Values are finite/non-negative, at least one positive, and computed amounts reconcile exactly. |
| Currency mismatch | Prevent combining, settling, or aggregating unlike currencies. Display separate balances. |
| Very large amount | Warn at product threshold; reject at documented technical/policy maximum. |

## Identity and session

| Edge case | Required outcome |
|---|---|
| Duplicate signup | `EmailAlreadyInUse`; offer sign-in/reset; never mutate existing user. |
| Unicode/case/whitespace email | Canonicalize with provider-safe policy; uniqueness enforced server-side; preserve safe display representation. |
| Wrong, empty, leaked, or weak password | Typed error and recovery; no authentication. Never log credential content. |
| Expired verification/reset link | Explain expiry and offer rate-limited resend. |
| Token expires mid-edit | Preserve non-sensitive draft, reauthenticate, then resume if still authorized. |
| Account disabled/deleted | Revoke session, clear sensitive cache, explain next step. |
| Multiple sessions | List/revoke sessions where supported; sensitive actions require recent authentication. |
| Startup offline | Valid cached session enters labeled offline mode; invalid/unknown session does not impersonate a user. |
| Clock skew | Authentication/server timestamps are authoritative; user-selected dates are separate fields. |

## Invitations, contacts, and guests

| Edge case | Required outcome |
|---|---|
| Invite self | Reject by verified UID/email. |
| Duplicate invite | Show existing pending/accepted state; resend obeys cooldown; no duplicate membership. |
| Unknown email | Create invitation, not user account. |
| Guest with same name | Permit but visually disambiguate; name is never identity. |
| Cancel draft | No persisted guest/invite/group side effects. |
| Guest claim | Requires verified identity, explicit confirmation, authorization, and atomic migration/alias. |
| Invitation revoked while open | Acceptance fails safely and refreshes current state. |
| Added on two devices | Backend uniqueness makes membership idempotent. |
| Contact blocked/abusive invite | Provide decline/block/report policy before public beta. |

## Group lifecycle

| Edge case | Required outcome |
|---|---|
| Blank/control-only name | Reject after Unicode-aware trim/normalization. |
| Long/RTL/emoji name | Enforce documented grapheme-aware limit; layout reflows safely. |
| Duplicate group name | Allow, but show distinguishing members/category/date. |
| Owner missing | Creation rejected; every active group has an owner. |
| Only current user | Allow draft only or require another participant before activation; state is explicit. |
| Duplicate/nonexistent member | Reject or merge duplicate draft; server rejects nonexistent unauthorized reference. |
| Currency change after event | Block and explain; future migration is separate workflow. |
| Remove member with balance | Block; offer settle or archived-member path. |
| Last owner leaves | Require ownership transfer or group archival/deletion. |
| Concurrent role/member edit | Version check/transaction; surface conflict rather than last-write-wins. |
| Archived group | Readable history; no new expense/settlement until restored by authorized role. |
| Permanent delete | Zero balances, owner authorization, reauthentication, retention handling, and explicit irreversible confirmation. |

## Expense creation and correction

| Edge case | Required outcome |
|---|---|
| Missing group/direct context | Block save; offer context selection/creation. |
| Payer not active member | Reject at domain and backend. |
| Participant outside context | Reject unless first added through valid membership/guest flow. |
| Duplicate participant | Merge in draft or reject with participant-specific error; never double-count. |
| Empty participant list | Reject. |
| Payer excluded from split | Allow: payer can pay for others, but make this visible in review. |
| One participant | Allow only when it represents another person’s share; reject meaningless personal-only shared expense unless personal expenses become a feature. |
| Empty/long/control text | Required description is trimmed and grapheme-limited; notes are limited and sanitized for display, not destructively stripped. |
| Localized amount paste | Normalize supported Unicode digits/separators; reject ambiguity and pasted currency mismatch. |
| Backdated/future date | Allow reasonable backdating; warn/block according to documented window. Store server creation time separately. |
| Attachment still uploading | Expense may save with explicit attachment-pending state; upload failure does not roll back ledger event. |
| Double submit | In-flight lock plus idempotency key creates one event. |
| Offline membership stale | Queue visibly; server rejection restores repairable draft/context. |
| Edit stale revision | Optimistic concurrency rejects; show latest version and reapply/discard choices. |
| Edit changes balance | Review before/after impact and notify affected users. |
| Delete after settlements | Explain recalculation impact; soft-delete audit event; do not delete related settlements silently. |

## Settlement and debt simplification

| Edge case | Required outcome |
|---|---|
| Same payer/recipient | Reject. |
| No outstanding debt | Hide contextual settle action; manual flow explains there is nothing to settle and blocks save in MVP. |
| Amount over debt | Block and show maximum/current debt. |
| Partial payment | Allow and show exact remaining balance. |
| Debt changed during review | Revalidate on commit; refresh review if amount is now invalid. |
| Parties outside context | Reject. |
| Wrong currency | Reject; never convert automatically. |
| Duplicate payment | Idempotency prevents duplicate logical event. |
| Reversal twice | Second reversal is rejected as already reversed/idempotent. |
| Cyclic group debts | Simplification is deterministic and zero-sum; explanation remains traceable to unsimplified events. |
| Rounding drift | Impossible under minor-unit ledger and property-tested allocation. |

## Sync, concurrency, and data quality

| Edge case | Required outcome |
|---|---|
| Initial listener/query failure | Typed full-screen/inline state with retry; not an empty list. |
| Cached stale data | Show last sync; refresh without removing usable content. |
| Pending write on app restart | Restore pending event and idempotency key. |
| Process death during draft | Restore non-sensitive draft with expiry/discard action. |
| Permission revoked while open | Remove forbidden live content from cache/UI and navigate safely; do not leak metadata. |
| Partial multi-document failure | Transaction/batch prevents partial financial state. |
| Malformed legacy document | Quarantine/report by ID; do not silently drop and miscalculate balances. |
| Deleted member in history | Show immutable/tombstoned display snapshot, not generic “Someone.” |
| Pagination with new events | Stable cursor/order prevents duplicate/skip; refresh policy is explicit. |
| Device clock/timezone change | Server event order remains stable; selected expense date displays in chosen/local timezone policy. |
| Schema migration | Versioned readers/writers, migration telemetry, rollback path, and no mixed-version incorrect math. |

## Authorization and privacy

| Scenario | Required outcome |
|---|---|
| Unauthenticated request | Denied. |
| Unrelated user guesses ID | Read/write denied without revealing sensitive existence. |
| Former member requests future data | Denied; historical access follows explicit leave/removal policy. |
| Ordinary member edits another’s expense | Denied unless policy grants role/ownership; UI and server agree. |
| Admin corrects record | Allowed with reason and audit notification. |
| Receipt access | Same or stricter authorization than parent expense; signed links expire. |
| Analytics/crash report | Excludes email, names, titles, notes, raw amounts, receipts, and auth tokens. |
| Notification on lock screen | Uses privacy-safe summary according to preference/system visibility. |
| Account deletion | Reauthentication, shared-history retention explanation, session revocation, and supportable status. |

## Accessibility, layout, and input

- TalkBack labels name object and action: “Edit Dinner expense,” not “Edit.”
- Focus moves to the first invalid field and error summary; errors are announced once without trapping focus.
- 200% font scale, compact width, landscape, split-screen, and foldable list-detail modes preserve every action.
- Debt meaning uses words/signs/icons as well as color; contrast meets WCAG AA-equivalent targets in light/dark themes.
- Hardware keyboard and switch access have logical traversal, visible focus, submit, back, and dismiss behavior.
- IME never covers the active field or review/submit control; long forms scroll correctly.
- RTL and mixed-direction money text are tested with Arabic/Hebrew names and Latin currency codes.
- Reduced motion removes nonessential transformations; pending/success state is never animation-only.
- Dynamic type never truncates the exact amount or hides a destructive-action consequence.

## Required automated coverage

### Property/domain tests

- Zero-sum invariant across randomized expense/edit/delete/settlement/reversal sequences.
- Deterministic split results across participant orders defined by stable IDs.
- Parsing/scaling for all supported currencies and locales.
- Overflow, maximum boundaries, percentage/share precision, and mixed-currency rejection.

### Backend/rules tests

- Complete allow/deny matrix by auth, membership, role, ownership, event type, and record state.
- Atomic group/invitation/guest and financial revision operations.
- Idempotency under retries and concurrent devices.
- Stale-version conflict behavior and account/member removal effects.

### UI/workflow tests

- All use cases in `USE_CASES.md`, including pending/failure/retry/conflict branches.
- Process recreation and draft recovery.
- TalkBack semantics, 200% font screenshots, smallest width, dark theme, and RTL.
- Deep links for signed-out, unauthorized, deleted, revised, and valid targets.

