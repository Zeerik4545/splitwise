# Azure Ledger Design System

Status: adopted for the Android app  
Applies to: color, typography, shape, imagery, Compose component styling, and future iOS direction

This document defines the visual system. Product behavior, new screens, features, use cases, and target edge-case handling are defined in the [revamp specification](../revamp/README.md).

## Taste statement

**Calm money, clear relationships.**

The app should feel trustworthy enough for balances, friendly enough for groups, and energetic enough to make settling up feel lightweight. The visual signature is a quiet ice-blue canvas with confident ink-navy information, vivid azure actions, and one deep-blue “hero” surface per screen.

This is not a glassmorphism system. Translucency is an atmospheric accent, never the primary container for dense financial information.

## Platform direction

### Android: Material 3 Expressive

Android uses Material 3 semantic color roles, tonal elevation, large rounded containment, adaptive layouts, and clear state feedback. It takes the depth and blue atmosphere from the references without imitating iOS chrome.

- Use strong blue tonal layers and contrasting container shapes.
- Use opaque or near-opaque surfaces for transaction lists and forms.
- Reserve gradients for balance heroes, authentication atmosphere, and rare branded moments.
- Use native Material components and interaction states.
- Keep dynamic color off by default so the financial semantics and brand remain stable. It can become an explicit personalization option later.

