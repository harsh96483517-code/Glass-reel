# Glass Reels: performance audit and fixes

## Read this first
Same limits as the size task: this environment has **no network, no Android SDK, no device**. Therefore **nothing was built, run,
profiled or benchmarked here** and **no performance number is claimed**. What follows is a source-level audit: every item below
was verified by reading the code, then fixed. Whether the app is "zero-lag" can only be shown on your phone, so the app now
contains a real measurement tool (Settings > Performance > Measure smoothness, see section 5).

Regression tests, ANR/crash/leak checks and profiler runs were **not executed**. The Kotlin was checked only for brace/import
consistency. Please build, then test the list in section 4.

## 1. Verified problems, ranked

| # | Sev. | Where | Cause (verified in source) | Fix |
|---|---|---|---|---|
| 1 | High | `ui/Playback.kt` `play()`, `ui/Panels.kt` `ReelsPage` | Every swipe rebuilt the player with ONE item: no preloading, so each reel waited for file open + decoder start (black frame, delayed start). | New `Playback.playInQueue`: the player keeps previous / current / next prepared (max 3 items, `neighbourIds`). A swipe to a neighbour is a seek inside a prepared playlist; the window then slides by one. Whole library is never loaded. One player, never recreated. |
| 2 | High | `ReelsPage` / `AppRoot` player effect | `Subs.find` (a MediaStore query + file conversion) ran **before** `pb.play`, delaying the start of every video. | Playback starts immediately; the subtitle is looked up afterwards (`loadSubtitleAsync`) and attached only if one exists. "No subtitle" results are remembered (`Subs.noSubtitle`). |
| 3 | High | `AppViewModel.init` | 5 SQLite reads (3 flag queries, history, collections) on the **main thread** at cold start. | Read once off the main thread (`FlagStore.loadAll`, one query). `refresh()` waits for the hidden set before publishing the library, so hidden videos can never flash on screen. |
| 4 | High | `ui/Panels.kt` `ReelsPage`, `PlayerPage` | `while (true) { tick; delay(250) }` ran forever: also while paused, and in the background (during background audio) = needless CPU wake-ups and battery use. | `ProgressTicker`: ticks only while playing AND the app is visible (lifecycle-aware). |
| 5 | Med | `ui/Screens.kt` `SearchSheet` | Per key press, `lowercase()` was allocated for name/folder/mime of **every** video on the main thread. | Lower-cased search index built once per library change (off-thread, only while the sheet is open); filtering runs on `Dispatchers.Default` after a 90 ms pause. |
| 6 | Med | `ui/AppRoot.kt` page lambdas | Liked / Saved / Folder / Collection lists were re-filtered on **every** recomposition of the root (any selection tap, state change). | Built with `remember(visible, key)`; stable list instances also make `VideoGridPage`'s sort memo effective. |
| 7 | Med | `ui/Playback.kt` | ExoPlayer was created at app start (even if no video is ever opened) and used its default target buffer (~130 MB), too much for 2-3 GB phones. | Lazy creation on first use; `DefaultLoadControl` with a 16 MB (low-RAM) / 40 MB target, 25 s max buffer, no back buffer; decoder fallback enabled. |
| 8 | Med | `data/ThumbLoader.kt`, `rememberThumb` | A cached thumbnail still started as `null` and appeared one frame late (flicker); no reaction to memory pressure; same cache size on weak devices. | Synchronous `peek`, `onTrimMemory` handling (`trim`), smaller cache on small heaps. Decode concurrency was already limited to 3 and requests are cancelled when a cell leaves the screen. |
| 9 | Med | `AppViewModel.refresh` | Resume + permission result could start two library scans at once. | Previous scan is cancelled when a new one starts. |
| 10 | Low | `data/FlagStore.kt` | `WHERE kind = ?` and `collection_items WHERE video_id = ?` could not use the primary keys; no WAL (reads wait for writes). | DB v2: two indexes (created on upgrade, **no data touched**), WAL on, one-query load. |
| 11 | Low | `ui/Components.kt`, `AppRoot` | `RoundedCornerShape`, gradient `Brush` and `GlassAppearance` objects re-created for every cell / recomposition. | Hoisted / remembered. |

