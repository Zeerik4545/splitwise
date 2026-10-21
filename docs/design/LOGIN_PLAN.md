# Sign-in redesign: premium, branded, with Liquid Glass

Status: phase 1 built (2026-10-21). §2 answered: glass card yes; mark A2; tagline "Who owes whom, and exactly why." Skyline: variant C, wired 2026-10-21. Still waiting on: the official Google "G". Not yet done: §8 reduced-motion check on a device, §9 startup benchmark, screenshots of RTL / 200% font / 320dp.
Who does what: Gemini in Antigravity makes the assets from [LOGIN_ASSET_PROMPTS.md](LOGIN_ASSET_PROMPTS.md). Claude builds the screens, wires the assets in and checks the result.

## 1. Where it is now

- **Sign in:** a plain Material form under the skyline illustration (`illus_signin`), with the heading "Sign in". The Google button has text only, with no Google logo.
- **Other auth screens:** Create account, Forgot password and Verify email are bare forms.
- **Launch:** `LaunchScreen` shows the app name and a spinner on white. On Android 12+, the system splash still shows the rejected Azure launcher icon.
- **What's missing:** nothing on the screen says what the app is or why to trust it.
- **Screenshots are out of date:** `docs/screenshots/2026-10-21/sign_in__*.jpg` predate the Metro theme (they still have blue buttons). Retake them after this work.

## 2. Decisions needed first

1. **Glass on the auth screens.** `METRO_UI_GUIDE.md` bans glass and blur. Proposal: allow exactly one glass surface, the form card on the four auth screens, and keep the ban everywhere else. If yes, this work also amends that rule in the guide.
2. **A brand mark without a name.** `PRODUCT.md` forbids a logo tied to the placeholder name. A symbol with no letters isn't tied to any name, but it is still a brand asset, so the team lead picks it from Gemini's concepts. If the answer is no, the lockup is the wordmark alone, and the splash shows the wordmark.
3. **Tagline.** Recommended: "Who owes whom, and exactly why." Alternative: "Shared costs, traced stop by stop." Both stay inside the product's calm, no-hype tone.

## 3. Concept

Sign in becomes the app's brand moment.
- **Ground:** a full-bleed ink "night map". Four metro lines cross the screen and meet at one interchange, with a city skyline on the horizon.
- **Form:** sits on a single floating glass card.
- **Why glass works here:** there is colour behind it. The lines blur into soft bands of orange, cobalt, magenta and green under the card.
- **Themes:** the ink ground is the same in light and dark theme. The card follows the theme: frosted white in light, frosted ink in dark.

```
+------------------------------+
| (mark) AppName               |  lockup: mark + app_name wordmark, white
| Who owes whom, and exactly   |  tagline, muted #A9B4C0
| why.             \  |  /     |
|  -----------------( O )----  |  four lines meet at the interchange
| _|^|_|^^|_|^|__|^^^|_|^|_|^  |  skyline silhouette
|  +------------------------+  |
|  | Sign in                |  |
|  | [ mail  Email        ] |  |
|  | [ lock  Password  eye] |  |  glass card: blur, tint, 1dp rim
|  |       Forgot password? |  |
|  | [       Sign in       ]|  |  solid orange, 56dp
|  | ---------- or -------- |  |
|  | [ G Continue with Google] |
|  | Don't have an account? |  |
|  |         Create account |  |
|  +------------------------+  |
+------------------------------+
```

## 4. What makes it premium

