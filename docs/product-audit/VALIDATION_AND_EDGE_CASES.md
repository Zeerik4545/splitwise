# Validation and Edge Cases

The current UI performs a few positive-amount/blank checks, but repository methods accept unvalidated input. Validation must exist at the domain/repository boundary and be enforced again by Firestore rules or a trusted backend. UI validation alone is not a security or integrity boundary.

## Required financial invariants

These invariants should hold for every accepted write:

1. Money is represented in integer minor units (for example cents), or a currency-aware decimal type—not `Double`.
2. Amount is finite, positive where required, within a documented maximum, and valid for the currency's scale.
3. Split member IDs are unique, authorized for the expense context, and every split is non-negative.
4. The sum of splits equals the expense total exactly in minor units.
5. Payer, participants, and settlement parties exist and belong to the relevant group/direct relationship.
6. A settlement has different payer/recipient IDs and cannot silently exceed the outstanding scoped debt.
7. All balance calculations are scoped to the authenticated user's authorized graph; unrelated tenants never enter simplification.
8. Writes are idempotent and multi-document changes are atomic.
9. Server timestamps and authenticated actor IDs provide audit provenance.
10. Deletion/correction preserves recoverability and history according to product policy.

## Authentication and account validation

| Case | Current behavior/risk | Required behavior/test |
|---|---|---|
| Empty email/name | UI checks blank values only. | Trim Unicode whitespace; show field-specific errors; repository rejects invalid requests. |
| Invalid email (`a@`, multiple `@`, spaces, Unicode domain) | Sign-in accepts any nonblank value; add-friend only checks `contains("@")`. | Use one normalized email policy and proven parser; preserve original display value where appropriate. |
| Existing email signup | Signs into and may rename the existing account (`FirestoreSplitwiseRepository.kt:209-223`). | Return `EmailAlreadyInUse`; never authenticate or mutate without proof of ownership. |
| Wrong/empty password | Ignored. | Reject; test wrong, empty, expired, disabled, rate-limited, and reset flows. |
| Email case/whitespace | Lowercased/trimmed in Firestore repository, but behavior must be consistent everywhere. | Canonicalize once; enforce a unique server-side index/mapping. |
| Startup before users snapshot loads | Email lookup can report “not found” while data is still loading. | Disable auth action during required initialization or use Firebase Auth directly; test slow/offline startup. |
| Stored user ID references deleted user | Current user remains null with no explanation. | Clear invalid session and show a specific reauthentication state. |
| Concurrent signup on two devices | Client list check is race-prone. | Server-enforced uniqueness and transactional account creation. |
| Session theft/local tampering | Plain SharedPreferences ID determines identity. | Use Firebase Auth tokens; never trust a locally supplied member ID as identity. |

## Friend and invitation validation

| Case | Current behavior/risk | Required behavior/test |
|---|---|---|
| Add self | UI/repository catches normalized matching email. | Also enforce by authenticated UID server-side. |
| Already friends asymmetrically | Only current user's list decides “already friends”; two separate updates can partially fail. | Atomic symmetric relationship or canonical friendship document; repair inconsistent legacy state. |
| Unknown email | Creates a real `users` document before that person signs up. | Create a pending invitation/contact, not an authenticated-user identity. |
| Blank generated person email | Group quick-add calls `addMember(name)` with empty email. | Separate local guest member from registered account; define conversion/merge flow. |
| Duplicate guest names | Unlimited duplicates. | Permit intentionally but disambiguate in UI; prevent accidental rapid duplicates. |
| Cancel group after quick-add | Person persists although group is canceled. | Draft locally and commit atomically on group confirmation. |
| Friend removed/deleted | No lifecycle exists. | Define outstanding-balance behavior, history retention, and picker visibility. |
| Long or control-character names | No max length or character policy. | Normalize line breaks/control characters, enforce safe length, test RTL/emoji/combining marks. |

## Group validation

