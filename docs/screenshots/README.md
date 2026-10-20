# Screenshot gallery (M10 review material)

Every main screen rendered on the fake in-memory repository, in five variants, for the beta audit
(PLAN.md §4 M10) and the visual redesign review.

## Regenerate

```
tools/screenshots.sh            # output: docs/screenshots/<today>/ (index.html + PNGs)
tools/screenshots.sh my-label   # custom folder name
```

Needs one running emulator/device and `adb`. The script takes the shared emulator lock
(`/private/tmp/claude-501/splitwise-emulator.lock`), runs only the
`com.example.splitwise.screenshots` test package (`ScreenshotSuiteTest`), pulls PNGs from the app's
external files dir (`/sdcard/Android/data/com.example.splitwise/files/screenshots`), releases the
lock, and writes `index.html`. A run takes several minutes (five variants, ~35 captures each).
Steps that could not be captured are listed in `failures.txt` next to the images and shown as
"missing" in the gallery. Open `index.html` directly in a browser; it has no external assets.

The suite is opt-in (runner argument `screenshots=true`, which the script sets), so the regular
`connectedDebugAndroidTest` run skips it. Dated gallery folders are gitignored; share the folder or zip it.

Source: `app/src/androidTest/java/com/example/splitwise/screenshots/ScreenshotSuiteTest.kt`.
To add a screen, add a `step { ...; shot("name") }` in `shellScreens()`; variants are the `variants` list.

## Variants (file suffix `__<variant>.png`)

| Variant | What it is |
|---|---|
| `light` | Default light theme, 1x font. |
| `dark` | `SplitwiseTheme(darkTheme = true)`. |
| `rtl` | `LocalLayoutDirection = Rtl` (layout mirroring only; strings stay English). |
| `font200` | `LocalDensity` with `fontScale = 2f` (200% text). |
| `w320` | Content forced to 320dp width (`requiredWidth`) inside the normal window. |

Each shot is the content area only (no status/navigation bars). Dialogs, snackbars and the keyboard
are not captured (separate windows).

## Reviewing (team lead)

Open `index.html`: rows are screens, columns are variants; click a thumbnail to enlarge, click again to close.
Compare across a row for the same screen: clipped or overlapping text in `font200`/`w320`, mirrored
icons and alignment in `rtl`, contrast and elevation in `dark`. Note findings per file name
(`<screen>__<variant>.png`) so they map straight to a screen and a variant.

Images are downscaled to 540px wide when the folder exceeds 15 MB (SHRINK=0 keeps full 1080px).
Occasional "Failed to inject touch input" or PixelCopy failures are listed in failures.txt; rerun to fill gaps.
