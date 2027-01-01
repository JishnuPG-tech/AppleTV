# Serverless Supabase Migration & Troubleshooting Log

Complete record of migrating the `tg-stream` backend from the suspended Render server (`tg-stream-ml2y.onrender.com`) to **Supabase Edge Functions + `pg_cron`**, along with every issue encountered, fixed, and still open.

---

## 1. Supabase Project & Architecture

- **Project Name:** `tg-stream`
- **Project Ref:** `vwihqhipirvimawvjpnr`
- **Region:** `eu-north-1`
- **Base Edge Function URL:** `https://vwihqhipirvimawvjpnr.supabase.co/functions/v1`
- **Android APK (`JishnuPG-tech/AppleTV`):** `DEFAULT_BASE_URL` in `app/src/main/java/com/appletv/clone/data/ApiConfig.kt` points to:
  ```text
  https://vwihqhipirvimawvjpnr.supabase.co/functions/v1/api
  ```
- **Local Streaming Engine:** `apex-android` (`libapex_stream.so`, embedded Rust `grammers_client` MTProto server) runs on `http://127.0.0.1:19876` on the phone.

### Postgres Tables (`public`)
- `media_items` (146 rows after duplicate cleanup)
- `users` (2 rows — `$argon2id$` password hashes)
- `metadata_overrides` (10 locked override rows)
- `review_queue` (2 rows)
- `watch_progress` (0 rows)
- `user_watch_progress` (0 rows)

> **Security Note:** Row Level Security (RLS) is currently **disabled** on all 6 tables in `public`. Explicit `GRANT SELECT, INSERT, UPDATE, DELETE` was given to `service_role` so Edge Functions work cleanly.

---

## 2. Deployed Edge Functions (`verify_jwt = false`)

### `api` (`version 13`, `ACTIVE`)
URL: `https://vwihqhipirvimawvjpnr.supabase.co/functions/v1/api`

| Method & Route | Description |
| :--- | :--- |
| `GET /ping`, `/keepalive`, `/heartbeat`, `/health` | Health check + boolean-only secret diagnostics (`has_api_id`, `has_api_hash`, `has_bot_token`, `has_session`, `has_tmdb_key`, `channel`) |
| `GET /tg-stream/catalog` | Returns `{ count, items }` from `public.media_items` |
| `GET /tg-stream/search?q=...` | Searches catalog by title, overview, genre, year, language, cast |
| `GET /tg-stream/upcoming?region=IN&kind=...&lang=...` | Fetches trending movies/TV + top Indian OTT releases + upcoming (up to **60 items**, all with posters, plus TMDB `/watch/providers` `w92` logos) |
| `GET /tg-stream/trailer/:kind/:tmdb_id` | Returns YouTube trailer key from TMDB |
| `GET /tg-stream/subtitles/:imdb_id` | Returns empty fallback JSON (`{ ok: true, subtitles: [] }`) |
| `POST /tg-stream/crash` | Accepts crash reports (`{ ok: true }`) |
| `GET /tg-stream/progress` / `POST /tg-stream/progress` | Reads/saves watch progress in `user_watch_progress` or `watch_progress` |
| `GET /tg-stream/engine/config` | Bearer-auth endpoint returning `{ ok, api_id, api_hash, bot_tokens, session_string, channel }` for `LocalStreamEngine` |
| `POST /tg-stream/auth/login` | Verifies `$argon2id$` (via `hash-wasm`) and SHA-256 passwords |
| `POST /tg-stream/auth/register` | Creates pending user and sends Telegram admin inline buttons (`approve:` / `reject:`) |
| `GET /tg-stream/review`, `/overrides`, `/filenames` | Admin/ops endpoints (`APEX_OPS_KEY` or admin Bearer token) |
| `DELETE /tg-stream/item/:id` | Deletes item from `media_items` (admin/ops) |
| `GET /tg-stream/admin/users` | Lists users (admin/ops) |
| `POST /tg-stream/admin/users/{revoke,restore,reset-password,expiry}` | User management (admin/ops) |

