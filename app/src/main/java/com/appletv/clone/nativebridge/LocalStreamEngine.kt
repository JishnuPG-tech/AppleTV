package com.appletv.clone.nativebridge

import android.util.Log
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Self-healing JNI bridge for the embedded Rust MTProto streaming engine (libapex_stream.so).
 * - Automatically starts on app launch
 * - Automatically health-checks /ping and restarts if the local socket ever dies
 * - Automatically shuts down on app destroy
 */
object LocalStreamEngine {
    const val DEFAULT_PORT = 19876
    private const val TAG = "LocalStreamEngine"

    private val libraryLoaded = AtomicBoolean(false)
    private val running = AtomicBoolean(false)

    @Volatile private var lastApiId: String = ""
    @Volatile private var lastApiHash: String = ""
    @Volatile private var lastBotTokensCsv: String = ""
    @Volatile private var lastChannel: String = "jellyfinx"
    @Volatile private var lastSessionString: String = ""

    init {
        runCatching {
            System.loadLibrary("apex_stream")
            libraryLoaded.set(true)
            Log.i(TAG, "Loaded native libapex_stream.so")
        }.onFailure { err ->
            Log.w(TAG, "Native libapex_stream.so unavailable (${err.message})")
        }
    }

    fun isAvailable(): Boolean = libraryLoaded.get()

    fun isRunning(): Boolean = libraryLoaded.get() && running.get() && runCatching { nativeIsRunning() }.getOrDefault(false)

    fun isHealthy(port: Int = DEFAULT_PORT): Boolean {
        if (!isRunning()) return false
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("http://127.0.0.1:$port/ping").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 1_200
                readTimeout = 1_200
            }
            conn.responseCode in 200..299
        } catch (_: Throwable) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    fun start(
        apiId: String,
        apiHash: String,
        botTokensCsv: String,
        channelUsername: String = "jellyfinx",
        port: Int = DEFAULT_PORT,
        sessionString: String = "",
    ): Boolean {
        if (!libraryLoaded.get()) return false
        if (apiId.isBlank() || apiHash.isBlank() || (botTokensCsv.isBlank() && sessionString.isBlank())) return false
        lastApiId = apiId.trim()
        lastApiHash = apiHash.trim()
        lastBotTokensCsv = botTokensCsv.trim()
        lastChannel = channelUsername.trim().ifBlank { "jellyfinx" }
        lastSessionString = sessionString.trim()
        val ok = runCatching {
            nativeStart(port, lastApiId, lastApiHash, lastBotTokensCsv, lastChannel, lastSessionString)
        }.getOrDefault(false)
        running.set(ok)
        if (ok) Log.i(TAG, "Started local Rust engine on 127.0.0.1:$port")
        return ok
    }

    /** Restarts using cached config if available, otherwise re-provisions from server. */
    fun ensureRunning(baseUrl: String, authToken: String, port: Int = DEFAULT_PORT): Boolean {
        if (!libraryLoaded.get()) return false
        if (isHealthy(port)) return true
        Log.w(TAG, "Local engine unhealthy; restarting…")
        stop()
        if (lastApiId.isNotBlank() && lastApiHash.isNotBlank() && (lastBotTokensCsv.isNotBlank() || lastSessionString.isNotBlank())) {
            return start(lastApiId, lastApiHash, lastBotTokensCsv, lastChannel, port, lastSessionString)
        }
        return provisionAndStart(baseUrl, authToken)
    }

    fun provisionAndStart(baseUrl: String, authToken: String): Boolean {
        if (!libraryLoaded.get() || authToken.isBlank()) return false
        if (isHealthy()) return true
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("${baseUrl.trimEnd('/')}/tg-stream/engine/config").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 12_000
                setRequestProperty("Authorization", "Bearer ${authToken.trim()}")
            }
            if (conn.responseCode !in 200..299) return false
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val obj = org.json.JSONObject(body)
            if (!obj.optBoolean("ok", false)) return false
            start(
                apiId = obj.optString("api_id", ""),
                apiHash = obj.optString("api_hash", ""),
                botTokensCsv = obj.optString("bot_tokens", ""),
                channelUsername = obj.optString("channel", "jellyfinx"),
                sessionString = obj.optString("session_string", ""),
            )
        } catch (err: Throwable) {
            Log.w(TAG, "Local engine provisioning failed (${err.message})")
            false
        } finally {
            conn?.disconnect()
        }
    }

    fun stop() {
        if (!libraryLoaded.get()) return
        runCatching { nativeStop() }
        running.set(false)
        Log.i(TAG, "Stopped local Rust engine")
    }

    fun localStreamUrl(chatId: Long, messageId: Long, port: Int = DEFAULT_PORT): String =
        "http://127.0.0.1:$port/stream/$chatId/$messageId/video.mp4"

    private external fun nativeStart(
        port: Int,
        apiId: String,
        apiHash: String,
        tokenCsv: String,
        channel: String,
        sessionString: String,
    ): Boolean

    private external fun nativeStop()
    private external fun nativeIsRunning(): Boolean
}
