package com.appletv.clone.ui.screens

import java.util.Locale
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.appletv.clone.data.DownloadStatus
import com.appletv.clone.data.DownloadTaskState
import com.appletv.clone.data.MediaItem
import com.appletv.clone.data.ParallelDownloader
import com.appletv.clone.ui.AppleTvUiState
import com.appletv.clone.ui.AppleTvViewModel
import com.appletv.clone.ui.components.applePressScale

private val LBg = Color(0xFF000000)
private val LAccent = Color(0xFF0A84FF)
private val LSurface = Color(0xFF1C1C1E)
private val LDivider = Color(0xFF2C2C2E)
private val LOutline = Color(0x29FFFFFF)
private val LTextSecondary = Color(0xFFB4B4BA)
private val LWarning = Color(0xFFD96B27)
private val LDanger = Color(0xFFFF8A82)

private fun fmtSize(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024) String.format(Locale.US, "%.1f GB", mb / 1024)
    else String.format(Locale.US, "%.0f MB", mb)
}

private fun fmtSpd(bytesPerSecond: Long): String =
    String.format(Locale.US, "%.1f MB/s", bytesPerSecond / (1024.0 * 1024.0))

private fun fmtLeft(task: DownloadTaskState): String {
    if (task.speedBytesPerSec <= 0L || task.totalBytes <= 0L) return ""
    val seconds = (task.totalBytes - task.downloadedBytes) / task.speedBytesPerSec
    return when {
        seconds < 60 -> "<1m left"
        seconds < 3600 -> "${(seconds + 30) / 60}m left"
        else -> "${seconds / 3600}h ${(seconds % 3600) / 60}m left"
    }
}

private val episodeKeyPattern = Regex("""_s(\d+)_e(\d+)$""")

private fun matchMedia(key: String, catalog: List<MediaItem>): MediaItem? {
    val baseId = key.replace(episodeKeyPattern, "")
    catalog.firstOrNull { it.id == key }?.let { return it }
    catalog.firstOrNull { it.id == baseId }?.let { return it }
    if (key.startsWith("disk_")) {
        val msgId = key.substringAfterLast('_')
        if (msgId.all { it.isDigit() } && msgId.isNotEmpty()) {
            val token = "/$msgId/"
            catalog.firstOrNull { m ->
                (m.streamUrl?.contains(token) == true) ||
                    m.variants.any { it.streamUrl.contains(token) } ||
                    m.episodes.any { it.streamUrl?.contains(token) == true || it.variants.any { v -> v.streamUrl.contains(token) } }
            }?.let { return it }
        }
        val cleanKey = key.removePrefix("disk_").replace('_', ' ').lowercase().trim()
        return catalog.firstOrNull { m -> cleanKey.startsWith(m.title.lowercase().trim()) }
    }
    return null
}

/**
 * Pixel-faithful LibraryScreen matching the user's reference screenshot & provided code,
 * wired directly to ParallelDownloader, Watchlist, and the app's existing GlassNavBar.
 */
