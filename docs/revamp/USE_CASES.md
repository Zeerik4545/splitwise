# Use Cases and Acceptance Criteria

The following cases define target behavior for the revamp. They are not descriptions of the current implementation.

## UC-01 — Create and verify an account

**Actor:** new user  
**Goal:** establish a secure identity and enter the product  
**Preconditions:** user is signed out

Primary flow:

1. User enters display name, valid email, and policy-compliant password.
2. App creates the Firebase account and sends verification.
3. User verifies through the link/deep link.
4. App restores the verified session and collects default currency and preferences.
5. User reaches the empty Overview.

Alternate/failure flows:

- Existing email returns a safe “already in use” path to sign in/reset; it never authenticates or renames that account.
- Offline creation preserves non-sensitive form data and offers retry.
- Expired verification link offers resend with cooldown.
- Deep link opened on another device requires a valid session or safe sign-in continuation.

Acceptance:

- Given an incorrect password, when sign-in is attempted, then no local identity can bypass server authentication.
- Given an unverified account, when restricted shared-data access is attempted, then the user is routed to verification.
- Analytics contain outcome class only, never email or password.

## UC-02 — Create a group with members and guests

**Actor:** authenticated user  
**Goal:** prepare a shared ledger for a trip, home, event, or team

Primary flow:

1. User enters group name, ledger currency, and optional category/color.
2. User selects existing people, enters invite emails, or adds group-scoped guests.
3. App shows member/invitation/guest distinctions before creation.
4. User confirms; group and invitations are committed atomically.
5. Group detail opens with an empty-ledger action.

Alternate/failure flows:

- Canceling leaves no created contact, invitation, or group.
- Duplicate email/member is merged in the draft with an explanation.
- An invite to an existing account links by verified identity; it never mutates that account.
- Network failure keeps the draft and exposes retry.

Acceptance:

- Group requires an authenticated owner, nonblank normalized name, supported currency, and at least one additional participant for an active group.
- Currency is clearly marked as fixed after the first financial event.
- A guest is not represented as a fake user account.

## UC-03 — Record a common equal-split expense

**Actor:** group member  
**Goal:** record a shared cost quickly and correctly

Primary flow:

1. User taps Add expense from a group.
2. Group, currency, payer, and active members are prefilled visibly.
3. User enters description and localized amount.
4. User includes/excludes participants; Equal is selected.
5. Review shows each exact minor-unit share and current-user effect.
6. User saves once; pending state becomes confirmed.
7. Expense detail opens and group balances update.

Acceptance:

- The operation takes no more than one composer plus review for the default case.
- Shares sum exactly to total, including deterministic remainder allocation.
- Rapid repeated taps and safe retries create one logical expense.
- Failed save preserves the entire draft.

## UC-04 — Create a custom split

**Actor:** expense creator  
**Goal:** divide a cost using exact amounts, percentages, or weighted shares

Primary flow:

1. User changes split method.
2. App presents one input per included participant.
3. Sticky summary reports allocated and remaining values.
4. User resolves any remainder and applies the split.
5. Review shows computed currency amounts for all methods.

Acceptance:

- Exact amounts must sum to total minor units.
- Percentages must sum to exactly 100% under the documented precision policy.
- Shares must be non-negative and not all zero.
- Switching methods requests confirmation before discarding entered custom values.

## UC-05 — Understand a balance

**Actor:** any authorized affected user  
**Goal:** learn why they owe or are owed a displayed amount

Primary flow:

1. User opens a group/person balance.
2. App shows the simplified debt plus a “How calculated” action.
3. User sees contributing expenses, shares, settlements, corrections, and currency.
4. Each contribution links to immutable/current detail as appropriate.

Acceptance:

- The explanation reconciles exactly to the displayed balance.
- Reversed/deleted records are labeled and excluded according to policy; they do not vanish from audit history.
- Unrelated users’ records can never contribute to or be inferred from the calculation.

## UC-06 — Edit or correct an expense

**Actor:** expense creator or authorized group admin  
**Goal:** correct an ordinary mistake without destroying trust

Primary flow:

1. Actor opens Expense detail and chooses Edit.
2. App loads a versioned draft.
3. Changes pass the same validation as creation.
4. Review compares prior and new totals/shares and previews affected balances.
5. Actor enters/selects a correction reason and saves.
6. A new revision is committed and affected users are notified.

Conflict flow:

- If another edit occurred, the save is rejected as a conflict. App displays the latest version and offers reapply or discard; it never overwrites blindly.

Acceptance:

- History shows actor, timestamp, reason, and before/after summary.
- Edit cannot change to an unauthorized scope or participant.
- Idempotent retry does not create multiple revisions.

## UC-07 — Delete and undo an expense

**Actor:** expense creator or authorized admin  
**Goal:** remove an invalid financial event safely

Primary flow:

1. Actor selects Delete from Expense detail overflow.
2. Confirmation names expense, amount, participants, and balance impact.
3. On confirm, record is soft-deleted and an undo action remains for 30 seconds.
4. Balances recalculate and affected users are notified.
5. Undo restores the logical event with audit history.

