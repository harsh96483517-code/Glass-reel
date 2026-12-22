# Glass Reels v0.4

Offline video library built on the real Glasmio 0.1.6 Liquid Glass modules (included as source modules).

## Build (GitHub Actions)
Push this folder to a GitHub repo. The workflow `.github/workflows/build.yml` builds `app-debug.apk`
(needs JDK 21, Android SDK 37.1, NDK 27.1.12297006, CMake 3.22.1 — the workflow installs them).
Local: `./gradlew :app:assembleDebug`

## Done in Phase 1
- Real MediaStore scan of all local videos (Android 12+ permissions, Android 13 granular, Android 14 partial access)
- Thumbnail grid (2 or 3 per row) + list layout, sort (newest/oldest/name/duration/size)
- Glasmio floating glass dock (Home, Folders, Liked, Saved) + detached floating search button
- Search sheet rising from the bottom, history + clear history, offline
- Folders (auto-detected) + Collections (references only, no file copy)
- Long-press multi-select, select all, floating action dock above main dock
- Delete with confirmation + Android system delete dialog
- Like / Save are separate and persist (SQLite)

## Added in Phase 2
- Reels tab: full-screen vertical pager, random/shuffle, tap pause/play, mute, progress, like/save/hide/info, folder source chooser; hiding removes the video from the queue and the next one plays
- In-app Media3 player: seek, +/-10s, prev/next, speed, fit/fill/crop, volume, brightness, rotate, share, info, auto-hide controls, audio focus
- Hide + protected vault (lock icon on Home): PIN or pattern (salted PBKDF2 hash only) + system fingerprint prompt; multi-select hide/unhide

## Added in Phase 3
- Settings page (gear icon on Home): theme, accent color, glass intensity, 2/3 columns, reduce motion; rescan, folder visibility, default sort, clear thumbnail cache; Reels options (shuffle, autoplay, start muted, remember position, source folders); privacy (app lock, fingerprint, change/remove PIN or pattern, auto-lock timing); storage info; about, privacy policy, licenses
- Whole-app lock: asks to unlock at start and when you return after the chosen delay; app is hidden from recent-apps screenshots while lock is on

## Not done yet
Video editor (trim/rotate/crop/speed export).

## Not compiled
This code was written without a compiler available. The first GitHub build may report errors; send them back and they get fixed.

## v0.3: player upgrades
- **Subtitles** (CC button in Reels / feed top-right and in the player's bottom row; also Settings > Reels): load SRT / ASS / SSA / VTT
  from storage (remembered per video), auto-detect next to the video where Android lets the app see it, embedded tracks listed,
  ON/OFF, size, colour, background opacity, Top / Center / Bottom. Files are converted to UTF-8 so Hindi, Arabic, CJK etc. display correctly.
- **Brightness gesture**: swipe up/down on the left ~30% of the video; glass % capsule; window-level only, reset when you leave video screens.
- **Background audio**: one shared ExoPlayer (`Playback.get`) + `PlaybackService` (MediaSessionService). Notification with title,
  thumbnail, previous / play-pause / next (they follow the list you were swiping); lock-screen + Bluetooth controls; audio focus.
  Leaving the video screens, swiping the app from recents or closing it stops everything.
- **Picture-in-Picture**: PiP button, play/pause in the window, video aspect ratio, auto-enter on Home, full screen restored on expand,
  pauses if the PiP window is dismissed.
- New permissions: FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PLAYBACK, POST_NOTIFICATIONS (asked once), WAKE_LOCK.

## v0.4
- New emblem as launcher icon (with themed/monochrome layer) and inside the app (lock screen, permission screen, Settings > About).
- Reels / feed: the circled slider button is gone; top-right now has a **1x / 2x** speed toggle. New right-rail buttons:
  **Fit to screen** (crops the video to fill the whole display, e.g. Galaxy A16 5G 20:9, no black bars; remembered) and
  **Full screen** (landscape). Video screens are edge-to-edge (system bars hidden, drawn under the camera cut-out).
- Dock: capsule with Home / Folders / Liked / Saved, then a round **Reels** button, then the round **Search** button.
- Smoother: release builds are non-debuggable, thumbnail decoding limited to 3 at a time, list items typed, lighter transitions.
- **Auto update + releases**: `.github/workflows/release.yml` builds a signed release APK on every push and, on the default branch,
  publishes a GitHub Release `v0.4.<run>`. The app checks `harsh96483517-code/Glass-reel` releases on launch (Settings > About to
  turn off or check manually) and downloads/installs the new APK.
- Signing: `app/release.jks` is committed so every build has the same signature (required for updates to install over each other).
  The default passwords are in `app/build.gradle.kts`; to keep the key private, make the repo private or move the keystore into
  GitHub Secrets (`KEYSTORE_PASSWORD`, `KEY_PASSWORD` are already read from the environment).
- First install of a release over an older *debug* build needs one uninstall (different signature).

## v0.4.2: reel layout like the ReelVault reference
Top bar: back (feed only), title, speed (1x/2x), subtitles, picture-in-picture, volume. Right rail with labels: Like, Save (bookmark),
Share, More (Info, Hide, Fit to screen, Shuffle, Folders). Bottom-left: logo avatar + folder + file name. Bottom glass bar: play/pause,
seek slider (seeks when you let go, so dragging is smooth), time 00:00 / 00:57, full screen.

## v0.4.3
- Reels tab is a clean full-screen player: no dock, a back button (goes to Home, one step) and the video fills the phone screen
  (portrait videos cover the whole 20:9 display, landscape videos stay whole). Top icons and the bottom control bar sit on the video.
- The button beside the seek slider is now "Fit to screen" (not rotate). Rotate to landscape is in More.
- Reel / player controls and the dock on video screens use the dark glass look (white icons).
- Background audio is OFF by default (Settings > Reels > Background audio to enable); minimizing pauses the video.
- Back is always one step: Reels / Liked / Saved / Folders -> Home.

## v0.4.4
- Opening a video from a folder / collection / Liked / Saved now swipes only through THAT list (before, it swiped through every video).
- Reels tab: the title is a folder chip (All videos / folder name / N folders). Tap to choose the folders; only their videos play.
