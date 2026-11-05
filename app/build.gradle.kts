plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.google.services)
  alias(libs.plugins.baselineprofile)
}

// Release uploads use a local Play upload key when the dedicated build script supplies it.
// The fallback keeps ordinary local release builds usable before signing material is configured.
val playUploadKeystore = System.getenv("PLAY_UPLOAD_KEYSTORE")
val playUploadStorePassword = System.getenv("PLAY_UPLOAD_KEYSTORE_PASSWORD")
val playUploadKeyAlias = System.getenv("PLAY_UPLOAD_KEY_ALIAS")
val playUploadKeyPassword = System.getenv("PLAY_UPLOAD_KEY_PASSWORD")

android {
    namespace = "com.example.splitwise"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.oweorbit.android"
        minSdk = 24
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.1"
        // M10: true only in the baseline-profile plugin's benchmark variants (see androidComponents below).
        buildConfigField("boolean", "BENCHMARK", "false")
        // Push relay (relay/, docs/NOTIFICATIONS.md). "" = no relay: the app sends no events (benchmark variants too).
        buildConfigField("String", "RELAY_URL", "\"\"")
        // Sign in with Apple button. Off until the Firebase Apple provider and Apple Services ID exist and the web flow
        // was tried on a device (docs/GOOGLE_SIGN_IN_SETUP.md, "Sign in with Apple").
        buildConfigField("boolean", "APPLE_SIGN_IN", "false")
    }

    if (playUploadKeystore != null && playUploadStorePassword != null && playUploadKeyAlias != null && playUploadKeyPassword != null) {
        signingConfigs.create("playUpload") {
            storeFile = file(playUploadKeystore)
            storePassword = playUploadStorePassword
            keyAlias = playUploadKeyAlias
            keyPassword = playUploadKeyPassword
        }
    }

    buildTypes {
        debug {
            // `npm run dev` in relay/ (wrangler dev) on this machine, as the Android emulator sees it. It reads the
            // same local Auth/Firestore emulators debug builds use.
            buildConfigField("String", "RELAY_URL", "\"http://10.0.2.2:8787\"")
        }
        release {
            // The deployed Worker (relay/, `npx wrangler deploy`), no trailing slash.
            buildConfigField("String", "RELAY_URL", "\"https://splitwise-relay.tahirniacci009.workers.dev\"")
            // ponytail: signed with the debug key so testers' installs keep Google sign-in and App Links (both
            // registered for it); switch to a Play upload key + its SHAs in Firebase and assetlinks before publishing.
            signingConfig = signingConfigs.findByName("playUpload") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
      compose = true
      aidl = false
      buildConfig = true
      shaders = false
    }

    packaging {
      resources {
        excludes += "/META-INF/{AL2.0,LGPL2.1}"
      }
    }
}

kotlin {
    jvmToolchain(17)
}

// M10: the androidx.baselineprofile plugin adds non-debuggable `benchmarkRelease` and `nonMinifiedRelease`
// build types for :benchmark. Only those run on deterministic in-memory sample data (SplitwiseApp).
androidComponents {
    onVariants { variant ->
        if (variant.buildType in setOf("benchmarkRelease", "nonMinifiedRelease")) {
            variant.buildConfigFields?.put(
                "BENCHMARK",
                com.android.build.api.variant.BuildConfigField("boolean", "true", "benchmark-only in-memory data"),
            )
        }
    }
}

dependencies {
  // domain, data and the UI (docs/IOS_PORT.md); haze comes with it
  implementation(project(":shared"))

  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.kotlinx.coroutines.play.services)
  // M8: persisted sync records (queued / rejected writes)
  implementation(libs.kotlinx.serialization.json)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Local tests: jUnit, coroutines, Android runner
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)

  // Navigation
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)

  // Firebase
  val firebaseBom = platform(libs.firebase.bom)
  implementation(firebaseBom)
  implementation(libs.firebase.auth)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.messaging)
  implementation(libs.firebase.installations)

  // Google sign-in (Credential Manager)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services.auth)
  implementation(libs.googleid)

  // M10: installs the baseline profile on non-Play installs; the profile is generated by :benchmark
  implementation(libs.androidx.profileinstaller)
  baselineProfile(project(":benchmark"))
}
