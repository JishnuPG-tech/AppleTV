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
internal fun PlayerOverlay(
    item: MediaItem,
    episodeTitle: String,
    streamUrl: String?,
    isPlaying: Boolean,
    progress: Float,
    onClose: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onSaveProgress: (positionMs: Long, durationMs: Long) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    if (!streamUrl.isNullOrBlank()) {
        var playerStatus by remember(streamUrl) { mutableStateOf("Connecting to stream…") }
        var showControls by remember(streamUrl) { mutableStateOf(true) }
        var isMuted by remember(streamUrl) { mutableStateOf(false) }
        var playerPlaying by remember(streamUrl) { mutableStateOf(true) }
        var positionMs by remember(streamUrl) { mutableLongStateOf(0L) }
        var durationMs by remember(streamUrl) { mutableLongStateOf(0L) }
        val latestPos by rememberUpdatedState(positionMs)
        val latestDur by rememberUpdatedState(durationMs)
        DisposableEffect(streamUrl) {
            onDispose {
                if (latestDur > 0L) {
                    onSaveProgress(latestPos, latestDur)
                }
            }
        }
        var activeTab by remember(streamUrl) { mutableStateOf<String?>(null) } // "info" | "insight" | "continue"
        var showShareMenu by remember(streamUrl) { mutableStateOf(false) }
        var showSubsMenu by remember(streamUrl) { mutableStateOf(false) }
        var showAudioMenu by remember(streamUrl) { mutableStateOf(false) }
        var showSpeedMenu by remember(streamUrl) { mutableStateOf(false) }
        var showQualityMenu by remember(streamUrl) { mutableStateOf(false) }
        var activeUrl by remember(streamUrl) { mutableStateOf(streamUrl) }
        val availableVariants = remember(item.variants, streamUrl) {
            item.variants
                .distinctBy { "${it.quality.trim().lowercase()}|${it.fileSize}" }
                .ifEmpty {
                    listOf(
                        com.appletv.clone.data.StreamVariant(
                            quality = "HD",
                            codec = "",
                            fileSize = 0L,
                            fileSizeLabel = "",
                            streamUrl = streamUrl,
                        )
                    )
                }
        }
        var selectedQuality by remember(streamUrl) {
            mutableStateOf(
                availableVariants.firstOrNull { it.streamUrl == streamUrl }?.quality
                    ?: availableVariants.firstOrNull { it.quality.equals(com.appletv.clone.data.SettingsStore.quality(context), true) }?.quality
                    ?: availableVariants.first().quality
            )
        }
        var selectedSub by remember(streamUrl) { mutableStateOf("Off") }
        var selectedAudio by remember(streamUrl) {
            val lang = com.appletv.clone.data.SettingsStore.audioLanguage(context)
            mutableStateOf(
                when (lang.lowercase()) {
                    "en" -> "English"
                    "ml" -> "Malayalam"
                    "ta" -> "Tamil"
                    "hi" -> "Hindi"
                    else -> "Auto"
                }
            )
        }
        var selectedSpeed by remember(streamUrl) {
            mutableFloatStateOf(com.appletv.clone.data.SettingsStore.speed(context))
        }

        // Keep screen on while video is playing
        val localView = androidx.compose.ui.platform.LocalView.current
        DisposableEffect(localView, playerPlaying) {
            localView.keepScreenOn = playerPlaying
            onDispose { localView.keepScreenOn = false }
        }

        // Auto-pause playback when app goes to background
        val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                    playerPlaying = false
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
        var audioTracks by remember(streamUrl) { mutableStateOf<List<Pair<String, androidx.media3.common.TrackSelectionOverride>>>(emptyList()) }
        var textTracks by remember(streamUrl) { mutableStateOf<List<Pair<String, androidx.media3.common.TrackSelectionOverride>>>(emptyList()) }
        var useSoftwareDecoder by remember(streamUrl) { mutableStateOf(false) }
        var useVlc by remember(streamUrl, item.id) {
            val lower = (streamUrl + " " + item.title + " " + item.eyebrow + " " + (item.variants.firstOrNull()?.codec ?: "")).lowercase()
            val isHeavyCodec = lower.endsWith(".mkv") || lower.contains("2160p") || lower.contains("4k") || lower.contains("dv") || lower.contains("hdr") || lower.contains("hevc") || lower.contains("x265") || lower.contains("h265")
            mutableStateOf(isHeavyCodec)
        }
        var vlcSeekToMs by remember(streamUrl) { mutableStateOf<Long?>(null) }
        var lastSeekAtMs by remember(streamUrl) { mutableLongStateOf(0L) }

        val exoPlayer = remember(streamUrl, useSoftwareDecoder) {
            val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    /* minBufferMs = */ 12_000,
                    /* maxBufferMs = */ 60_000,
                    /* bufferForPlaybackMs = */ 500,
                    /* bufferForPlaybackAfterRebufferMs = */ 1_500,
                )
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
            val renderersFactory = androidx.media3.exoplayer.DefaultRenderersFactory(context)
                .setEnableDecoderFallback(true)
                .apply {
                    if (useSoftwareDecoder) {
                        setMediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                            val all = androidx.media3.exoplayer.mediacodec.MediaCodecSelector.DEFAULT
                                .getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
                            val sw = all.filter { info ->
                                info.name.startsWith("c2.android.", ignoreCase = true) ||
                                    info.name.startsWith("OMX.google.", ignoreCase = true)
                            }
                            if (sw.isNotEmpty()) sw else all
                        }
                    }
                }
            val httpFactory = androidx.media3.datasource.DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(30_000)
                .setReadTimeoutMs(30_000)
            val mediaSourceFactory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(httpFactory)
            ExoPlayer.Builder(context, renderersFactory)
                .setMediaSourceFactory(mediaSourceFactory)
                .setLoadControl(loadControl)
                .build()
                .apply {
                    addListener(object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            android.util.Log.i("AppleTVPlayer", "state=$playbackState url=${streamUrl.substringBefore("?")} dur=$duration")
                            playerStatus = when (playbackState) {
                                Player.STATE_BUFFERING -> "Buffering…"
                                Player.STATE_READY -> ""
                                Player.STATE_ENDED -> "Ended"
                                else -> "Connecting…"
                            }
                            if (duration > 0) durationMs = duration
                        }

                        override fun onIsPlayingChanged(playing: Boolean) {
                            playerPlaying = playing
                        }

                        override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                            val aList = mutableListOf<Pair<String, androidx.media3.common.TrackSelectionOverride>>()
                            val tList = mutableListOf<Pair<String, androidx.media3.common.TrackSelectionOverride>>()
                            var hasAudioGroup = false
                            var hasSupportedAudio = false
                            tracks.groups.forEach { group ->
                                if (group.type == androidx.media3.common.C.TRACK_TYPE_AUDIO) {
                                    hasAudioGroup = true
                                }
                                for (i in 0 until group.length) {
                                    val supported = group.isTrackSupported(i)
                                    if (group.type == androidx.media3.common.C.TRACK_TYPE_AUDIO && supported) {
                                        hasSupportedAudio = true
                                    }
                                    val fmt = group.getTrackFormat(i)
                                    val lang = fmt.language
                                        ?.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
                                        ?.let { code ->
                                            val loc = java.util.Locale.forLanguageTag(code)
                                            loc.getDisplayLanguage(java.util.Locale.ENGLISH)
                                                .takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
                                                ?: code.uppercase()
                                        }
                                    val cleanLabel = fmt.label?.takeIf { raw ->
                                        raw.isNotBlank() &&
                                            !raw.contains("www.", ignoreCase = true) &&
                                            !raw.contains("http", ignoreCase = true) &&
                                            !raw.contains(".solar", ignoreCase = true) &&
                                            !raw.contains(".com", ignoreCase = true) &&
                                            !raw.contains("kbps", ignoreCase = true) &&
                                            !raw.contains("aac", ignoreCase = true) &&
                                            raw.length <= 24
                                    }
                                    val label = lang ?: cleanLabel ?: if (group.type == androidx.media3.common.C.TRACK_TYPE_AUDIO) "Audio ${aList.size + 1}" else "Subtitle ${tList.size + 1}"
                                    val ov = androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup, i)
                                    when (group.type) {
                                        androidx.media3.common.C.TRACK_TYPE_AUDIO -> aList.add(label to ov)
                                        androidx.media3.common.C.TRACK_TYPE_TEXT -> tList.add(label to ov)
                                    }
                                }
                            }
                            audioTracks = aList.distinctBy { it.first.trim().lowercase() }
                            textTracks = tList.distinctBy { it.first.trim().lowercase() }
                            // Auto-switch to LibVLC if audio is unsupported (AC3 / EAC3 / DTS / TrueHD) so every movie has sound
                            if (!useVlc && hasAudioGroup && !hasSupportedAudio) {
                                android.util.Log.i("AppleTVPlayer", "Unsupported audio codec — switching to LibVLC for sound: ${streamUrl.substringBefore("?")}")
                                pause()
                                stop()
                                useVlc = true
                            }
                        }

                        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                            android.util.Log.e("AppleTVPlayer", "error=${error.errorCodeName} vlc=$useVlc url=${streamUrl.substringBefore("?")}", error)
                            if (!useVlc &&
                                error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED
                            ) {
                                playerStatus = "Switching to LibVLC…"
                                pause()
                                stop()
                                useVlc = true
                            } else {
                                playerStatus = "Playback error: ${error.errorCodeName}"
                            }
                        }
                    })
                    setMediaItem(
                        ExoMediaItem.Builder()
                            .setUri(streamUrl)
                            .build()
                    )
                    if (!useVlc) {
                        prepare()
                        playWhenReady = true
                    }
                }
        }
        val progressEntries by com.appletv.clone.data.WatchProgressStore.entries.collectAsState()
        val initialProgressKey = remember(item.id, streamUrl) {
            val ep = item.episodes.firstOrNull { it.streamUrl == streamUrl }
            if (ep != null) {
                com.appletv.clone.data.WatchProgressStore.episodeKey(item.id, ep.season, ep.number)
            } else {
                com.appletv.clone.data.WatchProgressStore.movieKey(item.id)
            }
        }
        val initialSavedEntry = remember(initialProgressKey, progressEntries) { progressEntries[initialProgressKey] }

        var initialSeekApplied by remember(streamUrl) { mutableStateOf(false) }
        LaunchedEffect(streamUrl, initialSavedEntry) {
            if (!initialSeekApplied && initialSavedEntry != null) {
                val savedPos = initialSavedEntry.positionMs
                val dur = initialSavedEntry.durationMs
                if (savedPos > 3_000L && (dur <= 0L || savedPos < dur * 0.92f)) {
                    initialSeekApplied = true
                    positionMs = savedPos
                    lastSeekAtMs = System.currentTimeMillis()
                    if (useVlc) {
                        vlcSeekToMs = savedPos
                    } else {
                        exoPlayer.seekTo(savedPos)
                    }
                    android.util.Log.i("AppleTVPlayer", "Auto-resumed $initialProgressKey to $savedPos ms")
                }
            }
        }

        LaunchedEffect(exoPlayer, useVlc) {
            var tick = 0
            while (true) {
                if (!useVlc) {
                    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    val recentlySeeked = (System.currentTimeMillis() - lastSeekAtMs) < 2_500L
                    val isBuffering = exoPlayer.playbackState == Player.STATE_BUFFERING
                    if (!(recentlySeeked && (pos == 0L || isBuffering))) {
                        positionMs = pos
                    }
                    if (exoPlayer.duration > 0) durationMs = exoPlayer.duration
                }
                tick++
                if (tick % 4 == 0 && durationMs > 0L && positionMs > 0L) {
                    val currentEp = item.episodes.firstOrNull { it.streamUrl == streamUrl }
                    val saveKey = if (currentEp != null) {
                        com.appletv.clone.data.WatchProgressStore.episodeKey(item.id, currentEp.season, currentEp.number)
                    } else {
                        com.appletv.clone.data.WatchProgressStore.movieKey(item.id)
                    }
                    com.appletv.clone.data.WatchProgressStore.save(
                        context,
                        saveKey,
                        positionMs,
                        durationMs,
                    )
                }
                kotlinx.coroutines.delay(500L)
            }
        }
        var speedBoostActive by remember { mutableStateOf(false) }
        var holdSpeedLevel by remember { mutableStateOf(2f) }
        var seekFeedbackText by remember { mutableStateOf<String?>(null) }
        val playerHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current
        LaunchedEffect(seekFeedbackText) {
            if (seekFeedbackText != null) {
                kotlinx.coroutines.delay(750L)
                seekFeedbackText = null
            }
        }
        DisposableEffect(exoPlayer) {
            val activity = context as? android.app.Activity
            val prevOrientation = activity?.requestedOrientation ?: android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR
            onDispose {
                activity?.requestedOrientation = prevOrientation
                runCatching { exoPlayer.playWhenReady = false }
                runCatching { exoPlayer.volume = 0f }
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    runCatching {
                        exoPlayer.stop()
                        exoPlayer.release()
                    }
                }
            }
        }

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
                .pointerInput(exoPlayer, holdSpeedLevel) {
                    detectTapGestures(
                        onTap = {
                            if (speedBoostActive) {
                                speedBoostActive = false
                                exoPlayer.setPlaybackSpeed(1f)
                            }
                            showControls = !showControls
                        },
                        onDoubleTap = { offset ->
                            val isRight = offset.x > size.width / 2f
                            val delta = if (isRight) 10_000L else -10_000L
                            val target = (exoPlayer.currentPosition + delta).coerceIn(0L, exoPlayer.duration.coerceAtLeast(0L))
                            exoPlayer.seekTo(target)
                            playerHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            seekFeedbackText = if (isRight) "+10s »" else "« -10s"
                        },
                        onLongPress = { offset ->
                            if (offset.x > size.width / 2f) {
                                speedBoostActive = true
                                exoPlayer.setPlaybackSpeed(holdSpeedLevel)
                                playerHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            }
                        },
                        onPress = {
                            tryAwaitRelease()
                            if (speedBoostActive) {
                                speedBoostActive = false
                                exoPlayer.setPlaybackSpeed(1f)
                            }
                        },
                    )
                },
        ) {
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
                            exoPlayer.setPlaybackSpeed(holdSpeedLevel)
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
            if (useVlc) {
                key(activeUrl) {
                    com.appletv.clone.ui.components.VlcVideoSurface(
                        streamUrl = activeUrl,
                        isPlaying = playerPlaying,
                        isMuted = isMuted,
                        playbackSpeed = selectedSpeed,
                        selectedAudioLabel = selectedAudio,
                        selectedSubLabel = selectedSub,
                        seekToMs = vlcSeekToMs,
                        onSeekConsumed = { vlcSeekToMs = null },
                        onProgress = { pos, dur ->
                            positionMs = pos
                            if (dur > 0L) durationMs = dur
                        },
                        onStatus = { playerStatus = it },
                        onPlayingChanged = { playerPlaying = it },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = false
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Scrim when controls or tabs are visible
            if (showControls || activeTab != null) {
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
            if (playerStatus.isNotEmpty() && !showControls) {
                Text(
                    playerStatus,
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.7f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }

            if (showControls || activeTab != null) {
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
                                    exoPlayer.playWhenReady = false
                                    exoPlayer.volume = 0f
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
                                exoPlayer.volume = if (isMuted) 0f else 1f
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
                                val target = (positionMs - 10_000L).coerceAtLeast(0L)
                                positionMs = target
                                if (useVlc) vlcSeekToMs = target else exoPlayer.seekTo(target)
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
                                if (useVlc) {
                                    playerPlaying = !playerPlaying
                                } else {
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (playerStatus == "Buffering…" || playerStatus == "Connecting to stream…") {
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
                                val target = (positionMs + 10_000L)
                                val clamped = if (durationMs > 0) target.coerceAtMost(durationMs) else target
                                positionMs = clamped
                                if (useVlc) vlcSeekToMs = clamped else exoPlayer.seekTo(clamped)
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
                                onValueChange = { frac ->
                                    if (durationMs > 0) {
                                        val target = (frac * durationMs).toLong()
                                        positionMs = target
                                        lastSeekAtMs = System.currentTimeMillis()
                                        if (useVlc) {
                                            vlcSeekToMs = target
                                        } else if (!exoPlayer.isCurrentMediaItemSeekable) {
                                            exoPlayer.pause()
                                            exoPlayer.stop()
                                            vlcSeekToMs = target
                                            useVlc = true
                                        } else {
                                            exoPlayer.seekTo(target)
                                        }
                                    }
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
                                tint = if (showAudioMenu || selectedAudio != "Auto") Color(0xFF3EA6FF) else Color.White,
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
                                tint = if (showSubsMenu || selectedSub != "Off") Color(0xFF3EA6FF) else Color.White,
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
                        val audioOptions: List<Pair<String, androidx.media3.common.TrackSelectionOverride?>> =
                            listOf("Auto" to null) + audioTracks
                        audioOptions.forEach { (label, ov) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedAudio = label
                                        val builder = exoPlayer.trackSelectionParameters
                                            .buildUpon()
                                            .clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_AUDIO)
                                            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_AUDIO, false)
                                        if (ov != null) builder.setOverrideForType(ov)
                                        exoPlayer.trackSelectionParameters = builder.build()
                                        showAudioMenu = false
                                    }
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(Modifier.width(18.dp)) {
                                    if (selectedAudio == label) {
                                        Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Text(label, color = Color.White, fontSize = 15.sp, fontWeight = if (selectedAudio == label) FontWeight.SemiBold else FontWeight.Normal)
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
                            .padding(end = 18.dp, bottom = 72.dp)
                            .width(230.dp)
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
                        val subOptions: List<Pair<String, androidx.media3.common.TrackSelectionOverride?>> =
                            listOf("Off" to null) + textTracks
                        subOptions.forEach { (track, ov) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedSub = track
                                        val builder = exoPlayer.trackSelectionParameters
                                            .buildUpon()
                                            .clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_TEXT)
                                        if (track == "Off") {
                                            builder.setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, true)
                                            builder.setPreferredTextLanguage(null)
                                            builder.setIgnoredTextSelectionFlags(0)
                                        } else {
                                            builder.setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, false)
                                            if (ov != null) builder.addOverride(ov)
                                        }
                                        exoPlayer.trackSelectionParameters = builder.build()
                                        showSubsMenu = false
                                    }
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(Modifier.width(18.dp)) {
                                    if (selectedSub == track) {
                                        Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Text(track, color = Color.White, fontSize = 15.sp, fontWeight = if (selectedSub == track) FontWeight.SemiBold else FontWeight.Normal)
                            }
                        }
                    }
                }

                // QUALITY POPOVER
                if (showQualityMenu) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 136.dp, bottom = 140.dp)
                            .width(176.dp)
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
                                            val resumePos = positionMs
                                            activeUrl = variant.streamUrl
                                            if (!useVlc) {
                                                exoPlayer.setMediaItem(androidx.media3.common.MediaItem.fromUri(variant.streamUrl))
                                                exoPlayer.prepare()
                                                if (resumePos > 0L) exoPlayer.seekTo(resumePos)
                                                exoPlayer.playWhenReady = playerPlaying
                                            }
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
                                        if (!useVlc) exoPlayer.setPlaybackSpeed(speed)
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
        return
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(item.gradientColors.map { it.copy(alpha = 0.55f) })),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(item.title, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(episodeTitle, color = Color.White.copy(0.75f), fontSize = 12.sp)
                }
                IconButton(onClick = {}) {
                    Icon(Icons.Filled.ClosedCaption, contentDescription = "Subtitles", tint = Color.White)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { onSeek(progress - 0.05f) }) {
                    Icon(Icons.Filled.Replay10, contentDescription = "Back 10s", tint = Color.White, modifier = Modifier.size(36.dp))
                }
                Spacer(Modifier.width(24.dp))
                FilledIconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier.size(68.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = Color.Black),
                ) {
                    Icon(
                        if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = "Play/Pause",
                        modifier = Modifier.size(34.dp),
                    )
                }
                Spacer(Modifier.width(24.dp))
                IconButton(onClick = { onSeek(progress + 0.05f) }) {
                    Icon(Icons.Filled.Forward10, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(36.dp))
                }
            }
            Column {
                Slider(value = progress, onValueChange = onSeek)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val curSec = (progress * 3000).toInt()
                    Text("%02d:%02d".format(curSec / 60, curSec % 60), color = Color.White.copy(0.75f), fontSize = 12.sp)
                    Text("50:00", color = Color.White.copy(0.75f), fontSize = 12.sp)
                }
            }
        }
    }
}