| # | Element | Detail | Made by |
|---|---|---|---|
| 1 | Ink backdrop and line map | Four 12dp lines with round caps and white ring stations meet at one interchange. They draw in on first show. | Code (Canvas) |
| 2 | Skyline | A one-colour silhouette strip, tinted in code (`InkSoft` on ink) so its colour can't drift | Gemini (raster) |
| 3 | Brand lockup | The mark, plus `app_name` in Figtree ExtraBold (so it renames itself), plus the tagline | Mark: Gemini (SVG). Wordmark: code |
| 4 | Glass card | Backdrop blur with tint and rim; specs in §5 | Code |
| 5 | Google button | The official Google "G" logo, as Google's branding rules require | Google's branding kit, never generated |
| 6 | Form polish | Material Symbols leading icons (Mail, Lock). "Forgot password?" aligned to the end. An "or" divider. 56dp primary button. Errors shown as an `errorContainer` block with an icon. | Code |
| 7 | Continuity | The system splash (API 31+) is ink plus the mark. `LaunchScreen` uses the same backdrop and lockup, with a thin orange `LinearProgressIndicator`. The card then rises in over the same backdrop, so nothing flashes white between launch and the form. | Code and theme XML |
| 8 | Keyboard | When the IME opens, the lockup collapses and the card slides up. The lines stay put, so the blur shifts behind the glass, which is the "liquid" moment. | Code |
| 9 | Status bar | Light icons on the auth screens in both themes | Code |

## 5. Liquid Glass, translated to Android

The project skill `.claude/skills/liquid-glass-design` is written for iOS 26 (SwiftUI, UIKit and WidgetKit), and none of its APIs exist in Compose. Its principles carry over:

