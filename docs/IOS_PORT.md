# iOS port (Kotlin Multiplatform + Compose Multiplatform)

Status: Phase 0 spike done 2026-11-05 (branch `worktree-wf_5633df22-582-1`, off `ios-port`). **Verdict: GO for Phases 1–4**, with the amendments below.
The plan is `~/.claude/plans/twinkling-baking-mist.md`. This file records what the spike proved, the pinned versions, and the gaps found along the way.

## What exists now

| Path | What it is | Keeps after the spike? |
|---|---|---|
| `shared/` | KMP library: `android` (AGP 9 `com.android.kotlin.multiplatform.library`), `iosArm64`, `iosSimulatorArm64`. Static framework `Shared`. `:app` does **not** depend on it yet. | yes |
| `shared/src/iosMain/.../MainViewController.kt` | `ComposeUIViewController` the Swift app hosts | yes (Phase 5 swaps `SpikeApp()` for the real root) |
| `shared/src/*/kotlin/com/example/splitwise/spike/` | Spike screen, Firebase checks, `fieldMap()` expect/actual | delete in Phase 4; move `fieldMap()` to `data/firebase/dto` in Phase 3 |
| `shared/src/commonMain/composeResources/values/` | `strings_metro_contacts.xml` (copied verbatim) and `spike_escapes.xml` | replaced by the Phase 4 resource move |
| `iosApp/project.yml` | XcodeGen spec (the source of truth). The generated `iosApp.xcodeproj` is committed too, so it opens without XcodeGen. | yes |
| `iosApp/iosApp/iOSApp.swift` | SwiftUI `@main`, hosts `MainViewControllerKt.MainViewController()` | yes |
| `iosApp/iosApp/SpikeFirebase.swift` | Firebase configured from code, no plist, emulator only | delete in Phase 5 |
| `iosApp/SpikeUITests/` | XCUITest: Nav3 push, edge swipe-back, button pop, haze screenshot | delete with the spike |
| `iosApp/spike-emulator/` | Own emulator config: auth 9199, firestore 8180, no UI, permissive rules except `spike_denied/` | delete with the spike |
| `iosApp/spike-screenshots/` | Evidence screenshots from the simulator | delete with the spike |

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
