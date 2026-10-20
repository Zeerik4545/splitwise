# Product Requirements

## 1. Problem

Shared expenses are socially sensitive and operationally messy. People need to answer three questions with confidence:

1. What happened?
2. Who currently owes whom, and why?
3. What action will settle it without creating a new mistake?

The previous prototype can capture basic records, but it does not provide trustworthy authentication, tenant isolation, atomic writes, explainable corrections, reliable offline states, or scalable workflows. The revamp therefore prioritizes trust and financial clarity before breadth.

## 2. Product outcome

Make the correct shared-money action feel obvious and reversible, even when the user is in a hurry or the network is unreliable.

### North-star metric

**Weekly active trusted ledgers:** unique direct or group ledgers in which an authorized user successfully records or confirms a financial event and no unresolved sync error remains after 24 hours.

This measures useful shared-money activity while excluding taps, opens, and silently failed writes.

### Input metrics

| Metric | Beta target |
|---|---:|
| Equal-split expense completion | At least 90% of started flows |
| Median time to record a common expense | Under 45 seconds |
| Custom-split completion | At least 80% of started flows |
| Successful settlement completion | At least 90% of started flows |
| Expense detail explanation success in usability test | At least 85% answer “why do I owe this?” correctly |
| Recoverable write failures | 100% preserve user input and expose retry |

### Guardrail metrics

| Metric | Threshold |
|---|---:|
| Confirmed duplicate financial writes | Under 0.1% |
| Unauthorized Firestore access in emulator suite | 0 accepted cases |
| Crash-free users | At least 99.8% |
| ANR-free users | At least 99.9% |
| Accessibility blockers in core flows | 0 at release |
| Expense corrections within 10 minutes | Monitor; investigate above 5% |

Targets are provisional until production baselines exist.

## 3. Target users

These are hypotheses, not research-backed personas.

### Primary: the casual coordinator

- Organizes dinners, trips, shared housing, or family expenses.
- Wants fast entry and confidence that everyone was included.
- Uses the app a few times per week, often while distracted.
- Needs plain language and defaults, not accounting terminology.

### Primary: the balance checker

- Opens the app to answer “what do I owe?” or “who still owes me?”
- Needs a traceable calculation and clear next action.
- Is sensitive to surprise edits and ambiguous payment status.

### Secondary: the group maintainer

- Manages membership, corrections, archive/export, and recurring costs.
- Values searchable history, roles, and an audit trail.
- Needs power without making the default flow complex.

## 4. Jobs to be done

- When we share a cost, help me record it correctly before I forget.
- When a split is not equal, help me allocate it without arithmetic errors.
- When I see a balance, show me how the app arrived at that number.
- When someone pays, help us record it once and make the remaining debt obvious.
- When a mistake happens, let authorized people correct it without erasing history.
- When the network is poor, tell me what is saved locally, what is pending, and what failed.

## 5. Product principles

### Trust before delight

Security, authorization, exact money, idempotency, and audit history are release requirements. Animation and insight features cannot compensate for an unreliable ledger.

### Progressive disclosure

Equal split is the shortest path. Exact, percentage, and shares are available when requested without making the default form intimidating.

### Explain, do not decorate

Every balance has a drill-down. Green/red are secondary cues; labels, signs, and plain-language explanations carry meaning.

### Honest state

Loading, empty, offline with cache, pending upload, failed, and synchronized are distinct states. Success is displayed only after the write contract confirms it.

### Reversible collaboration

Shared records use edit history, undo/reversal, actor identity, timestamps, and notifications. Permanent destructive actions require additional safeguards.

### Platform-native expression

Android uses the Azure Ledger Material 3 system. A future iOS client may use Liquid Glass for navigation and overlays while sharing information architecture and financial semantics.

## 6. Scope

### Must have for private beta

- Firebase Authentication with secure session lifecycle and verified identity.
- Member-scoped Firestore rules with automated denial tests.
- Currency-aware minor-unit money model and deterministic split engine.
- Overview, Groups & People, Activity, Account, and global Create navigation.
- Group and direct expenses with equal, exact, percentage, and shares splits.
- Expense detail, edit, correction history, soft delete, and undo.
- Settlement entry, detail, correction/reversal, and remaining-balance preview.
- Invitations and guest participants as separate identity types.
- Loading, offline, pending, failed, retry, and synchronized states.
- Searchable participant/group pickers and paginated history.
- Accessible, localizable UI with locale-aware money/date formatting.
- Analytics events that never include titles, notes, emails, receipt content, or raw amounts.

### Should have for public beta

- Notifications with deep links and granular preferences.
- Receipt attachments with upload and privacy lifecycle.
- Exportable group/account statement.
- Group roles, archive, leave, and safe member removal.
- Draft recovery across process death.
- Account data export and deletion workflow.

### Could have after beta

- Recurring expenses and reminders.
- Comments and correction requests.
- Category customization and lightweight spending summaries.
- Payment-provider links that open external apps without claiming payment confirmation.
- Optional Android dynamic color that preserves semantic finance colors.

### Explicitly out of scope for the first release

- Holding funds, wallets, bank balances, lending, or money transmission.
- Automatic foreign-exchange conversion.
- OCR as an authority that silently creates a financial record.
- Social feed, gamification, public profiles, or competitive leaderboards.
- AI-generated financial advice.
- Desktop/web/iOS implementation in this Android repository.

## 7. Core policy decisions

| Topic | Revamp policy |
|---|---|
| Money | Store integer minor units plus ISO 4217 currency; never use binary floating point for ledger math. |
| Group currency | Selected at creation. It cannot change after the first financial event without a future migration workflow. |
| Mixed currency | Keep separate currency balances; never silently add or convert unlike currencies. |
| Equal-split remainder | Assign deterministic leftover minor units by stable participant order and show the result before save. |
| Overpayment | Block by default in settle-up; users must create a separate expense/credit workflow instead of accidental reverse debt. |
| Expense edits | Creator or group admin may correct; every revision retains actor, reason, and timestamp. Affected members are notified. |
| Deletion | Soft delete with a 30-second undo and retained audit event; permanent purge follows retention policy. |
| Guests | Guests are group-scoped ledger participants, not fake authenticated users. Claim/merge requires verified user consent. |
| Member removal | Block while the member has a non-zero group balance. Offer settle, transfer with explicit consent, or keep as archived member. |
| Group deletion | Archive first. Permanent deletion is owner-only and requires zero balances plus retention-policy handling. |
| Settlement correction | Create a reversal/correction event; do not rewrite history silently. |
| Analytics | Record interaction metadata and outcome classes only; exclude personal and financial content. |

## 8. UX success criteria

- A first-time user can create a group and equal-split expense without guidance.
- A returning user can identify their total position and highest-priority debt from the Overview.
- A user can explain a displayed balance by opening its calculation trail.
- No destructive or financial action is committed from an unlabeled icon-only control.
- Every failed submit keeps the draft and offers a next step.
- Core tasks remain completable with TalkBack, 200% font scale, keyboard navigation, RTL text, and smallest supported width.

## 9. Release gates

The revamp cannot enter external beta until all are true:

1. Authentication and Firestore authorization P0 findings are closed.
2. Financial property tests prove zero-sum balances and deterministic rounding.
3. Every write has pending/success/failure behavior and idempotency coverage.
4. The five primary usability tasks achieve at least 80% completion with no critical issue.
5. TalkBack and 200% font-scale audits have no blockers.
6. Crash, ANR, startup, and slow-frame baselines are collected on a mid-tier device.
7. Privacy copy matches actual storage, sharing, export, and deletion behavior.

