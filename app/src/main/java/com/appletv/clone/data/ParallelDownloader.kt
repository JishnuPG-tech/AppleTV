package com.appletv.clone.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.app.NotificationCompat
import com.appletv.clone.data.download.DownloadManifest
import com.appletv.clone.data.download.DownloadQueue
import com.appletv.clone.data.download.SegmentedTransfer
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

/** Android wrapper around [SegmentedTransfer]: state, notifications and restore. */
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

    // ---- Persistent downloads: the folder on shared storage is the only source of truth ----

    private const val FOLDER = "Vuro"
    private var appContext: Context? = null
    private val keys = ConcurrentHashMap<String, String>()          // itemId -> "chatId_messageId"
    private val folders = ConcurrentHashMap<String, File>()         // itemId -> its download folder
    private val deleting: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val interrupted: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val queue = DownloadQueue(max = 2)
    private val userPaused: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private var networkState: String? = null
    private var watching = false
    private val streamPath = Regex("""/stream/(-?\d+)/(\d+)""")

    private fun publicDownloads() =
        android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)

    private fun defaultDir() = File(publicDownloads(), FOLDER)

    fun hasStorageAccess(): Boolean = android.os.Environment.isExternalStorageManager()

    fun getDownloadDir(context: Context): File =
        resolveFolderUri(SettingsStore.customFolderUri(context)) ?: defaultDir()

    fun locations(context: Context): List<Triple<String, String, File>> =
        listOf(Triple("downloads", "Downloads folder", defaultDir()))

    fun resolveFolderUri(uriString: String): File? {
        if (uriString.isBlank()) return null
        return runCatching {
            val id = android.provider.DocumentsContract.getTreeDocumentId(android.net.Uri.parse(uriString))
            val volume = id.substringBefore(':')
            val base = if (volume.equals("primary", true)) android.os.Environment.getExternalStorageDirectory()
            else File("/storage/$volume")
            File(base, id.substringAfter(':', "").trim('/'))
        }.getOrNull()
    }

    fun formatFolderLabel(uriString: String): String =
        resolveFolderUri(uriString)?.name ?: "Download/$FOLDER"

    fun freeStorageLabel(context: Context): String {
        var dir: File = getDownloadDir(context)
        while (!dir.exists()) dir = dir.parentFile ?: break
        return String.format(java.util.Locale.US, "%.1f GB free", dir.usableSpace / 1073741824.0)
    }

    /** Rebuilds the list from disk. Safe to call often; running downloads are left alone. */
    fun restore(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        watchNetwork(ctx)
        if (!hasStorageAccess()) return
        val found = LinkedHashMap<String, DownloadTaskState>()
        val roots = listOf(defaultDir(), getDownloadDir(ctx)).distinct()
        val downloadFolders = roots.flatMap { it.listFiles()?.filter(File::isDirectory).orEmpty() }
            .sortedBy { it.lastModified() }
        for (dir in downloadFolders) {
            val m = DownloadManifest.load(dir) ?: continue
            if (m.itemId in deleting || activeJobs.containsKey(m.itemId) || queue.isWaiting(m.itemId)) continue
            val video = File(dir, m.fileName)
            val complete = m.totalBytes > 0L && video.length() == m.totalBytes
            val partExists = File(dir, "video.part").length() == m.totalBytes && m.totalBytes > 0L
            keys[m.itemId] = m.key
            folders[m.itemId] = dir
            if (m.running && !complete) interrupted.add(m.itemId)
            found[m.itemId] = DownloadTaskState(
                itemId = m.itemId,
                title = m.title,
                url = serverUrl(ctx, m.chatId, m.messageId),
                status = if (complete) DownloadStatus.COMPLETED else DownloadStatus.PAUSED,
                downloadedBytes = if (complete) m.totalBytes else if (partExists) m.downloadedBytes else 0L,
                totalBytes = m.totalBytes,
                localPath = if (complete) video.absolutePath else null,
            )
        }
        // Finished videos saved by the previous version of the app.
        File(publicDownloads(), "Apple TV").listFiles()
            ?.filter { it.extension.lowercase() in setOf("mkv", "mp4", "webm", "avi", "mov") && it.length() > 0L }
            ?.forEach {
                val id = "disk_${it.nameWithoutExtension}"
                found[id] = DownloadTaskState(
                    itemId = id, title = it.nameWithoutExtension.replace('_', ' '), url = "",
                    status = DownloadStatus.COMPLETED, downloadedBytes = it.length(),
                    totalBytes = it.length(), localPath = it.absolutePath,
                )
            }
        _downloads.update { current -> found + current.filterKeys { activeJobs.containsKey(it) || queue.isWaiting(it) } }
    }

    /** Restarts downloads the user still wants: after a kill, a network failure or a Wi-Fi block. */
    fun resumeInterrupted(context: Context) {
        if (ApiConfig(context).authToken.isBlank() || SettingsStore.blockedByWifiOnly(context)) return
        interrupted.toList().forEach { id ->
            if (!interrupted.remove(id)) return@forEach
            val task = _downloads.value[id] ?: return@forEach
            if (task.status != DownloadStatus.COMPLETED) start(context.applicationContext, id, task.title, task.url)
        }
    }

    @Synchronized
    private fun watchNetwork(context: Context) {
        if (watching) return
        watching = true
        context.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onLost(network: Network) {
                    networkState = null
                }

                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    // Fires often (signal strength), so act only when something that matters changes.
                    val online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    val unmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                    val state = "$network $online $unmetered"
                    if (state == networkState) return
                    networkState = state
                    if (online) resumeInterrupted(context)
                }
            },
        )
    }

    private fun markNotRunning(itemId: String) {
        val dir = folders[itemId] ?: return
        DownloadManifest.load(dir)?.let { DownloadManifest.save(dir, it.copy(running = false)) }
    }

    private fun serverUrl(context: Context, chatId: Long, messageId: Long): String {
        if (com.appletv.clone.nativebridge.LocalStreamEngine.isAvailable()) {
            return com.appletv.clone.nativebridge.LocalStreamEngine.localStreamUrl(chatId, messageId)
        }
        val config = ApiConfig(context)
        val token = java.net.URLEncoder.encode(config.authToken.trim(), "UTF-8")
        return "${config.baseUrl}/tg-stream/stream/$chatId/$messageId/video.mp4?token=$token"
    }

    private fun updateState(state: DownloadTaskState) {
        _downloads.update { it + (state.itemId to state) }
    }

    /** Returns a message for the UI, or null if the tap was ignored. */
    fun startOrToggle(context: Context, itemId: String, title: String, url: String): String? {
        appContext = context.applicationContext
        val now = System.currentTimeMillis()
        if (now - (lastTapMs[itemId] ?: 0L) < 650L) return null
        lastTapMs[itemId] = now
        val current = _downloads.value[itemId]
        if (current?.status == DownloadStatus.DOWNLOADING || queue.isWaiting(itemId)) {
            pause(context, itemId)
            return "Paused · $title"
        }
        if (current?.status == DownloadStatus.COMPLETED) return "Already downloaded · $title"
        if (!hasStorageAccess()) return "Allow All files access to download"
        if (SettingsStore.blockedByWifiOnly(context)) return "Waiting for Wi-Fi (Wi-Fi only is on)"
        start(context.applicationContext, itemId, current?.title ?: title, url.ifBlank { current?.url.orEmpty() })
        return if (current == null) "Download started · $title" else "Resumed · ${current.title}"
    }

    fun pause(context: Context, itemId: String) {
        userPaused.add(itemId)
        interrupted.remove(itemId)
        queue.removeWaiting(itemId)
        pauseFlags[itemId]?.set(true)
        if (!activeJobs.containsKey(itemId)) markNotRunning(itemId)
        val prev = _downloads.value[itemId] ?: return
        val next = prev.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L, etaSeconds = 0L)
        updateState(next)
        notifyProgress(context.applicationContext, next)
    }

    fun pauseAll(context: Context) {
        // Queued items first, so a freed slot cannot start one of them.
        _downloads.value.values
            .filter { it.status == DownloadStatus.DOWNLOADING || queue.isWaiting(it.itemId) }
            .sortedByDescending { queue.isWaiting(it.itemId) }
            .forEach { pause(context, it.itemId) }
    }

    fun resumeAll(context: Context) {
        _downloads.value.values
            .filter { it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.FAILED }
            .forEach { startOrToggle(context, it.itemId, it.title, it.url) }
    }

    fun localFileUri(context: Context, itemId: String): String? =
        _downloads.value[itemId]?.localPath?.let(::File)?.takeIf { it.length() > 0L }
            ?.let { android.net.Uri.fromFile(it).toString() }

    fun cancel(context: Context, itemId: String) {
        deleting.add(itemId)
        queue.removeWaiting(itemId)
        interrupted.remove(itemId)
        pauseFlags[itemId]?.set(true)
        val job = activeJobs[itemId]
        val folder = folders.remove(itemId)
        val localPath = _downloads.value[itemId]?.localPath
        keys.remove(itemId)
        _downloads.update { it - itemId }
        context.getSystemService(NotificationManager::class.java).cancel(itemId.hashCode())
        scope.launch {
            job?.join() // never delete while a worker can still write
            folder?.deleteRecursively() ?: localPath?.let { File(it).delete() }
            deleting.remove(itemId)
        }
    }

    private fun start(context: Context, itemId: String, title: String, url: String) {
        val match = streamPath.find(url)
        if (match == null) {
            updateState(DownloadTaskState(itemId, title, url, DownloadStatus.FAILED))
            return
        }
        val chatId = match.groupValues[1].toLong()
        val messageId = match.groupValues[2].toLong()
        val key = "${chatId}_$messageId"
        // A different file chosen for the same title replaces the old partial.
        if (keys[itemId] != null && keys[itemId] != key) folders.remove(itemId)?.deleteRecursively()
        val dir = folders[itemId] ?: File(getDownloadDir(context), key)
        keys[itemId] = key
        folders[itemId] = dir
        userPaused.remove(itemId)
        interrupted.remove(itemId)

        if (!queue.offer(itemId)) {
            val waiting = (_downloads.value[itemId] ?: DownloadTaskState(itemId, title, url))
                .copy(status = DownloadStatus.IDLE, speedBytesPerSec = 0L, etaSeconds = 0L)
            updateState(waiting)
            // Saved now so a queued download also survives an app restart.
            dir.mkdirs()
            val saved = DownloadManifest.load(dir) ?: DownloadManifest(
                chatId, messageId, itemId, title, telegramFileName(context, chatId, messageId, title),
            )
            DownloadManifest.save(dir, saved.copy(running = true))
            return
        }

        val stop = AtomicBoolean(false)
        val previousStop = pauseFlags.put(itemId, stop)
        previousStop?.set(true)
        val previous = activeJobs[itemId]
        val initial = (_downloads.value[itemId] ?: DownloadTaskState(itemId, title, url))
            .copy(title = title, url = serverUrl(context, chatId, messageId), status = DownloadStatus.DOWNLOADING)
        updateState(initial)
        notifyProgress(context, initial)

        val job = scope.launch(start = CoroutineStart.LAZY) {
            previous?.join() // one writer per file
            var lastTime = System.currentTimeMillis()
            var lastBytes = initial.downloadedBytes
            runCatching {
                val manifest = DownloadManifest(
                    chatId, messageId, itemId, title, fileName = telegramFileName(context, chatId, messageId, title),
                )
                val transfer = SegmentedTransfer(dir, { serverUrl(context, chatId, messageId) }, stop) { done, total ->
                    val now = System.currentTimeMillis()
                    if (SettingsStore.blockedByWifiOnly(context)) stop.set(true)
                    if (!stop.get() && now - lastTime >= 500L) {
                        val speed = ((done - lastBytes) * 1000 / (now - lastTime)).coerceAtLeast(0L)
                        lastTime = now
                        lastBytes = done
                        val state = initial.copy(
                            downloadedBytes = done, totalBytes = total, speedBytesPerSec = speed,
                            etaSeconds = if (speed > 0L) (total - done) / speed else 0L,
                        )
                        updateState(state)
                        notifyProgress(context, state)
                    }
                }
                val finished = transfer.run(manifest)
                val saved = DownloadManifest.load(dir) ?: return@runCatching
                if (finished) {
                    val video = File(dir, saved.fileName)
                    val state = initial.copy(
                        status = DownloadStatus.COMPLETED, downloadedBytes = saved.totalBytes,
                        totalBytes = saved.totalBytes, localPath = video.absolutePath,
                    )
                    if (itemId !in deleting) {
                        updateState(state)
                        notifyProgress(context, state)
                    }
                } else {
                    val byUser = itemId in userPaused
                    DownloadManifest.save(dir, saved.copy(running = !byUser))
                    if (!byUser) interrupted.add(itemId) // stopped by the Wi-Fi only rule
                    if (pauseFlags[itemId] === stop && itemId !in deleting) {
                        _downloads.value[itemId]?.let {
                            updateState(it.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L, etaSeconds = 0L))
                        }
                    }
                }
            }.onFailure { error ->
                android.util.Log.e("ParallelDownloader", "Download failed: ${error.javaClass.simpleName}: ${error.message}")
                if (pauseFlags[itemId] === stop && itemId !in deleting) {
                    if (error is java.io.IOException && error.message?.contains("sign in") != true) {
                        interrupted.add(itemId) // retried when the network changes
                    }
                    _downloads.value[itemId]?.let {
                        val failed = it.copy(status = DownloadStatus.FAILED, speedBytesPerSec = 0L, etaSeconds = 0L)
                        updateState(failed)
                        notifyProgress(context, failed)
                    }
                }
            }
        }
        activeJobs[itemId] = job
        job.invokeOnCompletion {
            if (activeJobs.remove(itemId, job)) {
                queue.finished(itemId)?.let { next ->
                    _downloads.value[next]?.let { start(context, next, it.title, it.url) }
                }
            }
            if (activeJobs.isEmpty()) com.appletv.clone.playback.DownloadForegroundService.stop(context)
        }
        com.appletv.clone.playback.DownloadForegroundService.start(context, title)
        job.start()
    }

    /** The exact Telegram file name from the cached catalog; falls back to the title. */
    private fun telegramFileName(context: Context, chatId: Long, messageId: Long, title: String): String {
        val fromCatalog = runCatching {
            val text = File(context.filesDir, "catalog_cache.json").readText()
            findFileName(org.json.JSONTokener(text).nextValue(), "/$chatId/$messageId/")
        }.getOrNull()
        val name = (fromCatalog ?: "$title.mkv").replace(Regex("""[\\/:*?"<>|\u0000-\u001f]"""), "_").take(200)
        return if (name == "video.part" || name.startsWith("state.")) "video_$name" else name
    }

    private fun findFileName(node: Any?, path: String): String? {
        when (node) {
            is org.json.JSONObject -> {
                if (node.optString("stream_url").contains(path)) {
                    node.optString("file_name").takeIf { it.isNotBlank() }?.let { return it }
                }
                for (k in node.keys()) findFileName(node.opt(k), path)?.let { return it }
            }
            is org.json.JSONArray -> for (i in 0 until node.length()) findFileName(node.opt(i), path)?.let { return it }
        }
        return null
    }
}
