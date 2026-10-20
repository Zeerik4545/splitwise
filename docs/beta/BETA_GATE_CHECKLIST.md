# Beta Gate Checklist (M10)

Source: `docs/PLAN.md` section 4 (M10), section 6 (definition of done) and section 7 (open decisions). The gate is passed only when every row is **Done** or **Deferred (signed)**. Update Status and Evidence as work lands; link to files, run logs, recordings or issues, not to chat.

Status values: Not started, In progress, Blocked, Done, Deferred (with the approver's name and date in Evidence).

Candidate build: version ____ / commit ____ / date ____.

## 1. Usability

| # | Gate | Owner | Evidence | Status |
|---|---|---|---|---|
| 1.1 | 5 to 8 participants complete the five-task test using `docs/beta/USABILITY_TEST_KIT.md` | Facilitator | Master table + recordings: ____ | Not started |
| 1.2 | Unassisted completion at least 80% on every task | Facilitator | Section 9 calculation: ____ | Not started |
| 1.3 | Critical-error rate below 15% | Facilitator | ____ | Not started |
| 1.4 | Average confidence at least 4.0/5 on every task | Facilitator | ____ | Not started |
| 1.5 | No open severity 4 finding; severity 3 fixed or deferred with sign-off | Product + eng | Findings log: ____ | Not started |
| 1.6 | Any failed task re-tested with at least 3 new participants after the fix | Facilitator | ____ | Not started |
| 1.7 | Recordings deleted by the promised date; consent forms stored | Facilitator | ____ | Not started |

## 2. Accessibility and layout audit (zero blockers)

Audit every main screen: Overview, Groups & People, group detail, person detail, group composer, expense composer + review, expense detail, record payment, settlement detail, Activity, search, Account and sub-screens, sign in / create account / verify.

| # | Gate | Owner | Evidence | Status |
|---|---|---|---|---|
| 2.1 | TalkBack: every control has a label naming object and action; focus order sensible; errors and sync states announced | A11y agent / QA | Audit report: ____ | Not started |
| 2.2 | Font scale 200%: no clipped or overlapping text, all actions reachable | A11y agent / QA | ____ | Not started |
| 2.3 | RTL (Arabic or Urdu pseudo-locale): layouts mirror, money and names remain correct | A11y agent / QA | ____ | Not started |
| 2.4 | Dark theme: contrast passes, no unreadable states | A11y agent / QA | ____ | Not started |
| 2.5 | Smallest width (320 dp) and landscape: no clipping, no horizontal scroll | A11y agent / QA | ____ | Not started |
| 2.6 | 48 dp touch targets on all interactive elements | A11y agent / QA | ____ | Not started |
| 2.7 | Screenshots of the main states (light, dark, large text) captured for the record | Screenshots agent | ____ | Not started |

## 3. Stability and performance baselines (physical mid-tier device)

Device model / Android version / RAM: ____ . Release build, not debuggable, with minify as shipped. Decide the minimum Android version first (see 8.7).

| # | Gate | Owner | Evidence | Status |
|---|---|---|---|---|
| 3.1 | Crash-free in a scripted 30-minute session of all main flows, zero crashes | Performance agent / QA | ____ | Not started |
| 3.2 | No ANR in the same session (including offline to online transitions) | Performance agent / QA | ____ | Not started |
| 3.3 | Cold, warm and hot startup times recorded (median of 10) with a written budget | Performance agent | ____ | Not started |
| 3.4 | Frame baseline (jank %, P90/P99 frame time) on Overview, long Activity list, expense composer | Performance agent | ____ | Not started |
| 3.5 | Memory and APK size recorded; no leak found on repeated navigation | Performance agent | ____ | Not started |
| 3.6 | Crash reporting / analytics configured and verified to contain no names, emails, titles, notes, amounts or tokens | Eng | ____ | Not started |

## 4. Backend and rules

| # | Gate | Owner | Evidence | Status |
|---|---|---|---|---|
| 4.1 | Latest `firestore.rules` and `firestore.indexes.json` deployed to the production project | Eng | `firebase deploy` log + console screenshot: ____ | Not started |
| 4.2 | Emulator rules suite green on the candidate commit (rules, ledger, settlements, offline tests) | Eng | Test run: ____ | Not started |
| 4.3 | Full unit and device test suites green on the candidate commit | Eng | ____ | Not started |
| 4.4 | Denial matrix reviewed: non-members, former members, unauthenticated and unverified users cannot read or write shared data | Eng | ____ | Not started |
| 4.5 | Firestore quotas, budget alerts and App Check decision recorded | Eng | ____ | Not started |

## 5. Identity and privacy

| # | Gate | Owner | Evidence | Status |
|---|---|---|---|---|
| 5.1 | Google sign-in verified end to end on a real device with `connectEmulators = false`: first-time user, returning user, cancel (silent), same email as an existing password account | Eng | `docs/GOOGLE_SIGN_IN_SETUP.md` steps done (SHA-1, web client id in `google-services.json`): ____ | Not started |
| 5.2 | Email/password: sign up, verify, reset, change password, sign out clearing cached data | Eng / QA | ____ | Not started |
| 5.3 | Privacy copy reviewed against actual rules and storage (what is stored, who can see group history, what guests are, what is local only) | Product + legal | Signed-off copy: ____ | Not started |
| 5.4 | Debug-only code excluded from the release APK (no `DemoDataActivity`) | Eng | `aapt dump xmltree` / APK analyzer check: ____ | Not started |
| 5.5 | Test accounts and test data in the production project removed or isolated | Eng | ____ | Not started |

## 6. Design and release

| # | Gate | Owner | Evidence | Status |
|---|---|---|---|---|
| 6.1 | Design sign-off from the team lead (PLAN.md: visual direction currently not approved; either approved and applied, or explicit written approval to ship stock Material 3 for the private beta) | Team lead | ____ | Not started |
| 6.2 | Strings all in resources; no hard-coded user-facing text; locale-aware money and dates | Eng | ____ | Not started |
| 6.3 | Release build signed with the release key; release SHA-1 added to Firebase / Google sign-in | Eng | ____ | Not started |
| 6.4 | Version code and name set; release notes and known-issues list written | Eng / Product | ____ | Not started |
| 6.5 | `docs/PLAN.md` status updated for M10 | Eng | ____ | Not started |

## 7. Rollback plan

| # | Gate | Owner | Evidence | Status |
|---|---|---|---|---|
| 7.1 | Previous known-good build kept and installable (tag + signed artifact) | Eng | ____ | Not started |
| 7.2 | Staged distribution (internal track, then a small tester group) with the ability to halt | Eng | ____ | Not started |
| 7.3 | Rules rollback: previous `firestore.rules` version tagged and the redeploy command written down; rules changes are backward compatible with the last build | Eng | ____ | Not started |
| 7.4 | Data safety: Firestore export/backup taken before beta; schema v2 only, no destructive migrations | Eng | ____ | Not started |
| 7.5 | Stop criteria agreed (for example any money-correctness bug, any crash cluster, any data exposure) and who decides | Team lead | ____ | Not started |
| 7.6 | Support contact and feedback channel given to testers | Product | ____ | Not started |

## 8. Open decisions (PLAN.md section 7): resolve or defer explicitly

| # | Decision | Owner | Resolution or deferral (approver, date) | Status |
|---|---|---|---|---|
| 8.1 | New UI direction / design system | Team lead | ____ | Not started |
| 8.2 | History access after a member leaves | Product | ____ | Not started |
| 8.3 | Retention / purge window for soft deletes | Product + eng | ____ | Not started |
| 8.4 | Group admin permissions | Product | ____ | Not started |
| 8.5 | Reset vs migrate prototype data | | Decided 2026-10-20: reset | Done |
| 8.6 | Initial currencies and locales | | Decided 2026-10-20: USD, EUR, GBP, PKR, INR, AED, SAR | Done |
| 8.7 | Minimum Android version / device class (currently minSdk 24) | Eng | ____ | Not started |

## Sign-off

| Role | Name | Date | Decision (Go / No-go / Go with deferrals) |
|---|---|---|---|
| Engineering | | | |
| Product | | | |
| Team lead (design) | | | |
