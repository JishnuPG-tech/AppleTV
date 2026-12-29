package com.appletv.clone.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appletv.clone.data.DownloadStatus
import com.appletv.clone.data.DownloadTaskState
import com.appletv.clone.data.ParallelDownloader
import com.appletv.clone.ui.components.applePressScale

/**
 * Dedicated Apple TV-style Downloads & Queue screen.
 * Shows storage summary, active/paused queue with live speed/ETA, and completed offline files.
 */
@Composable
internal fun DownloadsScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val dlMap by ParallelDownloader.downloads.collectAsState()
    val allTasks = remember(dlMap) { dlMap.values.toList() }
    val activeTasks = remember(allTasks) {
        allTasks.filter {
            it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.PAUSED ||
                it.status == DownloadStatus.FAILED
        }
    }
    val completedTasks = remember(allTasks) {
        allTasks.filter { it.status == DownloadStatus.COMPLETED }
    }
    val totalBytes = remember(allTasks) {
        allTasks.sumOf { if (it.status == DownloadStatus.COMPLETED && it.totalBytes > 0L) it.totalBytes else it.downloadedBytes }
    }
    var pendingCancelTask by remember { mutableStateOf<DownloadTaskState?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentPadding = PaddingValues(bottom = 110.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.ChevronLeft,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Text(
                    text = "Downloads",
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                )
            }
        }

        if (allTasks.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1C1C1E))
                        .border(0.6.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Offline Storage",
                            color = Color.White.copy(alpha = 0.58f),
                            fontSize = 12.5.sp,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = formatDownloadBytes(totalBytes),
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = "${activeTasks.size} active · ${completedTasks.size} saved",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Spacer(Modifier.height(14.dp))
            }
        }

        if (allTasks.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 120.dp, start = 36.dp, end = 36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ArrowDownward,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.5f),
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "No Downloads Yet",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Movies and episodes you download will appear here for offline viewing.",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        if (activeTasks.isNotEmpty()) {
            item {
                Text(
                    text = "Active & Paused",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            items(activeTasks, key = { it.itemId }) { task ->
                DownloadQueueRow(
                    task = task,
                    onToggle = {
                        ParallelDownloader.startOrToggle(context, task.itemId, task.title, task.url)
                    },
                    onCancel = {
                        pendingCancelTask = task
                    },
                )
                HorizontalDivider(
                    color = Color.White.copy(alpha = 0.08f),
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            item { Spacer(Modifier.height(18.dp)) }
        }

        if (completedTasks.isNotEmpty()) {
            item {
                Text(
                    text = "Downloaded",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            items(completedTasks, key = { it.itemId }) { task ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Downloaded",
                        tint = Color(0xFF30D158),
                        modifier = Modifier.size(22.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = task.title,
                            color = Color.White,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = listOfNotNull(
                            task.qualityLabel.takeIf { it.isNotBlank() },
                            task.sizeLabel.takeIf { it.isNotBlank() }
                                ?: task.totalBytes.takeIf { it > 0L }?.let(::formatDownloadBytes),
                            "Ready offline",
                        ).joinToString(" · ")
                        Text(
                            text = meta,
                            color = Color.White.copy(alpha = 0.58f),
                            fontSize = 12.sp,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFF453A).copy(alpha = 0.14f))
                            .clickable { pendingCancelTask = task },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete download",
                            tint = Color(0xFFFF453A),
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                HorizontalDivider(
                    color = Color.White.copy(alpha = 0.08f),
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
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

@Composable
private fun DownloadQueueRow(
    task: DownloadTaskState,
    onToggle: () -> Unit,
    onCancel: () -> Unit,
) {
    val isDownloading = task.status == DownloadStatus.DOWNLOADING
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = task.title,
                color = Color.White,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (task.qualityLabel.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = task.qualityLabel,
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        val sizePart = if (task.totalBytes > 0L) {
            "${formatDownloadBytes(task.downloadedBytes)} / ${formatDownloadBytes(task.totalBytes)}"
        } else {
            formatDownloadBytes(task.downloadedBytes)
        }
        val subtitle = if (isDownloading) {
            val mbps = String.format("%.1f MB/s", task.speedBytesPerSec / (1024f * 1024f))
            val eta = if (task.etaSeconds > 0L) " · ${formatEtaSeconds(task.etaSeconds)} left" else ""
            "${task.percent}% · $sizePart · $mbps$eta"
        } else {
            "Paused · ${task.percent}% · $sizePart"
        }
        Text(
            text = subtitle,
            color = Color.White.copy(alpha = 0.62f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(task.progress.coerceIn(0.02f, 1f))
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(if (isDownloading) Color(0xFF0A84FF) else Color.White.copy(alpha = 0.5f)),
                )
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .applePressScale()
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isDownloading) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isDownloading) "Pause" else "Resume",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .applePressScale()
                    .clip(CircleShape)
                    .background(Color(0xFFFF453A).copy(alpha = 0.16f))
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Cancel",
                    tint = Color(0xFFFF453A),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private fun formatDownloadBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val gb = bytes / (1024f * 1024f * 1024f)
    return if (gb >= 1f) {
        String.format("%.1f GB", gb)
    } else {
        String.format("%.1f MB", bytes / (1024f * 1024f))
    }
}

private fun formatEtaSeconds(sec: Long): String = when {
    sec >= 3600 -> "${sec / 3600}h ${(sec % 3600) / 60}m"
    sec >= 60 -> "${sec / 60}m ${sec % 60}s"
    else -> "${sec}s"
}
