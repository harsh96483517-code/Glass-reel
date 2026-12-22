# ---- R8 rules for Glass Reels (release builds). AndroidX, Compose, Media3, Biometric and Glasmio ship their own
# ---- consumer rules inside their AARs; only what is specific to this app is listed here.

# JNI: Glasmio's native liquid-menu field is looked up by name from C++ (also shipped by glasmio-glass itself).
-keep class io.github.neoruaa.glasmio.glass.LiquidMenuNativeField { *; }

# Service declared in the manifest and bound by the Media3 MediaController.
-keep class com.harsh.glassreels.PlaybackService { *; }

# Remove Kotlin's runtime null-check intrinsics (pure size / speed win; no behaviour change in release).
-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    static void checkNotNull(java.lang.Object);
    static void checkNotNull(java.lang.Object, java.lang.String);
    static void checkNotNullParameter(java.lang.Object, java.lang.String);
    static void checkParameterIsNotNull(java.lang.Object, java.lang.String);
    static void checkNotNullExpressionValue(java.lang.Object, java.lang.String);
    static void checkExpressionValueIsNotNull(java.lang.Object, java.lang.String);
    static void checkReturnedValueIsNotNull(java.lang.Object, java.lang.String);
    static void checkFieldIsNotNull(java.lang.Object, java.lang.String);
}

# Annotation-only classes referenced by Guava / Media3 that are not on the Android classpath.
-dontwarn javax.annotation.**
-dontwarn org.checkerframework.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn com.google.j2objc.annotations.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn kotlinx.coroutines.debug.**
