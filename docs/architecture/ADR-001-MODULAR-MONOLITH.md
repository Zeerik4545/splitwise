# ADR-001 — Modular Monolith with Explicit Composition Root

Status: accepted  
Date: 2026-10-20

## Context

The prototype mixed UI construction, a global repository provider, Firebase singletons, authentication, persistence, and financial calculations. That made Compose tests environment-dependent, duplicated balance rules in fake and Firebase repositories, and let calculations read global adapter state.

The product is undergoing a broad revamp, but the team and domain boundaries do not justify microservices or aggressive Gradle modularization yet.

## Decision

Use a modular-monolith architecture with:

1. One Android application composition root that creates concrete dependencies.
2. Constructor/parameter injection from the composition root into navigation and ViewModels.
3. Focused repository ports for authentication and ledger capabilities.
4. Pure domain services for financial rules.
5. Firebase as an outer adapter, never constructed by UI/domain code.
6. A compatibility facade while the existing monolithic repository is incrementally split.

## Consequences

Positive:

- Unit and Compose tests can supply deterministic fakes.
- Firebase lifecycle and cleanup have one owner.
- Financial rules have one implementation and can be property-tested.
- Feature UI can be rebuilt without binding to a specific backend.
- Future local/offline and server adapters can implement the same ports.

Trade-offs:

- The existing Firebase repository remains large during migration.
- Manual dependency injection has some wiring code.
- `SplitwiseRepository` temporarily combines focused ports for compatibility.
- A later `Money` migration will intentionally change domain APIs again.

## Rejected alternatives

### Global service locator

Rejected because dependencies are hidden, production Firebase leaks into UI tests, and lifecycle ownership is unclear.

### Full dependency-injection framework immediately

Deferred. The current graph is small enough for a manual composition root. Adopt Hilt/Koin only when scoped graphs, assisted injection, or module count make manual wiring materially costly.

### Microservices or many Gradle modules now

Rejected as premature. They would add deployment/build boundaries without evidence of independent scaling or team ownership.

### Keep financial calculations in repositories

Rejected because adapters should persist/query data, not define domain truth. It also caused duplicate implementations and global-state coupling.

## Verification

- UI construction no longer references `SplitwiseRepositoryProvider`.
- Firebase Auth/Firestore are constructor-injected into their adapter.
- `LedgerCalculator` has direct unit tests.
- Compose tests inject the fake repository explicitly.
- Application and unit-test compilation pass after the change.

