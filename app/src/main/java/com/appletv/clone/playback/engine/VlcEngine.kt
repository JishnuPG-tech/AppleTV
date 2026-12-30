package com.appletv.clone.playback.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.util.Locale
import kotlin.concurrent.thread

class VlcEngine(
    private val context: Context,
    preferredAudio: String,
    private val hardware: Boolean,
    private val onFailure: (Failure, String) -> Unit,
) : PlayerEngine {
    override val state = MutableStateFlow(EngineState())
    private val libVlc = LibVLC(context, arrayListOf("--network-caching=3000", "--http-reconnect"))
    private val player = MediaPlayer(libVlc)
    private val main = Handler(Looper.getMainLooper())
    private val languageName = preferredAudio.takeIf { it.isNotBlank() }
        ?.let { Locale.forLanguageTag(it).getDisplayLanguage(Locale.ENGLISH) }

    private var attached = false
    private var released = false
    private var pending: Pair<String, Long>? = null
    private var url = ""
    private var hasPicture = false
    private var languageApplied = false
    private var ended = false
    private var speed = 1f
    private var muted = false

    // ExoPlayer handles these itself; VLC does not.
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                .build(),
        )
        .setOnAudioFocusChangeListener({ change -> if (change < 0) pause() }, Handler(Looper.getMainLooper()))
        .build()
    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = pause()
    }

    private val pictureWatchdog = Runnable {
        if (!released && !hasPicture && player.videoTracksCount > 0) {
            onFailure(Failure.UNSUPPORTED, "No picture")
        }
    }

    init {
        context.registerReceiver(noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        audioManager.requestAudioFocus(focusRequest)
        player.setEventListener { event ->
            val type = event.type
            val buffered = if (type == MediaPlayer.Event.Buffering) event.buffering else 0f
            val voutCount = if (type == MediaPlayer.Event.Vout) event.voutCount else 0
            main.post { if (!released) handle(type, buffered, voutCount) }
        }
    }

    private fun handle(type: Int, buffered: Float, voutCount: Int) {
        when (type) {
            MediaPlayer.Event.Buffering -> state.update {
                val busy = buffered < 100f
                it.copy(isBuffering = busy, message = if (busy) "Buffering ${buffered.toInt()}%…" else "")
            }
            MediaPlayer.Event.Playing -> {
                state.update { it.copy(message = "", isBuffering = false) }
                player.rate = speed
                player.volume = if (muted) 0 else 100
                if (!state.value.isPlaying) player.pause()
                refreshTracks()
                main.removeCallbacks(pictureWatchdog)
                if (!hasPicture) main.postDelayed(pictureWatchdog, 8_000)
            }
            MediaPlayer.Event.Vout -> if (voutCount > 0) {
                hasPicture = true
                main.removeCallbacks(pictureWatchdog)
            }
            MediaPlayer.Event.ESAdded -> refreshTracks()
            MediaPlayer.Event.EndReached -> {
                ended = true
                state.update { it.copy(isPlaying = false, message = "Ended", positionMs = it.durationMs) }
            }
            MediaPlayer.Event.EncounteredError -> {
                Log.e("AppleTVVLC", "EncounteredError, hardware=$hardware")
                onFailure(if (hardware) Failure.UNSUPPORTED else Failure.SOURCE, "VLC could not play this file")
            }
        }
    }

    private fun refreshTracks() {
        val audio = player.audioTracks?.filter { it.id >= 0 }.orEmpty()
        if (!languageApplied && languageName != null && audio.isNotEmpty()) {
            audio.firstOrNull { it.name.contains(languageName, ignoreCase = true) }?.let { player.audioTrack = it.id }
            languageApplied = true
        }
        val text = player.spuTracks?.filter { it.id >= 0 }.orEmpty()
        state.update {
            it.copy(
                audioTracks = audio.map { t -> TrackOption(t.id.toString(), t.name, t.id == player.audioTrack) },
                textTracks = text.map { t -> TrackOption(t.id.toString(), t.name, t.id == player.spuTrack) },
            )
        }
    }

    override fun load(url: String, startMs: Long) {
        this.url = url
        // Starting before the video surface exists gives sound with a black screen.
        if (!attached) {
            pending = url to startMs
            return
        }
        ended = false
        hasPicture = false
        languageApplied = false
        val media = Media(libVlc, Uri.parse(url))
        // force = false lets VLC fall back instead of insisting on an unsuitable decoder.
        media.setHWDecoderEnabled(hardware, false)
        if (startMs > 0L) media.addOption(":start-time=${startMs / 1000.0}")
        player.media = media
        media.release()
        state.update { it.copy(positionMs = startMs, message = "Connecting…", isBuffering = true) }
        player.play()
    }

    override fun play() {
        audioManager.requestAudioFocus(focusRequest)
        state.update { it.copy(isPlaying = true) }
        if (ended) load(url, 0L) else if (attached) player.play()
    }

    override fun pause() {
        state.update { it.copy(isPlaying = false) }
        if (player.isPlaying) player.pause()
    }

    override fun seekTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        state.update { it.copy(positionMs = target) }
        if (ended) load(url, target) else player.time = target
    }

    override fun setSpeed(speed: Float) {
        this.speed = speed
        player.rate = speed
    }

    override fun setMuted(muted: Boolean) {
        this.muted = muted
        player.volume = if (muted) 0 else 100
    }

    override fun selectAudio(id: String?) {
        if (id != null) player.audioTrack = id.toInt()
        refreshTracks()
    }

    override fun selectText(id: String?) {
        player.spuTrack = id?.toInt() ?: -1
        refreshTracks()
    }

    override fun refresh() {
        if (released || ended) return
        val time = player.time
        val length = player.length
        state.update {
            it.copy(
                positionMs = if (time > 0L) time else it.positionMs,
                durationMs = if (length > 0L) length else it.durationMs,
            )
        }
    }

    override fun release() {
        if (released) return
        released = true
        context.unregisterReceiver(noisyReceiver)
        audioManager.abandonAudioFocusRequest(focusRequest)
        main.removeCallbacksAndMessages(null)
        player.setEventListener(null)
        player.detachViews()
        // stop() can block on a slow network, so finish off the main thread.
        thread {
            runCatching { player.stop() }
            runCatching { player.release() }
            runCatching { libVlc.release() }
        }
    }

    @Composable
    override fun Surface(modifier: Modifier) {
        AndroidView(
            factory = { ctx ->
                VLCVideoLayout(ctx).also { layout ->
                    layout.post {
                        if (released || attached) return@post
                        player.attachViews(layout, null, true, false)
                        player.videoScale = org.videolan.libvlc.MediaPlayer.ScaleType.SURFACE_FILL
                        attached = true
                        pending?.let { (u, start) -> pending = null; load(u, start) }
                    }
                }
            },
            modifier = modifier,
        )
    }
}
