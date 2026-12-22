# APK size report: Glass Reels

## Read this first: what is and is not verified
The environment this work was done in has **no network access** (Gradle cannot download Android Gradle Plugin, Compose,
Media3 or the SF-symbol catalog) and **no Android SDK/NDK**. Therefore:

* **No APK was built here, so no "before" or "after" APK size was measured and no percentage is claimed.**
* Everything below in sections 1-4 is a **static audit of the repository** plus the **changes made** to fix what the audit found.
* The **measured** numbers will be produced by your next GitHub Actions run: the workflow now builds the old-style
  (unoptimized) release and the optimized release in the same run and writes the real before/after table
  (total, DEX, resources, assets, native libs, largest entries, % saved) to the run summary and to the artifact
  `APK_SIZE_REPORT_MEASURED.md`. Treat that file as the answer to "how much did we save".

## 1. Why the APK was large (findings, in order of likely impact)

| # | Cause | Evidence in the repo |
|---|---|---|
| 1 | **R8 / code shrinking was OFF for release.** All of AndroidX, Compose, Material3, Media3, Guava, miuix, Navigation3, Glasmio and `material-icons-extended` were packaged completely. | `app/build.gradle.kts`: `isMinifyEnabled = false`, no `isShrinkResources`. |
| 2 | **`material-icons-extended`** (thousands of icon classes) is a dependency of `glasmio-icons`, used only for ~40 fallback icons in `GlasmioIcons.kt`. Without R8 the entire set ships. | `glasmio-icons/build.gradle.kts`, `GlasmioIcons.kt`. |
| 3 | **The complete SF-symbol catalog (7,151 symbols) was packaged as assets.** glasmio-icons only keeps the used symbols when `glasmio.sfcompose.sourceRoots` is set; it was not set ("omit source selection to include the entire public catalog"). | `glasmio-icons/build.gradle.kts` (`PackageSfComposeAssets`), `scripts/package_sfcompose.py`, `gradle.properties` (property missing). |
| 4 | **Unused library code and resources of the Glasmio modules**: Tapback reaction artwork (six animated 132x132 WebPs, 2,209,820 bytes) used only by `GlasmioMessageReactionBar` / `GlasmioMessageContextMenu`, which the app never calls; Navigation3 + two miuix libraries pulled by `glasmio-scaffold` for navigation components the app does not use. | `glasmio-ui/.../drawable-nodpi/*tapback*`, `TapbackArtwork.kt`; `glasmio-scaffold/build.gradle.kts`. |
| 5 | **All four ABIs** of every native library (x86, x86_64 are emulator-only). Native code in the project: one library, `libglasmio_liquid_menu_sdf.so` (72 KB of C++ source, `-O3`); plus AndroidX graphics-path. | `glasmio-glass/src/main/cpp`, no `abiFilters` anywhere. |
| 6 | `.so` files stored page-aligned and uncompressed (default for minSdk >= 23). | no `useLegacyPackaging`. |
| 7 | App images: only `app_logo.png` 47,759 B, `ic_launcher_foreground.png` 44,834 B, `ic_launcher_monochrome.png` 34,742 B. | `app/src/main/res/drawable-nodpi`. |

**There are no 4K or 2K images and no oversized backgrounds, fonts, duplicate images or raw resources in this repository.**
The whole project is 6.5 MB of source including the Glasmio modules. The hypothesis "large images cause the size" is
false here; the causes are code shrinking, the symbol catalog, Material icons and ABIs.

Not measurable offline: the size of the SF catalog assets, the DEX size per library, the size of the packaged `.so`
files (they are produced by CMake in CI).

## 2. What was changed

