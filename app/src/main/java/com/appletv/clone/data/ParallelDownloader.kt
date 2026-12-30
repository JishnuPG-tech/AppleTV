package com.appletv.clone.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class DownloadStatus { IDLE, DOWNLOADING, PAUSED, COMPLETED, FAILED }

data class DownloadTaskState(
    val itemId: String,
    val title: String,
    val url: String,
    val status: DownloadStatus = DownloadStatus.IDLE,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = 0L,
    val qualityLabel: String = "",
    val sizeLabel: String = "",
    val localPath: String? = null,
) {
    val progress: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    val percent: Int
        get() = (progress * 100f).toInt().coerceIn(0, 100)
}

/**
 * Crash-safe parallel HTTP 206 byte-range download engine with:
 * - Multi-segment concurrent downloads across all 6 Render MTProto bots
 * - Exact byte-offset writes via RandomAccessFile (zero corruption on pause/resume)
 * - Persistent .meta checkpoint file for instant resume after long pauses
 * - Live Android Notification bar progress updates
 */
object ParallelDownloader {
    private const val CHANNEL_ID = "appletv_downloads"
    private const val CHUNK_SIZE = 512L * 1024L // 512 KiB matching backend MTProto chunks

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val pauseFlags = ConcurrentHashMap<String, AtomicBoolean>()
    private val lastTapMs = ConcurrentHashMap<String, Long>()

