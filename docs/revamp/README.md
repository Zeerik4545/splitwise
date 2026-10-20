# Product Revamp Specification

Status: product and experience specification; implementation is in progress  
Working product name: Splitwise Android  
Design language: Azure Ledger  
Last updated: 2026-10-20

## What this documentation represents

This folder defines the replacement product, not a polished version of the existing prototype. It is the target for product behavior, navigation, screens, feature scope, validation, accessibility, and delivery.

The existing audit remains useful evidence about what must not be carried forward:

- [`../product-audit/`](../product-audit/) documents weaknesses in the old implementation.
- [`../design/AZURE_LEDGER_DESIGN_SYSTEM.md`](../design/AZURE_LEDGER_DESIGN_SYSTEM.md) defines the adopted visual system.
- This folder defines what the rebuilt product should become.

Unless a row explicitly says **Implemented**, it is a specification—not a claim about the current code.

## Product snapshot

> A trustworthy shared-money ledger that lets people record, understand, and settle everyday expenses without needing accounting knowledge.

The revamp is organized around four user promises:

1. **Capture it quickly.** A common equal-split expense should take under 45 seconds.
2. **Explain every number.** A balance must always be traceable to expenses, shares, settlements, and corrections.
3. **Never fake success.** Pending, offline, failed, and completed operations must look different.
4. **Protect the relationship.** Corrections are recoverable and shared financial history is permissioned and auditable.

## Document map

| Document | Purpose |
|---|---|
| [Product requirements](PRODUCT_REQUIREMENTS.md) | Problem, users, outcomes, scope, principles, and release criteria |
| [Feature catalog](FEATURE_CATALOG.md) | Complete capability map, phases, dependencies, and acceptance summary |
| [Information architecture and screens](INFORMATION_ARCHITECTURE_AND_SCREENS.md) | Navigation, page inventory, component behavior, and system states |
| [Use cases](USE_CASES.md) | Primary and alternate user flows with acceptance criteria |
| [Validation and edge cases](VALIDATION_AND_EDGE_CASES.md) | Target rules for identity, money, groups, expenses, sync, privacy, and accessibility |
| [Assets and content](ASSETS_AND_CONTENT.md) | Existing/generated resources, required assets, iconography, copy, and localization |
| [Delivery roadmap](DELIVERY_ROADMAP.md) | Build sequence, gates, rollout, measurement, and explicit deferrals |

## Status vocabulary

| Status | Meaning |
|---|---|
| Implemented | Exists in the checked-in product and has been verified at the level stated |
| Partial | Some UI or code exists, but the end-to-end product promise is not complete |
| Specified | Defined here but not yet implemented |
| Deferred | Intentionally outside the current release target |
| Research needed | A product assumption that requires user or market evidence |

## Current implementation boundary

Implemented in the current theme pass:

- Azure Ledger light/dark color roles, typography, and shape scale.
- Generated Azure brand mark, authentication atmosphere, and launcher resources.
- Restyled authentication, navigation, group cards, and balance hero.

Not yet implemented:

- The secure identity, financial-domain, navigation, workflow, and feature architecture described in this folder.
- Most new screens and all new backend rules.
- iOS. Its future visual direction is documented, but this repository currently contains Android only.

## How the previous audit fits the revamp

Work on the audit is still necessary, but it should feed the replacement architecture instead of polishing screens that will be discarded.

| Audit theme | Revamp destination |
|---|---|
| Authentication and open Firestore access | F-001/F-002 and Roadmap Phase 0 |
| Floating-point money and global balances | F-003 plus the new scoped ledger model |
| Fire-and-forget writes and false success | F-004 plus shared pending/failure/conflict UI states |
| Destructive deletion and missing history | F-005/F-013/F-015 |
| Long chip pickers and fragile dialogs | Full-screen composers and searchable pickers |
| Missing edit/split/currency/group lifecycle | F-008 through F-015 |
| Missing offline, search, accessibility, localization | F-017/F-018/F-020 |

Recommended rule: close P0 security and correctness findings immediately, build P1 workflow foundations into the revamp, and avoid spending time on cosmetic fixes to an old screen unless that screen will ship during migration.

## Research confidence

No interviews, product analytics, support data, or usability sessions were supplied. Personas and behavioral assumptions in this specification are **directional hypotheses** based on the product category and code audit. They must not be presented as research findings.

Before public beta, validate the core add-expense and settle-up journeys with 5–8 representative users per major design iteration. Targets are defined in the product requirements and roadmap.