| Area | Change |
|---|---|
| R8 | `isMinifyEnabled = true`, `isShrinkResources = true` for release, `proguard-android-optimize.txt` + `app/proguard-rules.pro` (JNI class kept, `PlaybackService` kept, Kotlin null-check intrinsics removed, annotation-only `-dontwarn`s). Debug is unchanged (no R8). |
| Resource shrinking | On with R8 (drops the Tapback WebPs, unused strings/layouts of libraries). |
| SF symbols | `gradle.properties`: `glasmio.sfcompose.sourceRoots=app/src/main`, so only symbols named in the Glasmio modules and in the app are packaged. |
| ABIs | `ndk.abiFilters = arm64-v8a, armeabi-v7a` in `app` and in `glasmio-glass` (x86/x86_64 removed). arm64-v8a (Galaxy A16 5G) is included. |
| Native libs | `useLegacyPackaging = true` so `.so` files are compressed in the APK. NDK/CMake **kept**: they are required, `glasmio-glass` really builds `libglasmio_liquid_menu_sdf.so` and `GlasmioMenu` loads it. |
| Packaging | Excluded `DebugProbesKt.bin`, `kotlin-tooling-metadata.json`, `META-INF/{AL2.0,LGPL2.1}`. `lint { checkReleaseBuilds = false }` so lint can never block the release APK. |
| Images | `app_logo.png` (512 px) -> 256 px lossless WebP: 47,759 B -> 8,492 B. `ic_launcher_foreground` 44,834 B -> 18,184 B and `ic_launcher_monochrome` 34,742 B -> 15,636 B (lossless WebP, same pixels). Removed the helper `logo_512.png` (245,991 B, not packaged). Icon, logo and artwork look identical. |
| Dependencies | `glasmio-preference` removed from the app's dependencies (no import of it anywhere in `app/`). The module stays in the repo. Media3 audited: only `exoplayer`, `ui` (PlayerView) and `session`; no DASH/HLS/SmoothStreaming/Transformer/IMA/cast. Nothing more can be removed without replacing PlayerView or the session service. |
| Gradle | `org.gradle.caching` and `parallel` on; heap raised with a metaspace cap; baseline switch `-PbaselineBuild=true` (R8 off, all ABIs) for measuring. No experimental flags. |
| CI | One workflow `release.yml` (there is no separate `build.yml` any more): no `platform-tools`, concurrency cancel, retry on dependency failure, baseline-vs-optimized measurement (`continue-on-error` so measuring can never block a release), size report in the job summary, GitHub Release with exactly one `.apk`. |

Deliberately **not** done:
* `-O3` -> `-Os` in the native CMake file: risks the SDF math/performance for ~tens of KB.
* Physically deleting `GlasmioMessageReactionBar` / Tapback: `GlasmioMessageContextMenu` depends on it; R8 already removes both from the release APK and a library component should not be broken.
* Per-ABI APK splits: the in-app updater downloads the first `.apk` of the latest release; several APKs would make it pick an arbitrary ABI. A single universal arm64+arm32 APK keeps the updater, the application id and the signing key compatible.
* Replacing `material-icons-extended` by hand-drawn vectors: R8 keeps only the ~40 referenced icons, the remaining gain is small compared with the risk.

## 3. Compatibility
* `applicationId` unchanged (`com.harsh.glassreels`), same keystore `app/release.jks`, same `versionCode = run number` scheme and
  tag format `v0.4.<run>`, so existing installs can update and the updater (`/releases/latest`, first `.apk` asset) keeps working.
* All app code is unchanged: Home, library, folders, search, liked/saved, reels, player, subtitles (SRT/ASS/SSA/VTT), PiP,
  background audio, session notification, vault, PIN/pattern/fingerprint, app lock, settings, themes, SQLite, updater.

## 4. Risks you must check on a phone (R8 was never run here)
R8 full mode can remove code that is only reached by reflection. The rules above cover the known cases (JNI class, service).
After the first release build test: Reels playback, subtitles, PiP, the media notification buttons, PIN/pattern/fingerprint,
auto-update dialog, the glass menus (native library) and every icon. If something fails or an icon is missing:
* build error mentioning a missing class: add `-dontwarn <package>.**` to `app/proguard-rules.pro` (the build prints the rule);
* a blank icon: add its name to `glasmio.sfcompose.keep` in `gradle.properties`;
* a crash only in release: send the crash screen/logcat; the quickest switch is `isMinifyEnabled = false` in `app/build.gradle.kts`.

## 5. Signing (important)
`app/release.jks` and its default password are committed in the repository, so they are **not secret**. They were kept because
APKs already signed with them can only be updated by APKs signed with the same key. Recommended: make the repo private or
create a new keystore, store it and its passwords in GitHub Secrets (`KEYSTORE_PASSWORD`, `KEY_PASSWORD` are already read),
and accept one uninstall/reinstall when switching keys.

## 6. Build verification
| Check | Result |
|---|---|
| `./gradlew clean` | **not run** (no network / SDK here) |
| `./gradlew :app:assembleRelease` | **not run** |
| `./gradlew :app:assembleDebug` | **not run** (debug configuration is untouched) |
| Workflow YAML | parsed successfully |
| `scripts/apk_size_report.py` | executed on test archives, output correct |
| Brace/import consistency of Kotlin sources | checked, no change to Kotlin sources in this task |
| Measured before/after sizes | **will be produced by CI** (`APK_SIZE_REPORT_MEASURED.md`) |

## 7. Remaining opportunities (measure first)
* Read the CI report's "15 largest entries" and DEX size, then decide on custom icons instead of `material-icons-extended`.
* Remove `glasmio-scaffold`'s Navigation3/miuix dependencies if R8 does not already drop them (needs a Glasmio source change).
* `-Os` for the native library; `localeFilters` for media3-ui strings; a baseline profile (speed, not size).
* ABI splits only together with an ABI-aware updater.
