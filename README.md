# AppleTV — Android Streaming App

Native Kotlin + Jetpack Compose Android streaming application powered by a custom Rust MTProto backend (`tg-stream`), PostgreSQL (Supabase), TMDB metadata, and dual playback engines (Media3 ExoPlayer + LibVLC).

> Full technical documentation, commit log, and roadmap: [PROJECT_DOCUMENTATION.md](PROJECT_DOCUMENTATION.md)

## Features
- **Modern Compose UI:** Home, Originals, Upcoming, Library, Search, Detail Sheet, Settings, and custom Glass Navigation Bar.
- **Dual Playback Engines:** Media3 ExoPlayer + LibVLC with quality variant selection, audio/subtitle tracks, playback speed, and seeking.
- **Resumable Downloads:** Seal-inspired format picker, configurable save location, `RandomAccessFile` + `.part`/`.pos` checkpointing, HTTP `206` + `Content-Range` resume verification, `Wi-Fi only`, and notification toggle support.
- **Auth & Admin Approval:** Encrypted credential storage (`EncryptedSharedPreferences`, fail-closed), dedicated **Registration Pending** screen, and Telegram inline Approve/Reject workflow via the backend.
- **Offline Catalog Cache & Progress Sync:** Persists the last good catalog locally and syncs per-user watch progress (`user_watch_progress`) with the backend.

## Build & Install

```powershell
.\gradlew.bat assembleDebug
adb -s <DEVICE_ID> install -r app\build\outputs\apk\debug\app-arm64-v8a-debug.apk
```

## Related Repository
- **Canonical Backend:** [cybetron-hack/tg-stream](https://github.com/cybetron-hack/tg-stream)

## License
Released under the [MIT License](LICENSE).
