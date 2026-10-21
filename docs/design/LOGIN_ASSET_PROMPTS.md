# Sign-in assets: brief for Gemini (Antigravity)

You are making the assets for the sign-in redesign. Read `docs/design/LOGIN_PLAN.md` §3–§6 first for the concept. Your job is the assets only: Claude wires them into the app.

## Rules

- **What you may touch:**
  - Don't edit anything under `app/`, `tools/` or `docs/`.
  - Save everything under `design-assets/incoming/`, using the exact names below.
- **Provenance:** next to every image you generate, save the exact prompt you used as `<name>.prompt.txt`.
- **Backgrounds:** use solid pure white `#FFFFFF`. Never draw a transparency checkerboard; the white is removed later.
- **No text:** no letters, numbers or logos inside any asset that ships. The mocks in task 1 are the only exception.
- **The app name:** it is a placeholder. Never write "Splitwise". Where a name must appear (task 1 only), write "AppName".
- **Palette, exact hex only:**
  - ink `#101820` and ink soft `#1B2530`;
  - muted `#A9B4C0`, light grey `#E9EDF1` and white `#FFFFFF`;
  - orange `#C8480F`, cobalt `#1F5FBF`, magenta `#C2185B` and green `#00843D`.

## Task 1: approval mocks (dropped 2026-10-21: the built screen is the reference; do not regenerate)

These show the team lead the direction before it's built. Save them as `mock/sign_in_glass_light.png` and `mock/sign_in_glass_dark.png`. Use the tallest portrait ratio available (ideally 9:19.5) at the highest resolution.

Light:
```
High-fidelity Android sign-in screen, portrait, flat UI screenshot (no device frame, no hands, no perspective).
The whole screen is solid near-black ink #101820. Four thick metro-map lines with rounded ends cross the screen in orange #C8480F, cobalt #1F5FBF, magenta #C2185B and green #00843D, and meet at one interchange station drawn as a large white ring in the upper third, right of centre. Smaller stations are white rings on the lines. A low, flat city skyline silhouette in #1B2530 runs along the bottom of the top third.
Top left, under the status bar: a small simple geometric symbol and the word "AppName" in a bold geometric sans-serif (like Figtree ExtraBold), white. Under it, one line in grey #A9B4C0: "Who owes whom, and exactly why."
The lower 60% of the screen holds one floating frosted-glass card with 24px rounded corners and 16px margins from the screen edges. The card is white at about 80% opacity with a strong background blur, so the coloured lines behind it show through as soft blurred bands of colour. A thin bright 1px rim on the card's top edge fades out towards the bottom. No drop shadow.
Inside the card, top to bottom: the heading "Sign in" in bold ink #101820; an outlined text field with a mail icon and the label "Email"; an outlined field with a lock icon, the label "Password" and an eye icon at the right; a small orange text link "Forgot password?" aligned right; a full-width solid orange #C8480F button with 10px corners and white text "Sign in"; a thin divider with "or" in the middle; a full-width outlined button with the multicolour Google G logo and the text "Continue with Google"; and centred small text "Don't have an account?" followed by an orange link "Create account".
Calm, premium, generous spacing on an 8-point grid. No gradients except the card rim, no 3D, no glossy highlights, no emoji, no extra illustrations.
```

Dark: use the same prompt, with the card sentence replaced by:
```
The card is dark ink #1B2530 at about 78% opacity with a strong background blur, so the coloured lines behind it show through as soft blurred bands. Text inside the card is light #E8EDF2, field outlines are grey #A9B4C0, and the "Sign in" button is orange #FF9A5C with dark ink text.
```

## Task 2: brand mark concepts (write SVG code; don't generate images)

This is a symbol with no letters. The name isn't decided, so the mark must not hint at any word.

**Constraints:**
- **Canvas and strokes:**
  - `viewBox="0 0 48 48"`, with all content inside 4–44.
  - Strokes only, `stroke-width="6"`, round caps and joins, no fills.
