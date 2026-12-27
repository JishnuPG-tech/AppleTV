package com.appletv.clone.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import dev.liquiddroid.compose.GlassAlertButton
import dev.liquiddroid.compose.GlassAlertRole
import dev.liquiddroid.compose.LiquidAlert
import dev.liquiddroid.compose.LiquidButton
import dev.liquiddroid.compose.LiquidPane
import dev.liquiddroid.compose.LiquidSegments
import dev.liquiddroid.liquid.ButtonStyle

private fun formatMb(bytes: Long): String = String.format("%.1f MB", bytes / (1024f * 1024f))

private fun formatEta(sec: Long): String = when {
    sec >= 3600 -> "${sec / 3600}h ${(sec % 3600) / 60}m"
    sec >= 60 -> "${sec / 60}m ${sec % 60}s"
    else -> "${sec}s"
}

private fun resolveMediaForDownload(key: String, catalog: List<MediaItem>): MediaItem? {
    val baseId = key.substringBefore("_s")
    return catalog.firstOrNull { it.id == key } ?: catalog.firstOrNull { it.id == baseId }
}

@Composable
internal fun LibraryScreen(state: AppleTvUiState, vm: AppleTvViewModel) {
    val dlCtx = LocalContext.current
    val dlMap by ParallelDownloader.downloads.collectAsState()
    val downloadEntries = remember(dlMap) { dlMap.values.toList() }
    val saved = remember(state.catalog, state.watchlistIds) {
        state.catalog.filter { it.id in state.watchlistIds }
    }

    var selectedSection by remember { mutableStateOf(if (downloadEntries.isNotEmpty()) "downloads" else "watchlist") }
    var editMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var downloadToDelete by remember { mutableStateOf<DownloadTaskState?>(null) }

    val sectionTabs = remember {
        listOf(
            "downloads" to "Downloads",
            "watchlist" to "Watchlist",
        )
    }

    LiquidAlert(
        visible = confirmDelete,
        onDismissRequest = { confirmDelete = false },
        title = "Remove ${selectedIds.size} item${if (selectedIds.size == 1) "" else "s"}?",
        buttons = listOf(
            GlassAlertButton("Cancel", role = GlassAlertRole.Cancel, onClick = { confirmDelete = false }),
            GlassAlertButton("Delete", role = GlassAlertRole.Destructive, onClick = {
                selectedIds.forEach { vm.toggleWatchlist(it) }
                selectedIds = emptySet()
                editMode = false
                confirmDelete = false
            }),
        ),
    )

    downloadToDelete?.let { task ->
        LiquidAlert(
            visible = true,
            onDismissRequest = { downloadToDelete = null },
            title = "Delete download?",
            message = task.title,
            buttons = listOf(
                GlassAlertButton("Cancel", role = GlassAlertRole.Cancel, onClick = { downloadToDelete = null }),
                GlassAlertButton("Delete", role = GlassAlertRole.Destructive, onClick = {
                    ParallelDownloader.cancel(dlCtx, task.itemId)
                    downloadToDelete = null
                }),
            ),
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        contentPadding = PaddingValues(bottom = 110.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Library",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                )
                if (selectedSection == "watchlist" && saved.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (editMode) {
                            LiquidButton(
                                title = if (selectedIds.size == saved.size) "Clear" else "Select All",
                                onClick = {
                                    selectedIds = if (selectedIds.size == saved.size) emptySet() else saved.map { it.id }.toSet()
                                },
                                style = ButtonStyle.Regular,
                            )
                            if (selectedIds.isNotEmpty()) {
                                LiquidButton(
                                    title = "Delete",
                                    onClick = { confirmDelete = true },
                                    style = ButtonStyle.Destructive,
                                )
                            }
                        }
                        LiquidButton(
                            title = if (editMode) "Cancel" else "Edit",
                            onClick = {
                                editMode = !editMode
                                selectedIds = emptySet()
                            },
                            style = ButtonStyle.Regular,
                        )
                    }
                }
            }
        }

        item {
            val density = LocalDensity.current
            val selectedIdx = if (selectedSection == "downloads") 0 else 1
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .height(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1C1C1E))
                    .border(0.8.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                    .padding(3.dp),
            ) {
                val halfWidth = maxWidth / 2
                val halfPx = with(density) { halfWidth.toPx() }
                val offsetPx by animateFloatAsState(
                    targetValue = halfPx * selectedIdx,
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                    label = "lib_seg_tx",
                )
                Box(
                    modifier = Modifier
                        .graphicsLayer { translationX = offsetPx }
                        .width(halfWidth)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.18f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                )
                Row(modifier = Modifier.fillMaxSize()) {
                    sectionTabs.forEach { (key, label) ->
                        val active = key == selectedSection
                        val tint by animateColorAsState(
                            targetValue = if (active) Color.White else Color.White.copy(alpha = 0.65f),
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "lib_seg_tint",
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    selectedSection = key
                                    editMode = false
                                    selectedIds = emptySet()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                color = tint,
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (selectedSection == "downloads") {
            if (downloadEntries.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 80.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("No Downloads Yet", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Movies and TV show episodes you download will appear here with live progress.",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else {
                val totalDownloadedBytes = downloadEntries.sumOf { it.downloadedBytes }
                val activeCount = downloadEntries.count { it.status == DownloadStatus.DOWNLOADING }
                val completedCount = downloadEntries.count { it.status == DownloadStatus.COMPLETED }

                item {
                    LiquidPane(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = formatMb(totalDownloadedBytes),
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "$activeCount active · $completedCount completed",
                                    color = Color.White.copy(alpha = 0.62f),
                                    fontSize = 12.sp,
                                )
                            }
                            Text(
                                text = "${downloadEntries.size} item${if (downloadEntries.size == 1) "" else "s"}",
                                color = Color(0xFF3EA6FF),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                items(downloadEntries, key = { it.itemId }) { task ->
                    val media = resolveMediaForDownload(task.itemId, state.catalog)
                    val subtitle = when (task.status) {
                        DownloadStatus.DOWNLOADING -> {
                            val size = if (task.totalBytes > 0L) "${formatMb(task.downloadedBytes)} / ${formatMb(task.totalBytes)}" else formatMb(task.downloadedBytes)
                            val mbps = String.format("%.1f MB/s", task.speedBytesPerSec / (1024f * 1024f))
                            val eta = if (task.etaSeconds > 0L) " · ${formatEta(task.etaSeconds)} left" else ""
                            "${task.percent}% · $size · $mbps$eta"
                        }
                        DownloadStatus.PAUSED -> "Paused · ${task.percent}% · ${formatMb(task.downloadedBytes)}"
                        DownloadStatus.FAILED -> "Failed · Tap resume to retry"
                        DownloadStatus.COMPLETED -> "Downloaded · ${formatMb(task.totalBytes.coerceAtLeast(task.downloadedBytes))} · Ready offline"
                        DownloadStatus.IDLE -> "Queued"
                    }

                    LiquidPane(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (media != null) vm.openDetail(media)
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 56.dp, height = 78.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF2C2C2E)),
                            ) {
                                val poster = media?.posterUrl
                                if (!poster.isNullOrBlank()) {
                                    AsyncImage(
                                        model = poster,
                                        contentDescription = task.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = task.title,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = subtitle,
                                    color = when (task.status) {
                                        DownloadStatus.COMPLETED -> Color(0xFF30D158)
                                        DownloadStatus.FAILED -> Color(0xFFFF453A)
                                        else -> Color.White.copy(alpha = 0.65f)
                                    },
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                )
                                if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.PAUSED) {
                                    Spacer(Modifier.height(6.dp))
                                    LinearProgressIndicator(
                                        progress = { task.progress.coerceAtLeast(0.02f) },
                                        color = if (task.status == DownloadStatus.DOWNLOADING) Color(0xFF3EA6FF) else Color.White.copy(alpha = 0.45f),
                                        trackColor = Color.White.copy(alpha = 0.14f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .clip(CircleShape),
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (task.status != DownloadStatus.COMPLETED) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.14f))
                                            .clickable {
                                                ParallelDownloader.startOrToggle(dlCtx, task.itemId, task.title, task.url)
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (task.status == DownloadStatus.DOWNLOADING) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = if (task.status == DownloadStatus.DOWNLOADING) "Pause" else "Resume",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFFF453A).copy(alpha = 0.18f))
                                        .clickable { downloadToDelete = task },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Delete download",
                                        tint = Color(0xFFFF453A),
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (saved.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 80.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Your Watchlist Is Empty", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Tap + on any movie or TV show to save it here.",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else {
                items(saved, key = { it.id }) { item ->
                    val isChecked = item.id in selectedIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (editMode) {
                                    selectedIds = if (isChecked) selectedIds - item.id else selectedIds + item.id
                                } else {
                                    vm.openDetail(item)
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (editMode) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (isChecked) Color(0xFF0A84FF) else Color.Transparent)
                                    .border(1.5.dp, if (isChecked) Color(0xFF0A84FF) else Color.White.copy(alpha = 0.4f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isChecked) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(width = 56.dp, height = 78.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1C1C1E)),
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
                            Spacer(Modifier.height(2.dp))
                            val meta = if (item.genre.equals("Series", ignoreCase = true) || item.episodes.size > 1) {
                                "${item.episodes.size.coerceAtLeast(1)} episode${if (item.episodes.size == 1) "" else "s"}"
                            } else {
                                "Movie · ${item.year}"
                            }
                            Text(meta, color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp, maxLines = 1)
                        }
                        Icon(Icons.Filled.ChevronRight, null, tint = Color.White.copy(alpha = 0.45f))
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(start = 86.dp, end = 16.dp))
                }
            }
        }
    }
}
