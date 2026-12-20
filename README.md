# Glass Reels v0.3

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
