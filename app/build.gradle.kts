import java.util.Properties

val localProps = Properties()
val localPropsFile = rootProject.file("local.properties")
if (localPropsFile.exists()) localProps.load(localPropsFile.inputStream())

// Release identity lives in version.properties so the APK, BuildConfig,
// Settings UI, Update Center, tag gate, and release docs cannot drift apart.
// scripts/make-release.sh is the only supported way to bump these values.
val releaseProps = Properties().apply {
    rootProject.file("version.properties").inputStream().use(::load)
}
val appVersionCode = releaseProps.getProperty("versionCode")?.trim()?.toIntOrNull()
    ?: error("version.properties must define a numeric versionCode")
val appVersionName = releaseProps.getProperty("versionName")?.trim()?.takeIf { it.isNotEmpty() }
    ?: error("version.properties must define versionName")

// Release keystore resolution order (first hit wins):
//   1. Environment variables (used by GitHub Actions CI):
//        KEYSTORE_PATH, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD
//      (CI writes KEYSTORE_BASE64 secret to $RUNNER_TEMP/release.keystore
//       and exports KEYSTORE_PATH to it — see .github/workflows/build-release.yml)
//   2. local.properties (local dev machine, never committed):
//        KEYSTORE_PATH, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD
fun signingValue(name: String): String? =
    System.getenv(name)?.takeIf { it.isNotBlank() }
        ?: localProps.getProperty(name)?.takeIf { it.isNotBlank() }

val keystorePath = signingValue("KEYSTORE_PATH")
val keystoreFile = keystorePath?.let { rootProject.file(it).takeIf { f -> f.exists() } }
    ?: keystorePath?.let { file(it).takeIf { f -> f.exists() } }
val hasReleaseKey = keystoreFile != null &&
    signingValue("KEYSTORE_PASSWORD") != null &&
    signingValue("KEY_ALIAS") != null &&
    signingValue("KEY_PASSWORD") != null

