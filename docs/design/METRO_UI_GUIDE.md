# Metro Line UI guide (working rules for the redesign)

The approved direction is **Metro Line**. Each group is a metro line, and any balance is the route of stops (expenses and payments) that produced it. Product truth lives in `PRODUCT.md`; the direction contract is in `.impeccable/surfaces/`. This guide is the build vocabulary. `DESIGN.md` will be written from the finished build.

## Reference implementation (read these first, copy their idioms)

| Piece | File |
|---|---|
| Palette, line colours, `lineColorFor(groupId)`, `OwedGreen` / `OwesOrange`, `Ink` / `InkSoft` | `theme/Color.kt` |
| Figtree type scale, `TabularFigures` | `theme/Type.kt` |
| Shapes (`MetroShapes`: 6/10/12/16/24dp) | `theme/Theme.kt` |
| Signage panel + route strip (the signature) | `ui/components/BalanceSummaryCard.kt` |
| Group line row + `LineBadge` | `ui/components/GroupItemCard.kt` |
| Flat debt row | `ui/components/DebtItemRow.kt` |
| Screen composition, section headers, dividers | `ui/main/OverviewScreen.kt` (`SectionHeader`) |
| Stops behind a balance | `domain/ledger/BalanceRoute.kt` (`balanceRoute(...)`) |
| Empty state with illustration | `ui/common/StateViews.kt` (`EmptyState(illustration = R.drawable.illus_*)`) |

## Rules

**World**
- White ground, near-black ink. The **ink signage panel** (`Ink`, or `InkSoft` in dark theme, `shapes.large`, white text, muted `#A9B4C0`) is reserved for a screen's headline figure: a balance, an expense total, a payment amount. Use one panel per screen at most.
- A **group's identity is its line colour**. Wherever a group appears, use `LineBadge(group.id, group.name)` or `lineColorFor(group.id)`. Never invent colours; take everything else from `MaterialTheme.colorScheme` roles.
- **Route language:**
  - stations are rings on a 4dp track;
  - a filled station is confirmed and an outlined ring is pending (`LocalPendingIds`);
  - a struck-through or greyed station is reversed or deleted.
  - Use it where a sequence explains a number: history, a balance breakdown, the split of an expense.

**Layout**
- Lists are **flat rows** separated by `HorizontalDivider(color = outlineVariant)`, with 12dp vertical padding and no Card shadows. Nested cards are banned. A `surfaceContainerLow` block at `shapes.large` is fine to group form fields or a settings section.
- Section headers use `SectionHeader` style: `titleMedium`, `heading()` semantics, 16dp above, 4dp below, sentence case. No ALL-CAPS labels or eyebrows above headings, and no section numbers.
- Screen gutters are 16dp. Spacing is 4/8/12/16/24.

**Type and money**
- Use the Figtree roles only (`MaterialTheme.typography.*`), never ad-hoc `fontSize` (except fixed-size badge glyphs, as in `LineBadge`).
- Every money figure gets `fontFeatureSettings = TabularFigures`. A signed amount (+/−) also gets `textDirection = TextDirection.Ltr`.
- Owed and owe colours are always paired with words ("you are owed", "you owe") or a sign.

**Controls**
- Use standard Material 3 components only. Primary actions use `Button` (orange `primary`), secondary actions `FilledTonalButton` or `OutlinedButton`, and tertiary actions `TextButton`.
- Use `shapes.small` on buttons wherever the reference does; otherwise keep the Material defaults.
- **Icons come from Material Symbols** (`material-icons-extended` is a dependency).
  - **Emoji are not an icon system.** Replace category emoji with Material icons, e.g. Restaurant, ShoppingCart, DirectionsCar, Home, Movie, ShoppingBag, ReceiptLong.
  - Group names may still contain user-typed emoji; that's content.
- **Illustrations** (light and night variants are picked automatically):
  - `illus_empty_overview`, `illus_empty_groups`, `illus_empty_people`, `illus_empty_activity`, `illus_all_settled`, `illus_offline`, `illus_signin`;
  - pass them to `EmptyState(illustration = ...)` or use `Image(painterResource(...), contentDescription = null)`.
- No gradients, glass, blur, coloured side-borders on rows, or hard offset shadows.

**Must not break**
- Behaviour, navigation and callbacks stay the same.
- **Test-visible text:** do not change the text of strings that tests look up. Search `app/src/androidTest` for any literal before changing it. If a design needs a copy change that breaks a test, update that test in the same commit and say so.
- **Accessibility semantics** stay or improve:
  - labels that name the object ("Settle up: David Kim owes you $10.00");
  - `heading()` on titles, 48dp touch targets, and `liveRegion` on errors;
  - decorative elements hidden from TalkBack.
- The tours in `app/src/androidTest/.../ui/a11y/` must pass in Default, LargeFont (200%) and RTL.
- Dark theme must hold. Check contrast of anything coloured you add: ≥ 4.5:1 for text, ≥ 3:1 for large text and icons.
- **Strings:** add new strings only in your own `res/values/strings_metro_<area>.xml`. Don't add to `strings.xml`.
