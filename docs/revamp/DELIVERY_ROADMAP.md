# Delivery Roadmap

This sequence assumes a rebuild of critical layers rather than incremental visual patching of the prototype. Estimates are relative sizes, not calendar commitments.

## Phase 0 — Freeze unsafe behavior and establish foundations

**Outcome:** no external user can mistake the prototype for a safe financial product.

| Workstream | Deliverable | Size |
|---|---|---:|
| Identity | Firebase Auth, verification/reset/session lifecycle | L |
| Authorization | Member/role-scoped rules and emulator denial suite | L |
| Money | Minor-unit currency model and split engine | L |
| Writes | Suspend/typed operations, idempotency, transactions | L |
| State | Loading/offline/pending/failure/conflict model | M |
| Migration | Decide reset vs versioned migration of prototype data | M |

Exit gates:

- All audit P0s closed.
- Two unrelated user graphs pass tenant-isolation tests.
- Randomized financial property tests remain zero-sum.
- No write reports success before its contract permits.

## Phase 1 — Revamp skeleton and core happy path

**Outcome:** a user can securely create a group, add an equal/custom expense, understand the result, and record settlement.

Deliver:

- Real navigation: Overview, Groups & People, Activity, Account, and detail routes.
- Azure Ledger components and responsive state templates.
- Group/guest/invitation draft workflow.
- Full-screen expense composer, split editor, review, and detail.
- Equal, exact, percentage, and shares engine integration.
- Group/person balance explanation.
- Settlement composer, review, and detail.
- Searchable pickers and localized string foundation.

Exit gates:

- UC-01 through UC-08 pass deterministic UI/domain tests.
- Five-task usability test reaches at least 80% unassisted completion with no severity-4 issues.
- Light/dark, 200% font, RTL, and smallest-width screenshots pass review.

## Phase 2 — Corrections, resilience, and private beta

**Outcome:** the ledger remains trustworthy under mistakes, offline use, and concurrent devices.

Deliver:

- Revision/audit timeline, expense edit, delete/undo.
- Settlement correction/reversal.
- Offline queue, pending sync, failure repair, conflict resolution, draft recovery.
- Paginated Activity with filters/search.
- Group member/role/archive/leave behavior.
- Privacy/security/settings and instrumentation.

Exit gates:

- All private-beta Must requirements pass.
- UC-09 through UC-13 and network/concurrency matrix pass.
- Accessibility audit has zero blockers.
- Crash/ANR/startup/frame baselines meet agreed thresholds.

## Phase 3 — Public-beta completeness

**Outcome:** users can manage invitations, evidence, notifications, and their data lifecycle confidently.

Deliver:

- Notifications/deep links and preferences.
- Receipt upload/access/removal lifecycle.
- Statements/export.
- Account export/deletion and session management.
- Abuse controls for unwanted invitations.

Exit gates:

- Storage/rules audit covers receipts and exports.
- UC-14 passes including partial backend failure.
- Privacy policy and in-product copy match real behavior.
- Staged rollout and rollback dashboards are operational.

## Phase 4 — Evidence-led expansion

Only consider recurring expenses, comments, custom categories, insights, payment links, or optional dynamic color after beta metrics establish demand and core trust metrics remain healthy.

Each candidate requires:

1. User problem evidence.
2. A measurable outcome and guardrail.
3. Cheapest validation method.
4. Data/privacy review.
5. Explicit kill or iterate threshold.

## Parallel design and research track

| Activity | Timing | Output |
|---|---|---|
| Concept test of navigation and balance language | Early Phase 1 | Validated IA/copy changes |
| Moderated usability: five primary tasks, 5–8 people | Mid Phase 1 | Severity-ranked findings |
| Accessibility session with TalkBack users | Phase 1–2 | Blocking/non-blocking issues |
| Offline/conflict comprehension test | Phase 2 | State language and recovery changes |
| Beta interviews plus funnel analysis | Phase 2–3 | Evidence for retention and Phase 4 |

Personas in the PRD remain hypotheses until at least two sources—such as interviews plus analytics/support data—support them.

## Rollout

1. Internal dogfood with synthetic/non-sensitive data.
2. Invite-only private beta behind server-controlled feature flag.
3. 5% public-beta cohort, then 25%, 50%, and 100% only if guardrails hold.
4. Pause or roll back on authorization breach, incorrect balance, duplicate-write spike, crash/ANR regression, or unresolved migration corruption.

Rollback must disable new writes safely without hiding existing synchronized records. A visual regression alone can roll back the UI; schema/financial rollback requires a tested forward-fix or compatible reader strategy.

## Definition of done for every financial feature

- Product acceptance criteria and error states implemented.
- Domain validation and server authorization enforced.
- Idempotent success, retry, and concurrency behavior tested.
- Loading/offline/pending/failure/conflict states designed.
- TalkBack, 200% font, dark theme, RTL, and smallest width verified.
- Strings localized/resource-backed and analytics privacy-reviewed.
- Metrics and alerts exist before rollout.
- Documentation updated to mark the capability Implemented rather than Specified.

## Decision log needed before Phase 1 build

| Decision | Owner needed | Deadline |
|---|---|---|
| Prototype data reset versus migration | Product + engineering | Before Phase 0 schema work |
| Supported authentication providers | Product + security | Before auth UI finalization |
| Initial supported currencies/locales | Product | Before money/parser implementation |
| Historical access after member leaves | Product + privacy/legal | Before rules model |
| Retention and permanent purge windows | Privacy/legal + engineering | Before audit/delete implementation |
| Group admin permissions | Product | Before edit/correction rules |
| Supported minimum Android version/device class | Engineering + product | Before performance budgets |