if (!hasReleaseKey) {
    logger.warn(
        "[fork] No release keystore configured (KEYSTORE_PATH/KEYSTORE_PASSWORD/KEY_ALIAS/KEY_PASSWORD). " +
        "Release builds will fall back to the debug key. " +
        "For Play-store-quality releases set up a keystore — see docs/RELEASE.md."
    )
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

android {
    // NOTE (fork): namespace stays "social.tbone" on purpose.
    // The namespace controls generated code (R, BuildConfig, Hilt) and all
    // Kotlin sources live under social.tbone.* — keeping it avoids touching
    // 200+ files. Install identity comes from applicationId below, which IS
    // different from upstream, so this fork installs side-by-side with the
    // original T-Bone (social.tbone) without replacing it.
    namespace = "social.tbone"
    compileSdk = 34

    defaultConfig {
        // FORK IDENTITY — side-by-side with upstream (upstream: social.tbone).
        // App label stays "T-bone" (see res/values/strings.xml) per owner request.
        applicationId = "social.tbone.fork"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        minSdk = 26
        targetSdk = 34
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("boolean", "IS_BETA", "false")
    }

    signingConfigs {
        create("release") {
            if (hasReleaseKey) {
                storeFile = keystoreFile
                storePassword = signingValue("KEYSTORE_PASSWORD")
                keyAlias = signingValue("KEY_ALIAS")
                keyPassword = signingValue("KEY_PASSWORD")
            } else {
                // Fallback: sign release with the debug key so CI / local
                // builds never break when no keystore is configured.
                // The workflow marks such APKs clearly in the release notes.
                //
                // NOTE: we must go through signingConfigs.getByName("debug").
                // The bare `debug` accessor is only available inside
                // buildTypes { } (AGP registers it there), so referencing
                // `debug.signingConfig` from inside signingConfigs { } fails
                // Kotlin DSL script compilation and breaks the whole build.
                val debugSigning = signingConfigs.getByName("debug")
                storeFile = file("${System.getProperty("user.home")}/.android/debug.keystore")
                    .takeIf { it.exists() }
                    ?: debugSigning.storeFile
                storePassword = debugSigning.storePassword
                keyAlias = debugSigning.keyAlias
                keyPassword = debugSigning.keyPassword
            }
            // Sign with v1 + v2 + v3 for maximum installer compatibility
            // (GrapheneOS and other strict installers are happiest with v1
            // present). The v1 JAR signature used to be corrupted by
            // BouncyCastle's META-INF/versions/** OSGi entries, which carry
            // POSIX permission bits; those entries are excluded in the
            // packaging block below so v1 is clean.
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Keep release & beta APKs lean by shipping ARM device ABIs only
            // (debug keeps all ABIs so x86_64 emulators continue to work).
            ndk {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            }
        }
        create("beta") {
            initWith(getByName("release"))
            applicationIdSuffix = ".beta"
            versionNameSuffix = "-beta"
            buildConfigField("boolean", "IS_BETA", "true")
            matchingFallbacks += listOf("release")
        }
        // Meadowmark theme-engine preview builds (branch: meadowmark only).
        // Installs side-by-side with release AND beta so the daily driver is untouched.
        // IS_BETA=true keeps the in-app updater from ever replacing this build.
        create("meadowmark") {
            initWith(getByName("beta"))
            applicationIdSuffix = ".meadowmark"
            versionNameSuffix = "-meadowmark"
            buildConfigField("boolean", "IS_BETA", "true")
            matchingFallbacks += listOf("beta", "release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        // Unit tests run on the plain JVM; let android.* stubs return defaults.
        unitTests.isReturnDefaultValues = true
        // Robolectric art-gate tests need the merged app manifest and drawable
        // resources (including the Meadowmark texture fixtures) on the JVM.
        unitTests.isIncludeAndroidResources = true
        // Meadowmark's art-gate renders run under Robolectric native graphics
        // and need a little more heap than the plain JVM tests.
        unitTests.all { it.maxHeapSize = "2g" }
    }

    packaging {
        resources {
            // BouncyCastle ships multi-release OSGi manifests under
            // META-INF/versions/ with POSIX permission attributes that corrupt
            // the v1 (JAR) APK signature. They're unused at runtime — excluding
            // them keeps the v1 signature valid so the APK installs everywhere
            // (including GrapheneOS).
            excludes += "META-INF/versions/**"
            excludes += "META-INF/services/**"
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Unit tests run on the JVM, which does not inherit the Gradle CLI's system
// properties. Forward the opt-in flag for the live-network Blossom test
// (BlossomLiveTest) so `-DblossomLive=1` works; it stays empty — and the test
// stays skipped — for normal builds and CI.
tasks.withType<Test>().configureEach {
    systemProperty("blossomLive", System.getProperty("blossomLive") ?: "")
}

dependencies {
    // AndroidX Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.profileinstaller)

    // Android 8 (API 26) Fix: Core Library Desugaring
    // Enables API 31+ features (like MediaRecorder(Context)) to be used safely on API 26
    // by providing backported implementations.
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.0.4")

    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // DataStore
    implementation(libs.androidx.datastore.preferences)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    // Networking
    implementation(libs.okhttp)

    // Serialization
    implementation(libs.kotlinx.serialization.json)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)

    // Crypto
    implementation(libs.bouncycastle.prov)
    implementation(libs.secp256k1.kmp)
    implementation(libs.secp256k1.kmp.jni.android)
    // Apache-2.0 BOLT-11 parser; reuse the app's existing Bouncy Castle provider.
    implementation("app.cash.lninvoice:ln-invoice:0.0.6") {
        exclude(group = "org.bouncycastle", module = "bcprov-jdk15to18")
    }
    implementation("io.arrow-kt:arrow-core:2.0.1")

    // Images
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)

    // Logging
    implementation(libs.timber)

    // QR code
    implementation(libs.zxing.core)

    // Offline AI media filtering (LiteRT 1.4.2; bare .tflite add-on weights loaded on demand)
    implementation(libs.litert)

    // Fast on-device note translation. The AAR declares minSdk 28; the app
    // manifest overrides that merge constraint and TranslationDeviceSupport
    // keeps every native call behind an API-28 + ABI runtime gate.
    implementation("com.duckduckgo.translatekit:translate-kit-android:0.5.1")

    // Media3 — video compression/transcoding (also strips embedded metadata)
    implementation(libs.media3.transformer)
    implementation(libs.media3.effect)
    implementation(libs.media3.common)
    implementation(libs.media3.container)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.database)
    implementation(libs.media3.ui)
    implementation(libs.media3.session)
    implementation(libs.media3.datasource.okhttp)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test:runner:1.5.2")
    androidTestImplementation(libs.okhttp.mockwebserver)
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Unit tests (JVM only — build-time, never shipped in the APK)
    testImplementation("junit:junit:4.13.2")
    // Meadowmark art-gate screenshots (Robolectric native graphics, JVM only).
    testImplementation("org.robolectric:robolectric:4.13")
    // Unit-test HTTP against a real socket: verifies the exact bytes/headers
    // an upload sends, which is where the Blossom breakage lived.
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
}
