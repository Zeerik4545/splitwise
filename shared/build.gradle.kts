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

    android {
        namespace = "com.example.splitwise.shared"
        compileSdk = 36
        minSdk = 24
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
        commonMain.dependencies {
            implementation(libs.cmp.runtime)
            implementation(libs.cmp.foundation)
            implementation(libs.cmp.ui)
            implementation(libs.cmp.material3)
            implementation(libs.cmp.material.icons.extended)
            implementation(libs.cmp.components.resources)
            implementation(libs.cmp.navigation3.ui)
            implementation(libs.cmp.lifecycle.viewmodel.compose)
            implementation(libs.cmp.lifecycle.runtime.compose)
            implementation(libs.haze)
            implementation(libs.gitlive.firebase.auth)
            implementation(libs.gitlive.firebase.firestore)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.bignum)
            implementation(libs.atomicfu)
        }
    }
}

compose.resources {
    packageOfResClass = "com.example.splitwise.shared.resources"
}
