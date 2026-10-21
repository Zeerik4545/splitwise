# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Young adults in Pakistan, India and the Gulf (flatmates, friend groups, trip groups) splitting rent, groceries, utilities, dinners and trips. They often split across currencies (PKR, INR, AED, SAR, USD, EUR, GBP), and some members are guests without an account. Typical moment: right after paying, phone in one hand, recording it before they forget; later, checking "who owes whom" before settling in cash or by bank transfer.

## Product Purpose

A trustworthy shared-money ledger: record, understand and settle everyday shared expenses without accounting knowledge. Success means a common equal split is captured in under 45 seconds, every balance can be explained, and nobody argues about a number.

## Positioning

The ledger never fakes or hides anything. Every balance traces back to its expenses, shares, payments and corrections. Pending, offline and failed states look different from confirmed ones. Corrections are reversible events, never silent rewrites. Currencies are never converted or summed silently.

## Operating Context

- Groups (Flatmates, Trip, Book Club) and one-to-one people. Guests are group-scoped participants.
- Expense composer with equal, exact, percentage and shares splits; leftover minor units are shown before saving.
- Settle up records payments made outside the app (cash, bank transfer). The app never moves money.
- Activity timeline with filters and search; edit history; soft delete with a 30-second undo.
- Works offline with queued writes; sign-in by email/password or Google.

## Capabilities and Constraints

- Jetpack Compose with Material 3 (compileSdk 36, minSdk 24). Manual DI, Firestore backend.
- Money is integer minor units plus an ISO currency code, formatted by device locale.
- Out of scope: holding or moving money, wallets, automatic FX, social feed, gamification, AI advice.
- UI-only redesign: screen behaviour, copy meaning, and the accessibility semantics covered by `ui/a11y/**` tests must survive.

## Brand Commitments

- **The name is a placeholder.** "Splitwise" is another company's trademark and will be renamed before any public release. Design brand-neutral: no logo or app icon tied to the current name, and the name must be swappable via `app_name`.
- No binding colours, fonts or references from the team lead. The previous "Azure Ledger" direction (`docs/design/AZURE_LEDGER_DESIGN_SYSTEM.md`) was rejected.
- The team lead wants a premium feel.

## Evidence on Hand

- Current screens: `docs/screenshots/2026-10-21/index.html` (light, dark, RTL, 200% font, 320dp).
- No real users, testimonials or metrics yet. Usability sessions are planned (`docs/beta/USABILITY_TEST_KIT.md`). Don't fabricate any.

## Product Principles

1. **Explain every number.** A balance without its trail is a bug.
2. **Honest states.** Confirmed, pending, offline and failed must never look alike.
3. **Fast capture, careful correction.** Adding is quick; editing and reversing are deliberate and recorded.
4. **Protect the relationship.** Owing money is social. Tone stays calm and neutral, never shaming or gamified.

## Accessibility & Inclusion

- TalkBack, 200% font, RTL layouts and dark theme are first-class and covered by automated tours (`app/src/androidTest/.../ui/a11y/`). Touch targets are at least 48dp, and text contrast is at least 4.5:1.
- Users span English, Urdu and Arabic locales. Layouts must mirror, and amounts keep their sign left-to-right.
