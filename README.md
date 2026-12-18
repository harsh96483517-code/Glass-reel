# Glass Reels (Phase 1)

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

## Not done yet (next phases)
Reels, in-app player (Media3), Hide + protected vault, fingerprint/pattern/PIN, app lock, editor, settings.
Tapping a video currently opens it in the phone's video player app.

## Not compiled
This code was written without a compiler available. The first GitHub build may report errors; send them back and they get fixed.