| Case | Current behavior/risk | Required behavior/test |
|---|---|---|
| Blank name | UI blocks; repository does not. | Domain rejects blank-after-trim. |
| Extremely long/duplicate name | Accepted. | Set a documented max; duplicates may be allowed but should be distinguishable. |
| Group with only current user | Accepted. | Either allow as a draft with explanation or require at least one other participant. |
| Unknown/duplicate member IDs | `distinct()` removes duplicates, but existence and authorization are unchecked. | Reject nonexistent or unauthorized IDs; report which participant failed. |
| Current user missing | Repository silently adds current user only if non-null and can create a group without an authenticated owner. | Require authenticated creator; persist owner/roles. |
| Removing member with balance | Feature absent. | Block, settle, or transfer according to explicit policy; test each path. |
| Concurrent membership edits | Feature absent; future array replacement would lose updates. | Transactional/atomic membership model with conflict handling. |

## Expense validation

| Case | Current behavior/risk | Required behavior/test |
|---|---|---|
| `NaN` or infinity | `toDoubleOrNull` can parse special floating values; `amount <= 0` does not reject `NaN`. | Require finite money and parse to minor units/decimal. |
| More than two decimals | Accepted and later rounded, while splits may retain different precision. | Currency-aware scale; reject or clearly round before split calculation. |
| Very large value/overflow | No upper bound. | Document limits; reject overflow and unrealistic input safely. |
| Localized input (`1,25`, `1,000.50`) | `toDoubleOrNull` is locale-insensitive. | Locale-aware parser with unambiguous grouping/decimal behavior. |
| Empty/huge/control-character title | Only blank is blocked in UI. | Trim, length-limit, normalize line breaks/control characters, preserve legitimate Unicode. |
| No group selected in group mode | Saves with null group ID. | Block and route to create/select group. |
| Payer not in group | Repository accepts it; dialog state can be stale or manipulated. | Enforce membership server/domain-side. |
| Split participant not in group | Repository accepts arbitrary IDs. | Enforce membership and authorization. |
| Duplicate split member | Accepted and balance loop subtracts twice. | Reject duplicates or combine explicitly before validation. |
| Splits do not sum to total | Repository accepts mismatches, breaking zero-sum balances. | Exact minor-unit equality required. |
| Empty splits | Accepted by repository; payer receives the whole amount as credit. | Reject unless a separately defined personal-expense feature exists. |
| One participant only | Group UI permits it. | Warn or reject according to product policy; avoid meaningless shared balances. |
| Rapid double submit/retry | No in-flight lock or idempotency key. | Disable submit, use client-generated idempotency key, verify only one record. |
| Offline write rejected later | Dialog closes immediately and no error appears. | Pending sync state; restore draft or provide retry when rejected. |
| Backdated/future date | No date entry; timestamp is device time. | Use server provenance plus user-selected expense date; validate reasonable range. |
| Unauthorized delete | Any client can call delete and rules allow it. | Permission check, confirmation, soft delete/undo, emulator denial test. |
| Delete after settlement | Balances can reverse without explaining impact. | Show recalculation preview and retain audit trail. |

## Settlement validation

| Case | Current behavior/risk | Required behavior/test |
|---|---|---|
| Same payer and recipient | UI blocks; repository does not. | Domain/server reject. |
| Party outside current group | Dialog uses all visible members. | Scope picker and enforce membership. |
| Zero/negative/NaN/infinite amount | UI catches ordinary non-positive input only. | Finite, positive, currency-scale domain validation. |
| Amount above debt | Accepted and creates a reverse balance. | Default/cap to outstanding debt or require explicit overpayment confirmation and model credit intentionally. |
| No outstanding debt | Group button can still open an unprefilled dialog. | Hide/disable or clearly label manual payment; explain effect. |
| Wrong settlement scope | Main-level settlement uses null; group-level uses selected group ID. Empty-string/null persistence is inconsistent. | Canonical scope type; never overload null/empty string. |
| Duplicate payment | Rapid taps/retries can duplicate. | Idempotency and in-flight UI lock. |
| Payment correction | No edit/delete/reversal. | Reversal/correction workflow with audit history. |

