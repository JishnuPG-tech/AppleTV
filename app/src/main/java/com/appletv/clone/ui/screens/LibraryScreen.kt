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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ChevronRight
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
private val LAccentLight = Color(0xFF64B5FF)
private val LSurface = Color(0xFF1C1C1E)
private val LCard = Color(0xFF151517)
private val LDivider = Color(0xFF2C2C2E)
private val LOutline = Color(0x29FFFFFF)
private val LFill = Color(0x24FFFFFF)
private val LTextSecondary = Color(0xFFB4B4BA)
private val LWarning = Color(0xFFD96B27)
private val LDanger = Color(0xFFFF8A82)
private val LDangerFill = Color(0x2EFF453A)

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

private fun matchMedia(key: String, catalog: List<MediaItem>): MediaItem? {
    val baseId = key.substringBefore("_s")
    return catalog.firstOrNull { it.id == key } ?: catalog.firstOrNull { it.id == baseId }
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
                modifier = Modifier.padding(top = 12.dp, bottom = 14.dp),
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(LSurface)
                    .border(1.dp, LOutline, CircleShape)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                LSegment("Downloads", !watchlist, Modifier.weight(1f)) { watchlist = false }
                LSegment("Watchlist", watchlist, Modifier.weight(1f)) { watchlist = true }
            }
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
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "summary") { LSummary(downloads, active.size, completed.size) }
                    if (active.isNotEmpty()) {
                        item(key = "h-active") { LSectionTitle("Downloading") }
                        items(active, key = { it.itemId }) { task ->
                            val media = matchMedia(task.itemId, state.catalog)
                            LDownloadCard(
                                task = task,
                                media = media,
                                onToggle = { ParallelDownloader.startOrToggle(context, task.itemId, task.title, task.url) },
                                onRemove = { pendingCancelTask = task },
                                onPlay = { media?.let(vm::openDetail) },
                            )
                        }
                    }
                    if (completed.isNotEmpty()) {
                        item(key = "h-done") { LSectionTitle("Ready to watch") }
                        items(completed, key = { it.itemId }) { task ->
                            val media = matchMedia(task.itemId, state.catalog)
                            LDownloadCard(
                                task = task,
                                media = media,
                                onToggle = { ParallelDownloader.startOrToggle(context, task.itemId, task.title, task.url) },
                                onRemove = { pendingCancelTask = task },
                                onPlay = {
                                    val localUri = ParallelDownloader.localFileUri(context, task.itemId)
                                    val offlineMedia = (media ?: MediaItem(
                                        id = task.itemId,
                                        title = task.title,
                                        eyebrow = "OFFLINE DOWNLOAD",
                                        genre = "Download",
                                        year = "",
                                        rating = "PG-13",
                                        badges = listOf("Offline", "HD"),
                                        progress = 0f,
                                        gradientColors = listOf(Color(0xFF1C1C1E), Color(0xFF2C2C2E)),
                                        description = "Downloaded video file available for offline viewing.",
                                        episodes = emptyList(),
                                    )).run {
                                        val playUrl = localUri ?: streamUrl
                                        copy(
                                            streamUrl = playUrl,
                                            episodes = listOf(
                                                com.appletv.clone.data.Episode(
                                                    number = 1,
                                                    title = title,
                                                    duration = "Offline",
                                                    streamUrl = playUrl,
                                                )
                                            )
                                        )
                                    }
                                    vm.openPlayer(offlineMedia, offlineMedia.episodes.first())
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
    Box(
        modifier
            .height(42.dp)
            .clip(CircleShape)
            .background(if (selected) LFill else Color.Transparent)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else LTextSecondary,
        )
    }
}

@Composable
private fun LSummary(all: List<DownloadTaskState>, active: Int, completed: Int) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${fmtSize(all.sumOf { it.downloadedBytes })} · $active active · $completed completed",
            modifier = Modifier.weight(1f),
            fontSize = 13.sp,
            color = LTextSecondary,
        )
        Text(
            if (all.size == 1) "1 item" else "${all.size} items",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = LAccentLight,
        )
    }
}