References: [Material 3 in Compose](https://developer.android.com/develop/ui/compose/designsystems/material3) and [Material theming guidance](https://developer.android.com/codelabs/m3-design-theming).

### iOS: Liquid Glass, later

An eventual iOS client can use Liquid Glass for navigation, floating controls, and transient overlays while sharing the same color, spacing, type hierarchy, and semantic finance colors.

- Glass belongs in navigation and controls, not behind long transaction text.
- Use system materials and vibrancy instead of custom fake blur.
- Maintain contrast as content moves beneath glass.
- Keep the same “one hero surface” rule so Android and iOS feel related without looking cloned.

## Reference synthesis

| Reference | Keep | Avoid |
|---|---|---|
| Light blue login | Airy background, luminous blue action, generous whitespace | Baked-in text, excessive glow, game-like social login treatment |
| Purple bill splitter | Clear bill-splitting focus, rounded grouping, friendly people context | Muddy purple dominance, tiny labels, novelty sliders for exact money |
| Monochrome finance app | Information hierarchy, clean list rhythm, restrained chrome | Low-contrast gray-on-gray and oversized wallet metaphor |
| Blue portfolio app | Deep navy hero, blue atmospheric depth, bold numeric hierarchy | Dense investment-dashboard complexity and decorative charts |
| White wallet app | Simple cards, approachable icon grid, visible recent activity | Generic fintech look and weak hierarchy between actions |

## Color tokens

### Brand foundations

| Token | Hex | Use |
|---|---:|---|
| Ink Navy | `#071A33` | High-emphasis text, deepest hero layer |
| Ink Navy Soft | `#102A50` | Dark tonal surface |
| Azure Primary | `#155EEF` | Primary action, active navigation, focus |
| Azure Bright | `#2D8CFF` | Gradient endpoint, highlights |
| Azure Deep | `#0B45B5` | Pressed/hero midtone |
| Sky Accent | `#55C2FF` | Small highlights and tertiary accents |
| Ice Blue | `#F3F8FF` | Branded light background |
| Mist Blue | `#D9E9FF` | Primary container and selection |

### Financial semantics

| Meaning | Light surface | Dark/hero surface | Rule |
|---|---:|---:|---|
| Owed to user | `#087A55` | `#74E2B4` | Always pair with “owed” or a plus sign |
| User owes | `#B52D35` | `#FFB4AB` | Always pair with “owe” or a minus sign |
| Neutral/settled | `onSurfaceVariant` | White at 72–78% | Always include “settled” text |
| Error | Material `error` role | Material `error` role | Never reuse as ordinary debt color without copy |

### Distribution rule

- 60% ice/background and neutral surfaces.
- 30% ink/navy structure and typography.
- 10% vivid azure actions and highlights.
- Green/red are semantic only; they are not decorative brand colors.

## Typography

Use the Android system sans family now. This keeps rendering fast and supports language/fallback coverage. The hierarchy is more important than a custom font.

| Role | Size / line height | Weight | Use |
|---|---|---|---|
| Display small | 36 / 42sp | Bold | Auth or rare branded moment |
| Headline large | 32 / 38sp | Bold | Hero balances |
| Headline medium | 28 / 34sp | Bold | Major detail balance |
| Headline small | 24 / 30sp | Semibold | Screen title |
| Title large | 22 / 28sp | Bold | Section title |
| Title medium | 17 / 24sp | Semibold | Card title |
| Body large | 16 / 24sp | Regular | Primary content |
| Body medium | 14 / 20sp | Regular | Supporting content |
| Label large | 14 / 20sp | Semibold | Buttons and controls |

Rules:

- Financial totals use tabular numerals when a suitable bundled font is added.
- Do not letter-space body copy.
- Uppercase is limited to short eyebrow labels such as `TOTAL BALANCE`.
- Layouts must reflow at 200% font scale; do not shrink text to preserve a row.

## Shape and containment

| Token | Radius | Use |
|---|---:|---|
| Extra small | 10dp | Tiny badges and compact states |
| Small | 14dp | Chips and compact controls |
| Medium | 18dp | Inputs and buttons |
| Large | 24dp | Standard cards/dialog subcontainers |
| Extra large | 30dp | Auth card, sheets, hero moments |

Rules:

- Parent containers are rounder than their children.
- Use one prominent extra-large shape per visual region.
- Avoid stacking multiple outlined rounded rectangles when spacing alone can group content.
- Minimum touch target is 48dp even when the visible icon is smaller.

## Elevation and translucency

- Default list cards: tonal surface plus 1dp outline, zero physical elevation.
- Hero balance card: 8dp visual elevation and a navy-to-azure gradient.
- Dialogs/sheets: opaque or at least 94% surface opacity.
- Atmospheric art may use soft translucency; form fields and transaction text may not.
- In dark mode, prefer tonal separation over brighter shadows.

## Spacing

Use a 4dp base with an 8dp layout rhythm.

| Token | Value | Typical use |
|---|---:|---|
| 1 | 4dp | Icon/text micro-gap |
| 2 | 8dp | Related inline content |
| 3 | 12dp | Compact card padding |
| 4 | 16dp | Default screen/card spacing |
| 5 | 20dp | Dense hero/card padding |
| 6 | 24dp | Section separation |
| 8 | 32dp | Major section separation |

## Component rules

### Balance hero

- One per dashboard/detail screen.
- Deep navy → azure gradient.
- Total is the largest text; direction is explicit copy beside/below it.
- Breakdown metrics sit in low-opacity white subcontainers.
- Never put a second competing gradient card on the same screen.

### Transaction and group cards

- Use `surfaceContainerLow` with a subtle `outlineVariant` border.
- Title first, context second, current-user balance last.
- Entire card may open details; destructive actions belong in detail/overflow.
- Use semantic green/red only on the amount and matching label.

### Buttons

- Primary: azure fill, white text, 18dp radius, 48–56dp height.
- Secondary: primary-container or outline; never a second gradient.
- Destructive: error role with confirmation/undo.
- Show progress and disable only the in-flight action.

### Inputs

- 18dp radius, semantic Material colors, field-specific supporting/error text.
- No translucent text fields over detailed imagery.
- Searchable pickers replace long horizontal chip carousels.

### Navigation

- Use a tonal surface, not glass, on Android.
- Selected destination uses primary color plus primary-container indicator.
- Three to five stable top-level destinations only.

## Motion

- Fast feedback: 100–150ms.
- Standard state/container transition: 200–300ms.
- Hero or navigation transition: up to 400ms when it communicates hierarchy.
- Prefer fade-through, shared-axis, and subtle container transforms.
- No looping decorative motion in financial workflows.
- Respect reduced-motion settings.

## Accessibility guardrails

- WCAG AA contrast: 4.5:1 for normal text and 3:1 for large text/icons.
- Debt direction never relies on color alone.
- Every icon-only action has a context-specific label.
- Decorative generated artwork has `contentDescription = null`.
- Test TalkBack order, 200% font scale, dark theme, smallest supported width, and RTL.
- Keep live text and controls separate from generated raster art.

## Generated assets

Both assets were generated with the built-in image-generation tool and copied into the project. The original generated files remain in the Codex generated-images directory.

### Authentication backdrop

- App asset: `app/src/main/res/drawable-nodpi/azure_ledger_backdrop.webp`
- Format: 1024×1536 WebP, text-free, 30KB after project compression.
- Use: authentication and selected branded empty states only.
- Prompt summary: bright ice-blue portrait field, quiet center, abstract counterweighted blue arcs in opposite corners, premium soft 3D Material mood, no UI/text/logo/device.

<details>
<summary>Exact generation prompt</summary>

```text
Use case: stylized-concept
Asset type: portrait Android authentication and empty-state background artwork, consumed behind live Jetpack Compose UI
Primary request: create an original abstract financial-balance atmosphere inspired by the supplied blue mobile-interface references, without copying any logo, layout, text, or branded element
Scene/backdrop: very light ice-blue field with generous quiet negative space through the center and lower half for readable UI; soft layered arcs and flowing ledger-like ribbons entering only from the top-left and bottom-right edges
Subject: abstract balance motif made from two counterweighted curved bands and subtle circular ledger marks; no literal coins, people, phones, cards, or interface controls
Style/medium: premium soft 3D material, Android Material 3 Expressive mood, precise and modern, restrained depth, clean gradients, faint frosted translucency only in the artwork
Composition/framing: portrait 2:3, edge-weighted decoration, center kept calm and low contrast, safe for cropping across Android phones
Lighting/mood: cool daylight, confident, calm, trustworthy, optimistic
Color palette: ice #F3F8FF, mist blue #D9E9FF, azure #1769FF, electric blue #2D8CFF, deep navy #071A33, tiny cyan highlights; avoid purple dominance
Materials/textures: satin polymer, subtle glass edge highlights, very soft shadow, no grain
Constraints: no text, no letters, no numbers, no logos, no watermark, no app UI, no device mockup, no identifiable brand; keep overall brightness high enough for dark navy live text; make artwork feel native to a finance/bill-splitting app
Avoid: heavy glassmorphism, overglow, gaming aesthetic, photoreal objects, busy center, neon purple, black background
```

</details>

### Azure ledger mark

- App asset: `app/src/main/res/drawable-nodpi/app_logo_azure.png`
- Format: 512×512 transparent PNG.
- Use: in-app brand mark and source for the generated density-specific/adaptive Azure launcher resources.
- Prompt summary: preserve the shared split-ledger idea, simplify into a centered soft-3D mark, ink navy/azure/cyan palette, transparent background, no text or external tile.

<details>
<summary>Exact generation prompt</summary>

```text
Use case: style-transfer
Asset type: in-app brand mark variant with transparent background
Primary request: restyle the supplied existing split-ledger app icon into the new Azure Ledger visual system
Input images: the most recently shown app_logo.png is the edit target and conceptual reference
Subject: preserve the core idea of a shared ledger split into two balanced halves with a subtle division/settlement symbol; simplify it into a crisp, centered mark
Style/medium: premium soft 3D Material 3 Expressive app mark, clean geometry, satin polymer with restrained glass edge highlights
Composition/framing: centered square mark, generous transparent padding, readable at 32dp and 80dp
Color palette: deep ink navy #071A33, vivid azure #1769FF, bright blue #2D8CFF, small cyan #55C2FF highlights, white only for internal contrast; remove all green/teal
Lighting/mood: calm, trustworthy, precise, modern finance
Constraints: transparent background, no text, no letters, no numbers, no watermark, no external rounded-square tile or drop-shadow backdrop; keep silhouette simple and symmetric enough for a small icon; original design, do not copy any logo from the reference screenshots
Avoid: green, purple dominance, neon glow, tiny details, photorealistic book, currency symbols
```

</details>

## Do / do not

| Do | Do not |
|---|---|
| Use one blue hero to establish the screen | Put gradients on every card/button |
| Keep lists calm and opaque | Place transaction text on glass or artwork |
| Use large numbers with explicit meaning | Rely on red/green alone |
| Let Android be Material 3 Expressive | Copy iOS Liquid Glass component-for-component |
| Use generated art as atmosphere | Bake labels or controls into raster images |
| Preserve generous whitespace | Recreate the dense investment dashboard aesthetic |

## Implemented in this pass

- Full light/dark Material 3 color-role palette.
- Expressive shape scale and stronger typography hierarchy.
- Blue generated mark, authentication backdrop, and Azure launcher/splash resources.
- Branded authentication surface.
- Navy-to-azure total-balance hero.
- Tonal navigation and group cards.

## Next design pass

1. Convert hard-coded strings to resources and add locale-aware currency formatting.
2. Replace long chip rows with searchable pickers.
3. Add expense-detail and edit screens using the card/list rules above.
4. Add screenshot tests for light/dark, 200% font scale, and smallest width.
