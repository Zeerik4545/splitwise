# Splitwise Android Product Audit

> This evaluates the previous prototype. The replacement product is specified separately in the [revamp documentation](../revamp/README.md).

Audit date: 2026-10-20  
Scope: Android/Jetpack Compose UI, navigation, repository behavior, Firestore integration, validation, resilience, accessibility, and automated tests.

## Outcome

**Release recommendation: HOLD for any environment containing real user or financial data.**

The project is a functional prototype with a coherent primary flow, but it is not yet a safe multi-user expense product. The highest-risk problems are not visual polish: authentication is only an email lookup, the displayed password is ignored, every Firestore document is publicly readable and writable, client-side filtering is presented as privacy, and financial writes report success before Firestore confirms them.

The detailed reports are:

- [UI and UX audit](UI_UX_AUDIT.md)
- [Missing features](MISSING_FEATURES.md)
- [Validation and edge cases](VALIDATION_AND_EDGE_CASES.md)

## Audit assumptions

This is a static code and automated-check audit, not user research or a device usability study.

- Primary user/device assumption: consumer Android phone, mixed Wi-Fi/mobile networks, portrait-first.
- Product assumption: this is intended to become a real, authenticated, multi-user expense-sharing app rather than a local demo.
- Accessibility target: WCAG 2.2 AA-equivalent Android accessibility behavior; an owner is not identified in the repository.
- Performance targets proposed for future verification: p75 warm start under 1.5 seconds, p75 cold start under 2.5 seconds on a representative mid-tier device, fewer than 1% slow Compose frames in core flows, and no user-visible blocking during network I/O.
- The web-specific LCP/INP/CLS and per-route JavaScript budgets are not applicable to this native Android app. Equivalent Android startup, frame, ANR, and APK-size budgets should be set in CI.
- Feature-gap prioritization uses a minimum credible shared-expense product as the baseline, not full parity with any commercial product.

## Severity model

| Severity | Meaning | Release expectation |
|---|---|---|
| P0 / Critical | Data exposure, account takeover, incorrect balances, or blocked core task | Must fix before external use |
| P1 / Major | High-friction or unreliable core workflow | Fix before public beta |
| P2 / Moderate | Important completeness, accessibility, or scale issue | Plan for beta |
| P3 / Minor | Polish or maintainability issue | Backlog |

## Top findings

| Priority | Finding | Evidence | Consequence |
|---|---|---|---|
| P0 | Passwords are collected but never passed to or checked by the repository. Sign-in succeeds from email alone. | `AuthScreen.kt:163-203`, `SplitwiseViewModel.kt:195-197`, `FirestoreSplitwiseRepository.kt:248-257` | Anyone who knows an email can impersonate that user. |
| P0 | Signing up with an existing email signs into that account and can rename it. | `FirestoreSplitwiseRepository.kt:209-223` | Account takeover and profile mutation. |
| P0 | Firestore rules permit every read and write. | `firestore.rules:1-7` | Any client can read, change, or delete all users, groups, expenses, and settlements. |
| P0 | The UI promises a “Private Account,” but all collections are globally observed and privacy is only a client-side filter. | `MainScreen.kt:483-491`, `FirestoreSplitwiseRepository.kt:73-205`, `SplitwiseViewModel.kt:95-150` | Misleading privacy claim and exposure of names/emails/financial data. |
| P0 | Overall balances and simplified debts are calculated over the global repository, then only filtered for the current user. | `SplitwiseViewModel.kt:152-155`, `FirestoreSplitwiseRepository.kt:466-554` | Unrelated tenants can influence each other's computed creditors/debtors. |
| P0 | Firestore writes are fire-and-forget and the UI closes immediately. There is no success/failure result. | `FirestoreSplitwiseRepository.kt:296`, `424`, `428-429`, `454`; `MainScreen.kt:305-307`, `338-341` | Silent data loss, false success, duplicate retries, and inconsistent balances. |
| P1 | Expense deletion is immediate, unconfirmed, available wherever an expense is rendered, and has no undo. | `ExpenseItemRow.kt:156-164`, `MainScreen.kt:289`, `GroupDetailScreen.kt:295-301`, `FriendDetailScreen.kt:226-232` | Easy accidental or unauthorized financial-history loss. |
| P1 | Group expense mode can save with no valid group, and group settlements can use members outside the group. | `AddExpenseDialog.kt:83-99`, `248-325`, `409-416`; `MainScreen.kt:330-340` | Orphaned/mis-scoped financial records. |
| P1 | No loading, offline, retry, or sync-error state exists; listener failures are log-only. | `FirestoreSplitwiseRepository.kt:75-79`, `114-118`, `139-143`, `185-189`; `SplitwiseViewModel.kt:39-50` has no operation-state fields. | Empty data can be mistaken for “no data,” and failed writes appear successful. |
| P1 | Input validation exists mainly in dialogs, not in the repository/domain boundary. | `SplitwiseRepository.kt:27-61`, `FirestoreSplitwiseRepository.kt:276-455` | Invalid or malicious calls can bypass UI checks. |