Checked and found **not** to be a problem (no change): thumbnail decoding already runs on `Dispatchers.IO`, at the requested size
(`loadThumbnail(Size)`, never a full video frame, no `MediaMetadataRetriever` in the grid path); the memory cache is bounded
(LRU, byte-sized); the grids use stable keys and (now) `contentType`; the seek bar already isolates its recomposition
(`ReelProgress`); there is exactly one player, listener, session and controller; no Activity/Context is held by a singleton
(`Playback` uses the application context, `BrightnessState.window` lives in the composition); the receiver is unregistered;
MediaStore scanning is off the main thread and not repeated on resume unless the library is empty or permission changed.

Not changed on purpose:
* **GPU cost of Liquid Glass over live video** (about nine glass surfaces sampling a video layer every frame). This is the
  design; making it cheaper means changing how it looks, which you excluded. If the measurement shows slow frames only on
  video screens, this is the likely cause; options then are fewer glass controls on the video or a lower `glassDiffusion`
  there. Respecting *Reduce motion* is unchanged.
* Disk thumbnail cache: Android's `loadThumbnail` already keeps its own on-disk cache in the media provider; a second one would
  cost storage and add code for no measured gain.
* No `JankStats`/Macrobenchmark dependency: they need a connected device; the built-in FrameMetrics tool replaces them.

## 2. Files modified
`ui/Playback.kt` (rewritten), `ui/Panels.kt`, `ui/AppRoot.kt`, `ui/AppViewModel.kt`, `ui/Screens.kt`, `ui/Components.kt`,
`ui/Settings.kt`, `ui/Subs.kt`, `data/FlagStore.kt`, `data/ThumbLoader.kt`, `MainActivity.kt`, `app/build.gradle.kts` (test
dependency), `.github/workflows/release.yml` (non-blocking unit-test step). New: `ui/FrameMonitor.kt`,
`app/src/test/.../CoreLogicTest.kt`, this report.

## 3. Behaviour and data safety
No feature was removed. Existing likes, saves, hidden videos, collections and history are untouched (the DB upgrade only adds
indexes). Reels still loop one video; Next/Previous from the notification, subtitles, PiP, background audio, speed, volume and
brightness use the same code paths as before (subtitles may restart the current video once, only when a subtitle file exists).

## 4. What you must test on the phone (not executed here)
Reels: swipe fast up and down 30 times, hide a reel, shuffle, change folders; notification Next/Previous; subtitles (load file,
auto-detected); PiP and back; lock the screen with background audio on; vault open/close; search with a few thousand videos;
Home scroll; delete confirmation; rotation; app lock. Then measure (section 5).

## 5. How to measure (real numbers)
Settings > Performance > **Measure smoothness** > Start, use the app for a minute, return and Stop. It prints frames, slow-frame
percentage, frozen frames and median / 90th / 99th percentile frame time using the system's FrameMetrics. Do it once on the old
build (v0.4.x) and once on this one to get a true before/after. App start time and memory: Android Studio Profiler or
`adb shell am start -W com.harsh.glassreels/.MainActivity` and `adb shell dumpsys meminfo com.harsh.glassreels`.

## 6. Build and test status
| Item | Status |
|---|---|
| `assembleDebug` / `assembleRelease` | **not run here**; CI builds both release variants |
| Unit tests (`CoreLogicTest`: durations, sizes, preload window logic) | written, **not run here**; CI runs them (non-blocking) |
| Instrumentation tests, profiler, ANR / leak / crash checks | **not available / not run** |
| Final APK | produced by CI (`GlassReels-v0.4.<run>.apk`), not by this session |

## 7. Remaining limitations
Glass-over-video GPU load (above); the first frame after a long jump (not a neighbour) still needs a fresh decoder start;
a subtitle found for a reel restarts that reel once; `loadThumbnail` quality/size is chosen by Android.
