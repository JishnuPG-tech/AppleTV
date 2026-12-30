package com.appletv.clone.data

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class SyncResult(
    val items: List<MediaItem>,
    val statusMessage: String,
    val isLive: Boolean,
    val isUnauthorized: Boolean = false,
)

/**
 * Server-driven catalog repository replacing Apple's JetEngine32/storeapi layer.
 * Connects to GET /tg-stream/catalog (IMDb-first -> TMDB fallback metadata + stream URLs).
 */
class CatalogRepository(
    private val config: ApiConfig,
    private val cacheFile: File? = null,
) {

    fun loadCachedCatalog(): List<MediaItem> {
        val file = cacheFile ?: return emptyList()
        if (!file.exists()) return emptyList()
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) emptyList() else parseCatalogJson(raw)
        }.getOrDefault(emptyList())
    }

    suspend fun checkHealth(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(config.healthUrl()).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
            }
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
        }.getOrDefault(false)
    }

    suspend fun fetchCatalog(): SyncResult = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(config.catalogUrl()).openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 10000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                val bearer = config.authToken.ifBlank { config.apiKey }
                if (bearer.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer $bearer")
                }
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_UNAUTHORIZED) {
                conn.disconnect()
                return@withContext SyncResult(
                    items = emptyList(),
                    statusMessage = "Unauthorized",
                    isLive = false,
                    isUnauthorized = true,
                )
            }
            if (code !in 200..299) {
                conn.disconnect()
                return@withContext SyncResult(
                    items = emptyList(),
                    statusMessage = "Server returned HTTP $code",
                    isLive = false,
                )
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val parsed = parseCatalogJson(body)
            if (parsed.isEmpty()) {
                SyncResult(
                    items = emptyList(),
                    statusMessage = "Server catalog is empty",
                    isLive = false,
                )
            } else {
                cacheFile?.let { file ->
                    runCatching { file.writeText(body, Charsets.UTF_8) }
                }
                SyncResult(
                    items = parsed,
                    statusMessage = "Synced ${parsed.size} titles from server",
                    isLive = true,
                )
            }
        } catch (e: Exception) {
            SyncResult(
                items = emptyList(),
                statusMessage = "Offline / unreachable (${e.javaClass.simpleName})",
                isLive = false,
            )
        }
    }

    private fun parseCatalogJson(raw: String): List<MediaItem> {
        val arr = if (raw.trimStart().startsWith("[")) {
            JSONArray(raw)
        } else {
            val obj = JSONObject(raw)
            obj.optJSONArray("items") ?: obj.optJSONArray("catalog") ?: JSONArray()
        }

        val gradients = listOf(
            listOf(Color(0xFF0B1B2B), Color(0xFF1D4E68), Color(0xFF3A7CA5)),
            listOf(Color(0xFF1B4332), Color(0xFF2D6A4F), Color(0xFF52B788)),
            listOf(Color(0xFF1C1917), Color(0xFF44403C), Color(0xFF78716C)),
            listOf(Color(0xFF1E1B4B), Color(0xFF4338CA), Color(0xFF818CF8)),
            listOf(Color(0xFF450A0A), Color(0xFF991B1B), Color(0xFFEF4444)),
        )

        val rawItems = buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id", "item_$i")
                val title = o.optString("title", "Untitled")
                val chatId = o.optLong("chat_id", 0L)
                val msgId = o.optLong("message_id", 0L)
                val directStream = if (chatId != 0L && msgId != 0L) {
                    config.streamUrl(chatId, msgId)
                } else {
                    o.optString("stream_url")
                }
                fun parseVariants(parent: JSONObject, fbChat: Long, fbMsg: Long, fbUrl: String): List<StreamVariant> {
                    val vArr = parent.optJSONArray("variants") ?: return emptyList()
                    return buildList {
                        for (vIdx in 0 until vArr.length()) {
                            val vo = vArr.optJSONObject(vIdx) ?: continue
                            val vChat = vo.optLong("chat_id", fbChat)
                            val vMsg = vo.optLong("message_id", fbMsg)
                            val vUrl = if (vChat != 0L && vMsg != 0L) {
                                config.streamUrl(vChat, vMsg)
                            } else {
                                vo.optString("stream_url").ifBlank { fbUrl }
                            }
                            add(
                                StreamVariant(
                                    quality = vo.optString("quality", "HD").ifBlank { "HD" },
                                    codec = vo.optString("codec", ""),
                                    fileSize = vo.optLong("file_size", 0L),
                                    fileSizeLabel = vo.optString("file_size_label", ""),
                                    fileName = vo.optString("file_name", ""),
                                    streamUrl = vUrl,
                                )
                            )
                        }
                    }
                }
                val epArr = o.optJSONArray("episodes")
                val episodes = if (epArr != null && epArr.length() > 0) {
                    buildList {
                        for (j in 0 until epArr.length()) {
                            val ep = epArr.optJSONObject(j) ?: continue
                            val eChat = ep.optLong("chat_id", chatId)
                            val eMsg = ep.optLong("message_id", msgId)
                            val eUrl = if (eChat != 0L && eMsg != 0L) {
                                config.streamUrl(eChat, eMsg)
                            } else {
                                ep.optString("stream_url").ifBlank { directStream }
                            }
                            fun JSONObject.optClean(key: String): String? {
                                if (!has(key) || isNull(key)) return null
                                return optString(key).trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                            }
                            add(
                                Episode(
                                    number = ep.optInt("number", j + 1),
                                    title = ep.optString("title", "Episode ${j + 1}"),
                                    duration = ep.optString("duration", "—"),
                                    streamUrl = eUrl,
                                    season = ep.optInt("season", 1),
                                    overview = ep.optClean("overview") ?: ep.optClean("description"),
                                    thumbnailUrl = ep.optClean("thumbnail_url") ?: ep.optClean("still_url"),
                                    airDate = ep.optClean("air_date"),
                                    variants = parseVariants(ep, eChat, eMsg, eUrl),
                                )
                            )
                        }
                    }
                } else {
                    listOf(Episode(1, "Play Now", o.optString("duration", "HD"), directStream))
                }

                add(
                    MediaItem(
                        id = id,
                        title = title,
                        eyebrow = o.optString("eyebrow", "TELEGRAM · ${o.optString("genre", "MEDIA").uppercase()}"),
                        genre = o.optString("genre", "Movie"),
                        year = o.optString("year", "2025"),
                        rating = o.optString("rating", "NR"),
                        badges = listOf("4K", "Stream", "IMDb"),
                        progress = o.optDouble("progress", 0.0).toFloat(),
                        gradientColors = gradients[i % gradients.size],
                        description = o.optString("overview", o.optString("description", "")),
                        episodes = episodes,
                        imdbId = o.optString("imdb_id").ifBlank { null },
                        tmdbId = o.optLong("tmdb_id", 0L).takeIf { it > 0L },
                        posterUrl = o.optString("poster_url").ifBlank { null },
                        backdropUrl = o.optString("backdrop_url").ifBlank { null },
                        streamUrl = directStream.ifBlank { null },
                        language = o.optString("language").ifBlank { null },
                        variants = parseVariants(o, chatId, msgId, directStream),
                        runtime = o.optString("runtime").ifBlank { null },
                        providerName = o.optString("provider_name").takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) },
                        providerLogoUrl = o.optString("provider_logo_url").takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) },
                        cast = buildList {
                            val cArr = o.optJSONArray("cast")
                            if (cArr != null) {
                                for (k in 0 until cArr.length()) {
                                    val cObj = cArr.optJSONObject(k) ?: continue
                                    add(
                                        CastMember(
                                            name = cObj.optString("name", "Cast"),
                                            role = cObj.optString("role", ""),
                                            profileUrl = cObj.optString("profile_url").ifBlank { null },
                                        )
                                    )
                                }
                            }
                        },
                    )
                )
            }
        }
        // Merge duplicate movie/series entries (e.g. same title+year forwarded in multiple resolutions)
        val merged = LinkedHashMap<String, MediaItem>()
        for (item in rawItems) {
            val key = "${item.title.trim().lowercase()}|${item.year.trim()}"
            val existing = merged[key]
            if (existing == null) {
                merged[key] = item
            } else {
                val combinedVariants = (existing.variants + item.variants)
                    .distinctBy { it.fileName.ifBlank { "${it.quality}|${it.fileSize}|${it.streamUrl}" }.lowercase() }
                val combinedEpisodes = if (existing.isSeries || item.isSeries) {
                    (existing.episodes + item.episodes)
                        .distinctBy { it.season to it.number }
                        .sortedWith(compareBy<Episode> { it.season }.thenBy { it.number })
                } else {
                    existing.episodes
                }
                merged[key] = existing.copy(
                    variants = combinedVariants,
                    episodes = combinedEpisodes,
                )
            }
        }
        return merged.values.toList()
    }

    suspend fun fetchUpcoming(region: String = "IN"): List<UpcomingEntry> = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(config.upcomingUrl(region)).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                requestMethod = "GET"
                val bearer = config.authToken.ifBlank { config.apiKey }
                if (bearer.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer $bearer")
                }
            }
            val code = conn.responseCode
            if (code !in 200..299) return@withContext emptyList()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val obj = JSONObject(body)
            val arr = obj.optJSONArray("items") ?: return@withContext emptyList()
            fun JSONObject.optCleanStr(key: String): String? {
                if (!has(key) || isNull(key)) return null
                return optString(key).trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            }
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val genres = buildList {
                        val gArr = o.optJSONArray("genres")
                        if (gArr != null) {
                            for (g in 0 until gArr.length()) {
                                gArr.optString(g).trim().takeIf { it.isNotEmpty() }?.let(::add)
                            }
                        }
                    }
                    val providers = buildList {
                        val pArr = o.optJSONArray("providers")
                        if (pArr != null) {
                            for (p in 0 until pArr.length()) {
                                val po = pArr.optJSONObject(p) ?: continue
                                val pName = po.optCleanStr("name") ?: continue
                                val pLogo = po.optCleanStr("logo_url") ?: continue
                                add(WatchProviderInfo(pName, pLogo))
                            }
                        }
                    }
                    add(
                        UpcomingEntry(
                            id = o.optCleanStr("id") ?: "upcoming_$i",
                            tmdbId = o.optLong("tmdb_id", 0L),
                            kind = o.optCleanStr("kind") ?: "movie",
                            title = o.optCleanStr("title") ?: "Untitled",
                            overview = o.optCleanStr("overview").orEmpty(),
                            releaseDate = o.optCleanStr("release_date").orEmpty(),
                            region = o.optCleanStr("region") ?: region,
                            language = o.optCleanStr("language") ?: "en",
                            genres = genres,
                            posterUrl = o.optCleanStr("poster_url"),
                            backdropUrl = o.optCleanStr("backdrop_url"),
                            popularity = o.optDouble("popularity", 0.0),
                            providers = providers,
                        )
                    )
                }
            }
        } catch (_: Throwable) {
            emptyList()
        } finally {
            conn?.disconnect()
        }
    }
}
