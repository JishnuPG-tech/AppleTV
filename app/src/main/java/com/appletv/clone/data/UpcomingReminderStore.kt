package com.appletv.clone.data

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Locale

/** Persistent SharedPreferences store + release-day local notification scheduler for "Remind Me". */
object UpcomingReminderStore {
    private const val PREFS = "upcoming_reminders"
    private const val KEY_IDS = "reminded_ids"
    private const val KEY_META_PREFIX = "meta_"
    const val CHANNEL_ID = "upcoming_releases"

    fun loadAll(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_IDS, emptySet())?.toSet().orEmpty()
    }

    fun toggle(context: Context, id: String, title: String = "Upcoming release", releaseDate: String = ""): Set<String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val next = loadAll(context).toMutableSet()
        val added = next.add(id)
        if (!added) {
            next.remove(id)
            prefs.edit().remove("$KEY_META_PREFIX$id").apply()
        } else {
            prefs.edit().putString("$KEY_META_PREFIX$id", "$releaseDate|$title").apply()
        }
        prefs.edit().putStringSet(KEY_IDS, next).apply()

        if (added) {
            scheduleReleaseNotification(context, id, title, releaseDate)
        } else {
            cancelReleaseNotification(context, id)
        }
        return next
    }

    /** Best-effort cloud sync for watchlist & reminder IDs (falls back silently if offline). */
    suspend fun syncPreferencesFromServer(context: Context, config: ApiConfig) =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val token = config.authToken.ifBlank { config.apiKey }
            if (token.isBlank()) return@withContext
            runCatching {
                val conn = (java.net.URL("${config.baseUrl}/tg-stream/preferences").openConnection() as java.net.HttpURLConnection).apply {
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
                val obj = org.json.JSONObject(body)
                obj.optJSONArray("watchlist_ids")?.let { arr ->
                    val merged = config.watchlistIds.toMutableSet()
                    for (i in 0 until arr.length()) {
                        val id = arr.optString(i).trim()
                        if (id.isNotEmpty()) merged.add(id)
                    }
                    config.watchlistIds = merged
                }
                obj.optJSONArray("reminder_ids")?.let { arr ->
                    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    val merged = loadAll(context).toMutableSet()
                    for (i in 0 until arr.length()) {
                        val id = arr.optString(i).trim()
                        if (id.isNotEmpty()) merged.add(id)
                    }
                    prefs.edit().putStringSet(KEY_IDS, merged).apply()
                }
            }
        }

    /** Pushes watchlist & reminder IDs to the backend (best-effort, non-blocking). */
    suspend fun pushPreferencesToServer(context: Context, config: ApiConfig) =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val token = config.authToken.ifBlank { config.apiKey }
            if (token.isBlank()) return@withContext
            runCatching {
                val payload = org.json.JSONObject().apply {
                    put("watchlist_ids", org.json.JSONArray(config.watchlistIds.toList()))
                    put("reminder_ids", org.json.JSONArray(loadAll(context).toList()))
                }.toString()
                val conn = (java.net.URL("${config.baseUrl}/tg-stream/preferences").openConnection() as java.net.HttpURLConnection).apply {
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

    fun rescheduleAll(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        for (id in loadAll(context)) {
            val meta = prefs.getString("$KEY_META_PREFIX$id", null) ?: continue
            val parts = meta.split("|", limit = 2)
            if (parts.size == 2) {
                scheduleReleaseNotification(context, id, parts[1], parts[0])
            }
        }
    }

    private fun scheduleReleaseNotification(context: Context, id: String, title: String, releaseDate: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("title", title)
            putExtra("id", id)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val formats = listOf("yyyy-MM-dd", "dd-MM-yyyy", "dd/MM/yyyy", "yyyy/MM/dd", "MMM dd, yyyy")
        val parsedMs = formats.firstNotNullOfOrNull { fmt ->
            runCatching {
                val parser = SimpleDateFormat(fmt, Locale.US).apply { isLenient = false }
                // Non-lenient still accepts a 2-digit "year", so require a round trip.
                parser.parse(releaseDate)?.takeIf { parser.format(it) == releaseDate }?.time
            }.getOrNull()
        }
        val triggerAt = parsedMs?.takeIf { it > System.currentTimeMillis() } ?: return
        runCatching {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt + 9L * 3600L * 1000L, pi)
        }
    }

    private fun cancelReleaseNotification(context: Context, id: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            id.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        am.cancel(pi)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!ApiConfig(context).notifReminders) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val title = intent.getStringExtra("title") ?: "Upcoming release"
        val id = intent.getStringExtra("id") ?: "upcoming"
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(
                    UpcomingReminderStore.CHANNEL_ID,
                    "Upcoming Releases",
                    NotificationManager.IMPORTANCE_DEFAULT,
                )
            )
        }
        val notif = NotificationCompat.Builder(context, UpcomingReminderStore.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("Out Today on Apple TV")
            .setContentText("$title is releasing today!")
            .setAutoCancel(true)
            .build()
        nm.notify(id.hashCode(), notif)
    }
}

class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            UpcomingReminderStore.rescheduleAll(context)
        }
    }
}
