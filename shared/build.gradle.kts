// The shared KMP module (docs/IOS_PORT.md): domain, data and UI code for the Android app and the iOS app (iosApp/).
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

// For the iOS test executable's link (see getTest("DEBUG") below)
val firebaseProducts = rootDir.resolve("iosApp/build/DerivedData/Build/Products/Debug-iphonesimulator")
val firebaseTestLink = layout.buildDirectory.dir("firebase-test-link")
val xcodeDeveloper = System.getenv("DEVELOPER_DIR") ?: "/Applications/Xcode.app/Contents/Developer"
val xcodeToolchain = "$xcodeDeveloper/Toolchains/XcodeDefault.xctoolchain"
val simulatorSdk = "$xcodeDeveloper/Platforms/iPhoneSimulator.platform/Developer/SDKs/iPhoneSimulator.sdk"

kotlin {
    jvmToolchain(17)
    // expect class PlatformLocale / PlatformTimeZone / interface PlatformSerializable (Beta in Kotlin 2.3)
    compilerOptions.freeCompilerArgs.add("-Xexpect-actual-classes")

    android {
        namespace = "com.example.splitwise.shared"
        compileSdk = 36
        minSdk = 24
        // commonTest + androidHostTest on the JVM: :shared:testAndroidHostTest
        withHostTest {}
        // Packs composeResources into the AAR's assets, where Res reads them on Android
        androidResources { enable = true }
    }

    // iosApp links this as a static framework through Xcode's embedAndSignAppleFrameworkForXcode run script.
    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    // The iOS test executable (Phase 3). GitLive's cinterop klibs add `-framework FirebaseAuth / FirebaseCore /
    // FirebaseFirestore / FirebaseFirestoreInternal` to every executable. The app gets those from SwiftPM; the test links
    // the same objects from iosApp's Debug simulator build, so build the app first (docs/IOS_PORT.md "Phase 3 log").
    iosSimulatorArm64().binaries.getTest("DEBUG").linkerOpts(
        "-F", firebaseProducts.path, "-F", firebaseTestLink.get().asFile.path,
        "-framework", "absl", "-framework", "grpc", "-framework", "grpcpp", "-framework", "openssl_grpc",
        "-L", "$xcodeToolchain/usr/lib/swift/iphonesimulator", "-L", "$simulatorSdk/usr/lib/swift",
        "-lc++", "-lz", "-lsqlite3", "-framework", "Security", "-framework", "SystemConfiguration",
    )

    sourceSets {
        // Phase 1–2: only what the moved domain and data code needs, so the Android app's classpath barely moves
        // (docs/IOS_PORT.md "Phase 1 log"). Compose, GitLive, haze and nav3 come back in Phases 3–4.
        commonMain.dependencies {
            // = the app's serializationJson (1.9.0 since Phase 3, what GitLive needs)
            implementation(libs.kotlinx.serialization.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.bignum)
            // Phase 2: = the app's coroutines; StateFlow is in the public API (repositories, sync)
            api(libs.kotlinx.coroutines.core)
            // Phase 2: SynchronizedObject/synchronized locks in data/sync and MailDomainChecker (plain library, no plugin)
            implementation(libs.atomicfu)
            // The Compose compiler runs on every target, so the moved models (Expense, Group, Member, Money...) keep
            // the stability the app's Compose code inferred when they lived in :app. On Android the app's Compose BOM
            // picks the runtime version, so this adds nothing to its classpath.
            implementation(libs.cmp.runtime)
            // Phase 3: the Firebase layer (data/firebase, FirestoreSplitwiseRepository). api: the app builds the
            // repository from GitLive's FirebaseAuth/FirebaseFirestore. On Android they pin Firebase BoM 34.18.0 and
            // kotlinx-serialization 1.9.0, which the app's catalog now matches.
            api(libs.gitlive.firebase.auth)
            api(libs.gitlive.firebase.firestore)
            // Phase 4: the Compose Multiplatform UI stack (docs/IOS_PORT.md version matrix). On Android each one
            // resolves to the androidx artifact the app already has (its Compose BOM still wins), except
            // navigation3, which moves the app from 1.0.1 to 1.1.1.
            implementation(libs.cmp.foundation)
            implementation(libs.cmp.ui)
            implementation(libs.cmp.material3)
            implementation(libs.cmp.material.icons.extended)
            implementation(libs.cmp.lifecycle.viewmodel.compose)
            implementation(libs.cmp.lifecycle.runtime.compose)
            implementation(libs.cmp.navigation3.ui)
            implementation(libs.cmp.lifecycle.viewmodel.navigation3)
            implementation(libs.haze)
            // api: :app's UI code reads strings, drawables and fonts through Res and stringResource()
            api(libs.cmp.components.resources)
        }
        // Phase 4 step B: the Android actuals of the UI seams (ui/platform, Glass, contacts) are the app's code moved
        // as it was, on the app's own versions of these, so the Android classpath doesn't change.
        androidMain.dependencies {
            implementation(libs.androidx.core.ktx)
            implementation(libs.androidx.activity.compose)
            implementation(libs.kotlinx.coroutines.play.services) // Task.await (already on the app's classpath)
            // Liquid Glass on Android only; iOS draws it with haze (Glass.ios.kt). api: GlassBackdrop is its type.
            api(libs.backdrop)
        }
        iosMain.dependencies {
            implementation(libs.kotlinx.datetime)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

// SwiftPM builds FirebaseAuth, FirebaseCore, FirebaseFirestore & co. as plain .o files, not frameworks. Pack them into one
// static archive and give it the three framework names the klibs ask for; the linker then pulls only what the tests use.
val packFirebaseForIosTests by tasks.registering(Exec::class) {
    val products = firebaseProducts
    val out = firebaseTestLink.get().asFile
    inputs.files(fileTree(products) { include("*.o") })
    outputs.dir(out)
    doFirst {
        if (!products.resolve("FirebaseCore.o").exists()) {
            throw GradleException("The iOS tests link iosApp's Firebase build: run the iosApp xcodebuild (docs/IOS_PORT.md) first")
        }
        out.mkdirs()
    }
    workingDir(out)
    commandLine(
        "sh", "-c",
        "libtool -static -no_warning_for_no_symbols -o libFirebaseSPM.a \"\$1\"/*.o && " +
            "for n in FirebaseAuth FirebaseCore FirebaseFirestore; do mkdir -p \$n.framework && cp libFirebaseSPM.a \$n.framework/\$n; done",
        "sh", products.path,
    )
}
tasks.matching { it.name == "linkDebugTestIosSimulatorArm64" }.configureEach { dependsOn(packFirebaseForIosTests) }

// Strings, drawables and fonts for both apps (shared/src/commonMain/composeResources). Public, so :app can use Res.
compose.resources {
    publicResClass = true
    packageOfResClass = "com.example.splitwise.resources"
}