Acceptance:

- List rows do not expose one-tap destructive deletion.
- Permanent purge is not presented as ordinary delete.
- Delete/undo remains idempotent and authorized server-side.

## UC-08 — Settle a debt

**Actor:** payer or recipient  
**Goal:** record that money was paid outside the app

Primary flow:

1. User starts from a specific debt.
2. Payer, recipient, currency, and outstanding amount are shown.
3. User records full or partial amount, date, and optional note.
4. Review shows remaining debt.
5. User confirms; pending becomes synchronized and settlement detail opens.

Acceptance:

- Copy says “Record payment”; it does not imply the app transferred funds.
- Payer and recipient differ and belong to the ledger context.
- Amount is positive, correctly scaled, and no greater than outstanding debt.
- Duplicate submit/retry produces one settlement.

## UC-09 — Correct or reverse a settlement

**Actor:** settlement participant or authorized admin  
**Goal:** fix an incorrectly recorded payment

Primary flow:

1. Actor opens Settlement detail and selects Correct/Reverse.
2. App explains the balance change and requires a reason.
3. Confirmation creates a linked reversal or replacement event.
4. Activity and affected balances update; history remains visible.

Acceptance:

- Original settlement is never silently mutated or removed.
- Correction cannot cross currency or context.
- Both parties receive a privacy-safe notification.

## UC-10 — Work offline and recover sync

**Actor:** returning authenticated user  
**Goal:** view cached data and capture a valid expense during poor connectivity

Primary flow:

1. User opens cached app offline; last sync time is visible.
2. User creates an expense using cached authorized group membership.
3. App validates locally and queues an idempotent pending event.
4. Pending status is visible on Overview, group, activity, and detail.
5. On connectivity, server accepts and confirms the event.

Failure flow:

- Membership changed while offline. Server rejects; app keeps the draft/context, explains access changed, and offers copy/review or discard.

Acceptance:

- Offline empty cache is never presented as “no expenses.”
- Pending data is not labeled fully synced.
- Retry does not duplicate records.

## UC-11 — Invite and claim a guest identity

**Actor:** group owner and invited person  
**Goal:** preserve guest history when the real person joins

Primary flow:

1. Owner invites an email for an existing guest participant.
2. Recipient signs in with and verifies that address.
3. App shows the guest history and asks the recipient to claim it.
4. On confirmation and authorization, guest references migrate/alias transactionally.
5. Audit history records the identity claim without changing financial values.

Acceptance:

- Matching name alone can never trigger merge.
- Claim requires verified email plus explicit user confirmation.
- Conflicting/previously claimed guest identity is rejected and recoverable through support/admin policy.

## UC-12 — Remove a member or leave a group

**Actor:** owner/admin/member  
**Goal:** end active membership without corrupting history

Primary flow:

1. Actor opens member management.
2. App computes active balances and role constraints.
3. If zero, authorized removal/leave proceeds and history retains a tombstoned member snapshot.
4. If non-zero, app offers settle or remain as archived member; removal is blocked.

Acceptance:

- Last owner cannot leave without transferring ownership or archiving/deleting under policy.
- Removed member cannot read future records but retains permitted historical access according to policy.
- Historical names do not degrade to an unexplained “Someone.”

## UC-13 — Search and filter history

**Actor:** authenticated user  
**Goal:** find an old authorized expense or payment

Primary flow:

1. User searches by description/group/person and optionally filters by type, date, currency, or correction state.
2. Results load incrementally and preserve filter state when opening/backing out of detail.
3. Empty result distinguishes “no match” from offline/failed query.

Acceptance:

- Queries never scan or return unauthorized tenant data.
- Search does not include private receipt text or other users’ emails unless explicitly permitted.
- Pagination does not duplicate or skip events when new activity arrives.

## UC-14 — Export data or delete account

**Actor:** authenticated user with recent reauthentication  
**Goal:** exercise data rights without silently damaging shared ledgers

Primary flow:

1. User requests export or deletion from Privacy & Security.
2. App explains included data, shared-history retention, and timing.
3. Reauthentication succeeds.
4. Export is prepared securely, or deletion enters the documented cooling/processing state.
5. Completion/failure is communicated without exposing sensitive content in notifications.

Acceptance:

- Shared financial events retain a non-identifying/tombstoned actor snapshot when required for other members’ ledger integrity.
- Active sessions are revoked on confirmed deletion.
- Retry and partial backend failures are observable and supportable.

## Usability test scenarios

Use these as task goals, not step-by-step instructions:

1. “Four friends shared a dinner. You paid $83.47; split it equally among all four.”
2. “One person did not drink. Split a $120 bill using exact amounts and verify nothing remains.”
3. “Your balance says you owe Amina $31.12. Find out which expenses caused it.”
4. “You accidentally entered dinner as $84.37 instead of $83.47. Correct it and confirm the impact.”
5. “You paid your roommate $25 outside the app. Record it and verify the remaining amount.”

Initial usability targets: at least 80% unassisted completion per task, less than 15% critical-error rate, and average confidence of at least 4/5.

