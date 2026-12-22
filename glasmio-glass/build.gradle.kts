plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}
android { namespace = "io.github.neoruaa.glasmio.glass" }
dependencies {
    api(platform("androidx.compose:compose-bom:2026.09.00"))
    api("androidx.compose.ui:ui")
    api("androidx.compose.foundation:foundation:1.12.1")
    api("androidx.compose.material3:material3:1.4.0")
    testImplementation("junit:junit:4.13.2")
    api(project(":glasmio-core"))
    api(project(":glasmio-icons"))
    api("io.github.kyant0:shapes:1.2.1")
}

// -PbaselineBuild=true (size measurement) builds every ABI like the original project did.
val baselineBuild = providers.gradleProperty("baselineBuild").orNull == "true"

android {
    ndkVersion = "27.1.12297006"
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "3.22.1" } }
    defaultConfig {
        consumerProguardFiles("consumer-rules.pro")
        // Build the native liquid-menu library only for real phones (arm64 + 32-bit ARM): faster CI, nothing unused packaged.
        if (!baselineBuild) ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }
}
