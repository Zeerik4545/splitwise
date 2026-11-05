# iOS port (Kotlin Multiplatform + Compose Multiplatform)

Status: Phase 0 spike done 2026-11-05 (branch `worktree-wf_5633df22-582-1`, off `ios-port`). **Verdict: GO for Phases 1–4**, with the amendments below.
The plan is `~/.claude/plans/twinkling-baking-mist.md`. This file records what the spike proved, the pinned versions, and the gaps found along the way.

## What exists now

| Path | What it is | Keeps after the spike? |
|---|---|---|
| `shared/` | KMP library: `android` (AGP 9 `com.android.kotlin.multiplatform.library`, with `withHostTest {}`), `iosArm64`, `iosSimulatorArm64`. Static framework `Shared`. `:app` depends on it since Phase 1. | yes |
| `shared/src/iosMain/.../MainViewController.kt` | `ComposeUIViewController` the Swift app hosts. Phase 1: a placeholder that parses and splits a `Money` | yes (Phase 5 swaps in the real root) |
| `iosApp/project.yml` | XcodeGen spec (the source of truth). The generated `iosApp.xcodeproj` is committed too, so it opens without XcodeGen. | yes |
| `iosApp/iosApp/iOSApp.swift` | SwiftUI `@main`, hosts `MainViewControllerKt.MainViewController()` | yes |
| `iosApp/spike-emulator/` | Own emulator config: auth 9199, firestore 8180, no UI, permissive rules except `spike_denied/` | removed in Phase 8 part A (in git history at `c0cd71e`) |
| `iosApp/spike-screenshots/` | Evidence screenshots from the simulator | removed in Phase 8 part A (in git history at `c0cd71e`) |

Phase 1 deleted the spike's Kotlin (`spike/`, `fieldMap()` actuals, `composeResources`), `SpikeFirebase.swift` and `SpikeUITests/`. They are in git history at `ios-port` before Phase 1 (`git show 9c74eb4:shared/src/androidMain/kotlin/com/example/splitwise/spike/FieldMap.android.kt`); Phase 3 restores `fieldMap()` from there.

## Version matrix

Kotlin **2.3.20** and AGP **9.0.1** stay as they are. Versions were checked against `maven-metadata.xml` and the `.module` files on Maven Central / Google Maven on 2026-11-05.

| Library | Coordinate (catalog key) | Version | Why this one |
|---|---|---|---|
| Kotlin Multiplatform plugin | `org.jetbrains.kotlin.multiplatform` (`kotlin-multiplatform`) | 2.3.20 | = `kotlin` |
| AGP KMP library plugin | `com.android.kotlin.multiplatform.library` | 9.0.1 | = `androidGradlePlugin` |
| Compose Multiplatform plugin + runtime/foundation/ui/resources | `org.jetbrains.compose` and `org.jetbrains.compose.{runtime:runtime, foundation:foundation, ui:ui, components:components-resources}` | **1.10.3** | Newest 1.10.x. Maps to Jetpack Compose 1.10.5, and our BOM 2026.03.01 has 1.10.6, so the BOM wins on Android. 1.11+ would drag Android to Compose 1.11. |
| Material 3 | `org.jetbrains.compose.material3:material3` | **1.9.0** | Its Android variant is `androidx.compose.material3:material3:1.4.0`, exactly what the BOM gives the app. (1.10.0-alpha05 → material3 1.5.0-alpha.) |
| Material icons extended | `org.jetbrains.compose.material:material-icons-extended` | 1.7.3 | The last release. Android → `androidx…:1.7.6`; the BOM's 1.7.8 wins. |
| Navigation3 | `org.jetbrains.androidx.navigation3:navigation3-ui` | **1.1.1** (not 1.1.2+) | **1.1.2 and 1.2.0 pull `navigationevent-compose` 1.1.0, which upgrades Compose runtime to 1.11.0 and crashes on CMP 1.10 at launch** (`CompositionLocal LocalHostDefaultProvider not present`). 1.1.1 uses navigationevent-compose 1.0.1 (Compose 1.10.1). Android → `androidx.navigation3:*:1.1.1`; the app is on 1.0.1 today. |
| Lifecycle | `org.jetbrains.androidx.lifecycle:lifecycle-{viewmodel-compose,runtime-compose}` (and `-viewmodel-navigation3` if needed) | 2.10.0 | Android → `androidx.lifecycle:2.10.0`, same as the app |
| haze | `dev.chrisbanes.haze:haze` | 1.7.2 | Already in the app. Has iOS artifacts and needs CMP 1.10.0. |
| GitLive Firebase | `dev.gitlive:firebase-auth`, `dev.gitlive:firebase-firestore` | **2.7.0** | Latest stable (3.0.0-alpha02 moves to SwiftPM cinterop). Built with Kotlin 2.2.21. Android variant brings **Firebase BoM 34.18.0** and kotlinx-serialization-core 1.9.0. |
| Firebase iOS SDK (SPM) | `https://github.com/firebase/firebase-ios-sdk`, products FirebaseAuth + FirebaseFirestore | **11.8.x** (resolved 11.8.1) | GitLive 2.7.0's cinterop is compiled against the 11.8.0 pods, so pin `minorVersion: 11.8.0` |
| kotlinx-datetime | `org.jetbrains.kotlinx:kotlinx-datetime` | 0.8.0 | Built on `kotlin.time.Instant/Clock` |
| bignum | `com.ionspin.kotlin:bignum` | 0.3.10 | |
| atomicfu | `org.jetbrains.kotlinx:atomicfu` | 0.33.0 | Used as a plain library, no Gradle plugin |
| coroutines | `org.jetbrains.kotlinx:kotlinx-coroutines-core` | 1.10.2 | = `coroutines` |

The keys are in `gradle/libs.versions.toml` (`composeMultiplatform`, `cmp*`, `gitliveFirebase`, …).

## Results (iPhone 17 simulator, iOS 26.5, Xcode 26.6)

The Firebase lines are the app's own console output (`xcrun simctl launch --console-pty … app.oweorbit.ios`, prefix `SPIKE`), against `iosApp/spike-emulator`. Final run: 18/18 PASS. (`spike-emulator/` and `spike-screenshots/` were removed in Phase 8 part A; they are in git history at `c0cd71e`.)

| # | Check | Result | Evidence |
|---|---|---|---|
| a | Version matrix resolves and links for android + iosArm64 + iosSimulatorArm64 | PASS (after the nav3 pin) | `:shared:compileAndroidMain`, `:shared:compileKotlinIosSimulatorArm64`, `:shared:linkDebugFrameworkIosSimulatorArm64`, Xcode build |
| b | CMP screen renders; haze blur over scrolling content | PASS | `spike-screenshots/4-haze-blur.png`: rows blurred under the glass bar |
| c | Nav3: 2-key back stack of `@Serializable NavKey`s, `rememberNavBackStack(SavedStateConfiguration{polymorphic})`, push/pop | PASS | XCUITest `SpikeNavigationTests` passes; `2-nav3-detail.png` |
| c | iOS left-edge swipe-back | **PASS**: the edge drag pops the stack | same test: edge drag → home is back, detail gone (`3-after-edge-swipe.png`) |
| d | Compose resources: `%1$s`/`%2$s`/`%3$s`, `%1$d`, 3 `<plurals>` (one/other), curly quotes, `&amp;`, `…`/`é`/`·` | PASS | `1-home-strings-icons.png` |
| d | `\uXXXX` escape (`spike_unicode_escape` = `Loading\u2026 caf\u00e9`, real backslash escapes in the source) | PASS (build output) | `:shared:convertXmlValueResourcesForCommonMain` decodes it to `Loading… café` in `spike_escapes.commonMain.cvr` (checked by base64-decoding the entry); the runtime reads that file as is. Not in the screenshots, which predate the string. |
| d | Android escapes `\'`, `\"`, `%%` | **FAIL → fallback** | They show literally: `isn\'t`, `\"rent\"`, `%%: $5.00 left`. See gap 2. |
| e | material-icons-extended (Handshake, Payments, Savings, AutoMirrored ReceiptLong) | PASS | glass bar in `1-home-strings-icons.png` |
| f | email/password create; sign-out + sign-in | PASS | |
| f | `getIdToken(forceRefresh = true)` | PASS | |
| f | `reauthenticate(EmailAuthProvider.credential)` | PASS | |
| f | `signInWithCredential(OAuthProvider.credential("apple.com", idToken, rawNonce))` | PASS (with `rawNonce`; see gap 5) | providers=[apple.com] |
| f | auto-id `collection.document.id` | PASS | 20 chars |
| f | write an `ExpenseDto.toMap`-shaped `Map<String, Any?>` (int64s, list of maps, map of int64s, `serverTimestamp`, boolean, null, a double) | PASS | `set(map)` encodes raw maps |
| f | read it back as a heterogeneous map with the DTO types | PASS via `fieldMap()` | `totalMinor:Long splits:List<Map> splitInputs:Map<String,Long> deleted:Boolean fx:Double createdAt:Timestamp nothing:null`; ported `requireInt` rejects the 10.0 double |
| f | typed `data<@Serializable T>()` alternative | works, but **coerces** | a stored `10.0` decodes into a `Long` field as 10, so the "malformed doc" checks would be lost |
| f | transaction get + update + set | PASS | `runTransaction { get; updateFields; set }` |
| f | batch `arrayUnion(map)` / `arrayRemove(map)` + a `set` | PASS | `update(ref, mapOf(field to FieldValue.arrayUnion(map)))` |
| f | `get(Source.SERVER)` | PASS | fromCache=false |
| f | `snapshots(includeMetadataChanges = true)`: `documentChanges`, `metadata.hasPendingWrites`, `metadata.isFromCache` | PASS | `[changes=[] …] [changes=[ADDED:a] pending=[true]] [changes=[] pending=[false]]`. The confirmation is metadata-only, as `LedgerListeners` assumes. |
| f | `serverTimestamp` read with `ServerTimestampBehavior.ESTIMATE` | PASS | offline pending doc: NONE → null, ESTIMATE → Timestamp |
| f | `waitForPendingWrites` | PASS | disableNetwork → write → enableNetwork → `waitForPendingWrites()` → on server |
| f | error code `UNAVAILABLE` | PASS | offline `get(Source.SERVER)` |
| f | error code `PERMISSION_DENIED`: write and listener | PASS | `FirebaseFirestoreException.code == FirestoreExceptionCode.PERMISSION_DENIED` |
| f | bignum / atomicfu / kotlinx-datetime run on iOS | PASS | `INFO libs …` line |
| g | Same GitLive calls compile for Android | PASS | All checks are in `commonMain`. `:shared:compileAndroidMain` and `:app:assembleDebug` are green. |

## Gaps and fallbacks

1. **Nav3 CMP 1.1.2+ needs Compose 1.11.** Pin `cmpNavigation3 = 1.1.1` until the app moves to Compose 1.11 (BOM and CMP together). Moving to the CMP artifact upgrades Android's `androidx.navigation3` from 1.0.1 to 1.1.1, so Phase 1 must re-run the nav UI tests.
2. **CMP resources don't unescape `\'`, `\"`, `%%`.** They do handle `\uXXXX` (decoded at build time into the `.cvr`), XML entities and `%N$s`/`%N$d`. Since Android will read the same `composeResources`, the fix is applied once to the files during the Phase 4 move: `sed -e "s/\\\\'/'/g" -e 's/\\"/"/g' -e 's/%%/%/g'`. About 70 lines with `\'`, 8 `\"` and 2 `%%` today; no `\u` is used. Then check the two `%%` strings: CMP only substitutes `%N$x`, so a lone `%` stays literal. Add a unit test that fails if any `composeResources` string still contains `\'`.
3. **GitLive has no untyped document read.** `data<Map<String, Any?>>()` can't decode `Any`. Fallback: one `expect fun DocumentSnapshot.fieldMap(behavior)`:
   - Android: `android.getData(behavior)`, unchanged from today, with `com.google.firebase.Timestamp` → GitLive `Timestamp`.
   - iOS: `ios.dataWithServerTimestampBehavior()`, with NSNumber → Long/Double/Boolean by `objCType` (`q`/`c`/`d`), FIRTimestamp → `Timestamp`, NSNull → null.

   This keeps every hand-written `dto/*.kt` mapper as it is. Only `millis()` changes, to read GitLive's `Timestamp` (`seconds * 1000 + nanoseconds / 1_000_000`). **Decision: keep the Map mappers, not `@Serializable` DTOs** (typed decoding coerces numbers; see the table). Writes need no shim: `set(map)`, `update(ref, map)`, `batch.set/update(ref, map)` and `transaction.set(ref, map)` all encode raw `Map<String, Any?>` with GitLive `FieldValue`s inside. `FieldValue.serverTimestamp()` becomes the property `FieldValue.serverTimestamp`.
4. **GitLive API differences to absorb in Phase 3:**
   - `transaction.update(ref, vararg pairs)` is deprecated; use `updateFields(ref) { "f" to v }` or `update(ref, map)`.
   - The `runTransaction` body is `suspend` (fine: `ExpensesSource.change` resolves the group first anyway).
   - `snapshots(includeMetadataChanges)` is a `Flow`. A listener error ends the flow with a `FirebaseFirestoreException`, after the first (empty, cached) emission. `LedgerListeners` becomes a collector per `LiveQuery`, and `ListenerRegistration.remove()` becomes `Job.cancel()`.
   - `set()` and `commit()` suspend until the **server** acknowledges, the same as `Task.await()` today. Offline creates must stay in launched jobs (`PendingWrites` already does this).
