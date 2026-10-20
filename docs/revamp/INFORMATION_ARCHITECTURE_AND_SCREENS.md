# Information Architecture and Screen Specifications

## Navigation model

Authenticated users have four stable destinations and one contextual create action.

```text
App
├── Overview
│   ├── Balance by currency
│   ├── Priority debts and credits
│   └── Recent activity
├── Groups & People
│   ├── Groups
│   │   └── Group detail
│   └── People
│       └── Person detail
├── Activity
│   ├── Search and filters
│   └── Event detail
└── Account
    ├── Profile and preferences
    ├── Notifications
    ├── Privacy and security
    └── Data export/deletion

Global create
├── Expense
├── Settlement
├── Group
└── Invitation/guest
```

Expense, settlement, group, person, edit, search, and notification targets are real routes with stable IDs and restorable back stacks. A floating create button may be shown on Overview and Groups & People; it must not cover content or duplicate a screen’s primary action.

## Screen inventory

| ID | Screen | Primary purpose | Primary action |
|---|---|---|---|
| S-001 | Launch/session | Restore or resolve secure session | Continue automatically |
| S-002 | Welcome/sign in | Authenticate an existing user | Sign in |
| S-003 | Create account | Establish verified identity | Create account |
| S-004 | Verify/reset | Complete verification or recovery | Verify/reset |
| S-005 | First-run setup | Name, default currency, notification choice | Finish setup |
| S-010 | Overview | Understand net position and next action | Add expense |
| S-011 | Groups & People | Find or create a ledger context | Create/invite |
| S-012 | Group detail | Understand and manage one shared ledger | Add expense |
| S-013 | Person detail | Understand one direct relationship | Add expense / settle |
| S-014 | Activity | Find chronological financial events | Filter/search |
| S-020 | Expense composer | Create a correct expense | Review expense |
| S-021 | Split editor | Allocate amount across participants | Apply split |
| S-022 | Expense review | Verify effect before commit | Save expense |
| S-023 | Expense detail | Explain and manage an expense | Edit/overflow |
| S-024 | Expense edit | Correct with recalculation preview | Save correction |
| S-030 | Settle composer | Record a payment against a debt | Review settlement |
| S-031 | Settlement detail | Explain/correct a payment event | Correct/reverse |
| S-040 | Create/edit group | Configure group and draft participants | Create/save |
| S-041 | Member management | Invite, role, remove, leave | Contextual |
| S-050 | Search | Find group, person, or event | Open result |
| S-060 | Notifications | Review actionable changes | Open event |
| S-070 | Account | Manage identity and preferences | Contextual |
| S-071 | Privacy/security | Sessions, sharing, export, deletion | Contextual |

## Core screen specifications

### S-001 Launch/session

States:

- Checking session: branded launch surface; never render signed-out UI prematurely.
- Authenticated and hydrated: route to prior valid destination or Overview.
- Signed out/expired: route to Welcome with explanation when expiration matters.
- Offline with valid cached session: open cached app in offline mode.
- Invalid/deleted account: clear local session and show recovery guidance.

### S-002/S-003 Authentication

- Separate sign-in and create-account routes; a segmented control is optional, but each route has a distinct title and submit semantics.
- Email and password errors attach to fields and are announced.
- Password visibility, forgot password, verification resend, progress, and rate-limit states are present.
- Generated backdrop is decorative; all labels and controls remain live Compose content.
- Do not promise privacy until authorization and storage behavior support the copy.

### S-010 Overview

Content order:

1. App bar with profile, notifications, and global search.
2. Balance hero grouped by currency.
3. Next actions: highest priority debt/credit, pending invitation, or failed sync.
4. Recent activity preview.
5. Helpful empty state when no ledger exists.

The hero never combines currencies. If more than one exists, show a currency carousel/list with an explicit label—not a converted grand total.

### S-011 Groups & People

- Search field remains available as the list grows.
- `Groups` and `People` are views within the same destination; selection survives navigation.
- Rows show name, membership/invitation state, balance wording, currency, and latest relevant activity.
- Pending invitations and archived records have separate filters, not mixed silently into active results.

### S-012 Group detail

Content order:

1. Group identity, currency, member count, role-aware overflow.
2. User’s balance in this group and a link to calculation detail.
3. Simplified debt plan with explicit payer/recipient.
4. Expense and settlement timeline with filters.
5. Members and group settings.

