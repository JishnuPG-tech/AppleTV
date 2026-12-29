package com.appletv.clone.ui.components

import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

/**
 * Self-contained LibVLC video surface that decodes 10-bit HEVC, Dolby Vision,
 * AC3, EAC3, DTS, MKV, and MP4 natively (same approach as Jellyfin Android).
 */
@Composable
fun VlcVideoSurface(
    streamUrl: String,
    isPlaying: Boolean,
    isMuted: Boolean,
    playbackSpeed: Float,
    seekToMs: Long?,
    onSeekConsumed: () -> Unit,
    onProgress: (positionMs: Long, durationMs: Long) -> Unit,
    onStatus: (String) -> Unit,
    onPlayingChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    selectedAudioLabel: String = "Auto",
    selectedSubLabel: String = "Off",
) {
    val context = LocalContext.current
    val libVlc = remember {
        LibVLC(
            context,
            arrayListOf(
                "--network-caching=1500",
                "--file-caching=1500",
                "--avcodec-hw=any",
                "--avcodec-skiploopfilter=1",
                "--no-drop-late-frames",
                "--no-skip-frames",
            ),
        )
    }
    val mediaPlayer = remember(libVlc) { MediaPlayer(libVlc) }

    val applyTrackPrefs: () -> Unit = {
        if (!selectedAudioLabel.equals("Auto", ignoreCase = true)) {
            mediaPlayer.audioTracks?.firstOrNull { td ->
                td.id >= 0 && td.name.contains(selectedAudioLabel, ignoreCase = true)
            }?.let { mediaPlayer.audioTrack = it.id }
        }
        if (selectedSubLabel.equals("Off", ignoreCase = true)) {
            mediaPlayer.spuTrack = -1
        } else {
            mediaPlayer.spuTracks?.firstOrNull { td ->
                td.id >= 0 && td.name.contains(selectedSubLabel, ignoreCase = true)
            }?.let { mediaPlayer.spuTrack = it.id }
        }
    }

    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    LaunchedEffect(mediaPlayer) {
        mediaPlayer.setEventListener { event ->
            mainHandler.post {
                when (event.type) {
                    MediaPlayer.Event.Opening -> onStatus("Connecting…")
                    MediaPlayer.Event.Buffering -> {
                        val pct = event.buffering.toInt()
                        onStatus(if (pct < 100) "Buffering $pct%…" else "")
                    }
                    MediaPlayer.Event.Playing -> {
                        onStatus("")
                        onPlayingChanged(true)
                        applyTrackPrefs()
                    }
                    MediaPlayer.Event.Paused -> onPlayingChanged(false)
                    MediaPlayer.Event.EndReached -> {
                        onStatus("Ended")
                        onPlayingChanged(false)
                    }
                    MediaPlayer.Event.EncounteredError -> {
                        Log.e("AppleTVVLC", "EncounteredError")
                        onStatus("Playback error")
                        onPlayingChanged(false)
                    }
                }
            }
        }
    }

    LaunchedEffect(streamUrl) {
        onStatus("Connecting…")
        val media = Media(libVlc, Uri.parse(streamUrl)).apply {
            setHWDecoderEnabled(true, false)
            addOption(":network-caching=1500")
            addOption(":http-reconnect")
        }
        mediaPlayer.media = media
        media.release()
        mediaPlayer.play()
    }

    LaunchedEffect(isPlaying) {
        if (isPlaying && !mediaPlayer.isPlaying) mediaPlayer.play()
        else if (!isPlaying && mediaPlayer.isPlaying) mediaPlayer.pause()
    }

    LaunchedEffect(isMuted) {
        mediaPlayer.volume = if (isMuted) 0 else 100
    }

    LaunchedEffect(playbackSpeed) {
        mediaPlayer.rate = playbackSpeed
    }

    LaunchedEffect(selectedAudioLabel, selectedSubLabel) {
        applyTrackPrefs()
    }

    var lastSeekAtMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(seekToMs) {
        if (seekToMs != null) {
            lastSeekAtMs = System.currentTimeMillis()
            val dur = mediaPlayer.length
            if (dur > 0L) {
                val ratio = (seekToMs.toFloat() / dur.toFloat()).coerceIn(0f, 0.999f)
                mediaPlayer.position = ratio
            } else {
                mediaPlayer.time = seekToMs.coerceAtLeast(0L)
            }
            onSeekConsumed()
        }
    }

    LaunchedEffect(mediaPlayer) {
        while (true) {
            val pos = mediaPlayer.time.coerceAtLeast(0L)
            val dur = mediaPlayer.length.coerceAtLeast(0L)
            val recentlySeeked = (System.currentTimeMillis() - lastSeekAtMs) < 1_800L
            if (!(recentlySeeked && pos == 0L)) {
                onProgress(pos, dur)
            }
            delay(400L)
        }
    }

    DisposableEffect(mediaPlayer, libVlc) {
        onDispose {
            try {
                mediaPlayer.stop()
                mediaPlayer.detachViews()
                mediaPlayer.release()
                libVlc.release()
            } catch (_: Throwable) {
            }
        }
    }

    AndroidView(
        factory = { ctx ->
            VLCVideoLayout(ctx).also { layout ->
                mediaPlayer.attachViews(layout, null, false, false)
            }
        },
        modifier = modifier,
    )
}
