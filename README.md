# Vuro — Android Streaming App

Native Kotlin + Jetpack Compose Android streaming application powered by a custom Rust MTProto backend (`tg-stream`), PostgreSQL (Supabase), TMDB metadata, and dual playback engines (Media3 ExoPlayer + LibVLC).

> Full technical documentation, architecture, and roadmap: [PROJECT_DOCUMENTATION.md](PROJECT_DOCUMENTATION.md)

## Features
- **Modern Compose UI:** Home, Vuro+, Upcoming, Library, Search, Detail Sheet, Settings, and custom Glass Navigation Bar.
- **Dual Playback Engines:** Media3 ExoPlayer + LibVLC with automatic decoder fallback, quality variant selection, audio/subtitle tracks, playback speed, and seeking.
- **Crash-Safe Resumable Downloads:** Persistent manifest + segmented transfers (`Download/FlashFile/`), download queue (max 2 concurrent), auto-resume on network recovery, `Wi-Fi only`, and notification toggle support.
- **Auth & Admin Approval:** Encrypted credential storage (`EncryptedSharedPreferences`, fail-closed), persistent **Approval pending** screen across app restarts, background approval/rejection notifications (`ApprovalCheckJobService`), and Telegram inline Approve/Reject workflow via the backend.
- **Offline Catalog Cache & Progress Sync:** Persists the last good catalog locally and syncs per-user watch progress (`user_watch_progress`) with the backend.

## Build & Install

```powershell
.\gradlew.bat assembleRelease
adb -s <DEVICE_ID> install -r app\build\outputs\apk\release\app-arm64-v8a-release.apk
```

## Related Repository
- **Canonical Backend:** [cybetron-hack/tg-stream](https://github.com/cybetron-hack/tg-stream)

## License
Released under the [MIT License](LICENSE).
