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
| `iosApp/spike-emulator/` | Own emulator config: auth 9199, firestore 8180, no UI, permissive rules except `spike_denied/` | delete with the spike |
| `iosApp/spike-screenshots/` | Evidence screenshots from the simulator | delete with the spike |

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

The Firebase lines are the app's own console output (`xcrun simctl launch --console-pty … app.oweorbit.ios`, prefix `SPIKE`), against `iosApp/spike-emulator`. Final run: 18/18 PASS.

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
9. **ld warning:** Compose's bundled ICU data is built for iOS 17.2, while the deployment target is 16.0. It is harmless on the simulator. Phase 5 decides between raising the target to 17.2 and keeping 16.0 with a device test on iOS 16.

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

# Spike: own emulators (auth 9199, firestore 8180, no UI), then read the PASS/FAIL lines
~/.npm/_npx/7750544ccf494d8b/node_modules/.bin/firebase emulators:start \
  --project demo-spike --config iosApp/spike-emulator/firebase.json --only auth,firestore &
xcrun simctl launch --console-pty --terminate-running-process booted app.oweorbit.ios | grep SPIKE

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
