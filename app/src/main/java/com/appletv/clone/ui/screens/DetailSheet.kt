package com.appletv.clone.ui.screens
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.draw.blur
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import com.appletv.clone.ui.components.applePressScale
import com.appletv.clone.ui.components.appleSpring
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import com.appletv.clone.R
import com.appletv.clone.ui.components.GlassNavBar
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.appletv.clone.data.ExploreCategories
import com.appletv.clone.data.MediaItem
import com.appletv.clone.data.TvTab
import com.appletv.clone.ui.AppleTvUiState
import com.appletv.clone.ui.AppleTvViewModel
import com.appletv.clone.ui.theme.SfProRoundedFamily

@Composable
internal fun DetailSheetContent(
    item: MediaItem,
    inWatchlist: Boolean,
    onPlay: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onDownload: () -> Unit,
    onPlayEpisode: (com.appletv.clone.data.Episode) -> Unit,
    onDownloadEpisode: (com.appletv.clone.data.Episode) -> Unit = { onDownload() },
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
    val dlScopeCtx = LocalContext.current
    var qualityPickerTitle by remember { mutableStateOf<String?>(null) }
    var qualityPickerVariants by remember { mutableStateOf<List<com.appletv.clone.data.StreamVariant>>(emptyList()) }
    var qualityPickerAction by remember { mutableStateOf<((com.appletv.clone.data.StreamVariant) -> Unit)?>(null) }

    Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .background(appleSkeletonBrush()),
        ) {
            if (!item.backdropUrl.isNullOrBlank() || !item.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = item.backdropUrl ?: item.posterUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(0.92f)))
            )
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(item.title, color = Color.White, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                HeroThemeSubtitle(item)
            }
        }
        Column(Modifier.padding(16.dp)) {
            val progressEntries by com.appletv.clone.data.WatchProgressStore.entries.collectAsState()
            val isMovie = !item.genre.equals("Series", ignoreCase = true) && item.episodes.size <= 1
            val nextEp = if (!isMovie) com.appletv.clone.data.WatchProgressStore.nextEpisode(item) else null
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        if (!isMovie && nextEp != null) onPlayEpisode(nextEp) else onPlay()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    shape = CircleShape,
                    modifier = Modifier.height(46.dp).widthIn(min = 168.dp),
                ) {
                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    val playLabel = if (isMovie) {
                        val p = progressEntries[com.appletv.clone.data.WatchProgressStore.movieKey(item.id)]?.progress ?: 0f
                        if (p in 0.05f..0.89f) "Resume" else "Play"
                    } else {
                        "Play Episode ${nextEp?.number ?: 1}"
                    }
                    Text(playLabel, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(10.dp))
                IconButton(
                    onClick = onToggleWatchlist,
                    modifier = Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(0.18f)),
                ) {
                    Icon(if (inWatchlist) Icons.Filled.Check else Icons.Filled.Add, contentDescription = "Watchlist", tint = Color.White)
                }
                if (!item.streamUrl.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    val dlMap by com.appletv.clone.data.ParallelDownloader.downloads.collectAsState()
                    val dlState = dlMap[item.id]
                    val animatedProgress by animateFloatAsState(
                        targetValue = dlState?.progress ?: 0f,
                        animationSpec = tween(250),
                        label = "dl_ring",
                    )
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(0.18f))
                            .clickable {
                                val u = item.streamUrl ?: return@clickable
                                val status = dlState?.status
                                if (status == com.appletv.clone.data.DownloadStatus.DOWNLOADING ||
                                    status == com.appletv.clone.data.DownloadStatus.PAUSED ||
                                    status == com.appletv.clone.data.DownloadStatus.FAILED) {
                                    val msg = com.appletv.clone.data.ParallelDownloader.startOrToggle(dlScopeCtx, item.id, item.title, u)
                                    if (msg != null) android.widget.Toast.makeText(dlScopeCtx, msg, android.widget.Toast.LENGTH_SHORT).show()
                                } else {
                                    val list = item.variants.ifEmpty {
                                        listOf(
                                            com.appletv.clone.data.StreamVariant(
                                                quality = "Original",
                                                codec = item.language?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }.orEmpty(),
                                                fileSize = 0L,
                                                fileSizeLabel = "",
                                                streamUrl = u,
                                            )
                                        )
                                    }
                                    qualityPickerTitle = item.title
                                    qualityPickerVariants = list
                                    qualityPickerAction = { v ->
                                        val msg = com.appletv.clone.data.ParallelDownloader.startOrToggle(
                                            dlScopeCtx,
                                            item.id,
                                            "${item.title} (${v.quality})",
                                            v.streamUrl,
                                        )
                                        if (msg != null) android.widget.Toast.makeText(dlScopeCtx, msg, android.widget.Toast.LENGTH_SHORT).show()
                                        qualityPickerTitle = null
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        when (dlState?.status) {
                            com.appletv.clone.data.DownloadStatus.DOWNLOADING -> {
                                CircularProgressIndicator(
                                    progress = { animatedProgress.coerceAtLeast(0.03f) },
                                    color = Color.White,
                                    trackColor = Color.White.copy(alpha = 0.22f),
                                    strokeWidth = 2.8.dp,
                                    modifier = Modifier.size(40.dp),
                                )
                                Icon(Icons.Filled.Pause, contentDescription = "Pause", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                            com.appletv.clone.data.DownloadStatus.PAUSED,
                            com.appletv.clone.data.DownloadStatus.FAILED -> {
                                CircularProgressIndicator(
                                    progress = { animatedProgress.coerceAtLeast(0.03f) },
                                    color = Color.White.copy(alpha = 0.55f),
                                    trackColor = Color.White.copy(alpha = 0.16f),
                                    strokeWidth = 2.8.dp,
                                    modifier = Modifier.size(40.dp),
                                )
                                Icon(Icons.Filled.PlayArrow, contentDescription = "Resume", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            com.appletv.clone.data.DownloadStatus.COMPLETED -> {
                                Icon(Icons.Filled.Check, contentDescription = "Downloaded", tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                            else -> {
                                Icon(Icons.Filled.Download, contentDescription = "Download", tint = Color.White)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            val synopsis = item.description.ifBlank { "${item.title} (${item.year}) · ${item.genre}" }
            com.appletv.clone.ui.components.ExpandableDescription(synopsis)
            Spacer(Modifier.height(12.dp))
            com.appletv.clone.ui.components.MetaRow(
                meta = com.appletv.clone.ui.components.MediaMeta(
                    year = item.year,
                    duration = item.runtime?.takeIf { it.isNotBlank() } ?: item.genre,
                    score = item.rating.takeIf { it.isNotBlank() && it != "NR" && it != "IMDb" && it != "TMDB" },
                    rating = "PG-13",
                    quality = "4K",
                    dolbyVision = true,
                    dolbyAtmos = true,
                    access = listOf("CC", "SDH", "AD"),
                ),
            )
            if (!isMovie) {
                val bySeason = remember(item.episodes) {
                    item.episodes.groupBy { it.season }.toSortedMap()
                }
                val seasonKeys = remember(bySeason) { bySeason.keys.toList() }
                var selectedSeason by remember(item.id) {
                    mutableIntStateOf(nextEp?.season ?: seasonKeys.firstOrNull() ?: 1)
                }
                var seasonMenuExpanded by remember { mutableStateOf(false) }
                val activeEpisodes = remember(bySeason, selectedSeason) {
                    bySeason[selectedSeason].orEmpty().sortedBy { it.number }
                }

                Spacer(Modifier.height(22.dp))
                // Interactive Season N ↕ Picker (LiquidDroid LiquidMenu)
                dev.liquiddroid.compose.LiquidMenu(
                    expanded = seasonMenuExpanded,
                    onExpandedChange = { seasonMenuExpanded = it },
                    itemCount = seasonKeys.size,
                    anchor = { open ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { if (seasonKeys.size > 1) open() }
                                .padding(vertical = 4.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Season $selectedSeason",
                                color = Color.White,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Filled.UnfoldMore,
                                contentDescription = "Select Season",
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                ) { layer, close ->
                    seasonKeys.forEach { sNum ->
                        val sEps = bySeason[sNum].orEmpty()
                        val watchedCount = sEps.count {
                            val p = progressEntries[com.appletv.clone.data.WatchProgressStore.episodeKey(item.id, it.season, it.number)]?.progress ?: 0f
                            p >= 0.90f
                        }
                        val meta = if (watchedCount > 0) "${sEps.size} eps · $watchedCount watched" else "${sEps.size} eps"
                        dev.liquiddroid.compose.LiquidMenuItem(
                            title = "Season $sNum ($meta)",
                            backdrop = layer,
                            onClick = {
                                selectedSeason = sNum
                                close()
                            },
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Horizontal snapping 16:9 frosted episode cards (Apple Design momentum snap)
                val episodeListState = androidx.compose.foundation.lazy.rememberLazyListState()
                val episodeSnap = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(lazyListState = episodeListState)
                LazyRow(
                    state = episodeListState,
                    flingBehavior = episodeSnap,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(
                        items = activeEpisodes,
                        key = { "${it.season}_${it.number}" },
                    ) { ep ->
                        val epKey = com.appletv.clone.data.WatchProgressStore.episodeKey(item.id, ep.season, ep.number)
                        val epProgress = progressEntries[epKey]?.progress ?: 0f
                        val isWatched = epProgress >= 0.90f
                        val epLabel = ep.title.takeIf {
                            it.isNotBlank() &&
                                !it.contains(".mkv", ignoreCase = true) &&
                                !it.contains(".mp4", ignoreCase = true) &&
                                !it.contains("720p", ignoreCase = true) &&
                                !it.contains("1080p", ignoreCase = true) &&
                                !it.contains("WEBRip", ignoreCase = true)
                        } ?: "Episode ${ep.number}"
                        val epOverview = ep.overview
                            ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                            ?: item.description.ifBlank { "${item.title} — Season ${ep.season}, Episode ${ep.number}." }
                        var epMenuExpanded by remember { mutableStateOf(false) }

                        Box(
                            modifier = Modifier
                                .width(272.dp)
                                .height(292.dp)
                                .applePressScale()
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFF1C1C1E))
                                .clickable { onPlayEpisode(ep) },
                        ) {
                            // Top 16:9 episode still artwork
                            val thumb = ep.thumbnailUrl
                                ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                                ?: item.backdropUrl?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                                ?: item.posterUrl?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                            if (!thumb.isNullOrBlank()) {
                                AsyncImage(
                                    model = thumb,
                                    contentDescription = epLabel,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(172.dp)
                                        .align(Alignment.TopCenter),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(172.dp)
                                        .align(Alignment.TopCenter)
                                        .background(appleSkeletonBrush()),
                                )
                            }

                            // Smooth Apple-style vertical gradient scrim fading into tinted dark bottom
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0.0f to Color.Transparent,
                                            0.38f to Color.Black.copy(alpha = 0.25f),
                                            0.58f to Color(0xFF141416).copy(alpha = 0.90f),
                                            1.0f to Color(0xFF111113),
                                        ),
                                    ),
                            )

                            // In-progress playback bar right below the image area
                            if (epProgress in 0.02f..0.89f) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(top = 152.dp, start = 14.dp, end = 14.dp)
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.26f)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(epProgress.coerceIn(0.02f, 1f))
                                            .height(3.dp)
                                            .clip(CircleShape)
                                            .background(Color.White),
                                    )
                                }
                            }

                            // Episode metadata & bottom action bar
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                            ) {
                                Text(
                                    text = "EPISODE ${ep.number}",
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.6.sp,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = epLabel,
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = epOverview,
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 12.5.sp,
                                    lineHeight = 16.5.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isWatched) Icons.Filled.Replay else Icons.Filled.PlayArrow,
                                            contentDescription = if (isWatched) "Replay" else "Play",
                                            tint = Color.White.copy(alpha = 0.9f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = ep.duration.ifBlank { "—" },
                                            color = Color.White.copy(alpha = 0.85f),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        com.appletv.clone.ui.components.AppleDownloadCircleButton(
                                            downloadKey = "${item.id}_s${ep.season}_e${ep.number}",
                                            size = 28.dp,
                                            onClick = {
                                                val epKey = "${item.id}_s${ep.season}_e${ep.number}"
                                                val epUrl = ep.streamUrl ?: item.streamUrl ?: return@AppleDownloadCircleButton
                                                val dlMap = com.appletv.clone.data.ParallelDownloader.downloads.value
                                                val epDlState = dlMap[epKey]
                                                val status = epDlState?.status
                                                if (status == com.appletv.clone.data.DownloadStatus.DOWNLOADING ||
                                                    status == com.appletv.clone.data.DownloadStatus.PAUSED ||
                                                    status == com.appletv.clone.data.DownloadStatus.FAILED) {
                                                    val msg = com.appletv.clone.data.ParallelDownloader.startOrToggle(
                                                        dlScopeCtx,
                                                        epKey,
                                                        "${item.title} S${ep.season}E${ep.number}",
                                                        epUrl,
                                                    )
                                                    if (msg != null) android.widget.Toast.makeText(dlScopeCtx, msg, android.widget.Toast.LENGTH_SHORT).show()
                                                } else {
                                                    val list = ep.variants.ifEmpty {
                                                        listOf(
                                                            com.appletv.clone.data.StreamVariant(
                                                                quality = "Original",
                                                                codec = item.language?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }.orEmpty(),
                                                                fileSize = 0L,
                                                                fileSizeLabel = "",
                                                                streamUrl = epUrl,
                                                            )
                                                        )
                                                    }
                                                    qualityPickerTitle = "${item.title} · S${ep.season}E${ep.number}"
                                                    qualityPickerVariants = list
                                                    qualityPickerAction = { v ->
                                                        val msg = com.appletv.clone.data.ParallelDownloader.startOrToggle(
                                                            dlScopeCtx,
                                                            epKey,
                                                            "${item.title} S${ep.season}E${ep.number} (${v.quality})",
                                                            v.streamUrl,
                                                        )
                                                        if (msg != null) android.widget.Toast.makeText(dlScopeCtx, msg, android.widget.Toast.LENGTH_SHORT).show()
                                                        qualityPickerTitle = null
                                                    }
                                                }
                                            },
                                        )
                                        Box {
                                            Icon(
                                                imageVector = Icons.Filled.MoreHoriz,
                                                contentDescription = "More Options",
                                                tint = Color.White.copy(alpha = 0.85f),
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .clickable { epMenuExpanded = true }
                                                    .padding(4.dp),
                                            )
                                            val menuCtx = LocalContext.current
                                            DropdownMenu(
                                                expanded = epMenuExpanded,
                                                onDismissRequest = { epMenuExpanded = false },
                                                containerColor = Color(0xFF232220).copy(alpha = 0.96f),
                                                shape = RoundedCornerShape(18.dp),
                                            ) {
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Filled.Download, null, tint = Color.White, modifier = Modifier.size(19.dp)) },
                                                    text = { Text("Download", color = Color.White, fontSize = 15.sp) },
                                                    onClick = {
                                                        epMenuExpanded = false
                                                        onDownload()
                                                    },
                                                )
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Filled.Info, null, tint = Color.White, modifier = Modifier.size(19.dp)) },
                                                    text = { Text("Go to Episode", color = Color.White, fontSize = 15.sp) },
                                                    onClick = {
                                                        epMenuExpanded = false
                                                        onPlayEpisode(ep)
                                                    },
                                                )
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Filled.Share, null, tint = Color.White, modifier = Modifier.size(19.dp)) },
                                                    text = { Text("Share Episode", color = Color.White, fontSize = 15.sp) },
                                                    onClick = {
                                                        epMenuExpanded = false
                                                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                                            type = "text/plain"
                                                            putExtra(
                                                                android.content.Intent.EXTRA_TEXT,
                                                                "Watch ${item.title} — S${ep.season}E${ep.number}: ${ep.title} on Apple TV",
                                                            )
                                                        }
                                                        menuCtx.startActivity(android.content.Intent.createChooser(send, "Share Episode"))
                                                    },
                                                )
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Filled.Share, null, tint = Color.White, modifier = Modifier.size(19.dp)) },
                                                    text = { Text("Share Show", color = Color.White, fontSize = 15.sp) },
                                                    onClick = {
                                                        epMenuExpanded = false
                                                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                                            type = "text/plain"
                                                            putExtra(
                                                                android.content.Intent.EXTRA_TEXT,
                                                                "Watch ${item.title} on Apple TV",
                                                            )
                                                        }
                                                        menuCtx.startActivity(android.content.Intent.createChooser(send, "Share Show"))
                                                    },
                                                )
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Filled.CheckCircle, null, tint = Color.White, modifier = Modifier.size(19.dp)) },
                                                    text = { Text(if (isWatched) "Mark as Unwatched" else "Mark as Watched", color = Color.White, fontSize = 15.sp) },
                                                    onClick = {
                                                        epMenuExpanded = false
                                                        val key = com.appletv.clone.data.WatchProgressStore.episodeKey(item.id, ep.season, ep.number)
                                                        if (isWatched) {
                                                            com.appletv.clone.data.WatchProgressStore.save(menuCtx, key, 0L, 100L)
                                                        } else {
                                                            com.appletv.clone.data.WatchProgressStore.save(menuCtx, key, 100L, 100L)
                                                        }
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Trailers rail (matching reference Image 2)
                Spacer(Modifier.height(24.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Trailers", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    Box(
                        modifier = Modifier
                            .width(236.dp)
                            .height(142.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF1C1C1E))
                            .clickable(onClick = onPlay),
                    ) {
                        val trailerArt = item.backdropUrl ?: item.posterUrl
                        if (!trailerArt.isNullOrBlank()) {
                            AsyncImage(
                                model = trailerArt,
                                contentDescription = "${item.title} Trailer",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.3f to Color.Transparent,
                                        1.0f to Color.Black.copy(alpha = 0.85f),
                                    ),
                                ),
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(12.dp),
                        ) {
                            Text(
                                text = "${item.title}: Season $selectedSeason",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Filled.PlayArrow, null, tint = Color.White.copy(0.85f), modifier = Modifier.size(14.dp))
                                Text("2m", color = Color.White.copy(0.82f), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // Apple TV Cast & Crew, About, Information, Languages & Accessibility sections
            val displayCast = if (item.cast.isNotEmpty()) {
                item.cast
            } else {
                listOf(
                    com.appletv.clone.data.CastMember("Lead Cast", "Starring"),
                    com.appletv.clone.data.CastMember("Director", "Direction"),
                )
            }
            var showCastListDialog by remember(item.id) { mutableStateOf(false) }

            Spacer(Modifier.height(22.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showCastListDialog = true }
                    .padding(vertical = 2.dp),
            ) {
                Text("Cast & Crew", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Icon(Icons.Filled.ChevronRight, contentDescription = "View all Cast & Crew", tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(20.dp))
            }

            if (showCastListDialog) {
                androidx.compose.ui.window.Dialog(
                    onDismissRequest = { showCastListDialog = false },
                    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .statusBarsPadding()
                            .navigationBarsPadding(),
                    ) {
                        // Apple TV Top Bar: circular glass '<' back + centered 'Cast & Crew'
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .clickable { showCastListDialog = false }
                                    .align(Alignment.CenterStart),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ChevronLeft,
                                    contentDescription = "Back",
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                            Text(
                                text = "Cast & Crew",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }

                        // Vertical Cast & Crew list matching reference screenshot
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        ) {
                            items(displayCast.size) { idx ->
                                val member = displayCast[idx]
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF1C1C1E)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (!member.profileUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = member.profileUrl,
                                                contentDescription = member.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Text(
                                                text = member.name.take(1).uppercase(),
                                                color = Color.White.copy(alpha = 0.72f),
                                                fontSize = 22.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Text(
                                            text = member.name,
                                            color = Color.White,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (member.role.isNotBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = member.role,
                                                color = Color.White.copy(alpha = 0.56f),
                                                fontSize = 14.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                // Inset hairline divider aligned with text column
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 80.dp),
                                    thickness = 0.5.dp,
                                    color = Color.White.copy(alpha = 0.12f),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                displayCast.forEach { member ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(82.dp)) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!member.profileUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = member.profileUrl,
                                    contentDescription = member.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(Icons.Filled.Person, contentDescription = null, tint = Color.White.copy(0.75f), modifier = Modifier.size(34.dp))
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(member.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, textAlign = TextAlign.Center)
                        Text(member.role, color = Color.White.copy(0.55f), fontSize = 11.sp, maxLines = 1, textAlign = TextAlign.Center)
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            Text("About", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF1C1C1E))
                    .padding(16.dp),
            ) {
                Text(item.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Text(item.genre.uppercase(), color = Color.White.copy(0.5f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
                Spacer(Modifier.height(8.dp))
                Text(item.description, color = Color.White.copy(0.82f), fontSize = 14.sp, lineHeight = 20.sp)
            }

            Spacer(Modifier.height(22.dp))
            Text("Information", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    "Released" to item.year,
                    "Rated" to item.rating.ifBlank { "PG-13" },
                    "Category" to if (isMovie) "Movie" else "TV Show",
                ).forEach { (k, v) ->
                    Column {
                        Text(k, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(v, color = Color.White.copy(0.55f), fontSize = 13.sp)
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            Text("Languages", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column {
                    Text("Audio", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("Original Audio (Dolby Atmos, Dolby 5.1, AAC)", color = Color.White.copy(0.55f), fontSize = 13.sp)
                }
                Column {
                    Text("Subtitles", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("English (CC, SDH)", color = Color.White.copy(0.55f), fontSize = 13.sp)
                }
            }

            Spacer(Modifier.height(22.dp))
            Text("Accessibility", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column {
                    Text(
                        "SDH",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.border(0.8.dp, Color.White.copy(0.6f), RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Subtitles for the deaf and hard of hearing (SDH) include relevant non-dialogue information.",
                        color = Color.White.copy(0.55f),
                        fontSize = 13.sp,
                    )
                }
                Column {
                    Text(
                        "AD",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.border(0.8.dp, Color.White.copy(0.6f), RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Audio descriptions (AD) narrate what is happening on screen for those who are blind or have low vision.",
                        color = Color.White.copy(0.55f),
                        fontSize = 13.sp,
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
            var showFixMatch by remember(item.id) { mutableStateOf(false) }
            var fixTitle by remember(item.id) { mutableStateOf(item.title) }
            var fixYear by remember(item.id) { mutableStateOf(item.year) }
            var fixLang by remember(item.id) { mutableStateOf(item.language ?: "") }
            var fixTmdb by remember(item.id) { mutableStateOf(item.tmdbId?.toString() ?: "") }
            var fixIsSeries by remember(item.id) { mutableStateOf(!isMovie) }
            var fixSaving by remember(item.id) { mutableStateOf(false) }
            var fixStatus by remember(item.id) { mutableStateOf("") }
            val fixScope = rememberCoroutineScope()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .applePressScale()
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                    .clickable { showFixMatch = true }
                    .padding(vertical = 13.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Edit, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Fix Match", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            if (fixStatus.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(fixStatus, color = Color(0xFF30D158), fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            }

            if (showFixMatch) {
                androidx.compose.ui.window.Dialog(onDismissRequest = { if (!fixSaving) showFixMatch = false }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFF1C1C1E))
                            .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Fix Match", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Enter the exact title, year, language, or TMDB ID to lock the right match permanently.",
                            color = Color.White.copy(alpha = 0.58f),
                            fontSize = 12.sp,
                        )
                        // Movie / Series segmented pill
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .padding(3.dp),
                        ) {
                            listOf(false to "Movie", true to "Series").forEach { (seriesFlag, label) ->
                                val active = fixIsSeries == seriesFlag
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .background(if (active) Color(0xFF0A84FF) else Color.Transparent)
                                        .clickable { fixIsSeries = seriesFlag }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        OutlinedTextField(
                            value = fixTitle,
                            onValueChange = { fixTitle = it },
                            label = { Text("Title") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = fixYear,
                                onValueChange = { fixYear = it },
                                label = { Text("Year") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = fixLang,
                                onValueChange = { fixLang = it },
                                label = { Text("Language") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        OutlinedTextField(
                            value = fixTmdb,
                            onValueChange = { fixTmdb = it.filter(Char::isDigit) },
                            label = { Text("TMDB ID (optional)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .clickable(enabled = !fixSaving) { showFixMatch = false },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Cancel", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF0A84FF))
                                    .clickable(enabled = !fixSaving) {
                                        fixSaving = true
                                        fixScope.launch {
                                            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                runCatching {
                                                    val body = org.json.JSONObject().apply {
                                                        put("id", item.id)
                                                        put("title", fixTitle.trim())
                                                        put("year", fixYear.trim())
                                                        put("language", fixLang.trim())
                                                        put("is_series", fixIsSeries)
                                                        fixTmdb.toLongOrNull()?.let { put("tmdb_id", it) }
                                                    }.toString()
                                                    val conn = java.net.URL("${com.appletv.clone.data.ApiConfig.DEFAULT_BASE_URL.trimEnd('/')}/tg-stream/override")
                                                        .openConnection() as java.net.HttpURLConnection
                                                    conn.requestMethod = "POST"
                                                    conn.setRequestProperty("Content-Type", "application/json")
                                                    conn.doOutput = true
                                                    conn.connectTimeout = 10000
                                                    conn.readTimeout = 15000
                                                    conn.outputStream.use { it.write(body.toByteArray()) }
                                                    conn.responseCode in 200..299
                                                }.getOrDefault(false)
                                            }
                                            fixSaving = false
                                            showFixMatch = false
                                            fixStatus = if (ok) "Match updated! Refreshing…" else "Could not update match"
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (fixSaving) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                } else {
                                    Text("Save", color = Color.White, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
        val activePickerTitle = qualityPickerTitle
        if (activePickerTitle != null && qualityPickerVariants.isNotEmpty()) {
            com.appletv.clone.ui.components.DownloadQualitySheet(
                title = activePickerTitle,
                variants = qualityPickerVariants,
                subtitle = listOfNotNull(
                    item.genre.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) },
                    item.year.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) },
                    item.language?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) },
                ).joinToString(" · "),
                posterUrl = item.backdropUrl ?: item.posterUrl,
                durationBadge = item.runtime.orEmpty(),
                onSelect = { chosen -> qualityPickerAction?.invoke(chosen) },
                onDismiss = { qualityPickerTitle = null },
            )
        }
    }
}