### `telegram-webhook` (`ACTIVE`)
URL: `https://vwihqhipirvimawvjpnr.supabase.co/functions/v1/telegram-webhook`
- Indexes new Telegram `channel_post` / `edited_channel_post` / `message` media into `public.media_items`
- Handles `approve:<email>` / `reject:<email>` inline admin buttons

### `enrich-catalog` (`ACTIVE`)
URL: `https://vwihqhipirvimawvjpnr.supabase.co/functions/v1/enrich-catalog`
- Protected by `Authorization: Bearer <APEX_OPS_KEY>`
- Supports `?force=true` to re-parse from `variants[0].file_name` and skip `manual_override`

### `pg_cron` + `pg_net`
- Extensions enabled: `pg_cron`, `pg_net`
- Scheduled job: `enrich-catalog-daily` — `0 3 * * *` (daily at 03:00 UTC), `active: true`

---

## 3. Edge Function Secrets & Aliases

Configured in **Supabase Dashboard → Project Settings → Edge Functions → Secrets**:

| Logical Name | Accepted Secret Key Names | Verified on `/ping` |
| :--- | :--- | :--- |
| Telegram API ID | `TELEGRAM_API_ID` or `API_ID` | `has_api_id: true` |
| Telegram API Hash | `TELEGRAM_API_HASH` or `API_HASH` | `has_api_hash: true` |
| Bot Token(s) | `TELEGRAM_BOT_TOKEN` or `BOT_TOKEN` (`MULTI_BOT_TOKENS` / `BOT_TOKENS`) | `has_bot_token: true` |
| User MTProto Session | `USER_SESSION_STRING` (also `TELEGRAM_SESSION`, `SESSION_STRING`, `USER_SESSION`, `MTPROTO_SESSION`, `SESSION_TOKEN`) | `has_session: true` |
| TMDB Key | `TMDB_API_KEY` | `has_tmdb_key: true` |
| Channel Username | `TELEGRAM_CHANNEL_USERNAME` or `CHANNEL_USERNAME` (default: `jellyfinx`) | `"jellyfinx"` |
| Admin Telegram ID | `ADMIN_TELEGRAM_USER_ID` or `ADMIN_ID` | — |
| Webhook Secret | `TELEGRAM_WEBHOOK_SECRET` | optional |
| Ops Key | `APEX_OPS_KEY` | active (`401` when missing) |

---

## 4. Problems Faced & Fixes Applied

1. **`permission denied for table media_items`**
   - *Fix:* Granted `SELECT, INSERT, UPDATE, DELETE` to `service_role` on all 6 tables in `public`.
2. **Android APK still pointed at suspended Render server**
   - *Fix:* Updated `ApiConfig.DEFAULT_BASE_URL` in `JishnuPG-tech/AppleTV` to `https://vwihqhipirvimawvjpnr.supabase.co/functions/v1/api`.
3. **APK "Package appears to be invalid"**
   - *Cause:* Unsigned APK, and first signed APK only verified `v3` (`v1: false`, `v2: false`).
   - *Fix:* Aligned with `zipalign -f -P 16 4` (16 KB page alignment) and signed with `--min-sdk-version 21 --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true`.
4. **GitHub release asset upload `HTTP 401: Bad credentials`**
   - *Cause:* Remote VM GitHub proxy authenticates `api.github.com` and `git`, not `uploads.github.com`.
   - *Fix:* Uploaded signed R8 APKs to Google Drive instead.
5. **Admin login "Invalid email or password"**
   - *Cause:* Existing users in Postgres have `$argon2id$` hashes from the old Rust server; `api` initially only checked SHA-256.
   - *Fix:* Added `argon2Verify` (`https://esm.sh/hash-wasm@4.12.0`) to `api`.
