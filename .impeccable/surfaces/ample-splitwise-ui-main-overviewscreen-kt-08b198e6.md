---
version: 1
slug: "ample-splitwise-ui-main-overviewscreen-kt-08b198e6"
primary_target: "app/src/main/java/com/example/splitwise/ui/main/OverviewScreen.kt"
related_targets: ["app/src/main/java/com/example/splitwise/theme"]
---

# Surface brief: Overview (app home) and the app-wide world

Scope: the Android app's Overview tab first, then the shell, the theme and shared components every other screen inherits. Mode: Operate.
Audience and job: flatmates and friends in PK/Gulf checking who owes whom and adding an expense right after paying.
Constraints: UI-only; behaviour, copy meaning and the semantics that the `ui/a11y/**` tours check stay intact; brand-neutral (the name is a placeholder).

## Direction contract

THESIS: each group is a metro line, and any balance is the route of stops that produced it. Refuses the category default of a grey list of avatars with green and orange totals.

OWN-WORLD: wayfinding signage. White ground, near-black ink (#101820) and line colours (orange #F26B21, cobalt #1F5FBF, magenta #C2185B, green #00843D), assigned per group from a fixed set. One sign face (Figtree) with tabular figures. Signage panels in solid ink with white text; station dots are rings for pending and filled for confirmed. Corners at 16dp on panels and 10dp on line badges, with no gradients. Glass only on floating controls (user decisions 2026-10-21): Liquid Glass (lens refraction, Android 13+) on the tab pill, the "+" FAB and the Groups & People search field and segmented row, which content scrolls under; frosted top bars once content scrolls. Never on content rows or the ink panels.

STORY: the user sees their net position at once, sees which line (group) it comes from, and can trace any number stop by stop, so they trust it and settle or add an expense.

FIRST VIEWPORT: a top bar with the title; an ink signage panel with the net balance (large tabular figure) and the leading group's route strip (the last 3–4 stops with signed amounts, pending shown as a ring); a "Your lines" list where each row has a line-colour bar, a line badge, the name with members and currency, and a signed amount with its caption; an extended FAB "Add expense" in line orange; the standard Material bottom navigation.

FORM: Metro Line, candidate 1 of 7 on my ordered list (the pick card). seed:7df85944d5de5447

FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance

Signature interaction: tapping the route panel, or a line row, opens that group's balance route: a vertical line diagram with one station per expense or payment, the running total beside each, and the terminus equal to the shown balance.

Amendments (2026-10-21, user): bottom navigation is icon-only (names kept in semantics), shown as a floating frosted pill; the extended orange "Add expense" FAB floats above it. Later the same day: the FAB is icon-only "+" on orange-tinted Liquid Glass (name kept in semantics), and the Groups & People search field and segments float as Liquid Glass over the list.

Unresolved: dark scheme values (derived from the same line colours on a #0E141B ground); the group colour assignment rule (stable hash of groupId over the 4–6 line colours); tablet nav rail (later).
