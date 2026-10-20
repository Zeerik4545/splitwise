# Assets, Resources, and Content Plan

## Resource philosophy

Generated imagery establishes atmosphere and identity; it must not contain functional UI, text, numbers, financial data, or controls. Live interface content remains Compose text/vector UI so it is localizable, accessible, responsive, and theme-aware.

Use vector assets or Material Symbols for functional icons. Use generated raster art only for branded moments and empty/onboarding illustrations.

## Implemented resources

| Resource | Path | Status | Use |
|---|---|---|---|
| Azure ledger mark | `app/src/main/res/drawable-nodpi/app_logo_azure.png` | Implemented | In-app brand mark and launcher source |
| Azure atmosphere | `app/src/main/res/drawable-nodpi/azure_ledger_backdrop.webp` | Implemented | Authentication and rare branded empty states |
| Adaptive launcher | `app/src/main/res/mipmap-anydpi-v26/ic_launcher_azure*.xml` | Implemented | Android adaptive/round launcher |
| Themed monochrome icon | `app/src/main/res/drawable/ic_launcher_azure_monochrome.xml` | Implemented | Android themed launcher icon |
| Azure theme tokens | `app/src/main/java/com/example/splitwise/theme/` | Implemented | Light/dark color, type, and shape roles |

The exact built-in image-generation prompts and source treatment are recorded in [`../design/AZURE_LEDGER_DESIGN_SYSTEM.md`](../design/AZURE_LEDGER_DESIGN_SYSTEM.md#generated-assets).

## Required functional resource set

These should be vectors, not generated images:

| Set | Required concepts |
|---|---|
| Navigation | Overview, Groups & People, Activity, Account, Add |
| Financial actions | Expense, split, settle/record payment, receipt, repeat, export |
| Split methods | Equal, exact amount, percentage, weighted shares |
| Status | Pending sync, synced, retry, offline, conflict, reversed, archived |
| Group categories | Trip, home, couple, event, food, work, other |
| Security/privacy | Verified, sessions, lock, visibility, delete account |

Rules:

- Use one rounded icon family and consistent optical weight.
- Filled/selected and outlined/unselected variants must retain the same meaning.
- Emoji are not primary icons because pronunciation and rendering vary.
- Every functional icon has a localized semantic label when meaning is not already provided by adjacent text.

## Illustration backlog

Only create an illustration when it improves comprehension or emotional tone beyond an icon and copy.

| Asset ID | Context | Brief | Priority |
|---|---|---|---|
| ILL-01 | No ledgers yet | Two balanced blue ribbons forming a shared circle; open center for live CTA | Beta |
| ILL-02 | All settled | Calm aligned ledger bands/check motif; celebratory but not gamified | Beta |
| ILL-03 | Offline without cache | Disconnected paired arcs with quiet cloud/network cue | Beta |
| ILL-04 | Invitation pending | Two separate ledger marks connected by a dotted path | Public beta |
| ILL-05 | Export ready | Layered ledger sheet and secure download cue | Public beta |

Shared generation constraints:

```text
Original Azure Ledger abstract illustration; premium soft 3D Material mood;
ice #F3F8FF, mist #D9E9FF, azure #155EEF/#2D8CFF, ink #071A33;
quiet negative space; no text, numbers, currency symbols, logos, people,
phones, app UI, watermark, neon purple, or baked-in controls; accessible
cropping at compact Android sizes; provide transparent PNG when used as
a foreground object and WebP when used as a full background.
```

Generate these only when the corresponding screen is being implemented so composition can be tested against real copy, dark mode, font scaling, and device crops. Decorative content uses `contentDescription = null`.

## Category treatment

- Category uses a vector icon plus localized label.
- Categories never control ledger behavior; they are metadata/filtering only.
- Unknown/deleted custom category falls back to `Other` while preserving the stored label snapshot where policy permits.
- Category colors come from accessible tonal containers and never replace debt-direction semantics.

## Copy inventory

All user-facing copy moves to string/quantity resources. Required groups:

- Authentication, verification, reset, session expiration, rate limiting.
- Overview balance states by currency and direction.
- Group/member/invitation/guest lifecycle.
- Expense fields, split methods, allocation/remainder, review, correction, delete/undo.
- Settlement fields, outstanding/remaining amount, correction/reversal.
- Loading, cached/offline, pending, failed, conflict, retry, synchronized.
- Search/filter/empty/no-result states.
- Privacy, security, export, retention, and account deletion.
- Contextual TalkBack descriptions and state announcements.

## Content patterns

| Intent | Pattern | Example |
|---|---|---|
| Balance owed by user | `You owe {person} {amount}` | You owe Amina $31.12 |
| Balance owed to user | `{person} owes you {amount}` | Amina owes you $31.12 |
| Settled | `You’re settled up` | You’re settled up in Beach Trip |
| Pending | `Waiting to sync` plus timestamp/context | Waiting to sync this expense |
| Failed write | Cause + preserved state + action | Couldn’t save. Your draft is still here. Retry |
| Delete | Object + amount + consequence | Delete Dinner for $42.00? Balances for 4 people will change. |
| External payment | Record, never send | Record a payment |

Avoid “successfully” when the state label already communicates success. Avoid shame-inducing collection language and jokes about debt.

## Localization and formatting

- Use locale-aware currency formatting with explicit stored currency.
- Use plural resources for people, expenses, days, and invitations.
- Store timestamps in UTC/server time; display using explicit locale/timezone policy.
- Do not concatenate sentences from fragments; translators need full context.
- Resource comments explain placeholders and balance direction.
- Pseudolocalization, RTL, long German-like strings, and non-Latin names are release tests.
- Font fallback must cover supported scripts; custom fonts cannot block glyph coverage.

## Asset acceptance checklist

- Correct resource bucket and compression; no density warnings.
- Light/dark/cropped previews on smallest and largest supported devices.
- Generated asset contains no accidental text, watermark, external brand, or functional information.
- Source prompt and output path are documented.
- Functional icons remain legible at 24dp and touch targets remain at least 48dp.
- Screenshot tests verify overlays/text remain readable independently of illustration.