## Product scorecard

| Area | Assessment | Notes |
|---|---|---|
| Core expense flow | Prototype-ready | Create/view/delete expense and record settlement exist. |
| Authentication and authorization | Critical | UI-only identity selection; no real Firebase Auth usage despite dependency. |
| Financial integrity | Critical | Global calculation scope, floating-point money, missing domain validation, non-transactional writes. |
| Error recovery and offline behavior | Major gap | No operation state, retry, pending sync, or conflict handling. |
| UI clarity | Mixed | Main information hierarchy is understandable; complex forms rely on long chip rows and generic errors. |
| Accessibility | Major gap | Hard-coded strings, limited semantics, likely reflow issues, no accessibility tests. |
| Feature completeness | Early MVP | No editing, custom splits, currency/date/notes entry, group lifecycle, or payment correction. |
| Test confidence | Low for production | 13 local unit tests pass, but production Firestore, rules, UI workflows, failures, and accessibility are largely untested. |

## Recommended delivery order

1. **Secure the data plane:** implement Firebase Authentication, owner/member-based Firestore rules, server-enforced authorization, and emulator-backed rules tests.
2. **Protect financial integrity:** introduce integer minor-unit money, domain validators, scoped balance calculations, idempotent transactional writes, and typed operation results.
3. **Make state honest:** loading/offline/error/pending/success UI, retry paths, delete confirmation plus undo, and explicit sync status.
4. **Complete the core workflows:** edit/correct expenses and settlements, group membership lifecycle, custom split methods, date/notes/currency, and expense detail.
5. **Harden usability and accessibility:** searchable pickers, state restoration, localized resources, large-font/reflow fixes, TalkBack semantics, and accessibility tests.
6. **Add release gates:** Firestore emulator tests, Compose workflow tests, screenshot/large-font tests, performance benchmarks, and CI lint/test enforcement.

## Verification performed

- `./gradlew test lintDebug` — **passed**.
- Local unit tests — **13 passed** across `SplitwiseRepositoryTest` and `MainScreenViewModelTest`.
- Android lint — **0 errors, 19 warnings**. Notable product-facing warning: the 512×512 logo bitmap is placed in the densityless `drawable` folder (`app_logo.png`).
- Code-quality scan — 31 Kotlin files reviewed; it highlighted the 599-line Firestore repository and high-complexity listener/friend operations. Automated scores are advisory and do not offset the security and correctness findings above.
- Instrumented tests were inspected but not executed because no emulator/device run was part of this audit.

## Evidence limitations

- No production analytics, support tickets, interviews, screen-reader session, or device lab results were available.
- Visual contrast and touch behavior should be verified on-device; code inspection alone cannot certify accessibility.
- Findings describe the checked-in state on the audit date. Firestore console-side configuration outside this repository was not available.
