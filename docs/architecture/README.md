# Application Architecture

Status: foundational refactor implemented; target modules remain incremental  
Architecture style: modular monolith with clean dependency boundaries

## Why this architecture

The Android product is one client maintained by a small team with an evolving domain. Microservices or a highly fragmented Gradle-module graph would add operational and build complexity before domain boundaries are stable. The appropriate starting point is a modular monolith: one application, explicit internal boundaries, pure domain logic, replaceable data adapters, and dependency injection at the composition root.

## Dependency rule

```text
Android entry point
    │
    ▼
Application composition root (AppContainer)
    │ creates/injects
    ├──────────────► Firebase data adapters
    │                    │ implement
    ▼                    ▼
Compose UI ──► ViewModel ──► repository contracts
                    │
                    ▼
               pure domain services
               (LedgerCalculator)
```

Allowed dependencies:

- UI depends on ViewModels and immutable UI models.
- ViewModels depend on focused repository contracts and pure domain services.
- Data adapters depend on Firebase/Android SDKs and implement domain-facing contracts.
- Pure domain code depends only on Kotlin and domain models.
- The Android application boundary creates concrete dependencies.

Forbidden dependencies:

- Composables must not construct Firebase, repositories, or service locators.
- Domain calculations must not read global repository state or Android APIs.
- Data adapters must not contain Compose/UI state.
- Tests must not receive production Firebase dependencies unless they are explicit emulator integration tests.
- Authentication state must not be inferred from local IDs or UI state.

## Implemented foundation

| Concern | Implementation |
|---|---|
| Composition root | `di/AppContainer.kt` owns application-scoped concrete dependencies. |
| Explicit injection | `MainActivity` → `MainNavigation` → `SplitwiseViewModel`; no global repository provider. |
| Interface segregation | `AuthenticationRepository` and `LedgerRepository`, with a temporary `SplitwiseRepository` compatibility facade. |
| Pure domain logic | `domain/ledger/LedgerCalculator.kt` centralizes balance, simplification, and direct-balance calculations. |
| Auth lifecycle | Firestore listeners start only for an authenticated Firebase user and are removed/cleared on logout or repository close. |
| Test seam | Compose tests explicitly supply `DefaultSplitwiseRepository`; unit tests can inject contracts/services. |
| Scoped presentation math | ViewModel summaries calculate from the current user’s authorized UI graph rather than global repository calculations. |

## Target package structure

```text
com.example.splitwise
├── di/                         # composition root only
├── domain/
│   ├── auth/                   # identity/session models and use cases
│   ├── ledger/                 # money, split, balance, correction rules
│   ├── group/                  # membership/role policies
│   └── repository/             # focused ports/contracts
├── data/
│   ├── firebase/               # Firebase implementations and DTO mapping
│   ├── local/                  # offline cache/pending operation adapter
│   └── fake/                   # deterministic previews/tests
├── ui/
│   ├── overview/
│   ├── groups/
│   ├── expense/
│   ├── settlement/
│   ├── activity/
│   └── account/
└── theme/
```

Package migration is incremental. Moving files without first improving boundaries is not considered architecture work.

## Remaining critical architecture work

| Priority | Work | Reason |
|---|---|---|
| P0 | Replace open Firestore rules and global collection queries with UID/member-scoped schema and emulator tests | Client filtering is not tenant isolation |
| P0 | Replace `Double` ledger fields with `Money(minorUnits, currency)` | Current arithmetic cannot guarantee financial precision |
| P0 | Convert every mutation to suspending typed results with transactions/idempotency | Current non-auth writes are fire-and-forget |
| P1 | Introduce versioned DTO ↔ domain mappers | Firestore schema should not be the domain model |
| P1 | Split the 600+ line Firebase adapter by identity, groups, expenses, and settlements | Independent testing and clearer ownership |
| P1 | Add local cache/outbox and repository operation state | Required for honest offline/pending/retry UX |
| P1 | Replace selected-ID pseudo-navigation with real routes/SavedStateHandle | Restoration, deep links, and screen ownership |
| P2 | Split feature packages into Gradle modules only when team/build boundaries justify it | Avoid premature module overhead |

## Migration order

1. Secure Firebase schema/rules and add denial tests.
2. Introduce the `Money` domain type and migrate calculations/writes.
3. Make mutation APIs suspend and typed; add idempotent transactions.
4. Split Firebase adapter behind existing focused contracts.
5. Add offline cache/outbox.
6. Build revamped feature screens/use cases on these contracts.
7. Extract Gradle feature modules only if build time or team ownership creates evidence for them.

## Architecture decisions

- [ADR-001: Modular monolith with explicit composition root](ADR-001-MODULAR-MONOLITH.md)

