# Asset brief: illustrations for the Metro Line UI

For: whoever generates images with ChatGPT / Codex. Hand the finished files back and Claude wires them into the app.

## What we need, and what we don't

Generate only the **illustrations** listed below. Do **not** generate:
- **Icons.** The app uses Material Symbols, which keeps one consistent stroke and size.
- **Backgrounds, gradients or textures.** These are drawn in code.
- **App icon or logo.** These wait for the real product name ("Splitwise" is a placeholder and someone else's trademark).

## The visual world (paste this into every prompt)

> Flat vector illustration in the style of metro and airport wayfinding pictograms. Simple geometric figures and objects drawn with thick, rounded strokes of equal weight. A transit-map line runs through the scene as a thick coloured band with round station dots. Palette only: ink #101820, orange #C8480F, cobalt #1F5FBF, magenta #C2185B, green #00843D, light grey #E9EDF1, on a transparent background. No gradients, no shadows, no 3D, no texture, no text or letters, no faces with detailed features (a plain circle for heads). Generous empty space; the subject sits centred. Square canvas.

Cultural setting: young flatmates and friends in Pakistan and the Gulf. Everyday objects only (chai cups, a grocery bag, a rickshaw or bus, a suitcase, a rent key), nothing touristic or stereotyped, and no flags or religious symbols.

## The list

| File name | Where it shows | Prompt (after the world paragraph) |
|---|---|---|
| `illus_empty_overview` | Overview, nothing split yet | Three friends standing at a metro station platform, the empty line stretching ahead with one station dot glowing orange, waiting for the first trip. |
| `illus_empty_groups` | Groups tab, no groups | A blank metro map with a single short orange line and two stations, and a hand placing a third station dot. |
| `illus_empty_people` | People tab, no friends | Two simple figures at two station dots on different lines (orange and cobalt) that meet at an interchange station between them. |
| `illus_empty_activity` | Activity, no events | A departure board with empty rows and a single cup of chai on the counter in front of it. |
| `illus_all_settled` | Overview, every balance is zero | A line ending at a terminus station drawn as a large filled circle, with a small green tick inside the circle. |
| `illus_offline` | Offline / waiting to sync | A metro train paused at a station with a cobalt line; station dots ahead are drawn as hollow rings. |
| `illus_signin` | Sign-in screen, top half | A stylised city skyline (generic, no landmarks) with four coloured metro lines (orange, cobalt, magenta, green) crossing in front of it, meeting at one interchange. Wide 4:3 canvas instead of square. |

## Format and delivery

- **Preferred: SVG**, with flat fills and strokes only, no embedded bitmaps, no filters, under 40 KB each. Claude converts these to Android vector drawables.
- **If the tool can only make raster images:** PNG with a transparent background, 1200×1200 (1600×1200 for `illus_signin`). Claude converts them to WebP.
- Name the files exactly as in the table and put them in `design-assets/incoming/` at the repo root.
- **Dark theme:** generate each one once only. Claude swaps ink #101820 for #E8EDF2 in code for dark mode, so keep ink as a pure fill (no mixed tints).
- **Provenance:** for each file, save the exact prompt you used in a sibling `<name>.prompt.txt`. Claude embeds it in the shipped asset.

## Check before handing over

- No text, letters or numbers inside the image.
- Only the palette colours above (the tools sometimes drift, so re-run if you see browns, pastels or gradients).
- Stroke weight looks the same across all seven files; put them side by side.
- Nothing important within 8% of the edges (the app may crop slightly).
