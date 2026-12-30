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
internal fun HomeScreen(state: AppleTvUiState, vm: AppleTvViewModel) {
    if (state.isInitialLoading || state.catalog.isEmpty()) {
        // Dark shimmer skeleton loading (never flashes old demo catalog on startup)
        val infiniteTransition = rememberInfiniteTransition(label = "skeleton")
        val pulse by infiniteTransition.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.55f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "skeleton_alpha",
        )
        Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(520.dp)
                    .background(Color(0xFF1C1C1E).copy(alpha = pulse)),
            ) {
                ScreenHeader("Home", vm::openProfile)
            }
            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .width(160.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF2C2C2E).copy(alpha = pulse)),
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                repeat(2) {
                    Box(
                        modifier = Modifier
                            .width(162.dp)
                            .height(208.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1C1C1E).copy(alpha = pulse)),
                    )
                }
            }
        }
        return
    }
    val heroItems = remember(state.catalog.map { it.id }) {
        state.catalog.shuffled().take(5)
    }
    val progressMap by com.appletv.clone.data.WatchProgressStore.entries.collectAsState()
    val continueItems = remember(state.catalog, progressMap) {
        state.catalog.mapNotNull { item ->
            val mk = com.appletv.clone.data.WatchProgressStore.movieKey(item.id)
            val best = if (item.isSeries) {
                item.episodes
                    .mapNotNull { progressMap[com.appletv.clone.data.WatchProgressStore.episodeKey(item.id, it.season, it.number)] }
                    .maxByOrNull { it.updatedAt }
            } else {
                progressMap[mk] ?: progressMap[com.appletv.clone.data.WatchProgressStore.episodeKey(item.id, 1, 1)]
            }
            if (best != null && best.progress > 0.01f && best.progress < 0.90f) {
                Triple(item.copy(progress = best.progress), best.updatedAt, best.progress)
            } else null
        }.sortedByDescending { it.second }.map { it.first }
    }
    val pagerState = rememberPagerState(initialPage = state.heroIndex.coerceIn(0, (heroItems.size - 1).coerceAtLeast(0))) { heroItems.size }
    LaunchedEffect(pagerState.currentPage) {
        vm.selectHero(pagerState.currentPage)
    }
    // Auto-advance hero showcase smoothly every 5 seconds
    LaunchedEffect(heroItems.size) {
        if (heroItems.size > 1) {
            while (true) {
                delay(5000)
                val next = (pagerState.currentPage + 1) % heroItems.size
                pagerState.animateScrollToPage(
                    next,
                    animationSpec = tween(650, easing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)),
                )
            }
        }
    }
    val activeHero = heroItems.getOrElse(pagerState.currentPage) { state.catalog.first() }
    val ambientTop by animateColorAsState(
        targetValue = activeHero.gradientColors.firstOrNull() ?: Color(0xFF0D111D),
        animationSpec = tween(550, easing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)),
        label = "ambient_top",
    )
    val ambientMid by animateColorAsState(
        targetValue = activeHero.gradientColors.getOrElse(1) { Color(0xFF211F1E) },
        animationSpec = tween(550, easing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)),
        label = "ambient_mid",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Dynamic ambient background glow matching focused hero card (pure hardware gradient, zero fill-rate stall)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(520.dp)
                .background(
                    Brush.verticalGradient(
                        0f to ambientTop.copy(alpha = 0.85f),
                        0.45f to ambientMid.copy(alpha = 0.55f),
                        1f to MaterialTheme.colorScheme.background,
                    )
                ),
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxWidth(),
                    ) { page ->
                        val hero = heroItems[page]
                        val isWatchlisted = hero.id in state.watchlistIds
                        val checkRotation by animateFloatAsState(
                            targetValue = if (isWatchlisted) 360f else 0f,
                            animationSpec = spring(dampingRatio = 0.65f, stiffness = 360f),
                            label = "watchlist_rot",
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(540.dp)
                                .graphicsLayer { clip = true }
                                .background(appleSkeletonBrush())
                                .clickable { vm.openDetail(hero) },
                        ) {
                            if (!hero.backdropUrl.isNullOrBlank() || !hero.posterUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = hero.posterUrl ?: hero.backdropUrl,
                                    contentDescription = hero.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).coerceIn(-1f, 1f)
                                            val scaleSettle = 1f - (kotlin.math.abs(pageOffset) * 0.03f)
                                            translationX = pageOffset * size.width * 0.25f
                                            scaleX = scaleSettle
                                            scaleY = scaleSettle
                                        },
                                )
                            }
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0f to Color.Black.copy(0.35f),
                                            0.45f to Color.Transparent,
                                            0.82f to Color.Black.copy(0.72f),
                                            1f to Color.Black,
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    hero.title,
                                    color = Color.White,
                                    style = MaterialTheme.typography.displaySmall,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(4.dp))
                                HeroThemeSubtitle(hero)
                                Spacer(Modifier.height(14.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Button(
                                        onClick = { vm.openPlayer(hero) },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                                        shape = CircleShape,
                                        modifier = Modifier.height(46.dp).widthIn(min = 160.dp),
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Play", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                    }
                                    IconButton(
                                        onClick = { vm.toggleWatchlist(hero.id) },
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(0.24f)),
                                    ) {
                                        Icon(
                                            if (isWatchlisted) Icons.Filled.Check else Icons.Filled.Add,
                                            contentDescription = "Watchlist",
                                            tint = Color.White,
                                            modifier = Modifier.graphicsLayer { rotationZ = checkRotation },
                                        )
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    repeat(heroItems.size) { i ->
                                        val dotWidth by animateDpAsState(
                                            targetValue = if (i == pagerState.currentPage) 18.dp else 6.dp,
                                            animationSpec = tween(250, easing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)),
                                            label = "hero_dot",
                                        )
                                        Box(
                                            modifier = Modifier
                                                .padding(horizontal = 3.dp)
                                                .height(6.dp)
                                                .width(dotWidth)
                                                .clip(CircleShape)
                                                .background(if (i == pagerState.currentPage) Color.White else Color.White.copy(0.4f)),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    // Floating transparent "Home" header + avatar over the full-bleed hero
                    ScreenHeader("Home", vm::openProfile)
                }
                Spacer(Modifier.height(18.dp))
            }

        if (continueItems.isNotEmpty()) {
            item { RailTitle("Continue Watching") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(continueItems, key = { it.id }) { item ->
                        MediaCard(item = item, tall = false, showProgress = true, rank = null) { vm.openDetail(item) }
                    }
                }
                Spacer(Modifier.height(22.dp))
            }
        }

        item { RailTitle("Top Shows") }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(state.catalog.take(5)) { idx, item ->
                    MediaCard(item = item, tall = true, showProgress = false, rank = idx + 1) { vm.openDetail(item) }
                }
            }
            Spacer(Modifier.height(22.dp))
        }

        val moviesOnly = state.catalog.filter { !it.genre.equals("Series", ignoreCase = true) && it.episodes.size <= 1 }
        val seriesOnly = state.catalog.filter { it.genre.equals("Series", ignoreCase = true) || it.episodes.size > 1 }

        if (moviesOnly.isNotEmpty()) {
            item { RailTitle("Movies") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(items = moviesOnly, key = { "movie_${it.id}" }) { item ->
                        MediaCard(item = item, tall = true, showProgress = false, rank = null) { vm.openDetail(item) }
                    }
                }
                Spacer(Modifier.height(22.dp))
            }
        }

        if (seriesOnly.isNotEmpty()) {
            item { RailTitle("Series") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(items = seriesOnly, key = { "series_${it.id}" }) { item ->
                        MediaCard(item = item, tall = true, showProgress = false, rank = null) { vm.openDetail(item) }
                    }
                }
            }
        }

        // Top 10 Today (Apple TV+ / Netflix ranked poster rail)
        val topTen = state.catalog.sortedByDescending { it.rating.toDoubleOrNull() ?: 0.0 }.take(10)
        if (topTen.size >= 3) {
            item { RailTitle("Top 10 Today") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        count = topTen.size,
                        key = { idx -> "top10_${topTen[idx].id}" },
                    ) { idx ->
                        val item = topTen[idx]
                        MediaCard(item = item, tall = true, showProgress = false, rank = idx + 1) { vm.openDetail(item) }
                    }
                }
            }
        }

        // User-based personalized recommendations ("Because You Watched <Title>" or "Trending Now")
        val recommendedResult = run {
            val watchedIds = progressMap.keys.map { it.substringBefore("::") }.toSet()
            val seedItems = state.catalog.filter { it.id in watchedIds || it.id in state.watchlistIds }
            val likedGenres = seedItems
                .flatMap { it.genre.split(",", "/", "·") }
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() && it != "movie" && it != "series" }
                .groupingBy { it }
                .eachCount()
            val recs = state.catalog
                .filter { it.id !in watchedIds }
                .sortedByDescending { item ->
                    val genreScore = item.genre.split(",", "/", "·")
                        .sumOf { likedGenres[it.trim().lowercase()] ?: 0 } * 3
                    val ratingScore = item.rating.toDoubleOrNull()?.toInt() ?: 0
                    genreScore + ratingScore
                }
                .take(10)
            val seedTitle = seedItems.firstOrNull()?.title
            val recTitle = if (seedTitle != null) "Because You Watched $seedTitle" else "Trending Now"
            recTitle to recs
        }
        val (recTitle, recommended) = recommendedResult
        if (recommended.isNotEmpty()) {
            item { RailTitle(recTitle) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(items = recommended, key = { "rec_${it.id}" }) { item ->
                        MediaCard(item = item, tall = true, showProgress = false, rank = null) { vm.openDetail(item) }
                    }
                }
            }
        }

        // Your Watchlist rail
        val watchlistItems = state.catalog.filter { it.id in state.watchlistIds }
        if (watchlistItems.isNotEmpty()) {
            item { RailTitle("Your Watchlist") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(items = watchlistItems, key = { "wl_${it.id}" }) { item ->
                        MediaCard(item = item, tall = true, showProgress = false, rank = null) { vm.openDetail(item) }
                    }
                }
            }
        }

        // Dynamic Genre / Theme Rails (only shown when >= 2 matching titles exist)
        val genreRails = listOf(
            "Action & Adventure" to listOf("action", "adventure"),
            "Sci-Fi & Thrillers" to listOf("sci-fi", "science fiction", "thriller"),
            "Drama & Mystery" to listOf("drama", "mystery", "crime"),
            "Comedy" to listOf("comedy"),
        )
        genreRails.forEach { (railLabel, keywords) ->
            val matching = state.catalog.filter { item ->
                val text = "${item.genre} ${item.eyebrow}".lowercase()
                keywords.any { kw -> text.contains(kw) }
            }
            if (matching.size >= 2) {
                item { RailTitle(railLabel) }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(items = matching, key = { "${railLabel}_${it.id}" }) { item ->
                            MediaCard(item = item, tall = true, showProgress = false, rank = null) { vm.openDetail(item) }
                        }
                    }
                }
            }
        }
    }
    }
}