- **Stations and colour:** stations are rings (`r="6"`, stroke 4). Lines stop at a ring's outer edge, so the mark is one colour with no white fills. It must work as Android's monochrome and notification icon.
- **Simplicity:** no more than 3 elements. It must still read at 24px.
- **No letter shapes:** nothing that reads as a Latin or Arabic letter when upright.
- **No look-alikes:** avoid the London Underground roundel (a circle with a bar), Mastercard's overlapping circles, the Olympic rings, Splitwise's logo, the generic "share" glyph, and Material's fork/merge icons.

**Directions, 2 concepts each (6 in total):**
- **A. Interchange:** two lines meet at one station ring.
- **B. Split:** one line arrives at a station and leaves as two.
- **C. Settled:** two lines join and end at a terminus ring.

**Deliver to `design-assets/incoming/brand_mark/`:**
- `mark_A1.svg` … `mark_C2.svg`: one colour, using `stroke="currentColor"`.
- `mark_A1_colour.svg` … `mark_C2_colour.svg`: each line in its own line colour, with rings in `currentColor`.
- `index.html`: a contact sheet with the SVGs inline. Give each concept one row:
  - the mono mark at 24, 48, 96 and 192px on white (ink) and on `#101820` (white);
  - the colour version at 96px on white;
  - one sentence of rationale under the row.

## Task 3: skyline silhouette (image)

Make three variations: `auth_skyline_a.png`, `auth_skyline_b.png` and `auth_skyline_c.png`. Use the widest ratio available (ideally 21:9) at the highest resolution.

```
A single flat silhouette of a generic modern city skyline as a long horizontal strip, for a mobile app background. It feels like Karachi, Lahore, Dubai or Riyadh without being any of them: mid-rise apartment blocks with rooftop water tanks and AC units, a few slim residential towers of different heights, two construction cranes, a few date palms, and low shopfronts at street level.
Everything is one solid flat colour, #101820, on a solid pure white #FFFFFF background. Windows are small rectangular white cut-outs in a sparse, irregular rhythm. The buildings run off the left and right edges, and their base is one straight line flush with the bottom edge. At least the top 30% is empty white sky. Calm rhythm: taller buildings in the right third, lower ones on the left.
No landmarks, no domes, no minarets, no flags, no religious symbols, no signs, no text, letters or numbers, no people, no vehicles. No outlines, no gradients, no shadows, no texture, no perspective: a perfectly flat, front-on elevation.
```

## Task 4 (optional: wait until the user says go)

Spot illustrations `illus_verify_email.png` and `illus_reset_sent.png`, square, 1200×1200 or the closest available. They must match the seven existing `design-assets/incoming/illus_*.png`, so put them side by side and compare stroke weight.

Start each prompt with this world paragraph:
```
Flat vector illustration in the style of metro and airport wayfinding pictograms. Simple geometric figures and objects drawn with thick, rounded strokes of equal weight. A transit-map line runs through the scene as a thick coloured band with round station dots. Palette only: ink #101820, orange #C8480F, cobalt #1F5FBF, magenta #C2185B, green #00843D, light grey #E9EDF1, on a solid pure white #FFFFFF background. Fill enclosed shapes such as station dots and objects with light grey #E9EDF1, never white. No gradients, no shadows, no 3D, no texture, no text or letters, no faces with detailed features (a plain circle for heads). Generous empty space; the subject sits centred. Square canvas.
```
- `illus_verify_email`: a plain sealed envelope (no writing, no stamp) travelling along a cobalt line towards the next station, drawn as a hollow ring.
- `illus_reset_sent`: a simple key hanging from a station sign post beside an orange line, with that station drawn as a filled dot (arrived).

## Check before handing over

- **Palette:** zoom in. Regenerate if you see browns, pastels, gradients, glow or a checkerboard.
- **Text:** no text, letters or numbers in any shipped asset.
- **Skyline:** one colour on white, nothing else.
- **Marks:** each one still reads at 24px on both grounds in `index.html`.
- **Provenance:** every image has its `.prompt.txt`.

Then tell the user which files are ready and which you're unsure about. The next step is: "Claude, wire in the sign-in assets per LOGIN_PLAN.md §7."
