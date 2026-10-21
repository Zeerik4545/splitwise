# Performance (M10 beta gate)

PLAN §4 M10 requires "crash, ANR, startup and frame baselines on a mid-tier device". This doc covers the
tooling for the startup and frame baselines, the baseline profile, and debug StrictMode.

## What's in the repo

| Piece | Where |
|---|---|
| Macrobenchmarks (`StartupBenchmark`, `ScrollBenchmark`) | `benchmark/` (`com.android.test` targeting `:app`) |
| Baseline profile generator (`BaselineProfileGenerator`) | `benchmark/` |
| Committed baseline profile | `app/src/release/generated/baselineProfiles/` |
| Profile install on non-Play installs | `androidx.profileinstaller` in `:app` |
| StrictMode (debug builds only, `penaltyLog`) | `SplitwiseApp.onCreate` |

Versions: `androidx.benchmark` / `androidx.baselineprofile` plugin 1.5.0, `profileinstaller` 1.4.1,
`uiautomator` 2.4.0 (AGP 9.0.1).

### Build variants

The `androidx.baselineprofile` plugin adds two build types to `:app`; you don't declare them:

- `benchmarkRelease`: release, non-debuggable, `profileable`, signed with the debug key. Macrobenchmarks run on it.
- `nonMinifiedRelease`: same, unminified. Profile generation runs on it.

Both set `BuildConfig.BENCHMARK = true` (in `app/build.gradle.kts` `androidComponents`). `SplitwiseApp` then
uses `BenchmarkAppContainer`: signed in on the in-memory `DefaultSplitwiseRepository`, padded with 60 extra
expenses so the Activity list has a full page (50 rows) to fling. No Firebase repository is created. `debug`
and `release` keep `BENCHMARK = false` and are unchanged.

Consequence: startup numbers exclude Firebase Auth/Firestore construction and first listener work (the
`FirebaseInitProvider` still runs). They measure the app's own startup to a signed-in Overview.

## Running

Needs a connected device or emulator on API 28+. Don't run on a device someone is using for other tests
(agents share one emulator through `/private/tmp/claude-501/splitwise-emulator.lock`).

```sh
# Macrobenchmarks (startup + scroll). Results: benchmark/build/outputs/connected_android_test_additional_output/
./gradlew :benchmark:connectedBenchmarkReleaseAndroidTest

# On an emulator the library refuses to run unless the error is suppressed. Numbers are then
# prefixed EMULATOR_ in the JSON and are not representative:
./gradlew :benchmark:connectedBenchmarkReleaseAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR

# One class only
./gradlew :benchmark:connectedBenchmarkReleaseAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.example.splitwise.benchmark.StartupBenchmark

# Regenerate the baseline profile (runs BaselineProfileGenerator on nonMinifiedRelease, writes
# app/src/release/generated/baselineProfiles/{baseline,startup}-prof.txt). Commit the result.
./gradlew :app:generateBaselineProfile
```

Regenerate the profile after large UI changes (new screens on the startup → Overview → Activity →
composer path), or when the `Partial(BaselineProfile)` numbers drift toward `None`.

`StartupBenchmark` uses `BaselineProfileMode.Require`, so it fails loudly if the APK has no profile.

CI: nothing here runs in CI. Benchmarks need a device; `./gradlew :benchmark:assemble` is enough to keep the
module compiling.

## Budgets

The plan sets no numbers, only "baselines on a mid-tier device". Proposed beta budgets (Android vitals
bad-behaviour thresholds plus a tighter internal target), to confirm with the team lead:

| Metric | Internal target (mid-tier, `Partial(BaselineProfile)`) | Android vitals "bad" threshold |
|---|---|---|
| Cold start, `timeToInitialDisplayMs` median | ≤ 800 ms | ≥ 5 s |
| Warm start, `timeToInitialDisplayMs` median | ≤ 300 ms | ≥ 2 s |
| Activity fling, `frameDurationCpuMs` P90 | < 16 ms (60 Hz budget) | — |
| Activity fling, `frameOverrunMs` P90 | ≤ 0 ms | — |
| User-perceived crash rate | — | ≥ 1.09 % of daily users |
| User-perceived ANR rate | — | ≥ 0.47 % of daily users |

## Emulator numbers (emulator, not representative)

> **Emulator — not representative.** Measured 2026-10-21 on `sdk_gphone16k_arm64` (API 37, software GL,
> 4 GB RAM, swapping) shared with three other agents' builds and test runs on an 8-core host (load average
> ~20). Everything was 10–50× slower than a phone. They only show the harness works end to end. Don't
> compare them with the budgets below or quote them anywhere.

