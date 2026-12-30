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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.appletv.clone.data.ExploreCategories
import com.appletv.clone.data.MediaItem
import com.appletv.clone.data.ProgressSync
import com.appletv.clone.data.SettingsStore
import com.appletv.clone.data.WatchProgressStore
import com.appletv.clone.playback.engine.EngineKind
import com.appletv.clone.playback.engine.Failure
import com.appletv.clone.playback.engine.PlayerEngine
import com.appletv.clone.playback.engine.createEngine
import com.appletv.clone.data.TvTab
import com.appletv.clone.ui.AppleTvUiState
import com.appletv.clone.ui.AppleTvViewModel
import com.appletv.clone.ui.theme.SfProRoundedFamily

@Composable
internal fun PlayerOverlay(
    item: MediaItem,
    episode: com.appletv.clone.data.Episode?,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val streamUrl = episode?.streamUrl ?: item.streamUrl ?: return
    val episodeTitle = episode?.title.orEmpty()

    key(streamUrl) {
        val progressKey = remember { WatchProgressStore.keyFor(item, episode) }
        // A series must offer the episode's own files, never the show-level ones.
        val availableVariants = remember {
            (if (item.isSeries) episode?.variants.orEmpty() else item.variants)
                .distinctBy { "${it.quality.trim().lowercase()}|${it.fileSize}" }
        }
        val initialVariant = remember {
            val preferred = SettingsStore.quality(context)
            if (streamUrl.startsWith("file:")) null
            else availableVariants.firstOrNull { it.quality.equals(preferred, ignoreCase = true) }
                ?: availableVariants.firstOrNull { it.streamUrl == streamUrl }
        }
        var activeUrl by remember { mutableStateOf(initialVariant?.streamUrl ?: streamUrl) }
        var selectedQuality by remember { mutableStateOf(initialVariant?.quality ?: "Original") }
        var engineKind by remember { mutableStateOf(EngineKind.EXO) }
        var resumeMs by remember {
            val saved = WatchProgressStore.entries.value[progressKey]
                ?: WatchProgressStore.entries.value[WatchProgressStore.episodeKey(item.id, 1, 1)].takeIf { !item.isSeries }
            mutableLongStateOf(saved?.takeIf { it.positionMs > 3_000L && !it.isCompleted }?.positionMs ?: 0L)
        }
        var error by remember { mutableStateOf<String?>(null) }
        var attempt by remember { mutableIntStateOf(0) }
        var wantsPlay by remember { mutableStateOf(true) }

        var showControls by remember { mutableStateOf(true) }
        var isMuted by remember { mutableStateOf(false) }
        var showShareMenu by remember { mutableStateOf(false) }
        var showSubsMenu by remember { mutableStateOf(false) }
        var showAudioMenu by remember { mutableStateOf(false) }
        var showSpeedMenu by remember { mutableStateOf(false) }
        var showQualityMenu by remember { mutableStateOf(false) }
        var selectedSpeed by remember { mutableFloatStateOf(SettingsStore.speed(context)) }
        var speedBoostActive by remember { mutableStateOf(false) }
        var holdSpeedLevel by remember { mutableFloatStateOf(2f) }
        var seekFeedbackText by remember { mutableStateOf<String?>(null) }
        var scrubFraction by remember { mutableStateOf<Float?>(null) }

        var engine by remember { mutableStateOf<PlayerEngine?>(null) }
        DisposableEffect(engineKind, attempt) {
            lateinit var created: PlayerEngine
            var failed = false // one engine may report several errors; fall back only once
            created = createEngine(engineKind, context, SettingsStore.audioLanguage(context)) { failure, reason ->
                if (failed) return@createEngine
                failed = true
                created.refresh()
                val position = created.state.value.positionMs
                if (position > 0L) resumeMs = position
                val next = engineKind.next()
                val remote = remoteFallback(context, activeUrl)
                when {
                    failure == Failure.UNSUPPORTED && next != null -> engineKind = next
                    failure == Failure.SOURCE && remote != null -> {
                        activeUrl = remote
                        attempt++
                    }
                    else -> error = reason
                }
            }
            error = null
            created.load(activeUrl, resumeMs)
            if (!wantsPlay) created.pause()
            created.setSpeed(selectedSpeed)
            created.setMuted(isMuted)
            engine = created
            onDispose {
                wantsPlay = created.state.value.isPlaying
                created.release()
                engine = null
            }
        }
        val player = engine
        if (player != null) {
        val playback by player.state.collectAsState()
        val positionMs = scrubFraction?.let { (it * playback.durationMs).toLong() } ?: playback.positionMs
        val durationMs = playback.durationMs
        val playerPlaying = playback.isPlaying
        val playerStatus = error?.let { "Playback error: $it" } ?: playback.message

        fun saveLocal() {
            val now = player.state.value
            if (now.durationMs > 0L && now.positionMs > 0L) {
                WatchProgressStore.save(context, progressKey, now.positionMs, now.durationMs)
            }
        }
        fun saveEverywhere() {
            saveLocal()
            val now = player.state.value
            if (now.positionMs > 0L) ProgressSync.push(context, item, episode, now.positionMs, now.durationMs)
        }
        fun seekBy(deltaMs: Long) {
            val now = player.state.value
            val end = now.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
            player.seekTo((now.positionMs + deltaMs).coerceIn(0L, end))
        }
        fun endBoost() {
            if (speedBoostActive) {
                speedBoostActive = false
                player.setSpeed(selectedSpeed)
            }
        }

        LaunchedEffect(player) {
            var tick = 0
            while (true) {
                player.refresh()
                if (++tick % 4 == 0 && player.state.value.isPlaying) saveLocal()
                delay(500L)
            }
        }
        // Registered after the engine effect, so it is disposed first, while the player still exists.
        DisposableEffect(player) {
            onDispose { saveEverywhere() }
        }

        val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner, player) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                    player.pause()
                    saveEverywhere()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        val localView = androidx.compose.ui.platform.LocalView.current
        DisposableEffect(localView, playerPlaying) {
            localView.keepScreenOn = playerPlaying
            onDispose { localView.keepScreenOn = false }
        }
        val inPictureInPicture = rememberFullScreenPlayerWindow()

        val menuOpen = showShareMenu || showSubsMenu || showAudioMenu || showSpeedMenu || showQualityMenu
        LaunchedEffect(showControls, playerPlaying, menuOpen, scrubFraction) {
            if (showControls && playerPlaying && !menuOpen && scrubFraction == null) {
                delay(4_000L)
                showControls = false
            }
        }
        LaunchedEffect(seekFeedbackText) {
            if (seekFeedbackText != null) {
                delay(750L)
                seekFeedbackText = null
            }
        }
        val playerHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current

        fun formatTime(ms: Long): String {
            val totalSec = (ms / 1000L).coerceAtLeast(0L)
            val hrs = totalSec / 3600L
            val mins = (totalSec % 3600L) / 60L
            val secs = totalSec % 60L
            return if (hrs > 0) String.format("%d:%02d:%02d", hrs, mins, secs)
            else String.format("%02d:%02d", mins, secs)
        }

        val glassBg = Color(0xFF1C1C1E).copy(alpha = 0.72f)
        val glassBorder = Color.White.copy(alpha = 0.16f)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(player) {
                    detectTapGestures(
                        onTap = {
                            endBoost()
                            showControls = !showControls
                        },
                        onDoubleTap = { offset ->
                            val isRight = offset.x > size.width / 2f
                            seekBy(if (isRight) 10_000L else -10_000L)
                            playerHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            seekFeedbackText = if (isRight) "+10s »" else "« -10s"
                        },
                        onLongPress = { offset ->
                            if (offset.x > size.width / 2f) {
                                speedBoostActive = true
                                player.setSpeed(holdSpeedLevel)
                                playerHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            }
                        },
                        onPress = {
                            tryAwaitRelease()
                            endBoost()
                        },
                    )
                },
        ) {
            // A new engine gets a new view.
            var zoomScale by remember(player) { mutableStateOf(1f) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(player) {
                        detectTransformGestures { _, _, zoom, _ ->
                            if (zoom != 1f) {
                                zoomScale = (zoomScale * zoom).coerceIn(1f, 2.5f)
                            }
                        }
                    },
            ) {
                key(player) {
                    player.Surface(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoomScale
                                scaleY = zoomScale
                            },
                    )
                }
            }
            // Picture-in-picture shows the video only.
            if (inPictureInPicture) return@Box

            // Speed boost pill (tap to cycle 2x / 3x / 4x while active)
            if (speedBoostActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 18.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                        .clickable {
                            holdSpeedLevel = when (holdSpeedLevel) {
                                2f -> 3f
                                3f -> 4f
                                else -> 2f
                            }
                            player.setSpeed(holdSpeedLevel)
                        }
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                ) {
                    Text("${holdSpeedLevel.toInt()}× Speed »", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            // Double-tap ±10s feedback pill
            val activeSeekPill = seekFeedbackText
            if (activeSeekPill != null) {
                Box(
                    modifier = Modifier
                        .align(if (activeSeekPill.startsWith("+")) Alignment.CenterEnd else Alignment.CenterStart)
                        .padding(horizontal = 42.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.68f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    Text(activeSeekPill, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            // Scrim when controls or tabs are visible
            if (showControls) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.55f),
                                0.35f to Color.Black.copy(alpha = 0.15f),
                                0.65f to Color.Black.copy(alpha = 0.25f),
                                1f to Color.Black.copy(alpha = 0.85f),
                            )
                        )
                )
            }

            // Buffering / status badge
            if (playerStatus.isNotEmpty() && (!showControls || error != null)) {
                Text(
                    playerStatus,
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(top = 140.dp, start = 24.dp, end = 24.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.7f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }

            if (showControls) {
                // TOP BAR: Close + [PiP | AirPlay | Share] + Mute
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(glassBg)
                                .border(0.8.dp, glassBorder, CircleShape)
                                .applePressScale()
                                .clickable {
                                    player.pause()
                                    onClose()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(20.dp))
                        }

                        Row(
                            modifier = Modifier
                                .height(44.dp)
                                .clip(CircleShape)
                                .background(glassBg)
                                .border(0.8.dp, glassBorder, CircleShape)
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            Icon(
                                Icons.Filled.PictureInPictureAlt,
                                contentDescription = "PiP",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp).clickable {
                                    val activity = context as? android.app.Activity
                                    if (activity != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                        activity.enterPictureInPictureMode(
                                            android.app.PictureInPictureParams.Builder()
                                                .setAspectRatio(android.util.Rational(16, 9))
                                                .build(),
                                        )
                                    }
                                },
                            )
                            Icon(
                                Icons.Filled.Share,
                                contentDescription = "Share",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp).clickable {
                                    showShareMenu = !showShareMenu
                                    showSubsMenu = false
                                    showSpeedMenu = false
                                },
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(glassBg)
                            .border(0.8.dp, glassBorder, CircleShape)
                            .clickable {
                                isMuted = !isMuted
                                player.setMuted(isMuted)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Mute",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // SHARE POPOVER
                if (showAudioMenu || showSubsMenu || showQualityMenu || showSpeedMenu || showShareMenu) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures {
                                    showAudioMenu = false
                                    showSubsMenu = false
                                    showQualityMenu = false
                                    showSpeedMenu = false
                                    showShareMenu = false
                                }
                            },
                    )
                }

                if (showShareMenu) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(start = 70.dp, top = 66.dp)
                            .width(200.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF1F1F22).copy(alpha = 0.94f))
                            .border(0.8.dp, glassBorder, RoundedCornerShape(16.dp))
                            .padding(vertical = 6.dp),
                    ) {
                        listOf("Share Episode", "Share Show").forEach { label ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showShareMenu = false
                                        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(android.content.Intent.EXTRA_TEXT, "Watching ${item.title}")
                                        }
                                        context.startActivity(android.content.Intent.createChooser(intent, label))
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Color.White.copy(0.75f), modifier = Modifier.size(16.dp))
                                Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }

                // CENTER TRANSPORT: Replay 10 | Play/Pause | Forward 10
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(26.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(glassBg)
                            .border(0.8.dp, glassBorder, CircleShape)
                            .clickable {
                                seekBy(-10_000L)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Replay10, contentDescription = "Back 10s", tint = Color.White, modifier = Modifier.size(30.dp))
                    }

                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .clip(CircleShape)
                            .background(glassBg)
                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .clickable {
                                if (error != null) {
                                    engineKind = EngineKind.EXO
                                    attempt++
                                } else if (playerPlaying) {
                                    player.pause()
                                } else {
                                    player.play()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (playback.isBuffering && error == null) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(34.dp),
                            )
                        } else {
                            Icon(
                                if (playerPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (playerPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(44.dp),
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(glassBg)
                            .border(0.8.dp, glassBorder, CircleShape)
                            .clickable {
                                seekBy(10_000L)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Forward10, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                }

                // BOTTOM CONTROLS: Title + Controls Pill + Scrubber + Info/InSight/Continue Watching
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                ) {
                    // Title row
                    Column(Modifier.fillMaxWidth()) {
                        if (episodeTitle.isNotBlank() && episodeTitle != item.title) {
                            Text(
                                episodeTitle,
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                        Text(
                            item.title,
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    // Slim Apple TV Scrubber row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            formatTime(positionMs),
                            color = Color.White.copy(alpha = 0.80f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        val sliderFraction = if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                        BoxWithConstraints(
                            modifier = Modifier
                                .weight(1f)
                                .height(20.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.28f))
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(sliderFraction)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                            Slider(
                                value = sliderFraction,
                                onValueChange = { scrubFraction = it },
                                onValueChangeFinished = {
                                    scrubFraction?.let { if (durationMs > 0) player.seekTo((it * durationMs).toLong()) }
                                    scrubFraction = null
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.Transparent,
                                    activeTrackColor = Color.Transparent,
                                    inactiveTrackColor = Color.Transparent,
                                ),
                                modifier = Modifier.fillMaxWidth().height(20.dp),
                            )
                        }
                        Text(
                            if (durationMs > 0) "-${formatTime((durationMs - positionMs).coerceAtLeast(0L))}" else "--:--",
                            color = Color.White.copy(alpha = 0.80f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    // Split bottom bar: Speed icon-pill on left, Audio + Subtitles icon-only pill on right
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(CircleShape)
                                .background(glassBg)
                                .border(0.8.dp, glassBorder, CircleShape)
                                .clickable {
                                    showQualityMenu = !showQualityMenu
                                    showSpeedMenu = false
                                    showAudioMenu = false
                                    showSubsMenu = false
                                    showShareMenu = false
                                }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Filled.HighQuality, contentDescription = "Quality", tint = Color.White, modifier = Modifier.size(16.dp))
                            Text(selectedQuality, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }

                        Row(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(CircleShape)
                                .background(glassBg)
                                .border(0.8.dp, glassBorder, CircleShape)
                                .clickable {
                                    showSpeedMenu = !showSpeedMenu
                                    showQualityMenu = false
                                    showAudioMenu = false
                                    showSubsMenu = false
                                    showShareMenu = false
                                }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Filled.Speed, contentDescription = "Speed", tint = Color.White, modifier = Modifier.size(16.dp))
                            Text("${selectedSpeed}×", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }

                        Row(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(CircleShape)
                                .background(glassBg)
                                .border(0.8.dp, glassBorder, CircleShape)
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            Icon(
                                Icons.Filled.GraphicEq,
                                contentDescription = "Audio",
                                tint = if (showAudioMenu) Color(0xFF3EA6FF) else Color.White,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable {
                                        showAudioMenu = !showAudioMenu
                                        showSubsMenu = false
                                        showSpeedMenu = false
                                        showShareMenu = false
                                    },
                            )
                            Icon(
                                Icons.Filled.ClosedCaption,
                                contentDescription = "Subtitles",
                                tint = if (showSubsMenu || playback.textTracks.any { it.selected }) Color(0xFF3EA6FF) else Color.White,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable {
                                        showSubsMenu = !showSubsMenu
                                        showAudioMenu = false
                                        showSpeedMenu = false
                                        showShareMenu = false
                                    },
                            )
                        }
                    }
                }

                // AUDIO POPOVER (Translucent Apple TV style)
                if (showAudioMenu) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 18.dp, bottom = 72.dp)
                            .width(230.dp)
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState())
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color.Black.copy(alpha = 0.68f))
                            .border(
                                1.dp,
                                Brush.verticalGradient(
                                    0f to Color.White.copy(alpha = 0.30f),
                                    0.5f to Color.White.copy(alpha = 0.08f),
                                    1f to Color.White.copy(alpha = 0.22f),
                                ),
                                RoundedCornerShape(22.dp),
                            )
                            .padding(vertical = 10.dp),
                    ) {
                        Text(
                            "Audio",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                        )
                        playback.audioTracks.forEach { track ->
                            PlayerMenuRow(track.label, track.selected) {
                                player.selectAudio(track.id)
                                showAudioMenu = false
                            }
                        }
                    }
                }

                // SUBTITLES POPOVER (Translucent Apple TV style)
                if (showSubsMenu) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 18.dp, bottom = 68.dp)
                            .width(240.dp)
                            .heightIn(max = 210.dp)
                            .verticalScroll(rememberScrollState())
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color.Black.copy(alpha = 0.68f))
                            .border(
                                1.dp,
                                Brush.verticalGradient(
                                    0f to Color.White.copy(alpha = 0.30f),
                                    0.5f to Color.White.copy(alpha = 0.08f),
                                    1f to Color.White.copy(alpha = 0.22f),
                                ),
                                RoundedCornerShape(22.dp),
                            )
                            .padding(vertical = 10.dp),
                    ) {
                        Text(
                            "Subtitles",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                        )
                        PlayerMenuRow("Off", playback.textTracks.none { it.selected }) {
                            player.selectText(null)
                            showSubsMenu = false
                        }
                        playback.textTracks.forEach { track ->
                            PlayerMenuRow(track.label, track.selected) {
                                player.selectText(track.id)
                                showSubsMenu = false
                            }
                        }
                        val subCtx = LocalContext.current
                        val imdbId = remember(item.imdbId) { item.imdbId.orEmpty().trim() }
                        var onlineSubs by remember(imdbId, episode?.season, episode?.number) {
                            mutableStateOf<List<Pair<String, String>>>(emptyList())
                        }
                        var onlineSubsLoading by remember(imdbId, episode?.season, episode?.number) {
                            mutableStateOf(false)
                        }
                        var selectedOnlineSub by remember(imdbId, episode?.season, episode?.number) {
                            mutableStateOf<String?>(null)
                        }
                        LaunchedEffect(imdbId, episode?.season, episode?.number) {
                            if (imdbId.isBlank()) return@LaunchedEffect
                            onlineSubsLoading = true
                            val api = com.appletv.clone.data.ApiConfig(subCtx)
                            val fetched = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                runCatching {
                                    val query = if (item.isSeries && episode != null) {
                                        "?season=${episode.season}&episode=${episode.number}"
                                    } else {
                                        ""
                                    }
                                    val conn = (java.net.URL("${api.baseUrl}/tg-stream/subtitles/$imdbId$query")
                                        .openConnection() as java.net.HttpURLConnection).apply {
                                        requestMethod = "GET"
                                        connectTimeout = 10_000
                                        readTimeout = 10_000
                                        if (api.authToken.isNotBlank()) {
                                            setRequestProperty("Authorization", "Bearer ${api.authToken}")
                                        }
                                    }
                                    try {
                                        if (conn.responseCode in 200..299) {
                                            val raw = conn.inputStream.bufferedReader().use { it.readText() }
                                            val arr = org.json.JSONObject(raw).optJSONArray("subtitles")
                                            buildList {
                                                if (arr != null) {
                                                    for (i in 0 until arr.length().coerceAtMost(12)) {
                                                        val obj = arr.optJSONObject(i) ?: continue
                                                        val lang = obj.optString("lang", "Unknown").uppercase()
                                                        val url = obj.optString("url", "")
                                                        if (url.isNotBlank()) add(lang to url)
                                                    }
                                                }
                                            }
                                        } else {
                                            emptyList()
                                        }
                                    } finally {
                                        conn.disconnect()
                                    }
                                }.getOrDefault(emptyList())
                            }
                            onlineSubs = fetched
                            onlineSubsLoading = false
                        }
                        if (onlineSubsLoading) {
                            Text(
                                "Loading online subtitles…",
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                            )
                        } else if (onlineSubs.isNotEmpty()) {
                            Text(
                                "Online Subtitles",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                            )
                            onlineSubs.forEach { (lang, subUrl) ->
                                PlayerMenuRow(lang, selectedOnlineSub == subUrl) {
                                    selectedOnlineSub = subUrl
                                    android.widget.Toast.makeText(
                                        subCtx,
                                        "Loaded $lang subtitle",
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                    showSubsMenu = false
                                }
                            }
                        }
                    }
                }

                // QUALITY POPOVER
                if (showQualityMenu) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .navigationBarsPadding()
                            .padding(start = 18.dp, bottom = 68.dp)
                            .width(210.dp)
                            .heightIn(max = 210.dp)
                            .verticalScroll(rememberScrollState())
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF1F1F22).copy(alpha = 0.95f))
                            .border(0.8.dp, glassBorder, RoundedCornerShape(16.dp))
                            .padding(vertical = 8.dp),
                    ) {
                        Text(
                            "Quality",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                        availableVariants.forEach { variant ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedQuality = variant.quality
                                        if (variant.streamUrl != activeUrl) {
                                            if (positionMs > 0L) resumeMs = positionMs
                                            activeUrl = variant.streamUrl
                                            engineKind = EngineKind.EXO
                                            attempt++
                                        }
                                        showQualityMenu = false
                                    }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(Modifier.width(16.dp)) {
                                    if (selectedQuality == variant.quality) {
                                        Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    }
                                }
                                Column {
                                    Text(
                                        variant.quality,
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = if (selectedQuality == variant.quality) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                    if (variant.fileSizeLabel.isNotBlank()) {
                                        Text(
                                            variant.fileSizeLabel,
                                            color = Color.White.copy(alpha = 0.52f),
                                            fontSize = 11.sp,
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            "Black screen? Try",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                        EngineKind.entries.forEach { kind ->
                            PlayerMenuRow(kind.label, kind == engineKind) {
                                if (kind != engineKind) {
                                    if (positionMs > 0L) resumeMs = positionMs
                                    engineKind = kind
                                }
                                showQualityMenu = false
                            }
                        }
                    }
                }

                // SPEED POPOVER
                if (showSpeedMenu) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 56.dp, bottom = 140.dp)
                            .width(130.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF1F1F22).copy(alpha = 0.95f))
                            .border(0.8.dp, glassBorder, RoundedCornerShape(16.dp))
                            .padding(vertical = 8.dp),
                    ) {
                        Text(
                            "Speed",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                        listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedSpeed = speed
                                        player.setSpeed(speed)
                                        showSpeedMenu = false
                                    }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(Modifier.width(16.dp)) {
                                    if (selectedSpeed == speed) {
                                        Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    }
                                }
                                Text("${speed}×", color = Color.White, fontSize = 14.sp, fontWeight = if (selectedSpeed == speed) FontWeight.SemiBold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun PlayerMenuRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.width(16.dp)) {
            if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
        }
        Text(label, color = Color.White, fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

/** Landscape and immersive while the player is up. Returns true while in picture-in-picture. */
@Composable
private fun rememberFullScreenPlayerWindow(): Boolean {
    val context = LocalContext.current
    val activity = remember(context) {
        generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<androidx.activity.ComponentActivity>()
            .firstOrNull()
    }
    var inPictureInPicture by remember { mutableStateOf(activity?.isInPictureInPictureMode == true) }
    DisposableEffect(activity) {
        if (activity == null) return@DisposableEffect onDispose {}
        val listener = androidx.core.util.Consumer<androidx.core.app.PictureInPictureModeChangedInfo> {
            inPictureInPicture = it.isInPictureInPictureMode
        }
        activity.addOnPictureInPictureModeChangedListener(listener)
        val previousOrientation = activity.requestedOrientation
        activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val bars = androidx.core.view.WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        bars.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        onDispose {
            activity.removeOnPictureInPictureModeChangedListener(listener)
            activity.requestedOrientation = previousOrientation
            bars.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }
    return inPictureInPicture
}

/** The on-device engine URL can fail; the server serves the same file. */
private fun remoteFallback(context: android.content.Context, url: String): String? {
    val match = Regex("""^http://127\.0\.0\.1:\d+/stream/(-?\d+)/(\d+)/""").find(url) ?: return null
    val config = com.appletv.clone.data.ApiConfig(context)
    val token = java.net.URLEncoder.encode(config.authToken, "UTF-8")
    val (chat, message) = match.destructured
    return "${config.baseUrl}/tg-stream/stream/$chat/$message/video.mp4?token=$token"
}
