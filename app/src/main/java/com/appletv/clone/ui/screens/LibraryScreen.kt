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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.appletv.clone.data.DownloadStatus
import com.appletv.clone.data.ParallelDownloader
import com.appletv.clone.ui.AppleTvUiState
import com.appletv.clone.ui.AppleTvViewModel

@Composable
internal fun LibraryScreen(state: AppleTvUiState, vm: AppleTvViewModel) {
    val saved = remember(state.catalog, state.watchlistIds) {
        state.catalog.filter { it.id in state.watchlistIds }
    }
    var editMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    val dlCtx = LocalContext.current
    val dlMap by ParallelDownloader.downloads.collectAsState()

    if (saved.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxSize().background(Color.Black),
        ) {
            ScreenHeader("Library", vm::openProfile)
            Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 36.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Your Library Is Empty",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "TV shows and movies you save or download will appear here.",
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        return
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
                    if (editMode) "Downloaded" else "Library",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (editMode) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                                .clickable {
                                    selectedIds = if (selectedIds.size == saved.size) emptySet() else saved.map { it.id }.toSet()
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text("Select All", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (selectedIds.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF453A).copy(alpha = 0.22f))
                                    .border(0.8.dp, Color(0xFFFF453A).copy(alpha = 0.5f), CircleShape)
                                    .clickable {
                                        selectedIds.forEach { vm.toggleWatchlist(it) }
                                        selectedIds = emptySet()
                                        editMode = false
                                    }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            ) {
                                Text("Delete", color = Color(0xFFFF453A), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                            .clickable {
                                editMode = !editMode
                                selectedIds = emptySet()
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        Text(if (editMode) "Cancel" else "Edit", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        items(saved, key = { it.id }) { item ->
            val isChecked = item.id in selectedIds
            val dlState = dlMap[item.id]
            val fmtMb: (Long) -> String = { b -> String.format("%.1f MB", b / (1024f * 1024f)) }
            val fmtEta: (Long) -> String = { sec ->
                when {
                    sec >= 3600 -> "${sec / 3600}h ${(sec % 3600) / 60}m"
                    sec >= 60 -> "${sec / 60}m ${sec % 60}s"
                    else -> "${sec}s"
                }
            }
            val sub = when (dlState?.status) {
                DownloadStatus.DOWNLOADING -> {
                    val size = if (dlState.totalBytes > 0L) "${fmtMb(dlState.downloadedBytes)} / ${fmtMb(dlState.totalBytes)}" else fmtMb(dlState.downloadedBytes)
                    val mbps = String.format("%.1f MB/s", dlState.speedBytesPerSec / (1024f * 1024f))
                    val eta = if (dlState.etaSeconds > 0L) " · ${fmtEta(dlState.etaSeconds)} left" else ""
                    "${dlState.percent}% · $size · $mbps$eta"
                }
                DownloadStatus.PAUSED -> {
                    val size = if (dlState.totalBytes > 0L) "${fmtMb(dlState.downloadedBytes)} / ${fmtMb(dlState.totalBytes)}" else fmtMb(dlState.downloadedBytes)
                    "Paused · ${dlState.percent}% · $size"
                }
                DownloadStatus.COMPLETED -> {
                    val size = if (dlState.totalBytes > 0L) " · ${fmtMb(dlState.totalBytes)}" else ""
                    "Downloaded$size · Ready offline"
                }
                DownloadStatus.FAILED -> "Paused · Tap resume"
                else -> if (item.genre.equals("Series", ignoreCase = true) || item.episodes.size > 1) {
                    "${item.episodes.size.coerceAtLeast(1)} episode${if (item.episodes.size == 1) "" else "s"}"
                } else {
                    "Movie · ${item.year}"
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isChecked) Color.White.copy(alpha = 0.08f) else Color.Transparent)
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
                            .border(1.5.dp, if (isChecked) Color(0xFF0A84FF) else Color.White.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isChecked) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
                Box(
                    modifier = Modifier
                        .size(width = 52.dp, height = 72.dp)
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
                    Text(item.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Spacer(Modifier.height(2.dp))
                    Text(sub, color = Color.White.copy(alpha = 0.68f), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (dlState != null && (dlState.status == DownloadStatus.DOWNLOADING || dlState.status == DownloadStatus.PAUSED || dlState.status == DownloadStatus.FAILED)) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.5.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.18f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(dlState.progress.coerceIn(0.02f, 1f))
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(Color.White)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .clickable {
                                        ParallelDownloader.startOrToggle(dlCtx, item.id, item.title, dlState.url)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (dlState.status == DownloadStatus.DOWNLOADING) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (dlState.status == DownloadStatus.DOWNLOADING) "Pause" else "Resume",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF453A).copy(alpha = 0.18f))
                                    .clickable {
                                        ParallelDownloader.cancel(dlCtx, item.id)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Cancel",
                                    tint = Color(0xFFFF453A),
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
                Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(20.dp))
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.09f), modifier = Modifier.padding(start = if (editMode) 118.dp else 82.dp, end = 16.dp))
        }
    }
}
