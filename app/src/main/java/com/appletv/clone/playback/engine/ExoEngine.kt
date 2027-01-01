package com.appletv.clone.playback.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

class ExoEngine(
    context: Context,
    preferredAudio: String,
    private val onFailure: (Failure, String) -> Unit,
) : PlayerEngine {
    override val state = MutableStateFlow(EngineState())
    private val main = Handler(Looper.getMainLooper())
    private var firstFrame = false
    private var released = false

    // Sound with no picture raises no error, so check that a frame really arrived.
    private val frameWatchdog = Runnable {
        if (!released && !firstFrame && player.isPlaying && player.currentTracks.containsType(C.TRACK_TYPE_VIDEO)) {
            fail(Failure.UNSUPPORTED, "No picture from the hardware decoder")
        }
    }

    private val player: ExoPlayer = ExoPlayer.Builder(
        context,
        DefaultRenderersFactory(context).setEnableDecoderFallback(true),
    )
        // DefaultDataSource handles file:// and content:// and passes http(s) to the factory below.
        // An HTTP-only factory cannot open downloaded files.
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(
                DefaultDataSource.Factory(
                    context,
                    DefaultHttpDataSource.Factory()
                        .setAllowCrossProtocolRedirects(true)
                        .setConnectTimeoutMs(30_000)
                        .setReadTimeoutMs(30_000),
                ),
            ),
        )
        .build()

    init {
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            /* handleAudioFocus = */ true,
        )
        player.setHandleAudioBecomingNoisy(true)
        if (preferredAudio.isNotBlank()) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setPreferredAudioLanguage(preferredAudio)
                .build()
        }
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                state.update {
                    it.copy(
                        isBuffering = playbackState == Player.STATE_BUFFERING,
                        message = when (playbackState) {
                            Player.STATE_BUFFERING -> "Buffering…"
                            Player.STATE_ENDED -> "Ended"
                            else -> ""
                        },
                        isPlaying = if (playbackState == Player.STATE_ENDED) false else player.playWhenReady,
                    )
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                state.update { it.copy(isPlaying = playWhenReady) }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                main.removeCallbacks(frameWatchdog)
                if (isPlaying && !firstFrame) main.postDelayed(frameWatchdog, 6_000)
            }

            override fun onRenderedFirstFrame() {
                firstFrame = true
                main.removeCallbacks(frameWatchdog)
            }

            override fun onTracksChanged(tracks: Tracks) {
                val unsupported = listOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO).any {
                    tracks.containsType(it) && !tracks.isTypeSupported(it, /* allowExceedsCapabilities = */ true)
                }
                if (unsupported) {
                    fail(Failure.UNSUPPORTED, "Unsupported video or audio codec")
                    return
                }
                state.update {
                    it.copy(
                        audioTracks = options(tracks, C.TRACK_TYPE_AUDIO, "Audio"),
                        textTracks = options(tracks, C.TRACK_TYPE_TEXT, "Subtitle"),
                    )
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e("AppleTVPlayer", "ExoPlayer ${error.errorCodeName} url=${player.currentMediaItem?.localConfiguration?.uri}", error)
                // 3xxx parsing, 4xxx decoding, 5xxx audio output: VLC can usually handle these.
                val kind = if (error.errorCode in 3000..5999) Failure.UNSUPPORTED else Failure.SOURCE
                fail(kind, error.errorCodeName)
            }
        })
    }

    private fun fail(kind: Failure, reason: String) {
        // Posted so the caller can safely release this player from inside its own callback.
        main.post { if (!released) onFailure(kind, reason) }
    }

    private fun options(tracks: Tracks, type: Int, fallback: String): List<TrackOption> {
        val result = mutableListOf<TrackOption>()
        tracks.groups.forEachIndexed { g, group ->
            if (group.type != type) return@forEachIndexed
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                val format = group.getTrackFormat(i)
                val language = format.language
                    ?.takeIf { it.isNotBlank() && it != "und" }
                    ?.let { Locale.forLanguageTag(it).getDisplayLanguage(Locale.ENGLISH) }
                    ?.takeIf { it.isNotBlank() }
                // Release-group adverts are often stored in the label.
                val label = format.label?.takeIf { it.length <= 24 && !it.contains("www") && !it.contains(".com") }
                val name = listOfNotNull(language, label?.takeIf { it != language }).joinToString(" · ")
                    .ifBlank { "$fallback ${result.size + 1}" }
                result += TrackOption("$g:$i", name, group.isTrackSelected(i))
            }
        }
        return result
    }

    override fun load(url: String, startMs: Long) {
        firstFrame = false
        player.setMediaItem(MediaItem.fromUri(url), startMs.coerceAtLeast(0L))
        player.prepare()
        player.playWhenReady = state.value.isPlaying
    }

    override fun play() {
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
        player.play()
    }

    override fun pause() = player.pause()

    override fun seekTo(positionMs: Long) {
        player.seekTo(positionMs.coerceAtLeast(0L))
        state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    override fun setSpeed(speed: Float) = player.setPlaybackSpeed(speed)

    override fun setMuted(muted: Boolean) {
        player.volume = if (muted) 0f else 1f
    }

    override fun selectAudio(id: String?) = select(C.TRACK_TYPE_AUDIO, id, disableWhenNull = false)

    override fun selectText(id: String?) = select(C.TRACK_TYPE_TEXT, id, disableWhenNull = true)

    private fun select(type: Int, id: String?, disableWhenNull: Boolean) {
        val builder = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(type)
            .setTrackTypeDisabled(type, id == null && disableWhenNull)
        if (id != null) {
            val (g, i) = id.split(':').map { it.toInt() }
            player.currentTracks.groups.getOrNull(g)?.let {
                builder.setOverrideForType(TrackSelectionOverride(it.mediaTrackGroup, i))
            }
        }
        player.trackSelectionParameters = builder.build()
    }

    override fun refresh() {
        // After an error or before prepare, keep the last known position.
        if (released || player.playbackState == Player.STATE_IDLE) return
        state.update {
            it.copy(
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = player.duration.takeIf { d -> d > 0L } ?: it.durationMs,
            )
        }
    }

    override fun release() {
        if (released) return
        released = true
        main.removeCallbacks(frameWatchdog)
        // ExoPlayer throws if released off its own thread, and a leaked player keeps the
        // hardware decoder, so the next video plays sound on a black screen.
        player.release()
    }

    @Composable
    override fun Surface(modifier: Modifier) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                }
            },
            update = { it.player = player },
            onRelease = { it.player = null },
            modifier = modifier,
        )
    }
}