## Data, network, and concurrency edge cases

| Case | Current behavior/risk | Required behavior/test |
|---|---|---|
| Listener permission/network error | Logged and ignored. | Typed error state, cached-data policy, retry/backoff. |
| Partial friendship update | Two independent document updates. | Batch/transaction or single canonical relationship document. |
| Malformed Firestore document | Mapping silently drops documents in broad `catch (Exception)` blocks (`FirestoreSplitwiseRepository.kt:81-93`, `120-132`, `145-178`, `191-202`). | Report schema error with document ID, quarantine invalid data, monitor occurrence. |
| Listener lifecycle | Four listeners are registered and never explicitly removed. Repository is singleton today, but ownership is implicit. | Define lifecycle and close/remove listeners in tests and future non-singleton use. |
| Unbounded collection reads | Entire collections are observed. | Authorized, indexed, paginated queries with limits. |
| Device clock skew | Client timestamps order activity. | Server timestamp for creation/update plus separate user-selected expense date. |
| Global balance contamination | `calculateBalances(null)` includes all records in the global repository. | Query/scope by authenticated tenant graph before calculation; property-test isolation. |
| Deleted/missing member referenced by history | UI falls back to “Someone.” | Preserve immutable display snapshot or tombstone identity; show data-quality state. |
| Process death during draft | `remember` state disappears. | Saved draft or explicit discard/recovery policy. |
| Multiple currencies | All values are summed as USD. | Currency partitioning/conversion policy; never add unlike currencies directly. |

## Accessibility and layout edge cases

- TalkBack traversal and labels for tabs, profile, dialogs, checkboxes, chips, expense actions, and balances.
- 200% font scale, smallest supported screen width, landscape, split screen, and display-size changes.
- Long names/emails/group titles, RTL text, emoji, combining characters, and mixed-direction currency text.
- Hardware keyboard: logical focus order, Enter/Next actions, Escape/back behavior, and visible focus.
- High contrast/dark theme and color-vision deficiencies; debt direction must remain understandable without red/green.
- Keyboard/IME covering dialog fields and errors, especially `SettleUpDialog`, which does not vertically scroll.
- Screen-reader announcement of validation errors, loading, successful save, failed save, deletion, and undo.

## Required automated test additions

### Domain and repository tests

- Property tests: balances remain zero-sum for every valid expense/settlement sequence.
- Reject NaN, infinity, overflow, invalid scale, empty/duplicate splits, mismatched totals, unknown members, and unauthorized scope.
- Tenant-isolation tests with two unrelated user graphs.
- Deterministic last-cent allocation for equal/percentage splits.
- Idempotency and concurrent update tests.
- Settlement cap/reversal behavior.

### Firestore emulator and rules tests

- Unauthenticated requests denied.
- Member can read only authorized user/group/expense/settlement documents.
- Non-member reads/writes/deletes denied.
- Creator/member role rules for group membership and expense correction.
- Batched friendship/invitation operations are atomic.
- Schema and amount invariants enforced where rules can enforce them.

### Compose/UI tests

- Successful and failed login/signup; loading and offline states.
- Add expense for friend/group, validation focus, duplicate-submit prevention, and failure retry.
- Delete confirmation, cancellation, failure, and undo.
- Group creation cancel after drafting a person leaves no side effect.
- Settlement scoping and overpayment warning.
- Rotation/process-state restoration for every form and detail screen.
- TalkBack semantics and 200% font-scale screenshot tests.

## Current test gaps

The current local suite validates happy-path in-memory balance/auth/friend behavior and selected IDs. It does not exercise invalid domain input, Firestore tasks, open security rules, offline/failure behavior, concurrency, idempotency, accessibility, restoration, or destructive-action recovery. `MainScreenTest` also constructs the production provider rather than an injected fake (`MainScreenTest.kt:13-27`), so it is environment-dependent and does not provide deterministic auth/data setup.