`StartupBenchmark` (10 iterations, `timeToInitialDisplayMs`, min / median / max):

| Mode | `None` | `Partial(BaselineProfile)` |
|---|---|---|
| Cold | 13 681 / 17 030 / 28 057 ms | failed twice on the emulator (Perfetto didn't start, then "target package not running"); rerun on a device |
| Warm | 12 521 / 21 909 / 36 055 ms | 9 900 / 18 962 / 39 224 ms |

`ScrollBenchmark` (5 iterations, two flings down and one up on Activity):

| Metric | `None` | `Partial(BaselineProfile)` |
|---|---|---|
| `frameCount` median | 15 | 14 |
| `frameDurationCpuMs` P50 / P90 / P99 | 762 / 1 345 / 1 990 ms | 703 / 1 419 / 1 736 ms |
| `frameOverrunMs` P50 / P90 / P99 | 1 072 / 1 868 / 2 643 ms | 841 / 1 761 / 2 385 ms |

The baseline profile (`baseline-prof.txt`, ~18.8k rules, ~1.2k of them for `com.example.splitwise`) was
generated on the same emulator. It's journey-driven, so it holds on a device too, but regenerate it there
anyway (step 2 below).

## Before beta: a human must run on a physical mid-tier device

1. Pick a mid-tier phone (e.g. Pixel 6a / Galaxy A5x class, Android 13+), plugged in, screen on, unlocked,
   no other apps running, not thermally throttled.
2. `./gradlew :app:generateBaselineProfile` on that device; commit the profile if it changed.
3. `./gradlew :benchmark:connectedBenchmarkReleaseAndroidTest` (no `suppressErrors`). Record cold/warm
   `timeToInitialDisplayMs` (median, P90) for `None` and `Partial`, and `frameDurationCpuMs` /
   `frameOverrunMs` (P50/P90/P99) from the JSON, in a table here.
4. Real-backend startup: install the `release` build signed for internal testing, signed in on a real
   Firebase project, and check cold start with `adb shell am start -W -n com.example.splitwise/.MainActivity`
   after `adb shell am force-stop`. The benchmark variants skip Firebase (see above).
5. Crash and ANR baselines come from the private beta itself (Play Console vitals / Firebase Crashlytics,
   which isn't wired yet): one week of beta traffic before calling the gate.

## StrictMode (debug builds)

`SplitwiseApp` enables, when `BuildConfig.DEBUG`: thread policy `detectDiskReads/DiskWrites/Network` and VM
policy `detectLeakedClosableObjects`, all `penaltyLog()` (never death). Filter with
`adb logcat -s StrictMode`.

Run once (2026-10-21, emulator) by cold-launching the debug app against the Firebase emulators and running
`AppShellTest`. Only `DiskReadViolation`s were logged; no network-on-main-thread, disk writes or leaked
closeables.

Fixed (the app's own):

| Violation | Fix |
|---|---|
| `MainActivity` opening `settings` prefs and reading the theme on the main thread (`AppPreferences.<init>`) | `SplitwiseApp` loads the `settings` and `sync` prefs files on a background thread at startup; `MainActivity` now uses the application context, so its main-thread call hits the cache. The theme read stays synchronous so the first frame has the right theme. |
| `DefaultAppContainer` opening `sync` prefs on the main thread (first `splitwiseRepository` access, during composition) | Same warm-up. |

Known and ignored (framework / Firebase internal, triggered by `FirebaseAuth.getInstance()` in
`DefaultAppContainer.<init>` on the main thread):

- `com.google.android.gms.common.internal.LibraryVersion.getVersion` reading a properties file from the APK
  (`ClassLoader.getResourceAsStream`), from `FirebaseAuth.<init>`.
- `FirebaseAuth.<init>` → `com.google.firebase.auth.internal.zzbl` reading Firebase Auth's own
  SharedPreferences (the persisted user).

These would only go away by creating `FirebaseAuth` off the main thread, which the session gate needs
immediately; not worth it unless startup traces on a real device show them as significant.

The warm-up fix compiles and passes unit tests, but hasn't been re-run on a device yet (the shared emulator
was busy). Check `adb logcat -s StrictMode` on the next debug run. If the warm-up thread loses the race on a slow device, the first main-thread call can still log a
`DiskReadViolation`; that's expected and harmless.
