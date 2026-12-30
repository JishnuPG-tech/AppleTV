package com.appletv.clone.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * The only code that talks to /tg-stream/progress. It owns its scope, so a save started while
 * the player is closing is not cancelled with the screen.
 *
 * The server key is (item_id, episode_number) with no season column, so seasons above 1 are
 * encoded as season * 1000 + episode. Movies use 0.
 */
object ProgressSync {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun push(context: Context, item: MediaItem, episode: Episode?, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L) return
        val number = when {
            episode == null || !item.isSeries -> 0
            episode.season <= 1 -> episode.number
            else -> episode.season * 1000 + episode.number
        }
        val app = context.applicationContext
        scope.launch {
            val body = JSONObject()
                .put("item_id", item.id)
                .put("episode_number", number)
                .put("progress", (positionMs.toDouble() / durationMs).coerceIn(0.0, 1.0))
                .put("position_ms", positionMs)
                .put("duration_ms", durationMs)
            request(app, body.toString())
        }
    }

    fun pull(context: Context) {
        val app = context.applicationContext
        scope.launch {
            val text = request(app, null) ?: return@launch
            runCatching {
                val root = JSONObject(text)
                val array = root.optJSONArray("items") ?: root.optJSONArray("entries") ?: return@runCatching
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val id = o.optString("item_id").ifBlank { continue }
                    val number = o.optInt("episode_number", 0)
                    val position = o.optLong("position_ms")
                    val duration = o.optLong("duration_ms")
                    // Accept seconds or milliseconds.
                    val updated = o.optLong("updated_at", 0L).let { if (it in 1 until 100_000_000_000L) it * 1000 else it }
                    val keys = buildList {
                        // Older app versions saved movies as episode 1, so 0 and 1 may both be a movie.
                        if (number <= 1) add(WatchProgressStore.movieKey(id))
                        if (number in 1..999) add(WatchProgressStore.episodeKey(id, 1, number))
                        if (number >= 1000) add(WatchProgressStore.episodeKey(id, number / 1000, number % 1000))
                    }
                    keys.forEach { WatchProgressStore.merge(app, it, position, duration, updated) }
                }
            }.onFailure { Log.w("ProgressSync", "Bad progress response: ${it.message}") }
        }
    }

    /** GET when [body] is null, otherwise POST. Returns the response text on success. */
    private fun request(context: Context, body: String?): String? = runCatching {
        val config = ApiConfig(context)
        val token = config.authToken.ifBlank { config.apiKey }
        if (token.isBlank()) return@runCatching null
        val connection = URL("${config.baseUrl}/tg-stream/progress").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray()) }
            }
            if (connection.responseCode in 200..299) connection.inputStream.bufferedReader().use { it.readText() } else null
        } finally {
            connection.disconnect()
        }
    }.getOrNull()
}
