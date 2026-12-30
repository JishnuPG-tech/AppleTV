package com.appletv.clone.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.appletv.clone.MainActivity
import com.appletv.clone.R
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Periodically checks whether a pending registration has been approved or declined
 * while the app is closed, and posts a system notification when the status changes.
 */
class ApprovalCheckJobService : JobService() {
    private val executor = Executors.newSingleThreadExecutor()

    override fun onStartJob(params: JobParameters?): Boolean {
        executor.execute {
            try {
                val config = ApiConfig(applicationContext)
                val email = config.pendingEmail
                val password = config.pendingPassword
                if (email.isBlank() || password.isBlank() || config.authToken.isNotBlank()) {
                    cancel(applicationContext)
                    return@execute
                }
                if (config.pendingStatus == "approved" || config.pendingStatus == "rejected") {
                    cancel(applicationContext)
                    return@execute
                }

                val status = queryApprovalStatus(config.loginUrl(), email, password)
                when (status) {
                    "approved" -> {
                        config.pendingStatus = "approved"
                        showNotification(
                            applicationContext,
                            title = "Registration Approved",
                            body = "Your Vuro account ($email) is approved. Tap to sign in.",
                        )
                        cancel(applicationContext)
                    }
                    "rejected" -> {
                        config.pendingStatus = "rejected"
                        showNotification(
                            applicationContext,
                            title = "Registration Declined",
                            body = "The admin declined your registration request for $email.",
                        )
                        cancel(applicationContext)
                    }
                    else -> {
                        // Still pending — schedule a fast follow-up check
                        scheduleSoon(applicationContext)
                    }
                }
            } catch (_: Throwable) {
                // Retry on next scheduled run
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = true

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    companion object {
        private const val JOB_ID = 42019
        private const val FAST_JOB_ID = 42021
        private const val CHANNEL_ID = "vuro_approval_status"
        private const val NOTIF_ID = 42020
        private const val INTERVAL_MS = 15L * 60L * 1000L // 15 minutes (Android minimum)
        private const val FAST_DELAY_MS = 30L * 1000L // 30 seconds

        fun schedule(context: Context) {
            val app = context.applicationContext
            val scheduler = app.getSystemService(JobScheduler::class.java) ?: return
            val info = JobInfo.Builder(JOB_ID, ComponentName(app, ApprovalCheckJobService::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(INTERVAL_MS)
                .setPersisted(true)
                .build()
            scheduler.schedule(info)
            scheduleSoon(app)
        }

        fun scheduleSoon(context: Context) {
            val app = context.applicationContext
            val scheduler = app.getSystemService(JobScheduler::class.java) ?: return
            val fast = JobInfo.Builder(FAST_JOB_ID, ComponentName(app, ApprovalCheckJobService::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setMinimumLatency(FAST_DELAY_MS)
                .setOverrideDeadline(FAST_DELAY_MS * 2)
                .build()
            scheduler.schedule(fast)
        }

        fun cancel(context: Context) {
            val scheduler = context.applicationContext.getSystemService(JobScheduler::class.java) ?: return
            scheduler.cancel(JOB_ID)
            scheduler.cancel(FAST_JOB_ID)
        }

        fun queryApprovalStatus(loginUrl: String, email: String, password: String): String {
            var conn: HttpURLConnection? = null
            return try {
                conn = (URL(loginUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 15_000
                    readTimeout = 15_000
                    setRequestProperty("Content-Type", "application/json")
                }
                val body = JSONObject()
                    .put("email", email.trim())
                    .put("password", password)
                    .toString()
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                when {
                    conn.responseCode in 200..299 -> "approved"
                    conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty().contains("declined") -> "rejected"
                    else -> "pending"
                }
            } finally {
                conn?.disconnect()
            }
        }

        fun showNotification(context: Context, title: String, body: String) {
            val mgr = context.getSystemService(NotificationManager::class.java) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Account Approval",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Notifies you when your Vuro registration is approved or declined"
                }
                mgr.createNotificationChannel(ch)
            }
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pi = PendingIntent.getActivity(
                context,
                NOTIF_ID,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_logo_mini)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()
            mgr.notify(NOTIF_ID, notif)
        }
    }
}
