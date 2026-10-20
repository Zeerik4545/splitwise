# UI and UX Audit

This is a heuristic and implementation audit. Severity follows the rubric in [the audit summary](README.md#severity-model).

## Critical trust and task-completion issues

### UX-01 — Authentication UI creates a false security expectation (P0)

The screen asks for a password and masks it, but neither login nor signup sends the password anywhere (`AuthScreen.kt:163-203`). Login is an email lookup (`FirestoreSplitwiseRepository.kt:248-257`). The failure message also tells users to use “Quick Sign In below,” although no quick-sign-in control is rendered (`AuthScreen.kt:193-196`).

**Impact:** users reasonably believe their account is password-protected when it is not; error recovery points to a nonexistent action.

**Recommendation:** either label the build clearly as a local demo and remove the password field, or implement real authentication before external use. Add forgot-password, email verification, password visibility toggle, progress, failure, and rate-limit states.

**Acceptance:** incorrect credentials never authenticate; duplicate email signup does not sign in; all copy reflects available actions; auth state survives process restart securely.

### UX-02 — “Private Account” copy is factually incorrect (P0)

The profile dialog claims groups, expenses, and balances are private (`MainScreen.kt:483-491`). In reality, all collections are observed globally (`FirestoreSplitwiseRepository.kt:73-205`) and Firestore rules allow every read/write (`firestore.rules:1-7`).

**Impact:** the interface makes a material privacy promise the implementation cannot keep.

**Recommendation:** remove the claim immediately until backend authorization is enforced. Afterward, describe sharing boundaries precisely rather than using an absolute “private” label.

### UX-03 — The app cannot distinguish loading, offline, empty, and failed states (P0/P1)

`SplitwiseUiState` contains no loading, error, connectivity, or pending-operation state (`SplitwiseViewModel.kt:39-50`). Snapshot failures only go to Logcat (`FirestoreSplitwiseRepository.kt:75-79`, `114-118`, `139-143`, `185-189`).

**Impact:** a network failure looks like “no groups” or “user not found”; writes appear successful even when rejected.

**Recommendation:** model `initialLoading`, `refreshing`, `offlineWithCache`, `operationPending`, and typed failures. Show inline retry and preserve user-entered form data after recoverable failures.

### UX-04 — Destructive deletion is one tap with no context or recovery (P1)

Every expense row can show a generic delete icon that immediately invokes deletion (`ExpenseItemRow.kt:156-164`). There is no confirmation, ownership check, snackbar, or undo.

**Impact:** accidental deletion of shared financial history is likely, and users cannot recover.

**Recommendation:** move delete into an expense detail/overflow menu; confirm using the expense name and amount; restrict by policy; offer undo or a soft-delete window; expose backend failure.

### UX-05 — Settlement controls can silently create the wrong record (P1)

The group-level “Settle Up” button preselects the first group debt without telling the user (`GroupDetailScreen.kt:174-180`). The dialog receives all visible members rather than only group members (`MainScreen.kt:330-340`), and permits any positive amount with no debt cap (`SettleUpDialog.kt:153-166`).

**Impact:** users can record a payment between the wrong people, outside the group, or above the actual debt.

**Recommendation:** launch from a specific debt or require an explicit payer/recipient choice; scope choices to context; display current debt and remaining balance; warn/confirm overpayments; show a review step.

## Form and interaction issues

### UX-06 — Long horizontal chip rows do not scale (P1)

Friends, groups, payers, and recipients are selected through horizontally scrolling chips (`AddExpenseDialog.kt:199-212`, `255-268`, `279-293`; `SettleUpDialog.kt:83-127`).

**Impact:** off-screen choices are easy to miss, long names truncate the usable set, and dozens of friends/groups become impractical.

**Recommendation:** use searchable modal pickers with selected-item summaries. Keep chips for small, bounded categories only.

### UX-07 — Form errors are late and detached from fields (P1)

Expense, group, friend, settlement, and auth forms show one general error block after submission. Fields do not use per-field supporting text, and submit buttons remain enabled while required data is invalid (`AddExpenseDialog.kt:327-348`, `CreateGroupDialog.kt:170-189`, `SettleUpDialog.kt:143-166`).

**Impact:** users must infer which field needs correction, and screen readers may not announce the relationship.

**Recommendation:** validate on blur/submit, attach error text to the specific field, focus the first invalid field, announce errors, and disable submission only when doing so will not hide guidance.

### UX-08 — Add expense has an invalid “group” empty state (P1)

When there are no groups, group mode still renders payer/split controls from all visible members and can submit with `selectedGroupId = null` (`AddExpenseDialog.kt:83-99`, `246-325`, `409-416`).

**Impact:** a user can create a group-style multi-person expense without a group; it is then treated inconsistently as a direct expense.

**Recommendation:** replace group mode with an empty-state CTA to create a group, and block submission until a valid group is selected.

### UX-09 — Quick-add person mutates data before group creation is confirmed (P1)

Tapping the plus button calls `onAddNewMember` immediately (`CreateGroupDialog.kt:143-167`), while the group itself is created only on confirm. Canceling leaves the newly created person/friend behind.

**Impact:** cancel has unexpected side effects and can create duplicate or orphan contacts.

**Recommendation:** keep pending people local to the draft; persist the contact and group atomically on confirmation, or clearly separate “invite friend” from group creation.

### UX-10 — Draft state is lost on rotation/process recreation (P1)

Selected tab, dialogs, and form values use `remember`, not saveable state or ViewModel-backed drafts (`MainScreen.kt:91-102`; dialog state throughout `AddExpenseDialog.kt`, `CreateGroupDialog.kt`, and `SettleUpDialog.kt`). Detail navigation is also custom selected-ID state rather than real navigation destinations.

**Impact:** rotation, memory pressure, or process recreation can discard input or return users to the wrong place.

**Recommendation:** use `rememberSaveable` for small UI state, ViewModel/SavedStateHandle for drafts, and real navigation keys for group/friend details.

### UX-11 — No progress, debouncing, or idempotency feedback (P1)

Confirm actions remain tappable and dialogs close immediately after invoking synchronous-looking repository methods (`MainScreen.kt:305-307`, `318-320`, `338-341`). Firestore tasks are not awaited.

**Impact:** slow networks encourage repeated taps, duplicates, and uncertainty.

**Recommendation:** expose suspend operations, disable the active submit control, show progress, make writes idempotent, and close only after confirmed success.

### UX-12 — Expense rows expose too little detail and too much destructive affordance (P2)

Rows show title, payer, amount, group, and current-user effect, but no split breakdown, notes, full date, creator, sync status, or edit affordance (`ExpenseItemRow.kt:77-165`).

**Impact:** users cannot verify how a balance was calculated or correct ordinary mistakes.

**Recommendation:** make the row open an expense detail view; place edit/delete in that view; show participants, shares, date/time, category, notes, and history.

## Accessibility and content issues

### UX-13 — The app is effectively non-localizable (P1)

`strings.xml` contains only the app name, while the UI contains roughly 130 hard-coded user-facing strings. Currency formatting is manually fixed to `$` and often `Locale.US`.

**Impact:** translations, plural rules, regional number formats, and alternate currencies are blocked.

**Recommendation:** move copy to resources, use quantity strings, and centralize locale/currency formatting.

### UX-14 — Screen-reader semantics are incomplete or noisy (P1)

- Navigation icons have descriptions while their items also have visible labels (`MainScreen.kt:211-235`), which can produce redundant announcements.
- The profile click target is a generic clickable row without an explicit role/label (`MainScreen.kt:181-199`).
- Delete says only “Delete,” without naming the expense (`ExpenseItemRow.kt:156-164`).
- Emoji icons are raw text and may be announced inconsistently (`GroupItemCard.kt:55-71`, `ExpenseItemRow.kt:45-73`).
- Custom avatars have no semantic label (`AvatarBadge.kt:19-39`).

**Recommendation:** test all core flows with TalkBack; merge/clear decorative semantics; provide action-specific labels such as “Delete Sushi Dinner”; set roles and state descriptions; avoid emoji as the sole semantic icon.

### UX-15 — Large text and narrow screens are likely to reflow poorly (P1)

Debt cards place two avatars, an arrow, text, amount, and a Settle button in one row (`DebtItemRow.kt:48-120`). Group/friend action rows force two equal-width buttons (`GroupDetailScreen.kt:160-181`, `FriendDetailScreen.kt:164-193`).

**Impact:** at 200% font size or on small devices, labels may wrap, compress, or clip.

**Recommendation:** add adaptive layouts that stack actions/content, test 200% font scale and smallest supported width, and avoid fixed single-row information density.

### UX-16 — Touch-target and image-density details need correction (P2)

The profile control is approximately 42dp tall from a 34dp avatar plus 4dp vertical padding (`MainScreen.kt:183-192`), below the common 48dp target. Android lint also reports the 512×512 logo bitmap in the densityless `drawable` folder.

**Recommendation:** enforce at least 48dp targets and provide an adaptive/vector or correctly density-qualified logo.

### UX-17 — Hard-coded red/green semantics need non-color reinforcement everywhere (P2)

Most balances include “owe/owed” text, which is good, but several compact signed amounts rely heavily on red/green presentation (`GroupDetailScreen.kt:246-257`; theme colors in `Color.kt:13-17`). Contrast has not been measured across dark/light themes.

**Recommendation:** keep explicit text/sign/icon cues, verify contrast in both themes, and add screenshot/contrast tests for critical balance states.

## Information architecture and scale

### UX-18 — Activity and list views have no search, filter, grouping, or pagination (P2)

All activity is merged and sorted in memory (`ActivityTab.kt:65-68`), and Firestore listeners subscribe to entire collections without a query limit (`FirestoreSplitwiseRepository.kt:73-205`).

**Impact:** finding an old expense becomes difficult, and performance/cost degrade with growth.

**Recommendation:** query by authorized user/group with pagination; add date/group/person/type filters and search; group activity by date.

### UX-19 — Navigation is not deep-linkable or restorable (P2)

Navigation has only a `Main` destination (`Navigation.kt:11-24`). Friend/group details are conditionals driven by selected IDs (`MainScreen.kt:104-157`).

**Impact:** no direct link to an expense/group, weak back-stack restoration, and harder notification routing.

**Recommendation:** model group, friend, expense, and edit screens as navigation destinations with stable IDs and SavedStateHandle restoration.

## What is working well

- The three-tab structure is understandable and keeps the main tasks visible.
- Balance direction usually combines words, sign, amount, and color instead of color alone.
- Empty states exist for groups, friends, activity, and expense lists.
- Detail screens keep add-expense and settle-up actions near balance context.
- Lists use stable keys for groups, friends, activity items, and expenses in most places.

These strengths should be preserved while fixing the trust, state, and scale issues above.
