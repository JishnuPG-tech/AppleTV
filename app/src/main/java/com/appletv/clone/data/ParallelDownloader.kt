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
 * Resilient HTTP 206 byte-range download engine with:
 * - Automatic ProtocolException & socket EOF auto-recovery
 * - Exact byte-offset writes via RandomAccessFile (zero corruption on pause/resume)
 * - Persistent .pos checkpoint file for instant resume
 * - Live Android Notification bar progress updates & foreground service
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
        val restored = LinkedHashMap<String, DownloadTaskState>()
        val raw = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(PREFS_KEY, null)
        if (!raw.isNullOrBlank()) runCatching {
            val arr = org.json.JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("itemId")
                if (id.isBlank()) continue
                val rawStatus = runCatching { DownloadStatus.valueOf(o.optString("status")) }
                    .getOrDefault(DownloadStatus.PAUSED)
                val finalStatus = if (rawStatus == DownloadStatus.DOWNLOADING) DownloadStatus.PAUSED else rawStatus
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
        }
        // Auto-discover completed (.mkv) and paused (.part/.pos) downloads surviving uninstall/clear data
        runCatching {
            val knownPaths = restored.values.mapNotNull { it.localPath }.toMutableSet()
            val knownNames = restored.values.map { it.title.replace(Regex("[^a-zA-Z0-9 _-]"), "_").trim().lowercase() }.toMutableSet()
            for ((_, _, dir) in locations(ctx)) {
                val files = dir.listFiles() ?: continue
                for (f in files) {
                    when (f.extension.lowercase()) {
                        "mkv", "mp4", "m4v", "webm", "avi", "mov" -> {
                            val key = f.nameWithoutExtension.lowercase()
                            if (f.absolutePath in knownPaths || key in knownNames || f.length() <= 0L) continue
                            val id = "disk_${f.nameWithoutExtension}"
                            restored[id] = DownloadTaskState(
                                itemId = id,
                                title = f.nameWithoutExtension.replace('_', ' '),
                                url = "",
                                status = DownloadStatus.COMPLETED,
                                downloadedBytes = f.length(),
                                totalBytes = f.length(),
                                localPath = f.absolutePath,
                            )
                            knownPaths.add(f.absolutePath)
                            knownNames.add(key)
                        }
                        "part" -> {
                            val key = f.nameWithoutExtension.lowercase()
                            if (f.absolutePath in knownPaths || key in knownNames) continue
                            val posFile = File(dir, "${f.nameWithoutExtension}.pos")
                            val savedPos = if (posFile.exists()) posFile.readText().trim().toLongOrNull() ?: 0L else 0L
                            val id = "disk_${f.nameWithoutExtension}"
                            restored[id] = DownloadTaskState(
                                itemId = id,
                                title = f.nameWithoutExtension.replace('_', ' '),
                                url = "",
                                status = DownloadStatus.PAUSED,
                                downloadedBytes = savedPos.coerceAtMost(f.length()),
                                totalBytes = f.length(),
                                localPath = f.absolutePath,
                            )
                            knownPaths.add(f.absolutePath)
                            knownNames.add(key)
                        }
                    }
                }
            }
        }
        if (restored.isNotEmpty()) {
            _downloads.value = restored
            persist(restored)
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

    private fun isValidVideoHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 12L) return false
        return runCatching {
            val header = ByteArray(12)
            file.inputStream().use { it.read(header) }
            val isEbml = header[0] == 0x1A.toByte() && header[1] == 0x45.toByte() &&
                header[2] == 0xDF.toByte() && header[3] == 0xA3.toByte() // MKV / WebM
            val isFtyp = header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
                header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte() // MP4 / M4V / MOV
            val isAvi = header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
                header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() // AVI
            isEbml || isFtyp || isAvi
        }.getOrDefault(true)
    }

    fun freeStorageLabel(context: Context): String {
        val bytes = getDownloadDir(context).usableSpace
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        return if (gb >= 1.0) String.format(java.util.Locale.US, "%.1f GB free", gb)
        else String.format(java.util.Locale.US, "%.0f MB free", bytes / (1024.0 * 1024.0))
    }

    fun pauseAll(context: Context) {
        _downloads.value.values
            .filter { it.status == DownloadStatus.DOWNLOADING }
            .forEach { startOrToggle(context, it.itemId, it.title, it.url) }
    }

    fun resumeAll(context: Context) {
        _downloads.value.values
            .filter { it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.FAILED }
            .forEach { startOrToggle(context, it.itemId, it.title, it.url) }
    }

    private fun containerExt(url: String, title: String): String {
        val t = title.lowercase()
        val u = url.substringBefore('?').lowercase()
        return when {
            t.endsWith(".mp4") || t.endsWith(".m4v") || (u.endsWith(".mp4") && !t.endsWith(".mkv")) -> "mp4"
            t.endsWith(".webm") || u.endsWith(".webm") -> "webm"
            t.endsWith(".avi") || u.endsWith(".avi") -> "avi"
            t.endsWith(".mov") || u.endsWith(".mov") -> "mov"
            else -> "mkv"
        }
    }

    private fun variantFileStem(itemId: String, title: String, url: String): String {
        val cleanTitle = title.replace(Regex("[^a-zA-Z0-9 _-]"), "_").trim()
        val base = if (cleanTitle.isNotBlank()) cleanTitle else itemId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val msgId = Regex("""/stream/[^/]+/(\d+)/""").find(url)?.groupValues?.getOrNull(1)
        return if (!msgId.isNullOrBlank()) "${base}_$msgId" else base
    }

    fun localFileUri(context: Context, itemId: String): String? {
        val task = _downloads.value[itemId]
        val safeName = variantFileStem(itemId, task?.title.orEmpty(), task?.url.orEmpty())
        val dir = dirOf(context, safeName)
        val ext = containerExt(task?.url.orEmpty(), task?.title.orEmpty())
        val completed = File(dir, "$safeName.$ext").takeIf { it.exists() && it.length() > 0L }
            ?: listOf("mkv", "mp4", "m4v", "webm", "avi", "mov")
                .map { File(dir, "$safeName.$it") }
                .firstOrNull { it.exists() && it.length() > 0L }
        if (completed != null) {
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

    private fun isWritableDir(dir: File): Boolean {
        if (!dir.exists() && !dir.mkdirs()) return false
        return runCatching {
            val probe = File(dir, ".write_probe_${System.nanoTime()}")
            val ok = probe.createNewFile()
            if (ok) probe.delete()
            ok
        }.getOrDefault(false)
    }

    fun getDownloadDir(context: Context): File {
        val customUri = SettingsStore.customFolderUri(context)
        if (customUri.isNotBlank()) {
            val customDir = resolveFolderUri(customUri)
            if (customDir != null && isWritableDir(customDir)) {
                return customDir
            }
        }
        val all = locations(context)
        val chosen = all.firstOrNull { it.first == SettingsStore.location(context) }?.third
        if (chosen != null && isWritableDir(chosen)) return chosen
        val appExternal = context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)
            ?.let { File(it, "Apple TV") }
        if (appExternal != null && isWritableDir(appExternal)) return appExternal
        return File(context.filesDir, "Apple TV").apply { mkdirs() }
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
            val safeName = variantFileStem(itemId, task?.title.orEmpty(), task?.url.orEmpty())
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
                val safeName = variantFileStem(itemId, title, url)
                val partFile = File(dir, "$safeName.part")
                val metaFile = File(dir, "$safeName.pos")
                val ext = containerExt(url, title)
                val finalFile = File(dir, "$safeName.$ext")

                val activeToken = ApiConfig(context).authToken
                val freshUrl = if (activeToken.isNotBlank() && url.contains("token=")) {
                    url.replace(Regex("([?&]token=)[^&]*")) { it.groupValues[1] + java.net.URLEncoder.encode(activeToken, "UTF-8") }
                } else url

                // Determine exact remote size via Range probe
                val probe = (URL(freshUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    setRequestProperty("Range", "bytes=0-0")
                    connectTimeout = 10_000
                    readTimeout = 15_000
                }
                val contentRange = probe.getHeaderField("Content-Range")
                val totalSize = contentRange?.substringAfter('/')?.trim()?.toLongOrNull()
                    ?: probe.contentLengthLong.takeIf { it > 0L }
                    ?: existingTotal
                probe.disconnect()

                // Pre-check available storage before writing
                if (totalSize > 0L && dir.usableSpace in 1 until totalSize) {
                    val neededMb = totalSize / (1024L * 1024L)
                    val freeMb = dir.usableSpace / (1024L * 1024L)
                    throw java.io.IOException("Not enough storage ($freeMb MB free, need $neededMb MB)")
                }

                val rawMeta = if (metaFile.exists() && partFile.exists() && totalSize > 0L) {
                    metaFile.readText().trim()
                } else ""
                val savedSegs = rawMeta.split(",").mapNotNull { it.trim().toLongOrNull() }.takeIf { it.size == 4 }
                val startOffset = if (savedSegs != null) {
                    0L
                } else {
                    rawMeta.toLongOrNull()?.coerceIn(0L, totalSize) ?: 0L
                }
                val segCount = 4
                val initialSegSize = (totalSize + segCount - 1L) / segCount
                val initialDone = if (savedSegs != null) {
                    (0 until segCount).sumOf { idx ->
                        val baseStart = idx * initialSegSize
                        val segEnd = (baseStart + initialSegSize - 1L).coerceAtMost(totalSize - 1L)
                        (savedSegs[idx].coerceIn(baseStart, segEnd + 1L) - baseStart)
                    }
                } else startOffset

                val doneBytes = AtomicLong(initialDone)
                var lastSpeedTs = System.currentTimeMillis()
                var lastSpeedBytes = initialDone

                // Fast path: 4 concurrent HTTP 206 byte-range workers via lock-free FileChannel.write(buf, pos)
                val useParallel = totalSize >= 4L * 1024L * 1024L && (savedSegs != null || (totalSize - startOffset) >= 2L * 1024L * 1024L)
                if (useParallel) {
                    val remaining = totalSize - startOffset
                    val segSize = if (savedSegs != null) initialSegSize else (remaining + segCount - 1L) / segCount
                    val segPositions = java.util.concurrent.atomic.AtomicLongArray(segCount)
                    val segEnds = LongArray(segCount)
                    val progressLock = Any()
                    RandomAccessFile(partFile, "rw").use { raf ->
                        if (raf.length() != totalSize) raf.setLength(totalSize)
                        val channel = raf.channel
                        val requestUrlBase = if (activeToken.isNotBlank() && freshUrl.contains("token=")) {
                            freshUrl.replace(Regex("([?&]token=)[^&]*")) { it.groupValues[1] + java.net.URLEncoder.encode(activeToken, "UTF-8") }
                        } else freshUrl
                        kotlinx.coroutines.coroutineScope {
                            (0 until segCount).map { segIdx ->
                                val baseStart = if (savedSegs != null) segIdx * segSize else startOffset + segIdx * segSize
                                val segEnd = (baseStart + segSize - 1L).coerceAtMost(totalSize - 1L)
                                val segStart = savedSegs?.get(segIdx)?.coerceIn(baseStart, segEnd + 1L) ?: baseStart
                                segPositions.set(segIdx, segStart)
                                segEnds[segIdx] = segEnd
                                launch(Dispatchers.IO) {
                                    var pos = segStart
                                    var attempts = 0
                                    val buf = ByteArray(CHUNK_SIZE.toInt())
                                    while (pos <= segEnd && !paused.get() && isActive) {
                                        var segConn: HttpURLConnection? = null
                                        try {
                                            segConn = (URL(requestUrlBase).openConnection() as HttpURLConnection).apply {
                                                instanceFollowRedirects = true
                                                setRequestProperty("Range", "bytes=$pos-$segEnd")
                                                setRequestProperty("Accept-Encoding", "identity")
                                                setRequestProperty("Connection", "close")
                                                connectTimeout = 15_000
                                                readTimeout = 25_000
                                            }
                                            if (segConn.responseCode != HttpURLConnection.HTTP_PARTIAL) {
                                                throw java.io.IOException("Expected 206, got ${segConn.responseCode}")
                                            }
                                            segConn.inputStream.use { input ->
                                                while (pos <= segEnd && !paused.get() && isActive) {
                                                    val toRead = buf.size.coerceAtMost((segEnd - pos + 1L).toInt())
                                                    val read = input.read(buf, 0, toRead)
                                                    if (read <= 0) break
                                                    attempts = 0
                                                    channel.write(java.nio.ByteBuffer.wrap(buf, 0, read), pos)
                                                    pos += read
                                                    segPositions.set(segIdx, pos)
                                                    val cur = doneBytes.addAndGet(read.toLong())
                                                    val now = System.currentTimeMillis()
                                                    synchronized(progressLock) {
                                                        if (now - lastSpeedTs >= 350L) {
                                                            val segCsv = (0 until segCount).joinToString(",") { segPositions.get(it).toString() }
                                                            runCatching { metaFile.writeText(segCsv) }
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
                                            }
                                        } catch (_: Exception) {
                                            attempts++
                                            if (paused.get() || !isActive || attempts >= 8) break
                                            delay((1_000L * attempts).coerceAtMost(5_000L))
                                        } finally {
                                            runCatching { segConn?.disconnect() }
                                        }
                                    }
                                }
                            }.forEach { it.join() }
                        }
                    }
                    // Persist all 4 exact segment offsets so zero downloaded bytes are ever lost on resume.
                    val finalCsv = (0 until segCount).joinToString(",") { segPositions.get(it).toString() }
                    runCatching { metaFile.writeText(finalCsv) }
                } else RandomAccessFile(partFile, "rw").use { raf ->
                    if (totalSize > 0L && raf.length() != totalSize) {
                        raf.setLength(totalSize)
                    }
                    raf.seek(startOffset)

                    var attempt = 0
                    val maxAttempts = 6
                    while (!paused.get() && isActive) {
                        val currentPos = doneBytes.get()
                        if (totalSize > 0L && currentPos >= totalSize) {
                            break
                        }

                        var conn: HttpURLConnection? = null
                        var connSuccess = false
                        try {
                            val requestUrl = if (activeToken.isNotBlank() && freshUrl.contains("token=")) {
                                freshUrl.replace(Regex("([?&]token=)[^&]*")) { it.groupValues[1] + java.net.URLEncoder.encode(activeToken, "UTF-8") }
                            } else freshUrl

                            conn = (URL(requestUrl).openConnection() as HttpURLConnection).apply {
                                instanceFollowRedirects = true
                                if (currentPos > 0L) setRequestProperty("Range", "bytes=$currentPos-")
                                setRequestProperty("Accept-Encoding", "identity")
                                connectTimeout = 15_000
                                readTimeout = 25_000
                            }

                            val code = conn.responseCode
                            if (code == 401 || code == 403) {
                                throw java.io.IOException("Auth token expired or invalid (HTTP $code)")
                            }

                            if (currentPos > 0L && code == HttpURLConnection.HTTP_OK) {
                                doneBytes.set(0L)
                                raf.seek(0L)
                                metaFile.writeText("0")
                            } else {
                                raf.seek(doneBytes.get())
                            }

                            val input = conn.inputStream
                            val buffer = ByteArray(CHUNK_SIZE.toInt())
                            while (!paused.get() && isActive) {
                                val read = try {
                                    input.read(buffer)
                                } catch (_: Exception) {
                                    -1
                                }
                                if (read <= 0) break

                                connSuccess = true
                                attempt = 0
                                raf.write(buffer, 0, read)
                                val cur = doneBytes.addAndGet(read.toLong())

                                val now = System.currentTimeMillis()
                                if (now - lastSpeedTs >= 350L) {
                                    metaFile.writeText(cur.toString())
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
                            runCatching { input.close() }
                            conn.disconnect()

                            if (totalSize > 0L && doneBytes.get() >= totalSize) {
                                break
                            }
                        } catch (e: Exception) {
                            runCatching { conn?.disconnect() }
                            if (paused.get() || !isActive) break

                            if (doneBytes.get() > currentPos || connSuccess) {
                                attempt = 0
                            } else {
                                attempt++
                            }

                            if (attempt >= maxAttempts) {
                                val prev = _downloads.value[itemId] ?: initial
                                val pausedState = prev.copy(
                                    status = DownloadStatus.PAUSED,
                                    speedBytesPerSec = 0L,
                                    etaSeconds = 0L,
                                )
                                updateState(pausedState)
                                notifyProgress(context, pausedState)
                                return@launch
                            }

                            val backoffMs = (1_200L * attempt).coerceAtMost(5_000L)
                            android.util.Log.w("ParallelDownloader", "Resuming $itemId ($attempt/$maxAttempts) in ${backoffMs}ms: ${e.message}")
                            delay(backoffMs)
                        }
                    }
                }

                if (!paused.get() && totalSize > 0L && doneBytes.get() >= totalSize) {
                    if (!isValidVideoHeader(partFile)) {
                        error("Downloaded file failed video integrity check")
                    }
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
                    val prev = _downloads.value[itemId] ?: initial
                    val fail = prev.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L, etaSeconds = 0L)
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