@Composable
private fun LSectionTitle(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = 2.dp, top = 10.dp),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = LTextSecondary,
    )
}

@Composable
private fun LDownloadCard(
    task: DownloadTaskState,
    media: MediaItem?,
    onToggle: () -> Unit,
    onRemove: () -> Unit,
    onPlay: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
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

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(LCard)
            .border(1.dp, LDivider, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .size(width = 56.dp, height = 80.dp)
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
                Text(
                    cleanTitle,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    meta,
                    fontSize = 12.5.sp,
                    color = LTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LTag(qualityTag, LAccent.copy(alpha = 0.16f))
                    if (codecTag.isNotBlank()) LTag(codecTag, LDivider)
                }
            }
            val remove = if (task.status == DownloadStatus.COMPLETED) "Delete download" else "Cancel download"
            val (icon, label) = when (task.status) {
                DownloadStatus.COMPLETED -> Icons.Filled.PlayArrow to "Play offline"
                DownloadStatus.PAUSED -> Icons.Filled.PlayArrow to "Resume download"
                DownloadStatus.FAILED -> Icons.Filled.Refresh to "Retry download"
                else -> Icons.Filled.Pause to "Pause download"
            }
            LIconButton(
                icon, label,
                background = if (task.status == DownloadStatus.COMPLETED) LAccent else LDivider,
                content = Color.White,
                onClick = if (task.status == DownloadStatus.COMPLETED) onPlay else onToggle,
            )
            LIconButton(
                if (task.status == DownloadStatus.COMPLETED) Icons.Filled.Delete else Icons.Filled.Close,
                remove, LDangerFill, LDanger, onRemove,
            )
        }

        if (fileName.isNotBlank()) {
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(LDivider))
            Text(
                fileName,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = Color(0xFFAEAEB2),
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (task.status != DownloadStatus.COMPLETED) LProgressSection(task)
    }
}

@Composable
private fun LProgressSection(task: DownloadTaskState) {
    val progress by animateFloatAsState(task.progress.coerceIn(0f, 1f), label = "l_progress")
    val detail = when (task.status) {
        DownloadStatus.DOWNLOADING ->
            if (task.totalBytes <= 0L) "Connecting"
            else if (task.speedBytesPerSec > 0L) {
                listOf(fmtSpd(task.speedBytesPerSec), fmtLeft(task)).filter { it.isNotBlank() }.joinToString(" · ")
            } else "Downloading"
        DownloadStatus.PAUSED -> "Paused"
        DownloadStatus.FAILED -> "Failed"
        else -> "Waiting…"
    }
    val progressLabel = if (task.totalBytes <= 0L && task.status == DownloadStatus.DOWNLOADING) {
        "Starting…"
    } else {
        "${task.percent}% · ${fmtSize(task.downloadedBytes)} / ${fmtSize(task.totalBytes)}"
    }
    val detailColor = when (task.status) {
        DownloadStatus.PAUSED -> LWarning
        DownloadStatus.FAILED -> LDanger
        else -> LTextSecondary
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.5.dp)
                .clip(CircleShape)
                .background(LFill)
                .semantics { contentDescription = "${task.percent} percent downloaded" },
        ) {
            Box(
                Modifier
                    .fillMaxWidth(progress)
                    .fillMaxHeight()
                    .background(if (task.status == DownloadStatus.PAUSED) Color(0xFFD96B27) else LAccent),
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                progressLabel,
                fontSize = 12.sp,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                detail,
                textAlign = TextAlign.End,
                fontSize = 12.sp,
                color = detailColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LIconButton(icon: ImageVector, label: String, background: Color, content: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .applePressScale()
            .clip(CircleShape)
            .background(background)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = content, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun LTag(text: String, color: Color) {
    Text(
        text,
        color = Color.White,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(color).padding(horizontal = 8.dp, vertical = 2.dp),
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun LEmptyState(title: String, message: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(message, fontSize = 14.sp, color = LTextSecondary, textAlign = TextAlign.Center)
    }
}
