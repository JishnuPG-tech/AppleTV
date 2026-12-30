package com.appletv.clone.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

data class ProgressEntry(
    val key: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
) {
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val isCompleted: Boolean
        get() = progress >= 0.90f
}

/**
 * Persistent local watch progress store backing:
 * - Blue Apple TV progress bars on movie cards & episode rows
 * - Dynamic "Play Episode X" (auto-advances to next unwatched episode)
 * - Real "Continue Watching" rail (0% < progress < 90%)
 */
object WatchProgressStore {
    private const val PREFS_NAME = "appletv_watch_progress"
    private const val KEY_JSON = "entries_json"

    private val _entries = MutableStateFlow<Map<String, ProgressEntry>>(emptyMap())
    val entries: StateFlow<Map<String, ProgressEntry>> = _entries.asStateFlow()

    fun movieKey(itemId: String): String = "movie:$itemId"
    fun episodeKey(itemId: String, season: Int, number: Int): String = "ep:$itemId:s${season}e${number}"

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_JSON, null) ?: return
        runCatching {
            val obj = JSONObject(raw)
            val map = mutableMapOf<String, ProgressEntry>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val e = obj.optJSONObject(k) ?: continue
                map[k] = ProgressEntry(
                    key = k,
                    positionMs = e.optLong("pos", 0L),
                    durationMs = e.optLong("dur", 0L),
                    updatedAt = e.optLong("ts", 0L),
                )
            }
            _entries.value = map
        }
    }

    fun save(context: Context, key: String, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L) return
        val entry = ProgressEntry(
            key = key,
            positionMs = positionMs.coerceIn(0L, durationMs),
            durationMs = durationMs,
            updatedAt = System.currentTimeMillis(),
        )
        val updated = _entries.value.toMutableMap().apply { put(key, entry) }
        _entries.value = updated
        runCatching {
            val obj = JSONObject()
            updated.forEach { (k, v) ->
                obj.put(k, JSONObject().apply {
                    put("pos", v.positionMs)
                    put("dur", v.durationMs)
                    put("ts", v.updatedAt)
                })
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_JSON, obj.toString())
                .apply()
        }
    }

    fun getProgress(key: String): Float = _entries.value[key]?.progress ?: 0f
    fun isCompleted(key: String): Boolean = _entries.value[key]?.isCompleted ?: false

    /** Returns the next unwatched episode in ascending (season, number) order. */
    fun nextEpisode(item: MediaItem): Episode? {
        val sorted = item.episodes.sortedBy { it.season * 1000 + it.number }
        return sorted.firstOrNull { !isCompleted(episodeKey(item.id, it.season, it.number)) }
            ?: sorted.firstOrNull()
    }

    /** Pulls saved progress entries from the backend and merges newer timestamps locally. */
    suspend fun syncFromServer(context: Context, config: ApiConfig) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val token = config.authToken.ifBlank { config.apiKey }
        if (token.isBlank()) return@withContext
        runCatching {
            val conn = (java.net.URL("${config.baseUrl}/tg-stream/progress").openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 8_000
                setRequestProperty("Authorization", "Bearer $token")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return@withContext
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val arr = org.json.JSONObject(body).optJSONArray("entries") ?: return@withContext
            val merged = _entries.value.toMutableMap()
            var changed = false
            for (i in 0 until arr.length()) {
                val e = arr.optJSONObject(i) ?: continue
                val key = e.optString("key").ifBlank { e.optString("item_id") }.ifBlank { continue }
                val pos = e.optLong("position_ms", e.optLong("pos", 0L))
                val dur = e.optLong("duration_ms", e.optLong("dur", 0L))
                val ts = e.optLong("updated_at", e.optLong("ts", 0L))
                val existing = merged[key]
                if (dur > 0L && (existing == null || ts > existing.updatedAt)) {
                    merged[key] = ProgressEntry(key = key, positionMs = pos, durationMs = dur, updatedAt = ts)
                    changed = true
                }
            }
            if (changed) {
                _entries.value = merged
                val obj = JSONObject()
                merged.forEach { (k, v) ->
                    obj.put(k, JSONObject().apply {
                        put("pos", v.positionMs)
                        put("dur", v.durationMs)
                        put("ts", v.updatedAt)
                    })
                }
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_JSON, obj.toString())
                    .apply()
            }
        }
    }

    /** Pushes a single progress entry to the backend (best-effort, non-blocking). */
    suspend fun pushToServer(config: ApiConfig, key: String, positionMs: Long, durationMs: Long) =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val token = config.authToken.ifBlank { config.apiKey }
            if (token.isBlank() || durationMs <= 0L) return@withContext
            runCatching {
                val payload = JSONObject().apply {
                    put("key", key)
                    put("item_id", key)
                    put("position_ms", positionMs)
                    put("duration_ms", durationMs)
                    put("updated_at", System.currentTimeMillis())
                }.toString()
                val conn = (java.net.URL("${config.baseUrl}/tg-stream/progress").openConnection() as java.net.HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 6_000
                    readTimeout = 8_000
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Content-Type", "application/json")
                }
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                conn.responseCode
                conn.disconnect()
            }
        }
}
