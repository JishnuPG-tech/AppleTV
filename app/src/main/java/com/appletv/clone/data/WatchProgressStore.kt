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

    /** The one rule for keys. The player and every screen must agree on it. */
    fun keyFor(item: MediaItem, episode: Episode?): String =
        if (item.isSeries && episode != null) episodeKey(item.id, episode.season, episode.number)
        else movieKey(item.id)

    /** Applies a server entry only when it is newer than the local one. */
    @Synchronized
    fun merge(context: Context, key: String, positionMs: Long, durationMs: Long, updatedAt: Long) {
        if (durationMs <= 0L) return
        val local = _entries.value[key]
        if (local != null && updatedAt <= local.updatedAt) return
        _entries.value = _entries.value + (key to ProgressEntry(key, positionMs.coerceIn(0L, durationMs), durationMs, updatedAt))
        persist(context)
    }

    private fun persist(context: Context) {
        val obj = JSONObject()
        _entries.value.forEach { (k, v) ->
            obj.put(k, JSONObject().put("pos", v.positionMs).put("dur", v.durationMs).put("ts", v.updatedAt))
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_JSON, obj.toString()).apply()
    }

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

    @Synchronized
    fun save(context: Context, key: String, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L) return
        val entry = ProgressEntry(key, positionMs.coerceIn(0L, durationMs), durationMs, System.currentTimeMillis())
        _entries.value = _entries.value + (key to entry)
        persist(context)
    }

    fun getProgress(key: String): Float = _entries.value[key]?.progress ?: 0f
    fun isCompleted(key: String): Boolean = _entries.value[key]?.isCompleted ?: false

    /** Returns the next unwatched episode in ascending (season, number) order. */
    fun nextEpisode(item: MediaItem): Episode? {
        val sorted = item.episodes.sortedBy { it.season * 1000 + it.number }
        return sorted.firstOrNull { !isCompleted(episodeKey(item.id, it.season, it.number)) }
            ?: sorted.firstOrNull()
    }
}
