// The shared KMP module (docs/IOS_PORT.md): domain, data and UI code for the Android app and the iOS app (iosApp/).
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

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
    }

    // iosApp links this as a static framework through Xcode's embedAndSignAppleFrameworkForXcode run script.
    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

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
        }
        iosMain.dependencies {
            implementation(libs.kotlinx.datetime)
            // The placeholder screen in MainViewController.kt
            implementation(libs.cmp.foundation)
            implementation(libs.cmp.ui)
            implementation(libs.cmp.material3)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