@Composable
internal fun LibraryScreen(state: AppleTvUiState, vm: AppleTvViewModel) {
    val context = LocalContext.current
    val dlMap by ParallelDownloader.downloads.collectAsState()
    val downloads = remember(dlMap) { dlMap.values.toList() }
    val active = remember(downloads) { downloads.filter { it.status != DownloadStatus.COMPLETED } }
    val completed = remember(downloads) { downloads.filter { it.status == DownloadStatus.COMPLETED } }
    val saved = remember(state.catalog, state.watchlistIds) {
        state.catalog.filter { it.id in state.watchlistIds }
    }
    var watchlist by rememberSaveable { mutableStateOf(false) }

    var pendingCancelTask by remember { mutableStateOf<DownloadTaskState?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .background(LBg)
            .statusBarsPadding(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(
                "Library",
                color = Color.White,
                modifier = Modifier.padding(top = 12.dp, bottom = 10.dp),
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                LSegment("Downloads", !watchlist, Modifier) { watchlist = false }
                LSegment("Watchlist", watchlist, Modifier) { watchlist = true }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(LDivider))
        }

        if (!watchlist) {
            Box(Modifier.padding(horizontal = 16.dp)) { com.appletv.clone.ui.components.StorageAccessBanner() }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                watchlist && saved.isEmpty() -> LEmptyState(
                    "Your Watchlist is empty",
                    "Titles you save will show up here.",
                )
                watchlist -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(saved, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(LSurface)
                                .border(0.8.dp, LOutline, RoundedCornerShape(20.dp))
                                .clickable { vm.openDetail(item) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 50.dp, height = 70.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(appleSkeletonBrush()),
                            ) {
                                if (!item.posterUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = item.posterUrl,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                Text(item.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(3.dp))
                                val meta = if (item.genre.equals("Series", ignoreCase = true) || item.episodes.size > 1) {
                                    "${item.episodes.size.coerceAtLeast(1)} episode${if (item.episodes.size == 1) "" else "s"}"
                                } else {
                                    "Movie · ${item.year}"
                                }
                                Text(meta, color = LTextSecondary, fontSize = 13.sp)
                            }
                            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = LTextSecondary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                downloads.isEmpty() -> LEmptyState(
                    "No downloads",
                    "Download a title to watch it offline.",
                )
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 110.dp),
                ) {
                    item(key = "storage_bar") {
                        val freeLabel = remember(downloads.size) { ParallelDownloader.freeStorageLabel(context) }
                        val hasRunning = active.any { it.status == DownloadStatus.DOWNLOADING }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(freeLabel, color = LTextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            if (active.isNotEmpty()) {
                                Text(
                                    text = if (hasRunning) "Pause All" else "Resume All",
                                    color = LAccent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            if (hasRunning) ParallelDownloader.pauseAll(context)
                                            else ParallelDownloader.resumeAll(context)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                    if (active.isNotEmpty()) {
                        items(active, key = { it.itemId }) { task ->
                            val media = matchMedia(task.itemId, state.catalog)
                            LDownloadCard(
                                task = task,
                                media = media,
                                onToggle = {
                                    val resolvedUrl = task.url.ifBlank {
                                        val msgId = task.itemId.substringAfterLast('_')
                                        val token = "/$msgId/"
                                        media?.variants?.firstOrNull { it.streamUrl.contains(token) }?.streamUrl
                                            ?: media?.episodes?.flatMap { it.variants }?.firstOrNull { it.streamUrl.contains(token) }?.streamUrl
                                            ?: media?.streamUrl
                                            ?: ""
                                    }
                                    if (resolvedUrl.isNotBlank()) {
                                        ParallelDownloader.startOrToggle(context, task.itemId, media?.title ?: task.title, resolvedUrl)
                                    }
                                },
                                onRemove = { pendingCancelTask = task },
                                onPlay = { media?.let(vm::openDetail) },
                            )
                        }
                    }
                    if (completed.isNotEmpty()) {
                        items(completed, key = { it.itemId }) { task ->
                            val media = matchMedia(task.itemId, state.catalog)
                            LDownloadCard(
                                task = task,
                                media = media,
                                onToggle = {
                                    val resolvedUrl = task.url.ifBlank {
                                        val msgId = task.itemId.substringAfterLast('_')
                                        val token = "/$msgId/"
                                        media?.variants?.firstOrNull { it.streamUrl.contains(token) }?.streamUrl
                                            ?: media?.episodes?.flatMap { it.variants }?.firstOrNull { it.streamUrl.contains(token) }?.streamUrl
                                            ?: media?.streamUrl
                                            ?: ""
                                    }
                                    if (resolvedUrl.isNotBlank()) {
                                        ParallelDownloader.startOrToggle(context, task.itemId, media?.title ?: task.title, resolvedUrl)
                                    }
                                },
                                onRemove = { pendingCancelTask = task },
                                onPlay = {
                                    val localUri = ParallelDownloader.localFileUri(context, task.itemId)
                                    if (localUri == null) {
                                        vm.showDownloadBanner("File not found. It may have been moved or deleted.")
                                    } else {
                                        val target = media ?: MediaItem(
                                            id = task.itemId,
                                            title = task.title,
                                            eyebrow = "OFFLINE DOWNLOAD",
                                            genre = "Download",
                                            year = "",
                                            rating = "",
                                            badges = emptyList(),
                                            progress = 0f,
                                            gradientColors = listOf(Color(0xFF1C1C1E), Color(0xFF2C2C2E)),
                                            description = "",
                                            episodes = emptyList(),
                                        )
                                        val match = episodeKeyPattern.find(task.itemId)
                                        val episode = if (match != null) {
                                            val (season, number) = match.destructured
                                            target.episodes.firstOrNull { it.season == season.toInt() && it.number == number.toInt() }
                                                ?: com.appletv.clone.data.Episode(number.toInt(), task.title, "Offline", season = season.toInt())
                                        } else {
                                            target.episodes.firstOrNull()
                                        }
                                        vm.openPlayer(target, episode, localUri)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        val taskToCancel = pendingCancelTask
        if (taskToCancel != null) {
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { pendingCancelTask = null },
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.72f))
                        .clickable { pendingCancelTask = null },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .width(310.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xFF1C1C1E))
                            .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (taskToCancel.status == DownloadStatus.COMPLETED) "Delete Download?" else "Cancel Download?",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (taskToCancel.status == DownloadStatus.COMPLETED) {
                                "\"${taskToCancel.title}\" will be removed from this device."
                            } else {
                                "Cancel downloading \"${taskToCancel.title}\"? Downloaded progress will be removed."
                            },
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 13.5.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 18.sp,
                        )
                        Spacer(Modifier.height(20.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .clickable { pendingCancelTask = null },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Keep", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF453A))
                                    .clickable {
                                        ParallelDownloader.cancel(context, taskToCancel.itemId)
                                        pendingCancelTask = null
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    if (taskToCancel.status == DownloadStatus.COMPLETED) "Delete" else "Cancel",
                                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LSegment(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .width(IntrinsicSize.Max)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
    ) {
        Box(Modifier.height(42.dp), contentAlignment = Alignment.Center) {
            Text(
                label,
                fontSize = 15.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) Color.White else LTextSecondary,
            )
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(if (selected) Color.White else Color.Transparent))
    }
}

@Composable
private fun LDownloadCard(
    task: DownloadTaskState,
    media: MediaItem?,
    onToggle: () -> Unit,
    onRemove: () -> Unit,
    onPlay: () -> Unit,
) {
    // Compare the "chatId/messageId" part only: the host differs between local engine and server.
    val matchedVariant = remember(media, task.url) {
        val key = task.url.substringAfter("/stream/")
        media?.let { m -> m.variants + m.episodes.flatMap { it.variants } }
            ?.firstOrNull { it.streamUrl.substringAfter("/stream/") == key }
    }
    val cleanTitle = media?.title ?: task.title.substringBefore(" (")
    val meta = listOfNotNull(
        media?.genre?.substringBefore(" · ")?.takeIf { it.isNotBlank() },
        media?.runtime?.takeIf { it.isNotBlank() },
    ).joinToString(" · ").ifBlank { "Video" }
    val qualityTag = matchedVariant?.quality ?: task.qualityLabel.ifBlank {
        Regex("""(2160p|4K|1080p|720p|480p|360p)""", RegexOption.IGNORE_CASE).find(task.title)?.value ?: "HD"
    }
    val codecTag = matchedVariant?.codec?.split(" · ")?.firstOrNull {
        it.equals("HEVC", true) || it.equals("H.265", true) || it.equals("AV1", true) || it.equals("x264", true)
    }.orEmpty()
    val fileName = matchedVariant?.fileName.orEmpty()

    val done = task.status == DownloadStatus.COMPLETED
    val details = listOf(meta, listOf(qualityTag, codecTag).filter { it.isNotBlank() }.joinToString(" "))
        .joinToString(" · ")
    val accent = when (task.status) {
        DownloadStatus.PAUSED -> LWarning
        DownloadStatus.FAILED -> LDanger
        else -> LAccent
    }

    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(top = 16.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    Modifier
                        .size(width = 52.dp, height = 76.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(appleSkeletonBrush()),
                ) {
                    if (!media?.posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = media?.posterUrl,
                            contentDescription = "$cleanTitle poster",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(cleanTitle, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(details, color = LTextSecondary, fontSize = 13.sp)
                }
            }

            // No maxLines: the complete file name must always be visible.
            Text(fileName.ifBlank { task.title }, color = LTextSecondary, fontSize = 12.sp, lineHeight = 18.sp)

            if (!done) {
                val progress by animateFloatAsState(task.progress.coerceIn(0f, 1f), label = "l_progress")
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(LDivider)
                        .semantics { contentDescription = "${task.percent} percent downloaded" },
                ) {
                    Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(accent))
                }
            }

            val status = when (task.status) {
                DownloadStatus.COMPLETED -> "Downloaded · ${fmtSize(task.totalBytes)}"
                DownloadStatus.PAUSED -> "Paused"
                DownloadStatus.FAILED -> "Failed"
                DownloadStatus.DOWNLOADING ->
                    if (task.totalBytes <= 0L) "Connecting…"
                    else listOf(
                        if (task.speedBytesPerSec > 0L) fmtSpd(task.speedBytesPerSec) else "Downloading",
                        fmtLeft(task),
                    ).filter { it.isNotBlank() }.joinToString(" · ")
                else -> "Waiting…"
            }
            val amount = when {
                !done && task.totalBytes > 0L ->
                    "${task.percent}% · ${fmtSize(task.downloadedBytes)} of ${fmtSize(task.totalBytes)}\n"
                !done && task.downloadedBytes > 0L ->
                    "${fmtSize(task.downloadedBytes)} downloaded\n"
                else -> ""
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    amount + status,
                    color = if (done) LTextSecondary else accent,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.weight(1f),
                )
                when (task.status) {
                    DownloadStatus.COMPLETED -> LIconButton(Icons.Filled.PlayArrow, "Play offline", Color.White, onPlay)
                    DownloadStatus.PAUSED -> LIconButton(Icons.Filled.PlayArrow, "Resume download", Color.White, onToggle)
                    DownloadStatus.FAILED -> LIconButton(Icons.Filled.Refresh, "Retry download", Color.White, onToggle)
                    else -> LIconButton(Icons.Filled.Pause, "Pause download", Color.White, onToggle)
                }
                LIconButton(
                    if (done) Icons.Filled.Delete else Icons.Filled.Close,
                    if (done) "Delete download" else "Cancel download",
                    LTextSecondary,
                    onRemove,
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(LDivider))
    }
}

@Composable
private fun LIconButton(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .applePressScale()
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun LEmptyState(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, color = LTextSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}
