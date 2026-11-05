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

    sourceSets {
        // Phase 1–2: only what the moved domain and data code needs, so the Android app's classpath barely moves
        // (docs/IOS_PORT.md "Phase 1 log"). Compose, GitLive, haze and nav3 come back in Phases 3–4.
        commonMain.dependencies {
            // = the app's serializationJson, so Android keeps resolving 1.7.3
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

// Strings, drawables and fonts for both apps (shared/src/commonMain/composeResources). Public, so :app can use Res.
compose.resources {
    publicResClass = true
    packageOfResClass = "com.example.splitwise.resources"
}
