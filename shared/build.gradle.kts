// The shared KMP module (docs/IOS_PORT.md): domain, data and UI code for the Android app and the iOS app (iosApp/).
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType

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
            // = the app's serializationJson, so Android keeps resolving 1.7.3
            implementation(libs.kotlinx.serialization.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.bignum)
            // Phase 2: = the app's coroutines; StateFlow is in the public API (repositories, sync)
            api(libs.kotlinx.coroutines.core)
            // Phase 2: SynchronizedObject/synchronized locks in data/sync and MailDomainChecker (plain library, no plugin)
            implementation(libs.atomicfu)
        }
        iosMain.dependencies {
            implementation(libs.kotlinx.datetime)
            // The placeholder screen in MainViewController.kt
            implementation(libs.cmp.runtime)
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

// Compose code lives in iosMain only for now; Android's compilation has no Compose runtime to check against.
composeCompiler {
    targetKotlinPlatforms.set(setOf(KotlinPlatformType.native))
}
