plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// -PbaselineBuild=true builds the UNoptimized release (no R8, all ABIs) so CI can measure the size difference.
val baselineBuild = providers.gradleProperty("baselineBuild").orNull == "true"

android {
    namespace = "com.harsh.glassreels"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "com.harsh.glassreels"
        minSdk = 31
        targetSdk = 36
        // CI passes -PversionCode=<run number> -PversionName=0.4.<run number>; the in-app updater compares these.
        versionCode = (project.findProperty("versionCode") as String?)?.toIntOrNull() ?: 1
        versionName = (project.findProperty("versionName") as String?) ?: "0.4.0"
        if (!baselineBuild) {
            // Real phones only: 64-bit ARM (e.g. Galaxy A16 5G) and 32-bit ARM. x86 / x86_64 are emulator-only.
            // One universal APK is kept (not per-ABI splits) so the in-app updater always finds a single .apk.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    packaging {
        // .so files are stored compressed inside the APK (smaller download; minSdk 31 extracts them at install).
        jniLibs { useLegacyPackaging = true }
        resources {
            excludes += setOf("DebugProbesKt.bin", "kotlin-tooling-metadata.json", "/META-INF/{AL2.0,LGPL2.1}")
        }
    }
    lint {
        // lintVitalRelease must never be the reason a release APK is not produced.
        checkReleaseBuilds = false
        abortOnError = false
    }
    // One fixed key for every release, so each new APK installs over the previous one (needed for auto update).
    // Prefer GitHub Secrets KEYSTORE_PASSWORD / KEY_PASSWORD. The fallback is the historic default, kept ONLY so
    // APKs already signed with app/release.jks can still be updated (see APK_SIZE_REPORT.md > Signing).
    signingConfigs {
        create("release") {
            storeFile = file("release.jks")
            // GitHub Actions sets an unset secret to an EMPTY string, so blank counts as "not provided".
            storePassword = System.getenv("KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() } ?: "glassreels-release"
            keyAlias = "glassreels"
            keyPassword = System.getenv("KEY_PASSWORD")?.takeIf { it.isNotBlank() } ?: "glassreels-release"
        }
    }
    buildTypes {
        release {
            isDebuggable = false          // release builds run Compose far smoother than debug builds
            isMinifyEnabled = !baselineBuild
            isShrinkResources = !baselineBuild
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }
}
dependencies {
    implementation(project(":glasmio-scaffold"))
    // glasmio-preference is intentionally NOT a dependency: the app does not use its preference screens.
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.fragment:fragment:1.8.5")
    implementation("androidx.biometric:biometric:1.1.0")
    // Media3: only what the player really needs. No DASH / HLS / SmoothStreaming / Transformer / ima / cast.
    implementation("androidx.media3:media3-exoplayer:1.8.0")   // ExoPlayer (progressive playback, SRT/ASS/SSA/VTT parsers)
    implementation("androidx.media3:media3-ui:1.8.0")          // PlayerView (TextureView surface)
    implementation("androidx.media3:media3-session:1.8.0")     // MediaSessionService, notification, audio focus integration
    testImplementation("junit:junit:4.13.2")
}