| Liquid Glass rule | How it's done here |
|---|---|
| `glassEffect()` material | [Haze](https://github.com/chrisbanes/haze): `hazeSource` on the backdrop, `hazeEffect` on the card. Set `noiseFactor = 0`, because the guide bans texture. |
| Don't nest glass; reserve it for cards and controls | One glass layer only: the card. The buttons inside it stay solid or outlined. |
| No opaque background behind glass | The backdrop is the coloured line map, never a flat fill. |
| `tint` for prominence | Light: white at 0.80. Dark: `InkSoft` at 0.78. |
| Rim highlight | 1dp border, white fading from 45% to 6% opacity top to bottom (18% to 3% in dark). This is the only gradient the screen allows. |
| `interactive()` only on controls | The card doesn't react to touch. Buttons keep the Material ripple. |
| `glassEffectID` morph | Optional (§10): the card changes size between Sign in and Create account with `SharedTransitionLayout`. |
| Text on glass stays readable | Tint opacity never goes below 0.75. Check the worst case, the card over the orange line: text at least 4.5:1 in both themes. |
| (Android only) API 24–30 has no backdrop blur | Tint at 0.94 opacity with no blur. Haze falls back to this itself. |
| (Android only) Low-end phones | If `ActivityManager.isLowRamDevice`, use the same solid fallback. |

Tokens: card `shapes.extraLarge` (24dp), 16dp side margins, blur radius 28dp, no shadow.

## 6. Assets

| Asset | Made by | Ships as | When |
|---|---|---|---|
| Approval mocks, light and dark (`mock/sign_in_glass_*.png`) | Gemini, image | Not shipped; for the team lead | Before the build |
| Brand mark concepts (`brand_mark/*.svg` and `index.html`) | Gemini, SVG written as code | `res/drawable/brand_mark.xml` (the chosen one) | Phase 1 |
| Skyline (`auth_skyline_{a,b,c}.png`) | Gemini, image | `res/drawable-nodpi/auth_skyline.webp` (alpha mask) | Phase 1 |
| Google "G" | Download from developers.google.com/identity/branding-guidelines | `res/drawable/ic_google_g.xml` | Phase 1 |
| `illus_verify_email`, `illus_reset_sent` | Gemini, image | Through the existing illustration pipeline | Optional |

Not needed: backgrounds, lines, gradients, glass effects or icons (all drawn in code or taken from Material Symbols). The app icon also waits, until the product has its real name.

## 7. Build steps (Claude, after §2 and the assets)

1. **Asset pipeline (`tools/illustrations.py`):**
   - Accept a white background by flood-filling it to transparent from the corners. Gemini can't output alpha.
   - Add a mask mode for the skyline: brightness becomes alpha, with a white fill.
2. **Dependency:** add Haze, pinned in `gradle/libs.versions.toml`, with a licence note in `docs/design/licenses/`.
3. **New `ui/auth/AuthBackdrop.kt`:** the ink ground, the line-map Canvas with its draw-in animation, the tinted skyline and the lockup.
4. **`AuthComponents.kt`:** `AuthScaffold` becomes the backdrop plus the glass card. It keeps the scroll, `safeDrawingPadding` and `heading()` semantics. All four auth screens use it. Sign in gets the full lockup and the skyline; the other three get a compact lockup (mark and wordmark).
5. **`AuthScreens.kt`:**
   - Add the Google "G" to the Google button, the "or" divider, and the end-aligned "Forgot password?".
   - `LaunchScreen` moves onto the backdrop. Its progress indicator keeps the same `contentDescription`.
6. **`FormMessage`:** becomes an `errorContainer` block with an icon. Keep its `testTag` and `liveRegion`.
7. **Splash:** in `values-v31/themes.xml`, set `windowSplashScreenBackground` to ink and `windowSplashScreenAnimatedIcon` to `brand_mark`. Set `windowBackground` to ink in `values/themes.xml`.
8. **Status bar:** light icons while the backdrop shows (a `DisposableEffect` on the insets controller), restored when it leaves.
9. **Strings:** add `auth_tagline` and `auth_or` in a new `res/values/strings_metro_auth.xml`. The test-visible strings ("Sign in", "Create account") don't change.
10. **Guide:** amend the glass rule in `METRO_UI_GUIDE.md`, and add the backdrop and glass card to its reference table.
11. **Clean up:** delete `illus_signin` (light, night and source) once the backdrop replaces it.

## 8. Motion

- **Lines:** draw in over 900ms, staggered by 90ms, with `FastOutSlowIn` easing. The interchange ring springs in at the end (damping ratio 0.6).
- **Lockup:** fades up 8dp at 300ms.
- **Card:** fades up 16dp at 200ms. The form takes input from the first frame.
- **When it plays:** once per process (`rememberSaveable`). It doesn't replay on rotation or when coming back from Create account.
- **"Remove animations":** Compose follows the system animator scale, so the screen should show the final frame straight away. Check this on a device.

## 9. Must not break

- **Tags and strings:** the `AuthTags` test tags, the texts "Sign in" and "Create account", and the autofill `contentType` values.
- **Accessibility:** `heading()` on titles, `liveRegion` on errors, and 48dp touch targets. Decorative images (map, skyline, mark) use `contentDescription = null`.
- **Tests:** `AuthScreenTest`, `AuthA11yTest` (Default, LargeFont 200% and RTL) and `ScreenshotSuiteTest`.
- **Small screens:** at 320dp width or 200% font, the lockup goes compact. The skyline hides when `fontScale >= 1.5` or the screen is under 600dp tall, and everything scrolls.
- **RTL:** the lockup and the card mirror. The map is decorative and stays as drawn.
- **Performance:** measure startup with the `benchmark` module before and after. The blur must not cause jank on mid-range phones.

## 10. Optional, later

- The card changes size between auth screens (shared element), as a nod to `glassEffectID`.
- Scroll parallax: the lines move at 0.3× scroll speed behind the card.
- Spot illustrations on the Verify email and "reset link sent" states.

## 11. Not doing

- App icon and Play Store art: they wait for the real name.
- Glass anywhere outside the auth screens.
- Biometric sign-in, magic links or an onboarding carousel: these are new behaviour, not a UI redesign.

## Done when

- The §2 decisions are answered, and every generated asset has its `.prompt.txt`.
- Tests pass, and the screenshots are retaken for the 4 auth screens plus launch, in light, dark, RTL, 200% font and 320dp, into `docs/screenshots/<date>/`.
- Contrast on the worst-case glass sample is measured and recorded, for both themes.
- `METRO_UI_GUIDE.md` is amended.