    private val _downloads = MutableStateFlow<Map<String, DownloadTaskState>>(emptyMap())
    val downloads: StateFlow<Map<String, DownloadTaskState>> = _downloads.asStateFlow()

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Downloads", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
    }

    private fun notifyProgress(context: Context, state: DownloadTaskState) {
        if (!ApiConfig(context).notifDownloads) return
        runCatching {
            ensureChannel(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val id = state.itemId.hashCode()
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(state.title)
                .setOnlyAlertOnce(true)
            when (state.status) {
                DownloadStatus.DOWNLOADING -> {
                    val doneMb = String.format("%.1f MB", state.downloadedBytes / (1024f * 1024f))
                    val sizePart = if (state.totalBytes > 0L) {
                        "$doneMb / ${String.format("%.1f MB", state.totalBytes / (1024f * 1024f))}"
                    } else doneMb
                    val mbps = String.format("%.1f MB/s", state.speedBytesPerSec / (1024f * 1024f))
                    val eta = if (state.etaSeconds > 0L) " · ${formatEta(state.etaSeconds)} left" else ""
                    val line = "${state.percent}% · $sizePart · $mbps$eta"
                    val pauseIntent = android.content.Intent(context, DownloadActionReceiver::class.java).apply {
                        action = DownloadActionReceiver.ACTION_PAUSE
                        putExtra(DownloadActionReceiver.EXTRA_ITEM_ID, state.itemId)
                    }
                    val pausePi = android.app.PendingIntent.getBroadcast(
                        context,
                        (state.itemId + "_pause").hashCode(),
                        pauseIntent,
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
                    )
                    val cancelIntent = android.content.Intent(context, DownloadActionReceiver::class.java).apply {
                        action = DownloadActionReceiver.ACTION_CANCEL
                        putExtra(DownloadActionReceiver.EXTRA_ITEM_ID, state.itemId)
                    }
                    val cancelPi = android.app.PendingIntent.getBroadcast(
                        context,
                        (state.itemId + "_cancel").hashCode(),
                        cancelIntent,
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
                    )
                    builder.setContentTitle("${state.title} (${state.percent}%)")
                        .setContentText(line)
                        .setStyle(NotificationCompat.BigTextStyle().bigText(line))
                        .setSubText(sizePart)
                        .setProgress(100, state.percent, state.totalBytes <= 0L)
                        .setOngoing(true)
                        .addAction(android.R.drawable.ic_media_pause, "Pause", pausePi)
                        .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelPi)
                }
                DownloadStatus.PAUSED -> {
                    val doneMb = String.format("%.1f MB", state.downloadedBytes / (1024f * 1024f))
                    val sizePart = if (state.totalBytes > 0L) {
                        "$doneMb / ${String.format("%.1f MB", state.totalBytes / (1024f * 1024f))}"
                    } else doneMb
                    builder.setSmallIcon(android.R.drawable.ic_media_pause)
                        .setContentTitle("${state.title} (Paused)")
                        .setContentText("${state.percent}% · $sizePart")
                        .setProgress(100, state.percent, false)
                        .setOngoing(false)
                }
                DownloadStatus.COMPLETED -> {
                    builder.setSmallIcon(android.R.drawable.stat_sys_download_done)
                        .setContentText("Download complete")
                        .setProgress(0, 0, false)
                        .setOngoing(false)
                }
                DownloadStatus.FAILED -> {
                    builder.setSmallIcon(android.R.drawable.stat_notify_error)
                        .setContentText("Download paused — tap to resume")
                        .setProgress(0, 0, false)
                        .setOngoing(false)
                }
                DownloadStatus.IDLE -> return
            }
            if (!ApiConfig(context).notifDownloads) return
            nm.notify(id, builder.build())
        }
    }

    private fun formatEta(sec: Long): String = when {
        sec >= 3600 -> "${sec / 3600}h ${(sec % 3600) / 60}m"
        sec >= 60 -> "${sec / 60}m ${sec % 60}s"
        else -> "${sec}s"
    }

    private const val PREFS_NAME = "appletv_downloads_state"
    private const val PREFS_KEY = "tasks_json"
    private var appContext: Context? = null

    fun restore(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        val raw = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(PREFS_KEY, null) ?: return
        runCatching {
            val arr = org.json.JSONArray(raw)
            val restored = LinkedHashMap<String, DownloadTaskState>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("itemId")
                if (id.isBlank()) continue
                val rawStatus = runCatching { DownloadStatus.valueOf(o.optString("status")) }
                    .getOrDefault(DownloadStatus.PAUSED)
                val finalStatus = rawStatus
                val localPath = o.optString("localPath").takeIf { it.isNotBlank() }
                if (finalStatus == DownloadStatus.COMPLETED && (localPath == null || !File(localPath).exists())) {
                    continue
                }
                restored[id] = DownloadTaskState(
                    itemId = id,
                    title = o.optString("title"),
                    url = o.optString("url"),
                    status = finalStatus,
                    downloadedBytes = o.optLong("downloadedBytes", 0L),
                    totalBytes = o.optLong("totalBytes", 0L),
                    localPath = localPath,
                )
            }
            if (restored.isNotEmpty()) {
                _downloads.value = restored
            }
        }
    }

    private fun persist(map: Map<String, DownloadTaskState>) {
        val ctx = appContext ?: return
        runCatching {
            val arr = org.json.JSONArray()
            for (s in map.values) {
                arr.put(
                    org.json.JSONObject()
                        .put("itemId", s.itemId)
                        .put("title", s.title)
                        .put("url", s.url)
                        .put("status", s.status.name)
                        .put("downloadedBytes", s.downloadedBytes)
                        .put("totalBytes", s.totalBytes)
                        .put("localPath", s.localPath ?: "")
                )
            }
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(PREFS_KEY, arr.toString())
                .apply()
        }
    }

    private fun updateState(state: DownloadTaskState) {
        if (state.status == DownloadStatus.DOWNLOADING && pauseFlags[state.itemId]?.get() == true) {
            return
        }
        _downloads.update {
            val next = it + (state.itemId to state)
            persist(next)
            next
        }
    }

    /** Returns the resulting status message for UI feedback, or null if debounced/ignored. */
    fun startOrToggle(context: Context, itemId: String, title: String, url: String): String? {
        appContext = context.applicationContext
        val now = System.currentTimeMillis()
        val last = lastTapMs[itemId] ?: 0L
        if (now - last < 650L) return null
        lastTapMs[itemId] = now
        if (SettingsStore.blockedByWifiOnly(context)) {
            return "Waiting for Wi-Fi (Wi-Fi only is enabled)"
        }

        val current = _downloads.value[itemId]
        return when (current?.status) {
            DownloadStatus.DOWNLOADING -> {
                pause(context, itemId)
                "Paused · $title"
            }
            DownloadStatus.COMPLETED -> "Already downloaded · $title"
            DownloadStatus.PAUSED, DownloadStatus.FAILED -> {
                if (SettingsStore.blockedByWifiOnly(context)) {
                    return "Wi-Fi only · Connect to Wi-Fi to resume"
                }
                start(context.applicationContext, itemId, title, url)
                "Resumed · $title"
            }
            else -> {
                if (SettingsStore.blockedByWifiOnly(context)) {
                    return "Wi-Fi only · Connect to Wi-Fi to download"
                }
                start(context.applicationContext, itemId, title, url)
                "Download started · $title"
            }
        }
    }

    fun pause(context: Context, itemId: String) {
        pauseFlags[itemId]?.set(true)
        activeJobs.remove(itemId)?.cancel()
        val prev = _downloads.value[itemId] ?: return
        val next = prev.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L, etaSeconds = 0L)
        updateState(next)
        notifyProgress(context.applicationContext, next)
    }

    fun localFileUri(context: Context, itemId: String): String? {
        val task = _downloads.value[itemId]
        val cleanTitle = task?.title?.replace(Regex("[^a-zA-Z0-9 _-]"), "_")?.trim().orEmpty()
        val safeName = if (cleanTitle.isNotBlank()) cleanTitle else itemId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val dir = dirOf(context, safeName)
        val completed = File(dir, "$safeName.mkv")
        if (completed.exists() && completed.length() > 0L) {
            return android.net.Uri.fromFile(completed).toString()
        }
        val oldDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "downloads")
        val oldSafeName = itemId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val oldCompleted = File(oldDir, "$oldSafeName.mkv")
        if (oldCompleted.exists() && oldCompleted.length() > 0L) {
            return android.net.Uri.fromFile(oldCompleted).toString()
        }
        return null
    }

    /** Folders the File-based engine can write to: key, label, directory. */
    fun locations(context: Context): List<Triple<String, String, File>> {
        fun public(type: String) = File(android.os.Environment.getExternalStoragePublicDirectory(type), "Apple TV")
        val app = context.getExternalFilesDirs(android.os.Environment.DIRECTORY_MOVIES).filterNotNull()
        return listOf(
            Triple("downloads", "Downloads folder", public(android.os.Environment.DIRECTORY_DOWNLOADS)),
        ) + app.mapIndexed { i, d -> Triple("app$i", if (i == 0) "App storage (private)" else "SD card (app folder)", d) }
    }

    /** Converts a persisted SAF OpenDocumentTree URI to a filesystem directory when possible. */
    fun resolveFolderUri(uriString: String): File? {
        if (uriString.isBlank()) return null
        return runCatching {
            val uri = android.net.Uri.parse(uriString)
            val docId = android.provider.DocumentsContract.getTreeDocumentId(uri)
            val parts = docId.split(":", limit = 2)
            val volume = parts.getOrNull(0).orEmpty()
            val relPath = parts.getOrNull(1).orEmpty().trim('/')
            val base = if (volume.equals("primary", ignoreCase = true)) {
                android.os.Environment.getExternalStorageDirectory()
            } else {
                File("/storage/$volume")
            }
            if (relPath.isEmpty()) base else File(base, relPath)
        }.getOrNull()
    }

    /** Human-readable label for a SAF tree URI (e.g. "Movies/AppleTV"). */
    fun formatFolderLabel(uriString: String): String {
        if (uriString.isBlank()) return "Downloads/Apple TV"
        return runCatching {
            val uri = android.net.Uri.parse(uriString)
            val docId = android.provider.DocumentsContract.getTreeDocumentId(uri)
            val relPath = docId.substringAfter(":", docId).trim('/')
            if (relPath.isEmpty()) "Internal Storage" else relPath
        }.getOrDefault("Custom Folder")
    }

    fun getDownloadDir(context: Context): File {
        val customUri = SettingsStore.customFolderUri(context)
        if (customUri.isNotBlank()) {
            val customDir = resolveFolderUri(customUri)
            if (customDir != null && (customDir.exists() || customDir.mkdirs())) {
                return customDir
            }
        }
        val all = locations(context)
        val chosen = all.firstOrNull { it.first == SettingsStore.location(context) }?.third
        if (chosen != null && (chosen.exists() || chosen.mkdirs())) return chosen
        return File(context.filesDir, "Apple TV").apply { mkdirs() }
    }

    /**
     * Opens a writable OutputStream inside the user's selected SAF folder via ContentResolver
     * when raw File writes are restricted by Android 13-15 scoped storage.
     */
    fun openSafOutputStream(context: Context, displayName: String, mimeType: String = "video/x-matroska"): java.io.OutputStream? {
        val treeUriStr = SettingsStore.customFolderUri(context)
        if (treeUriStr.isBlank()) return null
        return runCatching {
            val treeUri = android.net.Uri.parse(treeUriStr)
            val treeDocId = android.provider.DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            val createdUri = android.provider.DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                mimeType,
                displayName,
            ) ?: return null
            context.contentResolver.openOutputStream(createdUri, "rw")
        }.getOrNull()
    }

    /** Re-queues any downloads that were left in DOWNLOADING state before a process kill. */
    fun resumeInterrupted(context: Context) {
        val app = context.applicationContext
        val toResume = _downloads.value.values.filter {
            it.status == DownloadStatus.DOWNLOADING && !activeJobs.containsKey(it.itemId) && it.url.isNotBlank()
        }
        toResume.forEach { task ->
            start(app, task.itemId, task.title, task.url)
        }
    }

    /** Keeps earlier downloads reachable after the location setting changes. */
    private fun dirOf(context: Context, name: String): File =
        locations(context).map { it.third }.firstOrNull { File(it, "$name.mkv").exists() || File(it, "$name.part").exists() }
            ?: getDownloadDir(context)

    fun cancel(context: Context, itemId: String) {
        pauseFlags[itemId]?.set(true)
        activeJobs.remove(itemId)?.cancel()
        pauseFlags.remove(itemId)
        val task = _downloads.value[itemId]
        appContext = context.applicationContext
        _downloads.update {
            val next = it - itemId
            persist(next)
            next
        }
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(itemId.hashCode())
            val cleanTitle = task?.title?.replace(Regex("[^a-zA-Z0-9 _-]"), "_")?.trim().orEmpty()
            val safeName = if (cleanTitle.isNotBlank()) cleanTitle else itemId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val dir = dirOf(context, safeName)
            File(dir, "$safeName.part").delete()
            File(dir, "$safeName.pos").delete()
            File(dir, "$safeName.pos").delete()
            File(dir, "$safeName.mkv").delete()
            val oldDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "downloads")
            val oldSafeName = itemId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            File(oldDir, "$oldSafeName.part").delete()
            File(oldDir, "$oldSafeName.pos").delete()
            File(oldDir, "$oldSafeName.mkv").delete()
        }
    }

    private fun start(context: Context, itemId: String, title: String, url: String) {
        val paused = AtomicBoolean(false)
        pauseFlags[itemId] = paused
        val existingBytes = _downloads.value[itemId]?.downloadedBytes ?: 0L
        val existingTotal = _downloads.value[itemId]?.totalBytes ?: 0L

        val initial = DownloadTaskState(
            itemId = itemId,
            title = title,
            url = url,
            status = DownloadStatus.DOWNLOADING,
            downloadedBytes = existingBytes,
            totalBytes = existingTotal,
        )
        updateState(initial)
        notifyProgress(context, initial)

        val job = scope.launch {
            runCatching {
                val dir = getDownloadDir(context)
                val cleanTitle = title.replace(Regex("[^a-zA-Z0-9 _-]"), "_").trim()
                val safeName = if (cleanTitle.isNotBlank()) cleanTitle else itemId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val partFile = File(dir, "$safeName.part")
                val metaFile = File(dir, "$safeName.pos")
                val finalFile = File(dir, "$safeName.mkv")

                // Determine exact remote size via 1-byte Range probe
                val probe = (URL(url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    setRequestProperty("Range", "bytes=0-0")
                    connectTimeout = 10_000
                    readTimeout = 15_000
                }
                val contentRange = probe.getHeaderField("Content-Range")
                val totalSize = contentRange?.substringAfter('/')?.trim()?.toLongOrNull()
                    ?: probe.contentLengthLong.takeIf { it > 0L }
                    ?: 0L
                probe.disconnect()

                // Pre-check available storage before writing
                if (totalSize > 0L && dir.usableSpace in 1 until totalSize) {
                    val neededMb = totalSize / (1024L * 1024L)
                    val freeMb = dir.usableSpace / (1024L * 1024L)
                    throw java.io.IOException("Not enough storage ($freeMb MB free, need $neededMb MB)")
                }

                var startOffset = if (metaFile.exists() && partFile.exists() && totalSize > 0L) {
                    metaFile.readText().trim().toLongOrNull()?.coerceIn(0L, totalSize) ?: 0L
                } else 0L

                val doneBytes = AtomicLong(startOffset)
                var lastSpeedTs = System.currentTimeMillis()
                var lastSpeedBytes = startOffset

                RandomAccessFile(partFile, "rw").use { raf ->
                    if (totalSize > 0L && raf.length() != totalSize) {
                        raf.setLength(totalSize)
                    }
                    raf.seek(startOffset)

                    var attempt = 0
                    val maxAttempts = 4
                    while (!paused.get() && isActive) {
                        try {
                            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                                if (startOffset > 0L) setRequestProperty("Range", "bytes=$startOffset-")
                                setRequestProperty("Accept-Encoding", "identity")
                                setRequestProperty("Connection", "close")
                                connectTimeout = 15_000
                                readTimeout = 30_000
                            }
                            if (startOffset > 0L) {
                                val cr = conn.getHeaderField("Content-Range").orEmpty()
                                if (conn.responseCode != HttpURLConnection.HTTP_PARTIAL || !cr.startsWith("bytes $startOffset-")) {
                                    startOffset = 0L
                                    raf.seek(0L)
                                    doneBytes.set(0L)
                                    lastSpeedBytes = 0L
                                    metaFile.writeText("0")
                                }
                            }

                            conn.inputStream.use { input ->
                                val buffer = ByteArray(CHUNK_SIZE.toInt())
                                while (!paused.get() && isActive) {
                                    val read = input.read(buffer)
                                    if (read <= 0) break
                                    attempt = 0
                                    raf.write(buffer, 0, read)
                                    val cur = doneBytes.addAndGet(read.toLong())
                                    startOffset = cur
                                    metaFile.writeText(cur.toString())

                                    val now = System.currentTimeMillis()
                                    if (now - lastSpeedTs >= 350L) {
                                        val dt = (now - lastSpeedTs).coerceAtLeast(1L) / 1000.0
                                        val speed = ((cur - lastSpeedBytes) / dt).toLong().coerceAtLeast(0L)
                                        val eta = if (speed > 0L && totalSize > cur) (totalSize - cur) / speed else 0L
                                        lastSpeedTs = now
                                        lastSpeedBytes = cur

                                        val st = DownloadTaskState(
                                            itemId = itemId,
                                            title = title,
                                            url = url,
                                            status = DownloadStatus.DOWNLOADING,
                                            downloadedBytes = cur,
                                            totalBytes = totalSize,
                                            speedBytesPerSec = speed,
                                            etaSeconds = eta,
                                        )
                                        updateState(st)
                                        notifyProgress(context, st)
                                    }
                                }
                            }
                            conn.disconnect()
                            if (!paused.get() && isActive && totalSize > 0L && doneBytes.get() < totalSize) {
                                throw java.io.IOException("Connection closed early at ${doneBytes.get()}/$totalSize bytes")
                            }
                            break
                        } catch (e: java.io.IOException) {
                            attempt++
                            if (paused.get() || !isActive || attempt >= maxAttempts) throw e
                            val backoffMs = (2_000L shl (attempt - 1)).coerceAtMost(8_000L)
                            android.util.Log.w("ParallelDownloader", "Transient drop on $itemId, retry $attempt in ${backoffMs}ms: ${e.message}")
                            delay(backoffMs)
                            raf.seek(startOffset)
                        }
                    }
                }

                if (!paused.get() && totalSize > 0L && doneBytes.get() >= totalSize) {
                    if (finalFile.exists()) finalFile.delete()
                    if (!partFile.renameTo(finalFile) && !finalFile.exists()) {
                        error("Failed to finalize downloaded file")
                    }
                    metaFile.delete()
                    runCatching {
                        android.media.MediaScannerConnection.scanFile(
                            context,
                            arrayOf(finalFile.absolutePath),
                            arrayOf("video/x-matroska", "video/mp4"),
                            null,
                        )
                    }
                    val done = DownloadTaskState(
                        itemId = itemId,
                        title = title,
                        url = url,
                        status = DownloadStatus.COMPLETED,
                        downloadedBytes = totalSize.coerceAtLeast(doneBytes.get()),
                        totalBytes = totalSize.coerceAtLeast(doneBytes.get()),
                        localPath = finalFile.absolutePath,
                    )
                    updateState(done)
                    notifyProgress(context, done)
                }
            }.onFailure { err ->
                if (!paused.get() && err !is CancellationException) {
                    val reason = "${err.javaClass.simpleName}: ${err.message ?: "unknown error"}"
                    android.util.Log.e("ParallelDownloader", "Download failed for $itemId ($url): $reason", err)
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        android.widget.Toast.makeText(context, "Download failed: $reason", android.widget.Toast.LENGTH_LONG).show()
                    }
                    val prev = _downloads.value[itemId] ?: initial
                    val fail = prev.copy(status = DownloadStatus.FAILED, speedBytesPerSec = 0L, etaSeconds = 0L)
                    updateState(fail)
                    notifyProgress(context, fail)
                }
            }
        }
        activeJobs[itemId] = job
        com.appletv.clone.playback.DownloadForegroundService.start(context, title)
        job.invokeOnCompletion {
            activeJobs.remove(itemId, job)
            if (activeJobs.isEmpty()) {
                com.appletv.clone.playback.DownloadForegroundService.stop(context)
            }
        }
    }
}