6. **`/tg-stream/upcoming` returned `401` (empty New tab)**
   - *Cause:* Invalid `TMDB_API_KEY` in Secrets.
   - *Fix:* Updated secret and upgraded `/tg-stream/upcoming` to return 60 trending + Indian OTT + upcoming items with 100% posters and `/watch/providers` logos.
7. **`/tg-stream/engine/config` returned `503`**
   - *Cause:* Secrets were saved as `API_ID`, `API_HASH`, `BOT_TOKEN`, and `USER_SESSION_STRING` instead of `TELEGRAM_*`.
   - *Fix:* Added all secret aliases to `api`.
8. **`USER_SESSION_STRING` ignored by `libapex_stream.so`**
   - *Cause:* `USER_SESSION_STRING` is a **Pyrogram** session string (not `grammers` binary format), and `apex-android/src/lib.rs` didn't accept or decode a session string.
   - *Fix:* Added `session_string` parameter to `LocalStreamEngine.kt` + `apex-android/src/lib.rs`, added a Pyrogram v1 (267 B) / v2 (271 B) → `grammers_session::Session` decoder (`insert_dc` + `set_user`), prioritized `"user"` client ahead of bots, and tried all connected clients in `stream_local`.
   - *Verified via Shizuku `curl`:*
     - `GET http://127.0.0.1:19876/ping` → `{"alive":true,"bots_connected":2,"service":"apex-android","status":"ok"}`
     - `GET http://127.0.0.1:19876/stream/3907801136/312/video.mp4` (`--range 0-100`) → `HTTP/1.1 206 Partial Content`, `content-range: bytes 0-100/4194304000`
9. **Startup race baking dead cloud URLs into `MediaItem`**
   - *Cause:* `CatalogRepository.kt` called `ApiConfig.streamUrl()` while `LocalStreamEngine.isRunning()` was still `false` (engine takes ~2.5s to start).
   - *Fix:* Changed `ApiConfig.streamUrl()` to check `LocalStreamEngine.isAvailable()`.
10. **Fake/duplicate catalog items (`Moon Knight` 2019, `Lanterns` 2014, `Linkz China Town` 2025)**
    - *Fix:* Deleted 6 fake/duplicate rows from `public.media_items` (152 → 146 items).
11. **`HTTP 416 Range Not Satisfiable` + `curl: (18)` on MKV seek probes**
    - *Fix:* Changed `stream_local` in `apex-android/src/lib.rs` to return `200 OK` with `Content-Length: 0` on out-of-bounds `Range` requests, and reduced `resolve_media` timeout to `6s`.
12. **Added URL logging to `ExoEngine.kt`**
    - `Log.e("AppleTVPlayer", "ExoPlayer ${error.errorCodeName} url=${player.currentMediaItem?.localConfiguration?.uri}", error)`

---

## 5. Open Issues to Resolve Next

1. **2 GB+ Playback Still Shows `ERROR_CODE_IO_BAD_HTTP_STATUS` (`404`) in ExoPlayer:**
   - Even though `curl` on `http://127.0.0.1:19876/stream/3907801136/312/video.mp4` returns `HTTP/1.1 206 Partial Content` (`content-range: bytes 0-100/4194304000`), ExoPlayer still reports `404` on `v5-signed.apk`.
   - Next diagnostic: run `logcat -d -s AppleTVPlayer | tail -n 20` on `app-arm64-v8a-release-v5-signed.apk` to capture the exact `url=...` printed by `ExoEngine.kt`.
2. **Harden `telegram-webhook` redeploy:**
   - Redeploying `telegram-webhook` with `chat_id` normalization (`-100` strip), existing `(chat_id, message_id)` lookup, and `metadata_overrides` locking failed to bundle once because `_shared/metadata.ts` was omitted from the upload. Re-deploy with both `telegram-webhook/index.ts` and `_shared/metadata.ts`.
3. **Enable RLS on `public` tables:**
   - Add appropriate RLS policies before enabling Row Level Security on the 6 exposed tables.
