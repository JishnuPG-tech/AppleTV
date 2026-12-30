package com.appletv.clone.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/** Saves crashes to disk and sends them to your server on the next launch. */
object CrashReporter {
    private const val FILE = "last_crash.txt"
    private var installed = false

    fun install(context: Context) {
        val app = context.applicationContext
        if (installed) return
        installed = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, error ->
            runCatching { save(app, "Thread: ${t.name}\n${error.stackTraceToString()}") }
            previous?.uncaughtException(t, error)
        }
    }

    /** Call at launch. The file is deleted only when the server accepts it. */
    fun send(context: Context) {
        val app = context.applicationContext
        thread {
            runCatching {
                collectSystemKills(app)
                val file = File(app.filesDir, FILE)
                val config = ApiConfig(app)
                if (!file.exists() || config.authToken.isBlank()) return@runCatching
                val c = URL("${config.baseUrl}/tg-stream/crash").openConnection() as HttpURLConnection
                c.requestMethod = "POST"
                c.doOutput = true
                c.connectTimeout = 30_000
                c.readTimeout = 30_000
                c.setRequestProperty("Authorization", "Bearer ${config.authToken}")
                c.setRequestProperty("Content-Type", "text/plain; charset=utf-8")
                c.outputStream.use { it.write(file.readText().toByteArray()) }
                if (c.responseCode in 200..299) file.delete()
                c.disconnect()
            }
        }
    }

    /** ANRs and native crashes never reach the Java handler, but Android records them. */
    private fun collectSystemKills(app: Context) {
        val prefs = app.getSharedPreferences("crash_reporter", Context.MODE_PRIVATE)
        val since = prefs.getLong("seen", 0L)
        val exits = app.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 5)
        exits.firstOrNull {
            it.timestamp > since &&
                (it.reason == ApplicationExitInfo.REASON_ANR || it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE)
        }?.let { save(app, "System exit reason ${it.reason}: ${it.description}") }
        exits.firstOrNull()?.let { prefs.edit().putLong("seen", it.timestamp).apply() }
    }

    private fun save(app: Context, detail: String) {
        val version = app.packageManager.getPackageInfo(app.packageName, 0).versionName
        val report = "App $version, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}\n$detail"
            .replace(Regex("token=[^&\\s\"]+"), "token=REDACTED")
        File(app.filesDir, FILE).writeText(report.take(3500))
    }
}
