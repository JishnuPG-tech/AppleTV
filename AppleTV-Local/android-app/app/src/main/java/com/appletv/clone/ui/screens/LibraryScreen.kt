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
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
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
private val LAccentDim = Color(0xFF001D3A)
private val LSurface = Color(0xFF1C1C1E)
private val LSurfaceHigh = Color(0xFF2C2C2E)
private val LOutline = Color(0x29FFFFFF)
private val LFill = Color(0x24FFFFFF)
private val LTextSecondary = Color(0xFFB4B4BA)
private val LWarning = Color(0xFFFFD60A)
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
        seconds < 60 -> "< 1m left"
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
        Column(Modifier.padding(horizontal = 18.dp)) {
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
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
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
                                    val localUri = task.localPath?.let { "file://$it" }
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
                            text = "Cancel Download?",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Are you sure you want to cancel downloading \"${taskToCancel.title}\"? Downloaded progress will be removed.",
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
                                Text("Cancel", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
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
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(LSurface)
            .border(1.dp, LFill, shape)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(LAccentDim), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.ArrowDownward, contentDescription = null, tint = LAccentLight, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(fmtSize(all.sumOf { it.downloadedBytes }), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("$active active · $completed completed", fontSize = 13.sp, color = LTextSecondary)
        }
        Text(
            if (all.size == 1) "1 item" else "${all.size} items",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = LAccentLight,
        )
    }
}

@Composable
private fun LSectionTitle(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
        color = LAccentLight,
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
    val shape = RoundedCornerShape(28.dp)
    val matchedVariant = remember(media, task.url) {
        media?.variants?.firstOrNull { it.streamUrl == task.url }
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
            .background(LSurfaceHigh)
            .border(1.dp, LOutline, shape)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                modifier = Modifier
                    .size(width = 82.dp, height = 115.dp)
                    .clip(RoundedCornerShape(16.dp))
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
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(cleanTitle, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(meta, fontSize = 13.sp, color = LTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LTag(qualityTag, LFill)
                    if (codecTag.isNotBlank()) LTag(codecTag, LFill)
                }
            }
        }

        if (fileName.isNotBlank()) {
            Text(
                fileName,
                modifier = Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(LSurface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = Color(0xFFD1D1D6),
            )
        }

        Spacer(Modifier.height(14.dp))

        if (task.status == DownloadStatus.COMPLETED) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LPillButton("Play offline", LAccent, Color.White, Modifier.weight(1f), onPlay)
                LPillButton("Delete", LDangerFill, LDanger, Modifier.weight(1f), onRemove)
            }
        } else {
            LProgressSection(task)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val label = when (task.status) {
                    DownloadStatus.PAUSED -> "Resume"
                    DownloadStatus.FAILED -> "Retry"
                    else -> "Pause"
                }
                LPillButton(label, LFill, Color.White, Modifier.weight(1f), onToggle)
                LPillButton("Cancel", LDangerFill, LDanger, Modifier.weight(1f), onRemove)
            }
        }
    }
}

@Composable
private fun LProgressSection(task: DownloadTaskState) {
    val progress by animateFloatAsState(task.progress.coerceIn(0f, 1f), label = "l_progress")
    val percent = task.percent
    val status = when (task.status) {
        DownloadStatus.DOWNLOADING -> "Downloading"
        DownloadStatus.PAUSED -> "Paused"
        DownloadStatus.FAILED -> "Download failed"
        DownloadStatus.COMPLETED -> "Completed"
        else -> "Waiting…"
    }
    val statusColor = when (task.status) {
        DownloadStatus.PAUSED -> LWarning
        DownloadStatus.FAILED -> LDanger
        else -> LAccentLight
    }
    val detail = if (task.status == DownloadStatus.DOWNLOADING && task.speedBytesPerSec > 0L) {
        listOf(fmtSpd(task.speedBytesPerSec), fmtLeft(task)).filter { it.isNotBlank() }.joinToString(" · ")
    } else ""

    Column(Modifier.padding(horizontal = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text("$percent%", modifier = Modifier.weight(1f), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(
                "${fmtSize(task.downloadedBytes)} of ${fmtSize(task.totalBytes)}",
                fontSize = 13.sp,
                color = LTextSecondary,
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(LFill),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(progress)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(if (task.status == DownloadStatus.PAUSED) Color(0xFF8E8E93) else LAccent)
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                status,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = statusColor,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                detail,
                fontSize = 12.5.sp,
                color = LTextSecondary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LPillButton(label: String, background: Color, content: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(48.dp)
            .applePressScale()
            .clip(CircleShape)
            .background(background)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = content, fontSize = 15.sp, fontWeight = FontWeight.Bold)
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
