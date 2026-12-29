# FlashFile — Complete Plan to Embed Rust Backend Inside Android APK

This folder is a clean, isolated copy of `android-app/` and `rust-backend/`. The original workspace in `AppleTV/` remains untouched.

## 1. Goal
- Run the **Rust MTProto streaming engine (`apex-tg-rust`) natively inside the Android APK** on `127.0.0.1:19876` (`arm64-v8a`).
- Keep the **Render backend (`https://tg-stream-ml2y.onrender.com`)** active for:
  - User authentication & registration (`/auth/login`, `/auth/register`, Argon2id + Supabase Postgres)
  - Telegram bot admin commands (`/users`, `/adduser`, `/revoke`, `/restore`, `/kick`, `/resetpass`, `/expire`)
  - Channel indexing, `file_name` / `variants[]` extraction, 24h auto-reindex & auto-enrich
  - TMDB genres, provider logos, and the `Upcoming` feed
  - Fallback streaming for `> 2 GB` files (or whenever local engine is stopped)

## 2. Target Workspace Structure (`FlashFile/rust-backend/`)
```text
FlashFile/rust-backend/
├── Cargo.toml                  # [workspace] members = ["apex-core", "apex-server", "apex-android"]
├── apex-core/                  # Shared library: models, ranges, cache, pool, stream (no axum/pg/sqlite)
├── apex-server/                # Existing Render binary (depends on apex-core)
└── apex-android/               # New cdylib crate compiled with cargo-ndk for arm64-v8a
    ├── Cargo.toml              # crate-type = ["cdylib"]
    └── src/lib.rs              # JNI exports + 127.0.0.1:19876 Axum streaming server
```

## 3. Prerequisites (One-Time Setup)
```powershell
rustup target add aarch64-linux-android
cargo install cargo-ndk
```
Also ensure Android NDK is installed in Android Studio (**SDK Manager → SDK Tools → NDK (Side by side)**).

## 4. Phase-by-Phase Execution

### Phase 1 — Split `rust-backend/` into Workspace
1. Create `apex-core/` containing `models.rs`, `ranges.rs`, `cache.rs`, `pool.rs`, and MTProto chunk fetching from `stream.rs`.
2. Move Render-specific code (`main.rs`, `config.rs`, `db.rs`, `pg.rs`, `metadata.rs`, `subtitles.rs`, `upcoming.rs`) into `apex-server/`.
3. Run `cargo check --workspace` to confirm zero regressions for Render.

### Phase 2 — Create `apex-android` (`libapex_stream.so`)
1. Expose 3 JNI functions in `apex-android/src/lib.rs`:
   - `nativeStart(port: Int, apiId: String, apiHash: String, tokenCsv: String, channel: String): Boolean`
   - `nativeStop()`
   - `nativeIsRunning(): Boolean`
2. Spawn a dedicated Tokio runtime on a background thread serving:
   - `GET /ping` → `200 OK`
   - `GET /stream/:chat_id/:message_id/video.mp4` → `MtprotoStreamer::stream_video` (HTTP 206 Range + `24 MB` `ChunkCache` + multi-bot failover)
3. Build directly into Android `jniLibs`:
   ```powershell
   cargo ndk -t arm64-v8a -o ..\android-app\app\src\main\jniLibs build --release -p apex-android
   ```

### Phase 3 — Android Integration (`FlashFile/android-app/`)
1. Create `LocalStreamEngine.kt` loading `System.loadLibrary("apex_stream")`.
2. Start `LocalStreamEngine` on app foreground (with keys from `EncryptedSharedPreferences`, never hardcoded plaintext in APK), and stop cleanly when backgrounded (`ProcessLifecycleOwner`) for **0% idle battery drain**.
3. Update `ApiConfig.streamUrl(chatId, messageId)`:
   - If `LocalStreamEngine.isRunning()` → `http://127.0.0.1:19876/stream/$chatId/$messageId/video.mp4`
   - Else → `https://tg-stream-ml2y.onrender.com/tg-stream/stream/$chatId/$messageId/video.mp4`
4. Update `app/src/main/res/xml/network_security_config.xml` to allow cleartext **only** for `127.0.0.1`:
   ```xml
   <domain-config cleartextTrafficPermitted="true">
       <domain includeSubdomains="false">127.0.0.1</domain>
   </domain-config>
   ```

### Phase 4 — Verification
1. Build `.\gradlew.bat assembleDebug` in `FlashFile/android-app/`.
2. Install `app-arm64-v8a-debug.apk` via ADB.
3. Confirm `http://127.0.0.1:19876/ping` responds inside the app.
4. Test playback & downloads (Pause/Resume/Seek) for both `< 2 GB` (local engine) and `> 2 GB` (Render sidecar fallback).
5. Check RAM overhead via `adb shell dumpsys meminfo com.appletv.clone`.

## 5. Key Guardrails
- **No Python / Pyrogram in APK** — pure Rust `grammers-client` only.
- **No hardcoded secrets in APK** — load credentials via `EncryptedSharedPreferences`.
- **Keep `ChunkCache` at `24 MB`** and max `3–4` concurrent chunks on mobile to avoid throttling & heat.