Primary `Add expense` action is visible. `Settle` is attached to a specific debt row or opens an explicit debt chooser; it never silently selects the first debt.

### S-013 Person detail

- Relationship balance and explanation.
- `Add expense` and `Settle` actions that fit or stack at large font sizes.
- Direct activity timeline and pending invitation/guest state.
- Remove/archive relationship policy is available only when balances permit.

### S-020 Expense composer

Use a full-screen, resumable draft with sections:

1. Context: group/person and currency.
2. Description and amount.
3. Paid by.
4. Participants and split method.
5. Date, category, notes, and receipt.
6. Review.

Defaults are visible and editable. Selecting a group limits payer and participant options to active group members/guests. Long lists use searchable pickers, not horizontal chip strips.

### S-021 Split editor

| Method | Input | Completion rule |
|---|---|---|
| Equal | Participant inclusion | Deterministic minor-unit sum equals total |
| Exact | Currency amount per participant | Remaining amount reaches zero |
| Percentage | Percentage per participant | Total equals exactly 100% |
| Shares | Positive integer/decimal weights | At least one positive share; computed amounts sum exactly |

The sticky footer shows allocated, remaining, and error state. The final preview shows every participant’s amount, including any remainder allocation.

### S-022 Expense review

- Human-readable sentence: who paid, total, context, and date.
- Participant table with exact amounts and current-user effect.
- Warnings for unusual dates, very high amounts, guests, or pending attachment upload.
- Submit enters an in-flight state and is idempotent.
- Failure keeps the review and draft; success routes to detail.

### S-023 Expense detail

- Description, amount/currency, group/person, date, payer, participants/shares, category, notes, receipt, creator, sync state.
- “How this affects balances” section explains the current user and links to group debt calculation.
- Revision timeline shows edits, delete/restore events, and actors.
- Edit/delete controls are role-aware and labeled; delete is not a row-level trash icon.

### S-030 Settle composer

- Starts from a selected debt whenever possible.
- Displays payer, recipient, currency, outstanding amount, payment amount, date, note, and remaining balance.
- Amount defaults to outstanding debt and cannot exceed it in the first release.
- Review precedes save. Success opens settlement detail and updates the debt view only after confirmed state.

### S-014 Activity

- Chronological events grouped by local date with explicit timezone behavior.
- Filters: event type, group/person, currency, sync/correction state, date range.
- Search matches authorized display metadata; backend queries are paginated.
- Revised or reversed records show status rather than disappearing.

### S-070/S-071 Account and privacy

- Profile, default currency for new direct ledgers, theme, language, notification preferences, accessibility preferences where needed.
- Verified email changes, password reset, active sessions, data export, and account deletion.
- Copy explains precisely who can see shared records and what remains after leaving/deleting an account.

## Shared UI states

Every data-driven screen defines these states:

| State | Required behavior |
|---|---|
| Initial loading | Skeleton or progress with stable layout; no fake empty state |
| Refreshing | Keep usable cached content; show non-blocking progress |
| Empty | Explain why it is empty and provide one relevant action |
| Offline with cache | Show last sync time and permitted offline actions |
| Offline without cache | Explain limitation and retry; do not imply no records exist |
| Pending write | Label affected row/event and prevent accidental duplicate action |
| Retryable failure | Preserve context/draft and provide retry |
| Permission failure | Explain access change and navigate safely out of forbidden content |
| Conflict | Show current version and choices to reapply or discard local change |
| Partial attachment failure | Keep financial event separate from attachment retry state |

## Responsive and accessibility behavior

- Compact phones: single column; action rows stack when text needs space.
- Landscape/foldable: use list-detail panes where appropriate without changing task order.
- 200% font scale: no financial amount, action, or validation message is clipped.
- Touch targets are at least 48dp; icon-only actions have contextual labels.
- TalkBack order follows visual/task order and announces validation, pending, success, failure, undo, and balance direction.
- RTL mirrors layout where appropriate but preserves number/currency readability.
- Reduced motion replaces container transformations with short fades.

## Voice and content rules

- Use “You owe A $10” and “B owes you $10,” not ambiguous signed numbers alone.
- Use “Record payment,” not “Send money,” unless the product actually moves funds.
- Use “Saved and synced,” “Waiting to sync,” and “Couldn’t save” as distinct outcomes.
- Errors state what happened and the next action; never use “Something went wrong” when a typed cause exists.
- Confirmation names the object and impact: “Delete Dinner for $42.00? This will recalculate balances for 4 people.”