5. **GitLive iOS `OAuthProvider.credential(providerId, idToken = …)` force-unwraps `rawNonce`** when `accessToken` is null. Apple sign-in always has a nonce, so pass it. Google: `GoogleAuthProvider.credential(idToken, null)`.
6. **The emulator host differs per platform:** `localhost` (iOS simulator) vs `10.0.2.2` (Android emulator). Pass it in from the host app, or as an `expect val`.
7. **Firebase Android BoM moves 33.10.0 → 34.18.0, and serialization 1.7.3 → 1.9.0, as soon as `:app` depends on `:shared`** (GitLive's Android variant pins them). BoM 34 removed the `-ktx` artifacts; the app uses the non-ktx ones, so it should be a no-op. Phase 1 should bump `firebaseBom` and `serializationJson` explicitly and run the 21 Firestore-emulator suites.
8. **Simulator Firebase Auth needs a signed build.** With `CODE_SIGNING_ALLOWED=NO`, every Auth call fails with keychain error -34018. Xcode's default ad-hoc "Sign to Run Locally" works without a team. Device builds need the Apple team (Phase 5).
9. **ld warning:** Compose's bundled ICU data is built for iOS 17.2, while the deployment target is 16.0. It is harmless on the simulator. Phase 5 decides between raising the target to 17.2 and keeping 16.0 with a device test on iOS 16. **Resolved in Phase 8 part A: the target is 17.2.**

No GitLive call needed an `expect/actual` beyond `fieldMap()`.

## Build and run

```bash
# One-time
brew install xcodegen                       # only to regenerate iosApp.xcodeproj from project.yml
cd iosApp && xcodegen && cd ..              # after editing project.yml

# Kotlin side
./gradlew :shared:compileAndroidMain :shared:compileKotlinIosSimulatorArm64
./gradlew :shared:linkDebugFrameworkIosSimulatorArm64     # optional: Xcode's run script does this

# iOS app (or open iosApp/iosApp.xcodeproj and Run on "iPhone 17")
cd iosApp
xcodebuild build -project iosApp.xcodeproj -scheme iosApp -configuration Debug \
  -destination 'platform=iOS Simulator,name=iPhone 17,OS=26.5' \
  -derivedDataPath build/DerivedData -clonedSourcePackagesDirPath build/SourcePackages
xcrun simctl boot "iPhone 17"
xcrun simctl install booted build/DerivedData/Build/Products/Debug-iphonesimulator/OweOrbit.app

# Nav3 / swipe-back / haze UI test (screenshots in the .xcresult)
xcodebuild test -project iosApp.xcodeproj -scheme iosApp \
  -destination 'platform=iOS Simulator,name=iPhone 17,OS=26.5' \
  -derivedDataPath build/DerivedData -clonedSourcePackagesDirPath build/SourcePackages
```

## Gotchas

- **First Kotlin/Native build** downloads the K/N bundle plus LLVM into `~/.konan`: **1.8 GB**, a few minutes. Later: iOS compile ≈ 2 min, debug framework link ≈ 4 min (Compose and skiko dominate), Xcode incremental ≈ 1–2 min.
- **Disk:** Firebase SPM checkout ≈ 1.2 GB, DerivedData ≈ 0.8 GB, `shared/build` ≈ 0.6 GB. All are ignored (`iosApp/.gitignore`, `shared/.gitignore`).
- **Memory (16 GB Mac):** one Gradle build at a time. The K/N link and Xcode's Swift/Firebase build both peak at several GB. Don't run them alongside an Android emulator.
- **Xcode run script** (`project.yml` → "Compile Kotlin framework") runs `./gradlew :shared:embedAndSignAppleFrameworkForXcode` from the repo root. It needs `ENABLE_USER_SCRIPT_SANDBOXING = NO` (it writes `shared/build`) and `FRAMEWORK_SEARCH_PATHS = $(SRCROOT)/../shared/build/xcode-frameworks/$(CONFIGURATION)/$(SDK_NAME)` plus `-framework Shared`. The framework is **static**, so the Firebase symbols GitLive references are resolved by the app's link against the SPM products, and `-ObjC` is set.
- **Compose a11y** works with XCUITest: `Button` texts are `app.buttons[...]`, and a `clickable` `Text` is a button, not a static text.
- **Firebase without a plist:** `FirebaseOptions(googleAppID:gcmSenderID:)` + `projectID` + `apiKey` (39 chars starting `AIza`) is enough for the emulators.
- **Nav3 on iOS has no reflection:** every `NavKey` subtype must be registered in the `SavedStateConfiguration`'s `polymorphic(NavKey::class)` module. Phase 4 needs one list for all of `NavigationKeys.kt`, and a forgotten key only fails at runtime when it is saved. Add a test that round-trips each key.
- **Emulator rules are an OR:** a broad `match /{document=**}` allow overrides a narrower deny.

## GO / NO-GO

**GO for Phases 1–4.** Every risky dependency compiles, links and runs on the iOS 26.5 simulator, and every Firebase call the data layer depends on behaves the same through GitLive. The one real gap (untyped reads) is a small expect/actual that keeps the existing DTO mappers.

Plan amendments:
- **Phase 1:**
  - Pin `cmpNavigation3 = 1.1.1`.
  - Bump `firebaseBom` → 34.18.0 and `serializationJson` → 1.9.0.
  - Expect `androidx.navigation3` 1.0.1 → 1.1.1 on Android, and re-run the nav and Firestore suites.
  - Keep the material3 CMP artifact at 1.9.0 (= androidx 1.4.0).
- **Phase 3:**
  - Add `fieldMap()` (from `spike/FieldMap.*.kt`) to `data/firebase/dto`, and change `millis()` to GitLive `Timestamp`.
  - Move listeners to `Flow` collection.
  - Pass `rawNonce` for Apple.
  - The Firebase iOS SDK stays on 11.8.x until GitLive 3.0 is stable.
- **Phase 4:**
  - Run the escape-conversion sed over the strings during the move, and add the guard test.
  - Register every `NavKey` in one `SavedStateConfiguration`, with a round-trip test.
- **Phase 5:**
  - Delete `spike/`, `SpikeFirebase.swift`, `SpikeUITests/`, `spike-emulator/` and `spike-screenshots/`.
  - Decide the iOS deployment target (16.0 vs 17.2, gap 9).

## Phase 1 log (2026-11-05): Gradle wiring, domain and data/model in common

**What moved** (`git mv`, same packages): `domain/**` and `data/model/**` from `app/src/main/java` to `shared/src/commonMain/kotlin`, and `newId()` from `data/SplitwiseRepository.kt` to `shared/.../data/Ids.kt`. Their tests went from `app/src/test` to `shared/src/commonTest` (kotlin.test). Two tests stay in `:app` because they need app classes: `ActivityRepositoryTest` (the fake repository) and `ExpenseCategoryJsonTest` (`ExpenseDraft`).

**Gradle:**
- `:app` has `implementation(project(":shared"))`.
- `shared` commonMain only has `kotlinx-serialization-core` (= `serializationJson`, 1.7.3) and `bignum` 0.3.10. Compose (runtime, foundation, ui, material3) and `kotlinx-datetime` are in **iosMain** only. GitLive, haze, nav3, icons and resources are dropped until Phases 3–4.
- `composeCompiler.targetKotlinPlatforms = native`: there's no Compose code on the Android side of `shared` yet. Phase 4 removes that line.
- `-Xexpect-actual-classes` silences the Beta warning for the expect classes below.
- **Android release runtime classpath:** only `com.ionspin.kotlin:bignum(-jvm) 0.3.10` is added. `kotlin-stdlib-jdk7` and `-jdk8` move to 2.0.0; both are empty since Kotlin 1.8. The Firebase BoM (33.10.0), serialization (1.7.3), navigation3 (1.0.1) and Compose are unchanged, so the gap 7 bumps wait for Phase 3.
- **Firebase is out of `iosApp` for now.** Nothing links GitLive, so the SPM package was removed from `project.yml`. Phase 3 puts back the `packages: Firebase` block and the FirebaseAuth/FirebaseFirestore dependencies; `Package.resolved` still pins 11.8.1.

**JVM APIs replaced in common code:**

| Was | Now | Android behavior |
|---|---|---|
| `UUID.randomUUID()` | `Uuid.random()` | same v4, lowercase 8-4-4-4-12 |
| `System.currentTimeMillis()` (default params, `groupEvent`) | `kotlin.time.Clock.System.now().toEpochMilliseconds()` | The stdlib uses `currentTimeMillis` below API 26 and `java.time.Instant.now()` above it. Same value. |
| `Math.addExact/subtractExact/negateExact` | private helpers in `Money.kt` | same checks; `ArithmeticException("long overflow")` |
| `java.math.BigInteger` in `SplitEngine` | bignum | `SplitEngineParityTest` (androidHostTest) diffs it against the old BigInteger code over 20k random and extreme inputs |
| `toSortedMap()` (JVM-only) | `entries.sortedBy { key }` | same order and contents |
| `Character.digit/isDigit/getType` | `digitToIntOrNull`, `isDigit`, `category` | On the JVM these call the same `Character` methods. |
| `Math.round` | `roundToLong` | is `Math.round` on the JVM |

**expect/actual added (Android actual = the old code verbatim):**
- `domain/money/PlatformLocale.kt`:
  - `expect class PlatformLocale`: `typealias java.util.Locale` on Android, `NSLocale` on iOS. App callers still pass `java.util.Locale` unchanged.
  - `numberSymbols(locale)`: `DecimalFormatSymbols` on Android; `NSNumberFormatter` on iOS, taking the last char of `minusSign` because of bidi marks.
  - `currencySymbol(code, locale)`.
  - `regionCurrencyCode(region)`: `Currency.getInstance(Locale.Builder().setRegion(..))` on Android; `NSLocale("en_XX").currencyCode` on iOS.
- `domain/activity/ActivityQuery.kt`:
  - `expect abstract class PlatformTimeZone`: `typealias java.util.TimeZone` on Android. On iOS it wraps a `kotlinx.datetime.TimeZone`. It is abstract because `java.util.TimeZone` is, and an `expect` can't be actualized by a class of different modality. `kotlinx.datetime.TimeZone` is `open`, hence the wrapper.
  - `systemTimeZone()`, `localMidnight()`, `localDayStart()`: `Calendar` on Android; kotlinx-datetime `atStartOfDayIn` on iOS, the same first instant of the day after a DST gap.
  - Why not kotlinx-datetime on Android too: its JVM side is `java.time`, which needs API 26 or desugaring, and the app's minSdk is 24.
- `data/model/PlatformSerializable.kt`: `expect interface`. `typealias java.io.Serializable` on Android, so `rememberSaveable { mutableStateOf(group.category) }` (`GroupMembers.kt`) still saves to the Bundle. An empty interface on iOS.
- Test only: `testLocale(tag)` and `testTimeZone(id)` in `commonTest/.../TestPlatform.kt`, with actuals in `androidHostTest` and `iosTest`.

**Visibility and cross-module fixes:**
- `Currencies.default` setter, `groupEvent()` and `PopularMailDomains` were `internal` and are now public, because `:app` uses them.
- Smart casts don't cross modules. Five app call sites read a model's nullable property into a local (or use `?.let`) instead: `InvitationsSource`, `ActivityEventRow`, `ActivityScreen` and `ExpenseDetailScreen` ×2.

**Gotchas:**
- On the JVM, `kotlin.test.Test` is `org.junit.Test`, so `@Test(expected = …)` compiles for the host test and only fails on iOS. Use `assertFailsWith`.
- JUnit takes the assert message first; kotlin.test takes it last. Every `assertEquals("msg", a, b)` was reordered. A string-only one would still compile wrongly, so check new ports by hand.
- `kotlin.jvm.JvmInline` needs an explicit import in common code.
- NSLocale category properties (`countryCode`, `currencyCode`, `currentLocale`) are extensions; import them from `platform.Foundation`.

**Tests** (`@Test` methods): before, `app/src/test` had 322. After, `app/src/test` has 253, `shared/commonTest` 69 (run on JVM and on the iOS simulator) and `shared/androidHostTest` 1 (the new parity test), so 322 + 1. `app/src/androidTest` stays at 240.

```bash
./gradlew :shared:testAndroidHostTest        # commonTest + androidHostTest on the JVM
./gradlew :shared:iosSimulatorArm64Test      # commonTest on the iOS simulator
./gradlew :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin :app:assembleDebug
```

**Release gates.** Before a Play release: `./gradlew :app:testDebugUnitTest :shared:testAndroidHostTest :app:bundleRelease`, plus the full device suite: `firebase emulators:start` (Auth 9099, Firestore 8080), then `./gradlew :app:connectedDebugAndroidTest` on the emulator, which runs all of `app/src/androidTest`, including the 13 `*RulesTest` classes (see `docs/GOOGLE_PLAY_LAUNCH.md`). Before an App Store release, run the same set and also `./gradlew :shared:iosSimulatorArm64Test`. The full device suite runs only at these release gates. It does not run after each rules or code change: then run only the affected test classes (and for a rules change, the affected `*RulesTest` classes before deploying the rules). Don't make `:app:testDebugUnitTest` depend on the shared tests: targeted `--tests <AppClass>` runs would then fail with "No tests found" in `:shared`.

## Phase 2 log (2026-11-05): pure data layer and platform shims in common

**What moved** (`git mv`, same packages, from `app/src/main/java` to `shared/src/commonMain/kotlin` unless noted):
- `data/sync/`: `OnlineOnly`, `PendingWrites`, `QueuedWrite`, `SyncStore` (with `KeyValueStore` and `InMemoryStore`). `ConnectivityMonitor.kt` went to `androidMain` as the actual.
- `data/firebase/SyncTracker.kt`, `MergedResults.kt`.
- `data/SplitwiseRepository.kt` (all of it was pure), `DefaultSplitwiseRepository.kt` (the fake), `PeopleLookup.kt`.
- `data/email/MailDomainChecker.kt`, `data/settings/AccountSettings.kt`.
- `dialable()` left `data/contacts/DeviceContacts.kt` for `shared/.../data/contacts/Dialable.kt`, because `PeopleLookup` needs it. The contact reading and `filterContacts` (`java.text.Normalizer`/`Collator`) stay in `:app`.
- Not moved: `ui/main/PaymentCheck.kt` `ConfirmedPayments`. It stores a `StringSet`, and `KeyValueStore` holds strings, so switching would change the stored format.

**JVM APIs replaced in common code:**

| Was | Now | Android behavior |
|---|---|---|
| `@Synchronized` / `synchronized(this)` (`PendingWrites`, `InMemoryStore`) | the class extends atomicfu `SynchronizedObject`, with `synchronized(this) { }` around the same bodies | On the JVM `SynchronizedObject` is `Any` and `synchronized` is `kotlin.synchronized`, so the bytecode does the same `monitorenter` on `this` |
| `ConcurrentHashMap` (`MailDomainChecker` cache) | `HashMap` guarded by a `SynchronizedObject` | same answers; the cache is still per process |
| `java.net.URI` (`JoinLinks.tokenFrom`) | private `parseUrl()`: scheme, host (no userinfo or port), path (no query or fragment). Like `URI`, it refuses whitespace, control characters and ``"<>\^`{|}`` | `JvmParityTest` (androidHostTest) diffs it against the old `URI` code over 41 links. Known difference: `URI.getPath` percent-decodes, `parseUrl` doesn't, so a `%41`-escaped token is now refused instead of decoded. |
| `URLEncoder.encode(domain, "UTF-8")` | `formEncode()` in `MailDomainChecker.kt` | `JvmParityTest` diffs it against `URLEncoder` |
| `System.currentTimeMillis()`, `UUID.randomUUID()` | `Clock.System.now().toEpochMilliseconds()`, `Uuid.random()` (as in Phase 1) | same |
| `uppercase(Locale.ROOT)` | `uppercase()` | Kotlin's `uppercase()` is `Locale.ROOT` |
| `@JvmName`, `@Volatile` | `kotlin.jvm.JvmName`, `kotlin.concurrent.Volatile` | the same annotations on the JVM |

**expect/actual added (the Android actual is the old code verbatim):**
- `data/sync/ConnectivityMonitor.kt`: `expect class ConnectivityMonitor { val isOnline: StateFlow<Boolean> }`. The expect declares no constructor, so Android keeps `ConnectivityMonitor(context)`. The iOS actual has no arguments and uses `nw_path_monitor` (`platform.Network`) on the main queue. It reports online until the first path update, which comes right after start.
- `data/sync/`: `SharedPreferencesStore` (androidMain, moved out of `SyncStore.kt` unchanged). The iOS version is `UserDefaultsStore(suiteName)` (iosMain): use one suite per Android prefs file (`"settings"`, `"sync"`).
- `data/PeopleLookup.kt`:
  - `sha256Hex(text)`: `MessageDigest` + `"%02x"` on Android; `CC_SHA256` (`platform.CoreCrypto`) on iOS. Common test vectors: `+923001234567` and `""`.
  - `defaultCountry()`: `Locale.getDefault().country`; `NSLocale.currentLocale.countryCode`.
  - `nationalToE164(number, iso)`: the default of the still-injected `national` parameter. `PhoneNumberUtils.formatNumberToE164` on Android. **It returns null on iOS**, so national numbers ("0300 …") aren't read on iOS until Phase 5 passes PhoneNumberKit from Swift as `national` (numbers typed with `+` work).
- `data/Http.kt`: `expect suspend fun httpGet(url): String`. It throws on any failure, an HTTP status of 400 or more included, and uses 3 s timeouts. Android: the old `HttpURLConnection` code, blocking (`MailDomainChecker` still calls it in `withContext(Dispatchers.IO)`). iOS: `NSURLSession` `dataTask`, cancelled with the coroutine. It returns a plain `String`, not an `HttpResult`; Phase 3 adds `httpPostJson` beside it for `Push.notify`.

**Preferences through `KeyValueStore`** (no `SharedPreferences` in common code):
- `AppPreferences(store: KeyValueStore = InMemoryStore())` replaces `AppPreferences(prefs: SharedPreferences? = null)`. `MainActivity` passes `SharedPreferencesStore(settings)`.
- `PendingJoin(prefs: KeyValueStore)` (still in `ui/join`) gets the same store.
- The file names (`settings`, `sync`), the keys (`theme_mode`, `pending_join_token`, `lastSyncedAt:<uid>`, `queuedWrites:<uid>`) and the JSON are unchanged, so existing installs keep their data. `SharedPreferencesStore.put` does what the old code did: `putString`, or `remove` for null, then `apply()`.

**Visibility:** `PendingWrites`, `SyncStore`, `SyncTracker`, `MergedResults`, `onlineOnly`, `prepareGroup/Expense/Settlement/Reversal`, `sharedWith`, `isPlausibleEmail`, `dialable` and the fake's `set*ForTest`/`rejectPendingForTest` were `internal` and are now public, because `:app` (Firestore layer, androidTest) uses them. Phase 3 can make them `internal` again once their callers move.

**Gradle:**
- `shared` commonMain adds `kotlinx-serialization-json` (1.7.3, the app's), `api(kotlinx-coroutines-core)` (1.10.2, the app's) and `atomicfu` 0.33.0. commonTest adds `kotlinx-coroutines-test`.
- **Android release runtime classpath:** only `org.jetbrains.kotlinx:atomicfu(-jvm):0.33.0` is new. Nothing in the compiled classes references it, since the locks compile to plain monitors. Everything else is unchanged (diffed `:app:dependencies --configuration releaseRuntimeClasspath`), and `:app:assembleRelease` (R8) is green.

**Gotchas:**
- `Dispatchers.IO` compiles in commonMain with `import kotlinx.coroutines.IO`, because android + iOS share coroutines' `concurrent` source set.
- `actual class` may add constructors the `expect class` doesn't declare. That is how `ConnectivityMonitor(context)` stays Android-only.
- On the JVM, `synchronized(lock) { … return }` inside an expression-bodied function doesn't compile. Use a block body.
- The JUnit→kotlin.test port moved the assert messages from first to last with a small script (20 calls). Two `assertEquals(a, b,)` with a trailing comma looked like 3-argument calls and had to be excluded by hand.

**Tests** (`@Test` methods):
- Before: `app/src/test` had 253, `shared/commonTest` 69 and `shared/androidHostTest` 1.
- After: `app/src/test` has 146, `shared/commonTest` 177 and `shared/androidHostTest` 3.
- 107 moved, and 3 are new: `formEncode_isUrlEncoderUtf8` (common), and `JvmParityTest` × 2 (host).
- `app/src/androidTest` stays at 240, and `app/src/testDebug` (`DemoDataTest`) at 1.
- `ListenerHelpersTest` and `ContactSearchTest` stay in `:app`: half of each tests code that hasn't moved (`normalizeInviteEmails`/`groupInvitation`, `filterContacts`).
- `AccountSettingsTest` stays too, since it checks `theme_mode` through a fake `SharedPreferences`.

## Phase 3 log (2026-11-05): the Firebase layer on GitLive

**What moved** (`git mv` in a move-only commit, same packages, then ported): `data/firebase/**` (the six sources, `LedgerListeners`, `IdempotentCreate`, `PasswordErrors`, `dto/**`) and `data/FirestoreSplitwiseRepository.kt` to `shared/src/commonMain`, on GitLive `firebase-auth`/`firebase-firestore` 2.7.0 (`api` deps, since the app builds the repository). `DtoMappersTest` (29) and `ListenerHelpersTest` (4) moved to `commonTest` (kotlin.test, messages last).
- **Not moved: `di/AppContainer.kt`.** It is the Android composition root (Context, BuildConfig, `CredentialManagerGoogleIdTokenProvider`, `Push`, `ConnectivityMonitor(context)`), so it stays in `:app`. Its emulator wiring moved to common `di/FirebaseEmulators.kt`: `useFirebaseEmulators(auth, firestore)` plus `expect val emulatorHost` ("10.0.2.2" / "localhost"). Its auth and firestore parameters are now GitLive's `Firebase.auth` / `Firebase.firestore` (wrappers of the same `getInstance()` objects); `Push` gets `auth.android` / `firestore.android`.
- `GroupDto`, `WriteBatch.eraseAccount` and `passwordChangeError` are public now, because the androidTest rules suites call them.

**How the GitLive port maps the old calls:**

| Was (Android SDK) | Now (GitLive, common) |
|---|---|
| `doc.data`, `getData(ESTIMATE)`, `getString`, `getBoolean` | `doc.fieldMap(behavior)` plus the existing `string()` / `field<T>()` readers. `fieldMap` is the spike's expect: Android = `getData()` unchanged, with `Timestamp` wrapped; iOS = `dataWithServerTimestampBehavior`, with NSNumber → Long/Double/Boolean by `objCType`. `millis()` reads GitLive's `Timestamp` (`seconds * 1000 + nanos / 1e6`, which is `toDate().time`). |
| `whereEqualTo` / `whereArrayContains` | `where { f equalTo v }` / `where { f contains v }`. On Android these are `where(Filter.equalTo / arrayContains)`, which is what the old calls do. |
| `batch.update(ref, field, value[, field, value])`, `ref.update(field, value)` | `update(ref, mapOf(...))` (same top-level field paths) |
| `set(ref, map, SetOptions.merge())` | `set(ref, map, merge = true)` |
| `FieldValue.serverTimestamp()` / `delete()` | `FieldValue.serverTimestamp` / `delete` (properties) |
| `runTransaction { tx -> }.await()` | `runTransaction { get(ref); update(ref, map); set(ref, map) }` |
| `task.await()` | The suspend call itself. GitLive on Android awaits the same Task, so the exceptions are the same SDK classes (GitLive's exception types are typealiases on Android). |
| `addSnapshotListener(MetadataChanges.INCLUDE)` + `ListenerRegistration.remove()` | One `snapshots(includeMetadataChanges = true).collect` job per `LiveQuery` on `Dispatchers.Main`, removed with `Job.cancel()`. The error branch is a `catch (FirebaseFirestoreException)` with the same `PERMISSION_DENIED` / `UNAVAILABLE` / `dropOnDenied` handling. |
| `AuthStateListener` | `auth.authStateChanged.collect(::handleAuthState)` in the repository's Main.immediate scope, cancelled in `close()` |
| `Handler(Looper.getMainLooper()).post` | `appScope.launch(Dispatchers.Main)` |
| `android.util.Log` | `expect fun log(level, tag, message, error)`. Android: `Log.i/w/e`, the 2-argument form when there is no error. iOS: `println`. |
| `UserProfileChangeRequest(displayName)` | `updateProfile(displayName, photoUrl = photoURL)`: GitLive always sets the photo too, and null would clear it. |
| `auth.signOut()` | `runBlocking { auth.signOut() }`: GitLive made it `suspend`, but both SDKs sign out synchronously. |
| `e.localizedMessage` | `e.message` (Firebase exceptions don't override `getLocalizedMessage`) |
| `GoogleAuthProvider.PROVIDER_ID` / `EmailAuthProvider.PROVIDER_ID` | `"google.com"` / `"password"` |
| `FirebaseAuthWeakPasswordException.reason` | `expect val reason`. Android: `getReason()`. iOS: null, so the generic "too weak" text shows. |
| `metadata.lastSignInTimestamp` | `expect val lastSignInMillis`. **GitLive's iOS `metaData.lastSignInTime` is in seconds since 2001** (`timeIntervalSinceReferenceDate`); Android's is millis since 1970. The iOS actual reads `lastSignInDate.timeIntervalSince1970 * 1000`. |
| `System.currentTimeMillis()` | `Clock.System.now().toEpochMilliseconds()` |

**Push:** the repository talks to a common `notifications/PushNotifier` (`register`, `unregister`, `confirmed(write)`, `expenseChanged`, `memberAdded`). The Android `Push` implements it by calling the `RelayEvent` factories in `PushModel.kt`, which stays in `:app`. iOS passes no notifier until Phase 6. `httpPostJson` was not added: `Push.notify` stays in `:app` with its `HttpURLConnection`, so nothing needs it yet. Add it with the iOS relay call in Phase 6.

**Dependency bumps forced by GitLive** (`:app:dependencies --configuration releaseRuntimeClasspath`, before → after):
- Firebase BoM 33.10.0 → 34.18.0:
  - firebase-auth 23.2.0 → 24.2.0, firestore 25.1.2 → 26.6.0, messaging 24.1.0 → 25.1.2, installations 18.0.0 → 19.1.2, installations-interop 17.1.1 → 17.3.0.
  - common 21.0.0 → 22.2.0, components 18.0.0 → 19.0.0, annotations 16.2.0 → 17.0.0, protolite-well-known-types 18.0.0 → 18.0.1.
  - `firebase-common-ktx` is gone: BoM 34 dropped KTX. Nothing imported `com.google.firebase.ktx`. Only the generated baseline profiles list `FirebaseCommonLegacyRegistrar`, which is harmless.
- play-services-base/basement 18.5.0 → 18.9.0, -tasks 18.2.0 → 18.4.0, -cloud-messaging 17.2.0 → 17.4.0; protobuf-javalite 3.25.1 → 3.25.5.
- kotlinx-serialization (bom, core, json) 1.7.3 → 1.9.0.
- New:
  - the GitLive artifacts (`dev.gitlive:firebase-{app,auth,common,common-internal,firestore}` 2.7.0, plus `-android`);
  - `androidx.datastore:*` 1.1.7 and `kotlin-parcelize-runtime` / `kotlin-android-extensions-runtime` 1.9.22 (from firebase-common 22);
  - `com.google.re2j:re2j` 1.6 (from firestore 26).

**iOS app:**
- `project.yml` has the `Firebase` SwiftPM package back (11.8.x; `Package.resolved` still pins 11.8.1), with FirebaseAuth and FirebaseFirestore.
- `iosApp/iosApp/FirebaseSetup.swift` configures Firebase from `iOSApp.init`. **Debug only:** emulator options without a plist, for project `splitwise-9d8c08` (the Android app's), so both apps see the same emulator data. Release has no Firebase config until Phase 5 brings the real `GoogleService-Info.plist`.

**iOS tests and Firebase:** GitLive's cinterop klibs carry `linkerOpts=-framework FirebaseAuth|FirebaseCore|FirebaseFirestore|FirebaseFirestoreInternal`. With GitLive in commonMain, the test executable failed with `framework 'FirebaseCore' not found`. The test binary now links iosApp's own Debug simulator build:
- `packFirebaseForIosTests` packs `iosApp/build/DerivedData/Build/Products/Debug-iphonesimulator/*.o` into one static archive, named as the three frameworks. (SwiftPM builds FirebaseAuth, FirebaseCore, FirebaseFirestore and their dependencies as plain objects.)
- The link adds `-F` to the products folder, where FirebaseFirestoreInternal, absl, grpc, grpcpp and openssl_grpc are real static frameworks. It also adds the Swift libs, `-lc++ -lz -lsqlite3`, Security and SystemConfiguration.
- **Build the iOS app once before `:shared:iosSimulatorArm64Test`.** Otherwise the task fails with a message saying so.
- The DTO tests then run on iOS against the real FIRTimestamp and FIRFieldValue.

**Verified:**
- JVM: `:app:testDebugUnitTest` 114 (113 + DemoDataTest), `:shared:testAndroidHostTest` 213. iOS: `:shared:iosSimulatorArm64Test` 210, including DtoMappersTest 29 and ListenerHelpersTest 4. `:app:compileDebugAndroidTestKotlin` is green.
- **Device gate:** `:app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=com.example.splitwise.data` on emulator-5554, against the local Auth/Firestore emulators: 21 suites, 95 tests, 0 failures. They now run the GitLive-backed repository and the `eraseAccount` batch on Android.
- **iOS smoke** (iPhone 17, iOS 26.5, Debug build, same local emulators): `xcrun simctl launch --console-pty booted app.oweorbit.ios -firebaseSmoke demo@test.dev demo1234` runs `shared/src/iosMain/.../debug/FirebaseSmoke.kt` and prints `SMOKE` lines. It:
  - signed in as the seeded demo user (`tools/seed_test_accounts.py`);
  - synced from the server (`Synced(fromCache=false)`, 159 members);
  - created a group with a guest (batch + serverTimestamp + group event) and an expense (`createOnce`), and got both back through the listeners (`1000 [600, 400] v1`, `createdAt` set);
  - edited the expense in a transaction (v2) and read its revision (`2 EDITED 'Smoke dinner'`);
  - saw the GROUP_CREATED event;
  - got a correct `lastSignInAt` (millis) from `securityInfo()`;
  - signed out.

  At launch, a stale session left by the Phase 0 spike logged "client is offline" and fell back to the Auth profile, as Android does.

**Gotchas:**
- GitLive's Android constructors (`FirebaseAuth(native)`, `FirebaseFirestore(native)`, `DocumentSnapshot(native)`) are `internal`. Use `Firebase.auth` / `Firebase.firestore` (the same singletons) or GitLive queries.
- `Query.where { }` is a member. The `dev.gitlive.firebase.firestore.where` extension is the deprecated `where(field, equalTo = …)`.
- `NSDate.timeIntervalSince1970` is a category property: `import platform.Foundation.timeIntervalSince1970`.
- Snapshots now arrive one main-loop hop later (GitLive's callbackFlow). A cancelled job never sees a buffered snapshot (prompt cancellation), which matches `ListenerRegistration.remove()`.

**Open issues:**
- `FirebaseSetup.swift` and the `iOSApp.init` call were in neither agent's owned list. Phase 5 replaces the Debug options with the real plist.
- On iOS, `FirebaseAuthWeakPasswordException.reason` is null, so the generic message shows. Map GitLive's iOS NSError userInfo if the exact reason matters.
- Push on iOS (APNs/FCM, and `httpPostJson` for the relay) is Phase 6.
- `GroupDto`, `eraseAccount` and `passwordChangeError` became public only for androidTest. The Phase 2 `internal → public` list could shrink once `:app` no longer needs them.

**Tests** (`@Test` methods):
- Before: `app/src/test` 146, `shared/commonTest` 177, `shared/androidHostTest` 3, `app/src/androidTest` 240, `app/src/testDebug` 1.
- After: `app/src/test` 113, `shared/commonTest` 210, `shared/androidHostTest` 3, `app/src/androidTest` 240, `app/src/testDebug` 1.
- 33 moved, none lost.

## Phase 4 log, step A (2026-11-05): Compose Multiplatform stack and shared resources

The UI code still lives in `:app`; it now reads every string, drawable and font through the shared module's `Res`.

**Gradle:**
- `shared` commonMain adds, from the version matrix: `foundation`, `ui`, `material3` (1.9.0), `material-icons-extended` (1.7.3), `lifecycle-viewmodel-compose`, `lifecycle-runtime-compose`, `lifecycle-viewmodel-navigation3` (2.10.0, new catalog key `cmp-lifecycle-viewmodel-navigation3`), `navigation3-ui` (1.1.1) and `haze`. `components-resources` is `api`, so `:app` compiles against `Res` and `stringResource`. iosMain no longer lists foundation/ui/material3.
- `android { androidResources { enable = true } }` packs `composeResources` into the AAR's assets (`assets/composeResources/com.example.splitwise.resources/…` in the APK).
- `compose.resources { publicResClass = true; packageOfResClass = "com.example.splitwise.resources" }`.
- App catalog: `nav3Core` 1.0.1 → 1.1.1, the version CMP navigation3 1.1.1 resolves to. The Compose BOM is unchanged.
- **Android release runtime classpath** (diffed `:app:dependencies --configuration releaseRuntimeClasspath`):
  - `androidx.navigation3:navigation3-runtime`/`-ui` 1.0.1 → 1.1.1. The app's `Navigation.kt` and `ShellNavState` compile unchanged.
  - New jars: `org.jetbrains.compose.components:components-resources-android:1.10.3`, and `org.jetbrains.compose.ui:ui-backhandler-android:1.9.1` (a 4 KB AAR that CMP navigation3 pulls in).
  - Every other new or bumped `org.jetbrains.*` entry (lifecycle 2.10.0, material3 1.9.0, icons 1.7.3, foundation/ui 1.10.3, …) is a Gradle-metadata redirect to the androidx artifact. Those androidx versions are unchanged, because the BOM still picks them.

**What moved** (`git mv`, in a move-only commit):
- All 27 `app/src/main/res/values/strings*.xml` → `shared/src/commonMain/composeResources/values/`.
- `drawable-nodpi/*` → `drawable/`, `drawable-night-nodpi/*` → `drawable-dark/`, `drawable-xxxhdpi/ic_google_g.webp` → `drawable-xxxhdpi/`, and `font/figtree_*.ttf` → `font/`.

**Still in `app/res`** (only what Android reads itself):
- Launcher mipmaps, `ic_launcher_foreground.xml`, `splash_mark.xml`, `themes.xml` (+ `values-v31`) and `xml/` backup rules.
- `brand_mark.xml`: launcher, splash and the notification small icon (`Push.kt`). A copy is in `composeResources/drawable` for the auth screen.
- `values/colors.xml`: `ink`, the window and splash background. It used to sit in `strings_metro_auth.xml`.
- `values/strings.xml`: `app_name` (the manifest, `Push.kt`) and the six `notif_channel_*` strings (`PushModel.PushChannel` → `Push.kt`). `app_name` is also in `composeResources`, so keep the two copies in step.

**Escapes** (gap 2), converted once in the files:
- `\'` → `'` (80 lines), `\"` → `"` (6 lines) and `%%` → `%` (`ecomp_percent_left/over`, now `"%: %1$s left"`, which shows the same as before).
- The plural `expense_delete_impact` used a bare `%d`. CMP only fills `%N$s`/`%N$d` (`replaceWithArgs`, regex `%(\d+)\$[ds]`), so it is now `%1$d`.
- Guard: `ComposeResourcesEscapesTest` (androidHostTest) fails if a values file contains `\'`, `\"`, `%%`, `%s` or `%d`.

**Code (scripted, then reviewed by hand):**
- `R.string/plurals/drawable/font.x` → `Res.*.x`, with one import per accessor.
- `androidx.compose.ui.res.stringResource`/`pluralStringResource`/`painterResource` → `org.jetbrains.compose.resources.*`.
- `@StringRes Int` → `StringResource` (and the `Int`-typed holders: state, `HubRow`, `TypeChip`, `ExpenseField.label`, …). `@DrawableRes` → `DrawableResource`.
- `LocalResources.getString` inside coroutines → the suspend `getString`/`getPluralString`. Outside coroutines (click handlers), they are hoisted with `stringResource`.
- `Resources.placeOf()` → `@Composable placeOf()` + `suspend loadPlaceOf()` (SettleAll's save).
- `joinShareText(context, …)` → `suspend joinShareText(…)`.
- `Toast.makeText(app, R.string…)` → the text is resolved before the deletion starts.
- `theme/Type.kt`: `Figtree` and `Typography` are `@Composable` getters (CMP's `Font(resource)` is composable), with `remember(figtree)`.
- `RelayEvent` (pure, sent by the data layer) moved to `shared/commonMain/.../notifications/RelayEvent.kt`. `PushChannel`/`PushMessage`/`DeepLinks` stay in `:app` until the nav keys move.
- androidTest `str()` helpers read `Res` (`runBlocking { getString(id, *args) }`). `AuthViewModelTest` compares `StringResource`s (equality is by id).

**Runtime behavior (Android), checked in the CMP 1.10.3 bytecode:**
- `stringResource`/`painterResource` load **blocking** on Android (`ResourceState.blocking`, `runBlocking`), so the first frame already has its text and images, as before.
- The suspend `getString` caches each string in an `AsyncCache` (a `LAZY` `async`). Its first load of a string **dispatches once** on the caller's dispatcher (Compose's `AndroidUiDispatcher` posts). A side effect that can end the coroutine's scope (navigation, closing a dialog) must therefore not run *before* `getString`:
  - `JoinGroupPrompt` resolves "Joined …" before `onOpenGroup`.
  - Snackbar texts in `rememberShareJoinLink`, `rememberDeleteInvite`, the invitations list and `GroupMemberDialogs` are hoisted.
  - The rest only set local state, or run in the shell scope.
- Images: CMP only downscales a raster (`inDensity > inTargetDensity`), and unqualified `drawable/` counts as mdpi. That matches `drawable-nodpi` on any real device. The xxxhdpi Google G is downscaled as before.
- `drawable-dark` follows `isSystemInDarkTheme()`, as `drawable-night` followed the Activity configuration: both use the **system** dark mode, not the in-app theme setting (unchanged).
- **Same text:** `aapt2 dump resources` of the pre-move debug APK vs the generated `.cvr` files, all 671 strings + 7 plurals. Each was rendered the way its runtime renders it (Android `String.format` vs CMP `replaceWithArgs`) with the same arguments: all equal. The `app/res` copies are byte-identical in the new APK.

**Locale digits in counts:** Android's `getString(id, n)` formats `%d` with `String.format(configLocale, …)`, so an `ar`/`fa`/`bn` device shows native digits. CMP inserts `n.toString()` (ASCII). Every `%N$d` argument (5 strings: `auth_verify_resend_cooldown`, `contacts_add_count`, `ecomp_char_count`, `pay_char_count`, `picker_selected_count`; 7 plurals) is therefore passed as `Formatters.count(n)` (`String.format(Locale.getDefault(), "%d", n)`), and plurals keep `n` as the quantity. 17 call sites. **New `%N$d` strings need the same**; nothing enforces it. When the UI moves to commonMain, `count` needs an iOS actual (`NSNumberFormatter`, no grouping).

**Not done in step A (needs files owned elsewhere):**
- `GoogleIdTokenProvider` → common without `Context`: the app-scoped instance is built in `di/AppContainer.kt` (Phase 3's file) with no Activity in reach. Planned shape: `MainActivity` builds `CredentialManagerGoogleIdTokenProvider(this)` and provides it to `MainNavigation`/`LocalGoogleIdTokenProvider`, and `AppContainer` drops the property.
- `Push.kt` still reads `R.string.app_name`, `R.string.notif_channel_*` and `R.drawable.brand_mark`, which is why those stay in `app/res`.

**Tests** (`@Test` methods): `app/src/test` 146 → 147 (`FormattersTest.count_usesTheLocaleDigits`), `app/src/testDebug` 1 and `app/src/androidTest` 240 unchanged. `shared/commonTest` is 177 (also run on the iOS simulator), and `shared/androidHostTest` goes 3 → 4 with the guard.

**On the emulator** (Medium_Phone, API 36, gesture navigation; debug APK with the locale-digit fix):
- 51/51 pass: `AuthNavigationTest`, `AuthScreenTest`, `StateViewsTest`, `OfflineUiTest`, `DeleteAccountFlowTest`, `AppShellTest` (incl. `eachTabKeepsItsOwnBackStack`, `systemBack_atNonOverviewRoot_returnsToOverview`, `groupRow_opensGroupDetail_andBackReturnsToList`) and `ExpenseA11yTest`. The shell's back handling on navigation3 1.1.1 is covered by `AppShellTest` (Espresso back → `OnBackPressedDispatcher`).
- By hand on the auth `NavDisplay`: a full left-edge swipe (predictive back) pops Reset password → Sign in, a 40 px swipe cancels and stays, the back key pops, and back at the root leaves the app. Texts with apostrophes ("Don't have an account?", "we'll send you a link") render unescaped.
- **Not done:** the full 152-test `ui` package and `ScreenshotSuiteTest`. The host was memory-starved (a ~10 GB VM plus the emulator, 13 of 14 GB swap in use): tests ran ~1/min, one `ExpenseA11yTest` case timed out on an Activity lifecycle wait (it passed on the rerun), and after that the whole device ANR'd (system, Settings, GMS), even after an emulator restart. So the shell's predictive-back gesture was not checked by hand. Before merging, on an idle host: `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=com.example.splitwise.ui`, then `tools/screenshots.sh phase4a` here and `tools/screenshots.sh base` on `4386ff7`. Compare the two folders, not the stale `docs/screenshots/2026-10-29`, which predates the account deletion and tab changes.

## Phase 4 log, step B (2026-11-05): platform seams, UI still in `:app`

The UI code is still in `:app`, but it no longer calls Android or the JVM for anything the seams below cover. Each seam is in `shared`: an `expect` or an interface in commonMain, the Android actual is the app's code moved as it was, and the iOS actual is real (UIKit/Foundation/Contacts/UserNotifications).

**What moved** (`git mv` in a move-only commit, then edited):
- `ui/format/Formatters.kt` → `shared/androidMain/.../Formatters.android.kt` (the actual). The `expect object Formatters` is in commonMain.
- `data/contacts/DeviceContacts.kt` → commonMain (`DeviceContact`, `filterContacts`). The ContentResolver loader went to androidMain unchanged.
- `notifications/PushModel.kt` → commonMain (`PushMessage.parse`, `DeepLinks`, `ShellNavState.open`).
  - `PushChannel` keeps only its `id`. The Android string resources moved to the extension properties `label` and `description` in `:app` `notifications/PushChannels.kt`, so `Push.kt` compiles unchanged.
- `NavigationKeys.kt` and `ui/main/ShellNavState.kt` (`ShellNavState`, `TopLevelTab`) → commonMain, because `DeepLinks` and `open` need them.
  - `rememberShellNavState()` stays in `:app` (a new `ui/main/ShellNavState.kt`, so the class is still `ShellNavStateKt`). It uses the reflective `rememberNavBackStack(vararg)`, which iOS doesn't have. It moves once every key is registered in one `SavedStateConfiguration`.
- `data/auth/GoogleIdTokenProvider.kt` → commonMain.
- Tests: `FormattersTest`, `ContactSearchTest`, `PushModelTest` and `ShellNavStateTest` → commonTest (kotlin.test, with the JUnit assert messages moved last).

**Seams** (all in `shared`; the package is the same as the code that uses them):

| Seam | Android actual | iOS actual |
|---|---|---|
| `ui/format/Formatters` (`expect object`): `money`, `count`, `plainAmount`, `shortDate`, `monthAndDay`, `monthYear`, `dateTime`, plus `percent` and `currencyName`. Also `defaultLocale()`, and `decimalSeparator(locale)` (common, from `numberSymbols`). | The old object. `percent` is the composer's `NumberFormat.getNumberInstance(locale).format(BigDecimal.valueOf(bp, 2).stripTrailingZeros())`, and `currencyName` is `Currency.getInstance(code).displayName` | `NSNumberFormatter` with an exact `NSDecimalNumber(mantissa, exponent)` (no Double). `NSDateFormatter`, where `shortDate` uses the `"MMMd"` skeleton (`setLocalizedDateFormatFromTemplate`) instead of the Android pattern surgery. `NSLocale.displayNameForKey(NSLocaleCurrencyCode)` |
| `ui/expense/composer/PickerDates.kt`: `localDateAsUtc`, `utcDateAsLocal`, `sameDay`, `thisTimeYesterday` | The `Calendar` code from `ComposerSections.kt` (kotlinx-datetime's JVM side needs `java.time`, and minSdk is 24) | kotlinx-datetime |
| `ui/platform/Platform.kt`: `PlatformActions` through `LocalPlatformActions`, a `compositionLocalWithComputedDefaultOf`, so screens and UI tests get it without a provider: `share`, `openUrl`, `email`/`sms`/`whatsApp` (false when there's no app: the caller shares instead), `openAppSettings`, `openNotificationSettings`, `hasLanguageSettings`/`openLanguageSettings`, `notificationsEnabled(callback)`, `showToast` | `AndroidPlatformActions(LocalContext)`: the Intents from `JoinGroup`, `GroupContactsInvite`, `AccountSubScreens`, `ContactPicker` and `NotificationPermission`, word for word. `notificationsEnabled` calls back before it returns. The toast uses the application context. | `UIActivityViewController` (with a popover anchor for iPad), `UIApplication.openURL` (`mailto:`, `sms:/open?addresses=…`, `wa.me`; if the URL doesn't open, the share sheet takes over), `UIApplicationOpenSettingsURLString`, `UIApplicationOpenNotificationSettingsURLString`. `UNUserNotificationCenter.getNotificationSettings`, called back on the main queue. A `UIAlertController` instead of a toast. `hasLanguageSettings = false` (one language). |
| `BackHandler` | `androidx.activity.compose.BackHandler` | CMP `androidx.compose.ui.backhandler.BackHandler` |
| `SystemBarStyle(lightIcons)`: `AuthBackdrop`'s `LightSystemBarIcons` and `FullScreenDialog`'s window code | In a `Dialog`: the old `SideEffect` on its window. Otherwise: the old `DisposableEffect` on the Activity window, restored on leave. | `UIApplication.setStatusBarStyle` (deprecated). See open issues. |
| `dynamicColorScheme(dark)` (`Theme.kt`) | Android 12+ `dynamic*ColorScheme`, null below | null |
| `rememberNotificationPermission()`: `granted` + `request()` | null below Android 13. Otherwise `areNotificationsEnabled()` (read live, as before) and the `RequestPermission` launcher | `requestAuthorization(alert, badge, sound)`; `granted` is snapshot state, filled in asynchronously |
| `rememberStringSetStore(key)` (`ConfirmedPayments`) | The same `"settings"` SharedPreferences `getStringSet`/`putStringSet("confirmed_payments")`, so existing data is read as it is and nothing migrates | An `NSUserDefaults(suiteName = "settings")` string array |
| `ui/contacts/DeviceContactsAccess.kt`: `ContactsAccess`, `DeviceContactsState`, `rememberDeviceContacts()`, `phoneForDisplay()` | The `ContactPicker` permission flow + `loadDeviceContacts(context)`, unchanged. `PhoneNumberUtils.formatNumber` + `BidiFormatter` | `CNContactStore`: authorization status (a denial shows "open Settings" at once, since iOS can tell it apart from "not asked"), `requestAccessForEntityType`, `enumerateContacts` on `Dispatchers.IO`, sorted with `localizedCompare`. The same rows as Android: one per (contact, email), else the first phone. `phoneForDisplay` adds the RLM/LRE…PDF/RLM wrap that `BidiFormatter` adds in an RTL locale, without grouping (PhoneNumberKit comes in Phase 5). |
| `data/contacts` `fold()` (search) | `Normalizer` NFD | `decomposedStringWithCanonicalMapping`; then both strip `\p{Mn}` and lowercase |
| `ui/main/Glass.kt`: `GlassBackdrop`, `GlassLayer`, `rememberGlassBackdrop()`, `Modifier.layerBackdrop`, `emptyGlassBackdrop()`, `glassBlurs`, `Modifier.drawGlass(...)`. `liquidGlass` (surface, rim, press swell) stays common in `GlassChrome.kt`; only the backdrop drawing is behind the seam. | `typealias`es to Kyant's `Backdrop`/`LayerBackdrop`, and the old `drawBackdrop(vibrancy, blur 4dp, lens 16/32dp, Hue tint + surface)` call | haze: `hazeSource` on the content; `hazeEffect` (8dp blur over the page colour) clipped to the shape, under the same tint and surface. No lens (an approximation, as decided). |
| `GoogleIdTokenProvider.getIdToken()` (no `Context`) | `CredentialManagerGoogleIdTokenProvider(activity)`, built by `MainActivity`. It is passed to `MainNavigation` and provided as `LocalGoogleIdTokenProvider` (whose default now answers NotConfigured, not a real picker). | `NotConfiguredGoogleIdTokenProvider` until the Phase 5 Swift bridge |

**Other call-site changes:**
- `java.util.Locale` in UI signatures → `PlatformLocale`, and `Locale.getDefault()` → `defaultLocale()`. Both are `typealias`/same call on Android, so the app's unit tests still pass `Locale.US`.
- `ComposerState`: the two `BigDecimal` uses are now integer arithmetic. The PERCENT regex caps input at 3 whole digits and 2 decimals, so it's exact. `percentParsingAndText_matchBigDecimal` (app unit test) diffs both directions against the old BigDecimal code.
- `NotificationPermissionPrompt(repository, askedBefore, onAsked)`: `MainActivity` reads and writes the same `notifications_asked` boolean in `"settings"`.
- `AccountSubScreens` "last sign-in": `DateFormat.getDateTimeInstance(MEDIUM, SHORT)` → `Formatters.dateTime`. The same formatter with `Locale.getDefault()` instead of `Locale.getDefault(FORMAT)`, which Android sets to the same locale.
- `ExpenseComposerScreen`: three nav-key properties are read into locals, because smart casts don't cross modules.
- `backdrop` moved from `:app` to `shared` androidMain (`api`, because `GlassBackdrop` is its type). androidMain also lists `core-ktx` and `activity-compose`, at the app's versions. **The release runtime classpath is unchanged**, apart from the step A changes.

**Platform differences the common `FormattersTest` allows for** (it checks what both platforms must produce):
- iOS's `dateTime` reads "Oct 20, 2026 at 6:37 PM" where Android has ", ". The test checks the date, time and AM/PM parts.
- `shortDate` in the same year is the `MMMd` skeleton on iOS ("20. Okt." in de) but the stripped MEDIUM pattern on Android. The test checks the day, no year and no dangling punctuation.
- `dateTime_usesDefaultTimeZone` needs `TimeZone.setDefault`, so it moved to androidHostTest as `FormattersJvmTest`. The common tests build their timestamps in the device zone with kotlinx-datetime, instead of forcing UTC.
- `usesDefaultLocale` compares with `defaultLocale()` explicitly; iOS can't set the default locale.
- Exact huge amounts (2^53+1 cents), ar-SA round trips through `MoneyParser`, and fa-IR digits in `count` pass on both.

**Gotchas:**
- UIKit category members are extensions in Kotlin/Native, so they need their own import: `popoverPresentationController`, `setStatusBarStyle` and `statusBarStyle` are in `platform.UIKit`.
- `compositionLocalWithComputedDefaultOf { … LocalContext.currentValue }` gives a CompositionLocal whose default depends on another one. That's why no test had to add a provider.
- A local `val yesterday = remember { yesterday() }` doesn't resolve (the local shadows the function), so the seam is called `thisTimeYesterday()`.
- `expect class GlassLayer : GlassBackdrop` can be actualized by `typealias GlassLayer = LayerBackdrop`, because the supertypes match through the `GlassBackdrop = Backdrop` alias.

**Open issues / integrator:**
- `di/AppContainer.kt` still builds `CredentialManagerGoogleIdTokenProvider()` for its `googleIdTokenProvider` property, which nothing reads now. A no-argument factory function of that name, in `CredentialManagerGoogleIdTokenProvider.kt`, keeps it compiling and returns a NotConfigured provider. It is `@Deprecated` (WARNING), so every call shows in the build log; it can't be renamed until `di/**` is editable. When merging Phase 3, delete the property from `AppContainer` (both containers), then the factory.
- iOS status bar: `setStatusBarStyle` only takes effect with `UIViewControllerBasedStatusBarAppearance = NO` in the Info.plist (`iosApp/project.yml`, owned elsewhere). Alternatively, Phase 5's Swift host overrides `preferredStatusBarStyle`.
- iOS needs `NSContactsUsageDescription` in the Info.plist before the picker asks for access (Phase 6 checks it on a device).
- The release baseline profile names `ShellNavStateKt`, `NavigationKt` and others, and those classes are unchanged. Regenerate it with `:benchmark` before the next Play release anyway, since many UI classes moved.
- Left for step C (not platform seams, but JVM-only in common):
  - `System.currentTimeMillis()` (7 UI sites) → `Clock.System.now().toEpochMilliseconds()`.
  - `System.identityHashCode` (`LiquidPress`).
  - `Character.toChars`/`codePointAt` (`ContactPicker.initialsOf`).
  - `DialogProperties(decorFitsSystemWindows)` (`FullScreenDialog`), which is Android-only.
  - `rememberShellNavState` and its `SavedStateConfiguration`.

**Tests** (`@Test` methods):
- `app/src/test` 147 → 118: 30 moved to `shared`, and 1 is new (`percentParsingAndText_matchBigDecimal`).
- `shared/commonTest` 177 → 207: 29 moved in, and 1 is new (`PickerDatesTest`).
- `shared/androidHostTest` 4 → 5 (`FormattersJvmTest`).
- 330 → 330 + 2 new. `app/src/testDebug` 1 and `app/src/androidTest` 240 are unchanged.
- All pass: `:app:testDebugUnitTest` (119 with testDebug), `:shared:testAndroidHostTest` (212) and `:shared:iosSimulatorArm64Test` (207). `:app:compileDebugAndroidTestKotlin` is green.
- The iOS app builds (`xcodebuild build`, iPhone 17 / iOS 26.5). The release runtime classpath resolves the same 240 artifacts as step A (diffed `:app:dependencies --configuration releaseRuntimeClasspath`).
- Not run here: connected androidTests on a device. The ones to run before merging are `AppShellTest`, `DeleteAccountFlowTest`, `PeopleTest` and the contact-picker and composer UI tests.

## Phase 4 log, step C (2026-11-05): the UI in commonMain, the real app on iOS

**What moved** (`git mv` in a move-only commit, then edited; same packages): all of `ui/**` (with `SplitwiseViewModel` and `AuthViewModel`), `theme/**`, `Navigation.kt` and `notifications/NotificationPermission.kt` → `shared/src/commonMain`. `rememberShellNavState()` joined `ShellNavState` in `shared/.../ui/main/ShellNavState.kt` (the facade class is still `ShellNavStateKt`).

**Left in `:app`:** `MainActivity`, `SplitwiseApp`, debug `DemoDataActivity`, `CredentialManagerGoogleIdTokenProvider` (Credential Manager), `Push`/`PushService`/`PushChannels` (FCM, `R` strings) and the Firebase layer and `di/` (Phase 3's). `MainActivity` and `SplitwiseApp` are unchanged.

**Edits beyond the move:**
- **Nav3:** `NavKeys` (`NavigationKeys.kt`) is the one `SavedStateConfiguration`, with all 23 keys in its `polymorphic(NavKey::class)` module. The shell's stacks and the auth flow use `rememberNavBackStack(NavKeys, …)` on both platforms. On Android this replaces the reflective overload, which encodes each key with `NavKeySerializer` (class name + reflection). The configured one uses `PolymorphicSerializer(NavKey::class)` with the module. Both survive rotation and process death within one install, but the Bundle formats differ. An app update force-stops the package, so a Bundle saved by the old APK shouldn't reach the new one. This wasn't tested. `NavigationKeysTest` (common) round-trips every key through the module, with Json, because a `SavedState` is a `Bundle`, which host tests don't have.
- **JVM-only calls:**
  - `System.currentTimeMillis()` (7 sites) → `Clock.System.now().toEpochMilliseconds()`.
  - `Math.floorMod(h, n)` (`lineColorFor`, `AvatarBadge`) → `h.mod(n)`. Same result. `String.hashCode`/`Long.hashCode` are the same algorithm on K/N, so colours match across platforms.
  - `toSortedMap()` (`ComposerState`) → `entries.sortedBy { key }`.
  - `Character.toChars(codePointAt(0))` (`ContactPicker.initialsOf`) → the first char, or the surrogate pair when it is one.
  - `System.identityHashCode(this)` (`LiquidPress`) → `super.hashCode()`, which is Any's identity hash.
- **One new seam:** `edgeToEdgeDialogProperties()` (`ui/platform/Platform.kt`). Android: the old `DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)`. iOS: `usePlatformInsets = false, useSoftwareKeyboardInset = false`, because `FullScreenDialog` pads for the bars and the IME itself.
- **Visibility:** 23 `internal` declarations that `:app`'s unit and UI tests use are public now (`AuthTags`, `emailError`, `SwipeSettle`, `liquidSwell`, `TabBarMinimize`, `GlassSegmentedRow`, `AddPeopleScreen`, the `LiquidSelection` maths, …). The other 108 stay `internal`.
- **Gradle:** `:app` drops `implementation(libs.haze)`, which now comes through `:shared`. The release runtime classpath is still the same 240 artifacts as step B.
- **iOS root:** `MainViewController` hosts `MainNavigation` in `SplitwiseTheme`, the same root `MainActivity` composes, with `LocalAppPreferences` on `UserDefaultsStore("settings")` and `NotConfiguredGoogleIdTokenProvider`. It runs on the in-memory `DefaultSplitwiseRepository`, which starts signed in as Alex (`alex@example.com` / `secret123`). Phase 5 swaps in the Firebase repository and a real composition root. The SwiftUI host already `ignoresSafeArea()`, so `ComposeUIViewController` is full screen and the screens' `WindowInsets` code does the insets. There's no notification prompt and no deep links on iOS yet (Phase 5).

**Screenshots** (`docs/screenshots/ios-phase4/`, iPhone 17 / iOS 26.5, light mode): `1-sign-in` (after Sign out), `2-overview` (after signing in again), `3-groups`, `4-group-detail` (Trip to Tokyo), `5-expense-composer` (its FAB), `6-activity` and `7-account`. They were taken by a throwaway XCUITest bundle in a scratch Xcode project, which drives `app.oweorbit.ios` with `XCUIApplication(bundleIdentifier:)`. That leaves `iosApp/project.yml` alone. Compose's a11y tree is enough to drive it: tabs are `app.buttons["Overview"]`, the auth fields are `TextView`s with the `auth_email`/`auth_password` test tags as identifiers, and the FAB is labelled "Add expense…".

What they show: Figtree, every string (apostrophes, `&`, curly quotes, emoji), the Google G, the brand mark and the metro backdrop, Material icons, and the haze glass tab bar blurring the rows under it (`3-groups`, `6-activity`). The status-bar icons are dark on light pages and light on the auth backdrop, and nothing sits under the Dynamic Island or the home indicator. The search button's 4 pt right gutter (`2-overview`) comes from `TopAppBar` actions and isn't iOS-specific.

**Open issues:**
- Dark mode, the contact picker (`FullScreenDialog` on iOS), swipe-back on the shell and the keyboard were not checked on iOS. The simulator had a hardware keyboard, so `1-sign-in` → filled shows the card lifted without a visible keyboard.
- The glass on iOS is haze without the lens (as decided in step B). Compare it with Android side by side before release.
- The shell's `NavDisplay` back stacks on iOS: re-check the swipe-back gesture through `AppShell` (the spike only proved a 2-key stack).
- From step B, still open: the status bar style needs `UIViewControllerBasedStatusBarAppearance = NO`, `NSContactsUsageDescription` is missing, and `AppContainer.googleIdTokenProvider` should be dropped.

**Tests** (`@Test` methods): `app/src/test` 118, `app/src/testDebug` 1 and `app/src/androidTest` 240, all unchanged. `shared/commonTest` 207 → 208 (`NavigationKeysTest`), and `shared/androidHostTest` stays at 5. `:app:testDebugUnitTest` (119), `:shared:testAndroidHostTest` (213) and `:shared:iosSimulatorArm64Test` (208) are green. So are `:app:assembleDebug`, `:app:compileDebugAndroidTestKotlin` and the iOS `xcodebuild build`.

**Device UI suites** (emulator-5554, API 36, run with `am instrument` class by class after a restart for the qemu zombie leak): 95 tests in the 11 brief classes plus `SettlementFlowTest`. 92 pass and 3 fail, all 3 from before the port. `AppShellTest` 14/14 (`stateRestoration_keepsSelectedTabAndDetail` and `eachTabKeepsItsOwnBackStack` included), `ExpenseComposerTest` 17/17 (the 5 known failures and `edit_withReason_bumpsVersion` all passed this time), `AuthScreenTest` 13/13, `AccountScreensTest` 10/10, `SettlementFlowTest` 6/6 (`draft_survivesStateRestoration` included), the six a11y tours 18/18 (3 modes each), and `GroupsAndPeopleM4Test` 14/17.
- The 3 failures are `composer_createWithPersonGuestAndInvite_opensGroupDetail`, `composer_contactsButton_swapsFriendsForContacts_andSearchStillFindsFriends` and `hub_sendSentInvitationAgain_opensLetThemKnow`. They look for "On Splitwise" and "isn't on Splitwise yet", but `79872b4` ("prepare OweOrbit for Google Play") renamed those strings to OweOrbit before the port, and the test file hasn't changed since. `ios-port` already has the OweOrbit strings, so they fail there too (worked out from the code, not run). Open issue: update the expected text in the tests.
- `hub_oldCancelledInvite_showsItsStatus_andSwipesAway` timed out once on its swipe and passed twice when rerun on its own, so it's flaky.
- The Mac was swapping hard (about 14 of 15 GB swap in use) during the run. That gave system_server watchdog restarts, launcher ANRs and app "failed to complete startup" timeouts, which aborted whole runs or cascaded `Activity never becomes requested state "[DESTROYED]"` failures. Every test hit by those was rerun and passed.

## Wave 3 integration (2026-11-05): Phases 3 and 4 merged into `ios-port`

**Merge:**
- Phase 3 fast-forwarded onto `ios-port`, and Phase 4 merged on top of it.
- `shared/build.gradle.kts` conflicted: both sides are kept. GitLive and the CMP UI stack are in commonMain, and the iOS test-link task and `compose.resources` both stay.
- This log conflicted the same way: both phase logs are kept.

**Cleanup:**
- `AppContainer.googleIdTokenProvider` and the deprecated no-argument `CredentialManagerGoogleIdTokenProvider()` factory were deleted. `MainActivity` owns the provider.
- `GroupsAndPeopleM4Test` and `FindPeopleTest` now expect "On OweOrbit" / "isn't on OweOrbit yet", the text the app has shown since `79872b4`.

**Tests on the merged tree:**
- JVM: `:app:testDebugUnitTest` (86) and `:shared:testAndroidHostTest` (246) pass.
- iOS: `:shared:iosSimulatorArm64Test` passes 241 of 241. The iosApp simulator build succeeds with Firebase linked.
- Device, `package=com.example.splitwise.data`: 92 of 95 passed in the first run. The 3 failures (two 15 s listener timeouts and an auth-emulator "unexpected end of stream") passed 11 of 11 when `AccountDeletionRulesTest` and `ExpenseRevisionRulesTest` were rerun after an emulator restart (qemu zombies, 13.8 of 15 GB swap in use).
- Device, `package=com.example.splitwise.ui`: 149 of 152 passed (2 h 8 m under heavy swap).
  - The 5 old `ExpenseComposerTest` failures and the 3 stale-string tests now pass.
  - The 3 failures were `AuthNavigationTest.signIn_toCreateAccount_systemBackReturnsToSignIn` (window focus timeout), `SwipeActionsRowTest.fullSwipe_deletesAtOnce` and `GroupsAndPeopleM4Test.hub_oldCancelledInvite_showsItsStatus_andSwipesAway` (swipe timeouts). All 3 pass when rerun alone, so they are flaky under load.

**Open, carried forward:**
- Phase 5:
  - A common `SplitwiseRoot` shared by `MainActivity` and `MainViewController`.
  - The iOS Firebase repository and Release configuration.
  - `NSContactsUsageDescription`, plus `UIViewControllerBasedStatusBarAppearance = NO` in `project.yml`.
  - Generic iOS auth error text instead of the `e.message` fallbacks.
  - Delete `debug/FirebaseSmoke.kt`.
- The iOS `fieldMap` conversion needs an iosTest. Cache the NSNumberFormatter and NSDateFormatter instances.
- Regenerate the baseline profile before the next Play release.
- The `:app` JVM tests of moved UI helpers could move to commonTest so those helpers can be internal again.

## Phase 5 step A log (2026-11-05): the real iOS app shell on Firebase

**What changed:**
- **One root for both platforms:** `SplitwiseRoot` (`shared/commonMain/.../SplitwiseRoot.kt`) holds what `MainActivity.setContent` and `MainViewController` duplicated: the theme mode from `AppPreferences`, the `Surface`, `LocalAppPreferences` / `LocalGoogleIdTokenProvider`, `MainNavigation` with the join-token and open-link plumbing, and `NotificationPermissionPrompt`. The prompt shows when `notificationsAskedBefore` is non-null, which means push exists.
- **`MainActivity` keeps only the Android parts:** the `testTagsAsResourceId` semantics (passed in as `modifier`), the `PendingJoin`/intent handling, `CredentialManagerGoogleIdTokenProvider(this)`, and the `"settings"` prefs (`notifications_asked` is still a SharedPreferences boolean; passing it in keeps the stored format). Composition order, providers and values are the same as before.
- **iOS composition root** (`shared/iosMain/.../MainViewController.kt`), modelled on `di/AppContainer.kt`:
  - It builds `FirestoreSplitwiseRepository(Firebase.auth, Firebase.firestore, ConnectivityMonitor().isOnline, UserDefaultsStore("sync"), push = null)` once per process.
  - **Debug binaries** (`Platform.isDebugBinary`, which follows the Xcode configuration through `embedAndSignAppleFrameworkForXcode`) call `useFirebaseEmulators`, as Android does with `connectEmulators = BuildConfig.DEBUG`.
  - `Currencies.default` comes from the region (`defaultCountry()`). Android uses network, then SIM, then region; iOS has no carrier API. `PhoneNumbers.country` already defaults to the same region.
  - `MailDomainChecker` and `PeopleLookup` are common objects and need no wiring.
- **Release without a plist:** `FirebaseSetup.swift` (Release) calls `FirebaseApp.configure()` only when `GoogleService-Info.plist` is in the bundle. Without it, it logs, and Kotlin sees `Firebase.apps()` is empty. The root then shows a one-line "This build has no Firebase configuration (GoogleService-Info.plist), so OweOrbit can't start." screen instead of crashing, or of showing the fake ledger as if it were real. Debug is unchanged: emulator options for project `splitwise-9d8c08`, no plist.
- **Swift bridges:** `interface IosBridges` (iosMain, beside `MainViewController`), implemented by `iosApp/iosApp/Bridges.swift` (an `NSObject` subclass, which Obj-C protocols require) and passed in as `MainViewController(bridges:)`. It has three members:
  - `nationalToE164(number, countryIso)`: PhoneNumberKit `parse(_:withRegion:)` (which validates the number) → `.e164`. This is the iOS actual of `nationalToE164`, so `PhoneNumbers.toE164` now reads national numbers on iOS, as `PhoneNumberUtils.formatNumberToE164` does on Android.
  - `formatPhone(phone, countryIso)`: PhoneNumberKit with `ignoreType: true`, national only when typed without "+" and the number belongs to the device region, else international. This is Android's `formatNumber` (`formatInOriginalFormat`), with one known difference: an IDD-prefixed number shows as "+92 300 1234567" where Android keeps "00 92 300 1234567" (PhoneNumberKit strips the IDD and has no country-code source). Checked against PhoneNumberKit 4.3.0 in a scratch package: "0092 300 1234567" in AE gives "+92 300 1234567" (it gave "0300 1234567", a local-looking number, before the review fix), "050 123 4567" in AE stays national, "00971 50 123 4567" in AE shows national "050 123 4567". `phoneForDisplay` uses it, then adds the RTL bidi wrap it already had.
  - `googleIdTokenProvider`: `NotConfiguredGoogleIdTokenProvider` until step B. The Google button shows the existing `auth_google_not_configured` message. Step B adds the Apple slot here.

  The bridge sits in an `@Volatile internal var iosBridges`, set before the first frame. It is null in `iosTest`, where national numbers stay unread as before.
- **SPM:** PhoneNumberKit 4.3.0 (`minorVersion: 4.3.0`, pinned in `Package.resolved`).
- **iOS auth error text:** the three catch-alls that showed `e.message` (`signUp`, `signIn` in `FirebaseIdentitySource`, `addFriend` in `UsersSource`) now use `e.userMessage ?: <generic text>`. `internal expect val Exception.userMessage` lives in `PasswordErrors.kt`. Android: `message`, so the text is identical. iOS: `null` for GitLive's `FirebaseException` family (auth and firestore errors, whose message is the NSError description), so the generic English fallback shows; the app's own exceptions keep their text (e.g. `InvitationsSource.send`'s "already accepted an earlier invitation" reaches the Add friend error on both platforms). `UserMessageIosTest` (iosTest, 2 tests) pins both branches. The `log(…, e)` calls still get the exception.
- **`project.yml`:**
  - `NSContactsUsageDescription` is `contacts_disclosure_body` word for word.
  - `UIViewControllerBasedStatusBarAppearance: false`, so `SystemBarStyle`'s `setStatusBarStyle` takes effect.
  - `UILaunchScreen` is `LaunchBackground` (ink `#101820`) with `LaunchMark`, like Android's splash.
  - `ASSETCATALOG_COMPILER_APPICON_NAME: AppIcon`.
  - `CFBundleDisplayName` was already OweOrbit.
  - `iosApp.xcodeproj` is regenerated.
- **Icon and launch mark:** `design-assets/` has no app icon, only the brand-mark SVGs, so `iosApp/make_icons.swift` (CoreGraphics, `cd iosApp && swift make_icons.swift`) draws mark A2 (`brand_mark.xml` = `mark_A2_colour.svg`) into `Assets.xcassets`. The output is a 1024 px opaque `AppIcon` on ink, at the Android adaptive icon's proportion (the 48-unit box at 91.5 %), and a 160 pt `LaunchMark` @2x/@3x (the splash's 22 % inset of 288 dp).
- **Deleted:** `debug/FirebaseSmoke.kt` and its `-firebaseSmoke` hook in `FirebaseSetup.swift`. The real app now covers that path end to end.

**Verified** (iPhone 17, iOS 26.5, Debug, against the running emulators: Auth 9099, Firestore 8080; screenshots in `docs/screenshots/ios-phase5/`). A throwaway XCUITest bundle in a scratch project outside the repo drove `app.oweorbit.ios`, as in Phase 4 step C:
- Launch → the sign-in screen (`02`), with light status-bar icons over the auth backdrop. Signed in as `demo@test.dev` → Overview with the real emulator ledger (`03`), after the debug "Demo data" seeding had run on Android: 4 groups, 20 expenses. The icons are dark on the light pages and light in dark mode (`12`), so the status-bar flip works with `UIViewControllerBasedStatusBarAppearance = NO`.
- Created group "iOS Phase 5" with Sara (`04`, `05`). It appeared **live** on the Android emulator signed in as demo (`13`). That screenshot also shows Android's notification prompt firing as the circle grew, which is the prompt path in `SplitwiseRoot`. Added "Dinner from iOS", AED 42.50, split equally (`06`, `07`). The Android app shows the expense in the group (`14`). The currency is AED because the simulator's region is AE.
- Signed out (`08`), signed in again, and the group and expense came back from Firestore (`09`).
- PhoneNumberKit:
  - Profile → phone "050 123 4567" was saved as `+971501234567` and reread after a relaunch (`10`).
  - Add friend → "0527654321" shows "+971 52 765 4321 isn't on OweOrbit yet" (`11`).
- Launch screen (`00`) and home-screen icon (`01`).
- No-Firebase fallback (`15`): a Debug build with `FirebaseSetup` skipped temporarily (reverted, not committed) showed the explanatory screen and didn't crash. The Release configuration itself wasn't built (see below).
- Tests (`@Test` methods, before = after): `app/src/test` 85, `app/src/testDebug` 1, `app/src/androidTest` 240, `shared/commonTest` 241, `shared/androidHostTest` 5. None were added: `SplitwiseRoot` is wiring, covered by the device run below and the manual Android sign-in; the bridge logic is Swift, covered by the simulator run above.
- Green: `:app:testDebugUnitTest` (86), `:shared:testAndroidHostTest` (246), `:shared:iosSimulatorArm64Test` (241), `:app:compileDebugAndroidTestKotlin`, and the iosApp simulator `xcodebuild build`.
- Android: `:app:installDebug` on emulator-5554 → signed in as demo, the shell, the Demo data seeding, the live update and the notification prompt all work through `SplitwiseRoot`.
- Device (emulator-5554, after a restart for 589 qemu zombies): `AuthScreenTest`, `AuthNavigationTest`, `AppShellTest`, `DeleteAccountFlowTest` 34/34 passed (11 min, host swapping). These compose `MainNavigation` in a test Activity, so they guard the navigation the root hosts. `MainActivity` → `SplitwiseRoot` itself was checked by hand, as above.

**Blocked on the user's Apple / Firebase console steps** (nothing here needs code first):
1. **Firebase iOS app** for bundle id `app.oweorbit.ios`: download `GoogleService-Info.plist` into `iosApp/iosApp/` (`sources: [iosApp]` bundles it; xcodegen again). `iosApp/.gitignore` ignores it. Android's `google-services.json` is committed. The regenerated `project.pbxproj` will then list the plist, so either commit the plist too (it holds no secret beyond the API key Android already ships) or keep that pbxproj change local. Then verify: a **Release** simulator build (`-configuration Release`, the release K/N link, not run here for memory) signs in against the production project. Also check that Debug still uses the emulators (it ignores the plist).
2. **Apple Developer team id:** set `DEVELOPMENT_TEAM` in `project.yml`, then build to a device. On device, check Firebase Auth's keychain, PhoneNumberKit, the contacts prompt text, and the ICU ld warning / deployment target (gap 9).
3. **Google sign-in (step B):** the iOS OAuth client id plus the reversed client id URL scheme, then the `GIDSignIn` bridge in `Bridges.swift`.
4. **Sign in with Apple (step B):** the capability/entitlement (needs the team), the Firebase Apple provider (Services ID, key, team id, the Android return URL), and an `ASAuthorizationController` bridge with a nonce (`rawNonce`, gap 5).

**Open issues:**
- Other `e.message` paths can still show raw NSError text on iOS. They are outside this step's auth catch-alls: sync `ErrorState` (`SyncState.Failed.message`), the Profile phone/name failures (`AccountSubScreens`), and `SettleAll`'s per-payment errors. Map them as they come up in Phase 8.
- `make_icons.swift` draws the mark itself (no SVG renderer on the Mac). If the brand mark changes, update its paths too.
- Still open from the plan: delete `iosApp/spike-emulator/` and `spike-screenshots/`; decide the deployment target (16.0 vs 17.2).
- **Emulators from an agent:** an Android emulator started from an agent's background shell dies with that shell. Start it with `nohup … & disown`. Right after a restart the device is very slow (ANRs while typing). `cmd package compile -m speed -f app.oweorbit.android` makes the debug app usable.
- **XCUITest on Compose:** `app.textViews["X"]` matches the accessibility identifier (the test tag). For fields without a tag, match the label with a predicate, and type with `app.typeText` after tapping: the focused field's label changes.

## Phase 5 step B log (2026-11-05): Sign in with Apple on both platforms, Google on iOS

**The common contract** (`shared/.../data/auth/AppleSignIn.kt`):
- `AppleSignInProvider { signIn(auth); reauthenticate(user) }` returns `AppleSignInResult`: `Success(fullName, revocationToken)`, `Cancelled`, `NotConfigured` or `Error(message)`.
- The provider signs Firebase Auth in itself. Android has no Apple token without doing so, because its web flow both authorizes and signs in. Firebase's own exceptions are thrown, so `FirebaseIdentitySource` words them once, the way it words Google's.
- `NotConfiguredAppleSignIn` is the default (UI tests).

**Repository changes:**
- `AuthenticationRepository.signInWithApple(apple)`. The interface default is `AuthResult.NotConfigured`, which is a new `AuthResult` subtype.
- `AuthViewModel.signInWithApple(apple, notConfiguredMessage)` turns `NotConfigured` into the `auth_apple_not_configured` text, as the Google path does.
- `FirebaseIdentitySource.signInWithApple` follows the Google policy: one account per email, the collision text, sign-out when there is no email. In addition:
  - Apple's first-time name names the new profile, and the Auth display name if it is empty. An existing profile keeps its name.
  - Apple counts as a verified email provider in `isVerified` (Apple's tokens say `email_verified: true`, relay addresses included).
  - `SecurityInfo.usesApple` is new (default false). Security shows "You sign in with Apple" and "Signed in with Apple".
- **Deletion:**
  - `reauthenticateWithApple(provider)` runs Apple's sheet or page in the screen's scope, then `deleteAccount(Reauthentication.Apple)` (see "review fixes 2"). A closed sheet gives `NeedsReauth` ("Confirm with the Apple ID you use for this app").
  - The `revocationToken` is revoked in `deleteSignIn`, just before `user.delete()`, through `expect suspend fun FirebaseAuth.revokeAppleToken`.
    - iOS: `revokeTokenWithAuthorizationCode(authorizationCode)` (Firebase iOS 11.8, reached through GitLive's public `FirebaseAuth.ios`).
    - Android: `revokeAccessToken(<the web flow OAuthCredential's accessToken>)`, which firebase-auth 24.2.0 has. That is what Firebase's Android Apple guide passes.
  - A failed revoke is logged and the deletion goes on.
  - `DeleteAccountScreen` picks password, then Apple (`usesApple`), then Google.
- **Google on iOS:** GitLive's iOS `GoogleAuthProvider.credential` `requireNotNull`s the access token too. So `GoogleTokenResult.Success`, `signInWithGoogle` and `Reauthentication.Google` gained an `accessToken: String? = null`. Android passes null, as before.

**Seams:**
- **iOS** (`IosBridges`, implemented by `Bridges.swift`):
  - `signInWithGoogle(onResult)`: GIDSignIn 8.0. It reads `CLIENT_ID` from the bundled `GoogleService-Info.plist` and returns `NotConfigured` without one. It presents from the key window's top view controller. `iOSApp.swift` passes `onOpenURL` to `GIDSignIn.sharedInstance.handle`.
  - `appleSignInAvailable`: the Info.plist key `OweOrbitAppleTeam = $(DEVELOPMENT_TEAM)` is non-empty.
  - `signInWithApple(hashedNonce, onResult(idToken, code, name, NSError?))`: `ASAuthorizationController` with the `fullName` and `email` scopes. The name is formatted with `PersonNameComponentsFormatter`.
  - The Kotlin side (`SignInBridges.ios.kt`): `IosGoogleIdTokenProvider`, and `IosAppleSignIn`, which:
    - makes the nonce (two `Uuid.random()` = 244 CSPRNG bits) and hashes it with `sha256Hex`;
    - maps the `ASAuthorizationError` codes: 1001 → Cancelled, 1000 → NotConfigured, anything else → Error;
    - builds `OAuthProvider.credential("apple.com", idToken, rawNonce)`.
  - The old `NotConfiguredGoogleIdTokenProvider` is gone.
- **Android:** `WebFlowAppleSignInProvider(activity)` (:app, built by `MainActivity` like the Credential Manager provider).
  - `pendingAuthResult ?: startActivityForSignInWithProvider`, or `startActivityForReauthenticateWithProvider`, with the scopes `email` and `name`.
  - `ERROR_WEB_CONTEXT_CANCELED` → Cancelled and `ERROR_OPERATION_NOT_ALLOWED` → NotConfigured. Everything else is rethrown.
- **UI:**
  - The providers go `SplitwiseRoot(…, appleSignInProvider)` → `LocalAppleSignInProvider` + `MainNavigation`.
  - `SignInScreen` / `CreateAccountScreen` / `AuthNavigation` take `onAppleSignIn`.
  - "Continue with Apple" sits under Google. It is the Apple logo (`ic_apple_logo.xml`, a tinted vector) on black when the card is light and on white when it is dark (the same `surface.luminance()` test as `GlassCard`). It has the Google button's size, shape and 48 dp minimum, and the test tag `auth_apple`. The label is the accessible name and the logo is decorative.
  - `ProgressButton` gained `colors` and `tintIcon`. The defaults leave every other button unchanged.
  - New strings: `auth_continue_with_apple`, `auth_apple_not_configured`, `acct_apple_only(_body)`, `acct_sessions_method_apple`, `delete_account_apple_body`, `delete_account_err_apple`.
- **project.yml:**
  - `entitlements:` writes `iosApp/iosApp.entitlements` with `com.apple.developer.applesignin = [Default]`. **The ad-hoc simulator build without a team still builds, signs and runs with it**, and Firebase Auth's keychain still works: the email sign-in below ran on that build. So no flag gates it.
  - The GoogleSignIn package is added (`minorVersion: 8.0.0`, resolved 8.0.0; it shares GTMSessionFetcher 3, AppCheckCore 11 and GoogleUtilities 8 with Firebase 11.8).
  - `OweOrbitAppleTeam` is added.
  - The `CFBundleURLTypes` edit for the reversed client id is written in a comment, with the exact steps in `docs/GOOGLE_SIGN_IN_SETUP.md`.
- **Gradle:** shared `androidMain` adds `kotlinx-coroutines-play-services` (`Task.await` for the revoke). The app already had it at the same version, so the release classpath is unchanged.

**"Hide My Email":** these users' email is an `@privaterelay.appleid.com` address. Email invitations to their real address won't match them, but phone lookup still works. This is documented, with no work done. Firebase's emails reach relay addresses only after the sender is registered with Apple (setup step 5 in `GOOGLE_SIGN_IN_SETUP.md`).

**Verified:**
- **Auth emulator, by hand (REST):** `accounts:signInWithIdp` with `providerId=apple.com` and an unsigned JSON-claims `id_token` plus a nonce returns a new apple.com user, with `emailVerified: true` and `oauthAccessToken = FirebaseAuthEmulatorFakeAccessToken_apple.com`. `accounts:revokeToken` → 404 ("not implemented in the Auth Emulator").
- **Android device** (emulator-5554, against Auth 9099 / Firestore 8080). New `AppleSignInTest` (5), which signs in with `OAuthProvider.newCredentialBuilder("apple.com").setIdTokenWithRawNonce(fakeJwt, nonce)`, the credential the iOS sheet leads to. It covers:
  - the first sign-in creates the profile and the Auth display name with Apple's name, verified, `usesApple`;
  - a second sign-in without a name keeps the profile;
  - with no name, the name falls back to the email;
  - deletion re-authenticates with Apple, attempts the revoke (logged: the emulator doesn't implement it), deletes the sign-in, and the same Apple ID then gets a new uid;
  - a closed sheet during deletion gives `NeedsReauth` and changes nothing.

  Results: `AppleSignInTest` + `FirebaseAuthRepositoryTest` 9/9. `AuthScreenTest` 14 (+1 `signIn_appleButton_isLabelled_andShowsItsError`), `AuthNavigationTest` 3, `DeleteAccountFlowTest` 4, `AuthA11yTest` 3 (the auth a11y tour in its 3 modes) and `AccountScreensTest` 10: 34/34 in 21 min, with the host at 19.9 of 20 GB swap.
- **Android by hand** (debug build on the emulators): the Apple button shows under Google (`docs/screenshots/ios-phase5/25-android-auth-apple-button.png`). Tapping it opened Firebase's web flow (`GenericIdpActivity` → Chrome on `10.0.2.2:9099/emulator/auth/handler`, the emulator's fake IdP). Chrome's first run then ANR'd under host load, so the fake-IdP page was never completed. Closing Chrome brought back the sign-in screen with no message and the button enabled, which is the `ERROR_WEB_CONTEXT_CANCELED` → Cancelled path.
- **iOS simulator** (iPhone 17, iOS 26.5, Debug, with the entitlement and no team). The throwaway XCUITest driver from step A was run in light and dark mode:
  - The Apple button is black on the light card (`20`) and white on the dark one (`22`), with the same size as Google's.
  - Tapping it shows "Sign in with Apple isn't set up yet." (`21`). Google shows "Google sign-in isn't set up yet." (no plist, `23`).
  - Email sign-in as `demo@test.dev` against the emulators then works (`24`).
  - XCUITest finds the button as `app.buttons["auth_apple"]`, labelled "Continue with Apple".
- **JVM / iOS unit tests:**
  - `:app:testDebugUnitTest` 88: +2 in `AuthViewModelTest` (the Apple NotConfigured mapping; the iOS access token passed on).
  - `:shared:testAndroidHostTest` 246.
  - `:shared:iosSimulatorArm64Test` 249: +6 `AppleSignInIosTest`. It covers the nonce format and freshness, the SHA-256 vector, the ASAuthorization error mapping, the success → `apple.com` credential with the ID token, name and code, blank names dropped, no team → NotConfigured without asking Apple, and cancel → nothing signed in.
  - `:app:compileDebugAndroidTestKotlin` and the iosApp `xcodebuild build` are green.
- **`@Test` count** (before → after): `app/src/test` 85 → 87, `app/src/testDebug` 1, `app/src/androidTest` 240 → 246 (+5 `AppleSignInTest`, +1 `AuthScreenTest`), `shared/commonTest` 241, `shared/androidHostTest` 5, `shared/iosTest` 2 → 8. None were lost.

**Blocked on the Apple Developer account / Firebase console** (exact steps: `docs/GOOGLE_SIGN_IN_SETUP.md`):
1. **iOS Apple, for real.** Set `DEVELOPMENT_TEAM`, then run on a device or on a simulator signed into an Apple ID. Check:
   - Apple's sheet appears with the name and email scopes;
   - the first sign-in passes the name, and later ones don't;
   - Firebase accepts the ID token with the raw nonce in production;
   - a "Hide My Email" account gets the relay address;
   - deleting the account revokes the token (the app disappears from Settings → Apple ID → Sign in with Apple).
2. **Android Apple against production:**
   - the web flow on a real Firebase project with the Services ID, key and return URL;
   - what a **disabled** provider returns (assumed `ERROR_OPERATION_NOT_ALLOWED` → "isn't set up yet"; never observed);
   - Firebase storing Apple's name as the display name;
   - `revokeAccessToken` succeeding;
   - the `pendingAuthResult` path after the system kills the Activity mid-flow.
3. **iOS Google:**
   - the plist plus the `CFBundleURLTypes` edit;
   - GIDSignIn's sheet and redirect through `onOpenURL`;
   - Firebase accepting the ID and access tokens;
   - re-authentication for deletion with Google on iOS.
4. **Same email across providers:** an Apple ID with the same real email as an existing password or Google account. Firebase's linking and trust rules for apple.com in production decide whether it is linked or gets the collision text.

**Open issues:**
- If the system kills the Activity during Android's web flow, Firebase finishes the sign-in, but only a later tap on Apple reads `pendingAuthResult` and creates the profile. Until then the session restores from the Auth user without a `users` doc (the same restore path as any missing profile).
- The baseline profile names the old `MainNavigation(SplitwiseRepository, GoogleIdTokenProvider, …)` signature. Regenerate it before the next Play release (already on the list).
- The Android Apple button stays hidden (`BuildConfig.APPLE_SIGN_IN = false`) until the Firebase Apple provider is enabled and the web flow has been tried on a device (review fixes below).
- Apple's HIG prefers the system font for a custom Sign in with Apple button. Ours uses Figtree, like every other button. Revisit if App Review objects.

### Phase 5 step B review fixes (2026-11-05)

- **iOS Google, plist present but URL scheme missing:** `GIDSignIn.signIn` raises `NSInvalidArgumentException` ("missing support for the following URL schemes"), which nothing can catch. `Bridges.googleClientID` now also needs the plist's `REVERSED_CLIENT_ID` among `CFBundleURLTypes` → `CFBundleURLSchemes` (case-insensitive). Otherwise it returns `NotConfigured`, so the button shows "isn't set up yet" between setup steps 2 and 3. This path builds, but it can't run without the user's plist.
- **No Apple button on Android until it is set up:**
  - `AppleSignInProvider.available` is new. When it is false, the provider gives `MainNavigation` a null `onAppleSignIn`, and `SignInScreen` / `CreateAccountScreen` / `AuthNavigation` then draw no Apple button.
  - Android: `WebFlowAppleSignInProvider(activity, available = BuildConfig.APPLE_SIGN_IN)`, which is `false` in `defaultConfig`. The Play build looks as it did before step B. The Android screenshot suite now passes `null`. `25-android-auth-apple-button.png` shows the button as it will look once the flag is on.
  - iOS: `IosAppleSignIn.available = true`. App Store guideline 4.8 wants Apple next to Google, and the brief's "not set up yet" tap message (no team) stays.
  - `NotConfiguredAppleSignIn.available = false`.
- **One account per email, now tested** (`AppleSignInTest` +4). The Auth emulator does not always give a collision:
  - A verified Apple email and a verified password account: the emulator links the two (`providerUserInfo` = password + apple.com). REST probe: `signInWithIdp` returns the same `localId`, with no `needConfirmation`.
  - An Apple token with `email_verified: false`: the emulator returns `needConfirmation`, which the Android SDK throws as `FirebaseAuthUserCollisionException`.
  - Tests:
    - `collisionWithAPasswordAccount_isRefused_andTakesNothingOver`: the collision text, `currentUser == null`, `SignedOut`, and the password account keeps its uid, name and providers.
    - `linkedToAVerifiedPasswordAccount_keepsItsProfileAndPassword`: the same uid, the name "Owner" kept over Apple's "Mallory", and providers password + apple.com.
    - `unverifiedPasswordAccountsEmail_goesToTheAppleId_keepingTheProfile`: the same uid and name, and providers = apple.com only (Firebase drops the unproven password, as with Google).
    - `appleIdWithoutEmail_isRefused_andSignedOut`: the no-email branch.
  - Still to check in production: whether a verified-email Apple ID links or collides.
  - Also new: `AuthScreenTest.signIn_appleUnavailable_hasNoAppleButton`.
- **Verified:**
  - `:app:testDebugUnitTest` 88 and `:shared:testAndroidHostTest` 246, all passing.
  - `:app:compileDebugAndroidTestKotlin` green.
  - On device: `AppleSignInTest` 9 + `FirebaseAuthRepositoryTest` 4 = 13/13. `AuthScreenTest` 15 + `AuthNavigationTest` 3 + `DeleteAccountFlowTest` 4 + `AuthA11yTest` 3 = 25/25.
  - iOS: the iosApp simulator Debug `xcodebuild build` is green, and `:shared:iosSimulatorArm64Test` 249 passes. The scheme check in `Bridges.swift` is compiled but has not been run, because that needs a real plist.
- **`@Test` count:** `app/src/androidTest` 246 → 251. Every other source set is unchanged. None were lost.
- **Blocked (added to the list above):** Android with `APPLE_SIGN_IN = true` against the real project, including the disabled-provider error, before the flag ships. iOS Google with the plist present and the scheme missing or added.

### Phase 5 step B review fixes 2 (2026-11-05)

- **Apple re-authentication no longer runs in `viewModelScope`.** Before, `Reauthentication.Apple(provider)` carried `WebFlowAppleSignInProvider(MainActivity)` into `SplitwiseViewModel.deleteAccount`'s `viewModelScope` job. If the Activity was recreated while the Custom Tab was open, that job kept the old Activity, and a Firebase Task that never completed would leave `deleting` true for the life of the ViewModel.
  - Now: `AuthenticationRepository.reauthenticateWithApple(provider)` (→ `FirebaseIdentitySource.reauthenticateWithApple`) runs from `DeleteAccountScreen`'s `rememberCoroutineScope`, as Google's token fetch already did. A failure shows its text in the screen. Only the proof `Reauthentication.Apple` (now a `data object`) goes to the ViewModel. The revocation token stays in the identity source until `deleteSignIn`, as before.
  - Order change, Apple only: the sheet or page now comes before the balance gate (as Google's picker always did). The screen hides the button while balances are open, so in practice nothing changes.
  - `WebFlowAppleSignInProvider.reauthenticate` checks `FirebaseAuth.getInstance().pendingAuthResult` first, as `signIn` does. Firebase's pending result covers sign-in, link and re-authentication. The app only uses the default `FirebaseAuth`.
  - Shared helper `reauthFailure` maps Firebase failures for both paths, so the mapping is unchanged.
- **Tests:** `AppleSignInTest`'s two deletion tests call `reauthenticateWithApple` and then `deleteAccount(Reauthentication.Apple)`. `WebFlowAppleSignInProvider` itself still has no test, because it needs a browser and the real Apple provider. It is on the go-live list in `docs/GOOGLE_SIGN_IN_SETUP.md` (rotation and "Don't keep activities" during the web flow, for both sign-in and deletion).
- **Verified:** `:app:testDebugUnitTest` 88 and `:shared:testAndroidHostTest` 246 pass, and `:app:compileDebugAndroidTestKotlin` is green. On device: `AppleSignInTest` 9, `FirebaseAuthRepositoryTest` 4 and `DeleteAccountFlowTest` 4, so 17/17. iOS: the simulator Debug `xcodebuild build` is green, and `:shared:iosSimulatorArm64Test` 249 passes. The `@Test` counts are unchanged (87 / 251 / 254).

## Phase 8 part A log (2026-11-05): iOS code-level hardening

**What changed:**
- **No raw NSError text in the UI.** `userMessage` (`PasswordErrors.kt`) now extends `Throwable`, not `Exception`. Every user-visible `it.message ?: <fallback>` in `commonMain` uses it: the expense composer, join group, record payment, settlement detail (reverse), settle all (per-payment reasons), Profile phone/name/currency (`AccountSubScreens`), the delete-expense and Add friend dialogs, group members, contacts invite, the group composer, the people hub, the two `AppShell` snackbars, `DefaultSplitwiseRepository.addFriend`'s invitation fallback and `PendingWrites`' rejection text.
  - Android's actual is still `message`, so Android text is byte-identical. On iOS, GitLive's `FirebaseException` family gives `null`, so the screen's generic text shows. The app's own exceptions (`IllegalStateException`, `ExpenseConflictException`, `ExpensesSource.readable`'s permission and offline wrappers) keep their text.
  - `SyncState.Failed` / `ErrorState` needed nothing: `SyncTracker.onError` already builds fixed text from the error kind. The `log(…)` calls are unchanged.
- **Cached iOS formatters.** `Formatters.ios.kt` and `PlatformLocale.ios.kt` used to make an `NSNumberFormatter` / `NSDateFormatter` on every call, which is slow in scrolling lists. Now `cachedFormatter(vararg key) { make }` (in `PlatformLocale.ios.kt`) keeps one per key in a map behind an atomicfu lock. The key holds everything the formatter depends on:
  - the `NSLocale` itself (compared with `isEqual:`), the style, and the currency code, digits or date pattern;
  - for dates, `NSTimeZone.defaultTimeZone`, which is also set explicitly on the formatter.
  - The map is cleared on `NSCurrentLocaleDidChangeNotification`, so a changed setting that might not change the locale's equality (24-hour time, number format) still gets new formatters.
  - A formatter is never changed after it is made. Formatting from several threads is safe on iOS 7+, and mutating is not.
  - `percent` and `numberSymbols` share the plain decimal formatter, and `count` uses the ungrouped 0-digit one, which gives the same output for an `Int`.
- **`fieldMap()` iOS conversion is tested.** The pure part is now `internal fun fieldMapOf(Map<Any?, *>?)` in `FieldMap.ios.kt`, with no behaviour change. `FieldMapIosTest` (iosTest, 7 tests) feeds it a real `NSDictionary` and checks:
  - `NSNumber` int64/int32 → `Long`, double/float → `Double`;
  - BOOL → `Boolean` while an integer 1 stays `Long` (the `objCType` "c" trap);
  - `NSString` → `String`, `NSNull` → a present null;
  - `FIRTimestamp` → GitLive `Timestamp` (seconds and nanos);
  - a nested `NSDictionary` and an `NSArray` holding a map, a BOOL, an `NSNull` and a string;
  - a missing document → an empty map.
- **Apple sign-in in flight** (`Bridges.swift`). A second `signInWithApple` used to replace `appleFlow`. The first `AppleFlow` was then released, and its controller holds the delegate weakly, so the first caller's continuation was never resumed. Now `AppleFlow` answers once (`finish`), and a new request first finishes the pending one with `ASAuthorizationError(.canceled)`, which Kotlin maps to `Cancelled`. Re-authentication goes through the same `signInWithApple` bridge (`IosAppleSignIn.authorize`), so it is covered too. The `ASAuthorizationError` mapping is unchanged. **Error 1000 (`unknown`) → `NotConfigured` remains an assumption** (it is what a build without the capability or team gets) until a device test with the paid team shows what a real failure returns.
- **Deployment target 16.0 → 17.2** (gap 9). These are the minimums of what the app links:
  - Firebase iOS 11.8 SPM `.iOS(.v12)`, and the `FirebaseFirestoreInternal` binary is built with `minos 13.0`;
  - gRPC binaries 10.0, GoogleSignIn 8.0, PhoneNumberKit 4.3, GoogleUtilities and AppCheck: 12;
  - Kotlin/Native 2.3.20 `minVersion.ios = 14.0`, and skiko's static libraries are `minos 12.0`/`14.0`;
  - but skiko's `libicu.icudtl_dat.o` (the ICU data inside `Shared.framework`) is built for **17.2**.

  17.2 is the lowest target that links without the ld warning. At 16.0 the Debug build prints `object file (…Shared[1809](libicu.icudtl_dat.o)) was built for newer 'iOS-simulator' version (17.2) than being linked (16.0)`. At 17.2 it builds and links with no linker warning. Only `project.yml` sets a target: there is no Kotlin `osVersionMin` / `-mios-version-min` override, and K/N's 14.0 objects link into a 17.2 app without a warning. `iosApp.xcodeproj` is regenerated (just the two `IPHONEOS_DEPLOYMENT_TARGET` lines change).
- **Deleted:** `iosApp/spike-emulator/` and `iosApp/spike-screenshots/`. No build file referred to them. This file's mentions now say they were removed, and the stale spike-emulator commands are gone from "Build and run".

**Verified:**
- `:shared:iosSimulatorArm64Test` 256/256 (+7 `FieldMapIosTest`; `FormattersTest` 11 and `UserMessageIosTest` 2 still pass).
- `:shared:testAndroidHostTest` 246 and `:app:testDebugUnitTest` 88, all passing.
- The iosApp simulator Debug `xcodebuild build` (iPhone 17) succeeds with no ld warning.
- `@Test` count: `shared/iosTest` 8 → 15. Every other source set is unchanged.

**Open issues:**
- 17.2 drops iOS 16 devices. The ICU object holds only data, so 16.0 would most likely run; 17.2 was chosen for a warning-free link. Revisit if iOS 16 users matter.
- The cancelled earlier Apple request's system sheet isn't dismissed in code (no `ASAuthorizationController.cancel()`). The UI disables the button while a request runs, so two requests at once should not happen in practice.
- `UserMessageIosTest` didn't need a new case: the widened receiver is still an exception at every call site.

## Phase 8 part B log (2026-11-05): iOS polish and QA on the simulator

**How it was checked:** iPhone 17 simulator (iOS 26.5), Debug build against the local emulators (Auth 9099, Firestore 8080) with the seeded accounts and the demo data. A throwaway XCUITest runner in a scratch project outside the repo read a steps file (tap, type, edge swipe, rotate, screenshot, accessibility dump) and drove `app.oweorbit.ios`.
- Screenshots came from `xcrun simctl io screenshot`, because `XCUIScreen.screenshot()` leaves the software keyboard out.
- The accessibility dumps include each element's UIAccessibility traits (the snapshot's `traits` key; header = `0x10000`).
- Before/after images are in `docs/screenshots/ios-phase8/`.

**What changed:**
- **Keyboard:**
  - `MainViewController` now passes `onFocusBehavior = OnFocusBehavior.DoNothing`. CMP's default, `FocusableAboveKeyboard`, pans the whole view until the focused field clears the keyboard, on top of the app's own `ime` insets. In the expense composer, focusing a split amount lower down pushed the top bar under the status bar and lifted the docked "Add expense" twice (`02-keyboard-double-shift-before`).
  - The forms with a floating dock that rides the keyboard (expense composer, group composer, record payment, settle all) use the new `keyboardDockInset(dockHeight)` (`GlassChrome.kt`). While the keyboard is up, the scroll viewport stops at the dock instead of running under it. Compose scrolls a focused child back into view when its viewport shrinks (`ContentInViewNode`), so the field being typed in ends above the dock (`02-…-after`). With the keyboard down, nothing changes: the form still scrolls under the glass.
  - `AuthScaffold` and the account `SubScreen` (Profile, Security, Delete account, …) get `imePadding()` before their `verticalScroll`, for the same reason. Delete account's password field sat half under the keyboard (`05-delete-account-keyboard-before/after`). At large text sizes the auth fields can sit low in the card, so they need it too.
  - **Hiding the keyboard (iOS only):** a tap that nothing else handles, or a vertical drag, now clears the focus. This is `dismissKeyboardOnTapOrScroll` in `MainViewController`, passed to `SplitwiseRoot` as its modifier, and works like UIScrollView's `keyboardDismissMode`. iOS has no back key, and the decimal pads have no return key, so the composer's amount keyboard couldn't be closed before (`01-keyboard-no-dismiss-before`, `01-…-dismiss-by-tap-after`).
    - It watches the finger in the Final pass, not nested scrolling: bringing a focused field into view also scrolls.
    - A tap on another field or a button is consumed by that control, so focus moves as before.
- **Back during a save:**
  - The expense composer had `BackHandler(enabled = !saving)`. While it was saving, the handler was off, so the edge swipe (and Android's back) popped the composer mid-save. It is now `BackHandler { if (!saving) close() }`, the pattern `DeleteAccountScreen` already uses.
  - Record payment, Settle all and the group composer had no handler while their close button is disabled during a save. They gained `BackHandler(enabled = saving) {}`.
- **Status bar:** iOS `SystemBarStyle` restored "what was there before" on dispose. During a push both screens ask, and they leave in no fixed order. Sign in → Create account → back → sign in left the auth screens' light icons on the white Overview (`03-status-bar-overview-before/after`). It is now a request stack: the newest screen still asking wins, and no request means `UIStatusBarStyleDefault`.
- **Autofill (`ContentType`):** CMP on iOS ignores the `contentType` semantics. It takes UITextContentType from `KeyboardOptions.platformImeOptions`, else from the keyboard type: Email → emailAddress, Password → password, Phone → telephoneNumber.
  - New `expect fun autofillImeOptions(contentType)` (`ui/platform/Platform.kt`). iOS maps NewPassword → `newPassword` and PersonFullName → `name`; Android returns null.
  - It is used by: the Create account name and password, Profile's name, and Security's new and confirm password.
  - The simulator now offers "Use Strong Password?" on Create account (`04-autofill-strong-password-after`). Before, it only showed the Passwords bar.
  - Semantics added for Android's autofill: Profile name PersonFullName, phone PhoneNumber, Security current Password and new/confirm NewPassword, Delete account Password.
  - Add friend's field takes a name, email or phone, so it has no single type and none was added.
- **Orientation:** Android's activity has no `screenOrientation`, so it rotates. iOS already rotated (no Info.plist key), and `project.yml` now says so explicitly: portrait and both landscapes on iPhone, all four on iPad (iPad multitasking requires them).
- **Demo data on iOS:** `DemoData.kt` (`DemoData` + `DemoSeeder`) moved from `app/src/debug` to `shared/commonMain/.../debug` (`System.currentTimeMillis()` → `Clock`). Android's `DemoDataActivity` and `DemoDataTest` are unchanged. A Debug iOS build launched with `-seedDemoData` seeds once signed in and logs the summary under `DemoData`. Release binaries ignore the flag (`Platform.isDebugBinary`).
- **Screenshot script:** `tools/screenshots_ios.sh` is the iOS twin of `tools/screenshots.sh`.
  - It builds the new `iosAppUITests` target (`project.yml`, test action of the `iosApp` scheme). Then it runs `ScreenshotTests.testTour` once per variant (light, dark, largetext = accessibility XXXL, rtl = `-AppleTextDirection YES -NSForceRightToLeftWritingDirection YES`). Each run sets the simulator's appearance and content size, plus a 9:41 status bar, and restores them at the end.
  - Variables reach the test through the `TEST_RUNNER_` prefix.
  - The tour signs out, shoots sign in / create account / forgot password, signs in as demo (seeding with `-seedDemoData`, idempotent), and shoots 18 main screens.
  - A failed step goes to `failures.txt`, and the tour goes on from a relaunch.
  - The gallery is `screenshots.sh`'s (now `SKIP_RUN=1` with `VARIANTS`/`TITLE`/`NOTE` overrides), including its JPEG shrink over 15 MB.
  - Run once: 84 screenshots (21 screens × 4 variants), 5.5 MB as JPEG, in `docs/screenshots/ios-2026-11-05/`.
  - `failures.txt` lists 5 steps that failed, so their cells show a stale or wrong screen:
    - largetext: group_detail, expense_detail, group_composer, record_payment;
    - rtl: search.
  - The rtl one came from the tour's keyboard-hiding tap landing on the mirrored back button. It now taps the bar's middle, but that wasn't re-run.
  - The large-text ones are the tour's row taps: at 1.8× a row cut by the fold, or under the floating tab bar or add button, takes the tap elsewhere. Open: make those taps reliable and re-run the script.

**Checked and passed unchanged:**
- **Keyboard:** checked with the keyboard up on sign in, create account, forgot password, the expense composer (amount, description, exact split amounts, notes), group composer (name, people search), record payment, profile (name, phone), change password, delete account, search, activity search, and the group rename dialog. CMP dialogs sit above the keyboard by themselves (`useSoftwareKeyboardInset`).
  - The focused field stays visible everywhere, and nothing shifts twice.
  - On Sign in the "Sign in" button can sit partly under the keyboard while the password is focused. The keyboard's ✓ (Done) submits there, as on Create account and Reset password.
  - On Delete account the destructive button stays below the fold until you scroll, which also closes the keyboard.
- **Swipe-back:** the edge swipe pops every pushed screen in both NavDisplays.
  - Auth: create account and forgot password.
  - Shell: group detail, expense detail, group settings, balances, settle up, search, the account sub-screens and delete account.
  - Right to left, the swipe comes from the right edge.
  - Interceptors:
    - A dirty composer shows "Discard this expense?".
    - Swiping while Delete account is deleting does nothing (the deletion then finished).
    - GlassMenu's `BackHandler(enabled = expanded)` was checked in code only.
- **Safe areas:** across the tour in light, dark and large text (the gallery), nothing sits under the Dynamic Island or the home indicator: top bars, the glass tab bar, the composer docks, dialogs, the date picker and the contact search. In landscape the content clears the island side.
- **Dark mode:** every tour screen, the date picker, and the keyboard (which follows the system appearance).
- **Dynamic Type:** CMP maps `UIContentSizeCategory` to `fontScale` (`uiContentSizeCategoryToFontScaleMap`; accessibility XXXL = 1.8, against Android's 2.0 test scale). Text scales, rows stack (`ExpenseItemRow`'s ≥ 1.5 layout), and nothing clips badly (gallery column largetext). Nothing to wire.
- **Haptics:** CMP's `CupertinoHapticFeedback` maps both types the app uses. `GestureThresholdActivate` (SwipeActions) → light `UIImpactFeedbackGenerator`. `SegmentTick` (GlassMenu, the tab bar) → `UISelectionFeedbackGenerator.selectionChanged`. Neither is a no-op, so no mapping is needed (code check only; the simulator can't vibrate).
- **Date picker:** picking 2 Nov 2026 in the simulator's PKT (UTC+5) zone saved and showed "2 Nov". The picker reads correctly in dark mode.
- **VoiceOver tree:** covers the Android a11y tour's screens: sign in, create account, reset password, overview, search, activity, groups, group detail, balances, settings, add people, people, person detail, group composer (and with errors), expense detail, expense composer (and with errors), record payment, payment detail, account. Every screen has header-trait headings where Android marks them, and no on-screen button lacks a label.

**Tests** (`@Test` counts unchanged; nothing added: the changes are layout, gesture and UIKit wiring, checked on the simulator above):
- Green with `--max-workers=2`: `:app:compileDebugKotlin`, `:app:compileDebugAndroidTestKotlin`, `:shared:testAndroidHostTest` (246), `:app:testDebugUnitTest` (88), `:shared:iosSimulatorArm64Test` (249), and the iosApp simulator Debug `xcodebuild build` / `build-for-testing`.
- Android device classes to run for the touched common UI:
  - `ExpenseComposerTest`, `GroupsAndPeopleM4Test`, `FindPeopleTest`, `SettlementFlowTest` (record payment, settle all).
  - `AccountScreensTest`, `DeleteAccountFlowTest`, `AuthScreenTest`, `AuthNavigationTest`.
  - The a11y tours `AuthA11yTest`, `AccountA11yTest`, `ExpenseA11yTest`, `GroupsA11yTest`, `SettlementA11yTest`.
  - `AppShellTest`, and the screenshot suite (`tools/screenshots.sh`).

**Open issues:**
- **VoiceOver reading order (CMP behaviour, not fixed):**
  - A merged clickable row is read TalkBack-style: its own description, then at most 5 child texts in geometric order. Dated expense rows in group detail read "Oct, Bus pass top-up, you lent, 30, You paid $12.00" and drop the amount.
  - A button with both a content description and text reads both ("Paid by You, You", "Settle up: Farah owes you $34.09, Settle").
  - Fixing either changes Android's merged semantics, which the Android tests match on, so it needs a design call.
- **Android `SystemBarStyle`** has the same save-and-restore-on-dispose pattern that was fixed on iOS. Worked out from the code, not run: during the sign in ↔ create account transition it can restore the wrong icon colour. Check on Android, and port the request stack if it shows.
- The status bar and the keyboard follow the system appearance, not the in-app Appearance setting. Android's `enableEdgeToEdge()` bars do the same.
- The contact picker (`FullScreenDialog`) is its own window, so tap or drag doesn't hide its keyboard. Its list is padded for the keyboard. Whether the return key closes it wasn't checked.
- The root modifier hides the keyboard on any vertical drag. That includes a drag inside a multi-line field such as Notes.
- Firestore emulator: one account deletion failed with "Couldn't delete your account" while the iOS SDK logged gRPC `GOAWAY too_many_pings` (client briefly offline). The two retries, one with an edge swipe mid-deletion, succeeded.
- Real device / paid Apple account:
  - haptics felt by hand;
  - the keyboard with a hardware keyboard and on iPad;
  - VoiceOver spoken for real;
  - saving a strong password to iCloud Keychain, which needs the team and a `webcredentials` associated domain;
  - Dynamic Type changed while the app runs (the script relaunches);
  - ProMotion and glass cost (Phase 8 part A's list).
