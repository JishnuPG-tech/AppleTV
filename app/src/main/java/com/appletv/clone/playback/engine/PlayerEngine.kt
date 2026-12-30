package com.appletv.clone.playback.engine

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.StateFlow

data class TrackOption(val id: String, val label: String, val selected: Boolean)

data class EngineState(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    /** What the user wants (play or pause), not whether frames are moving right now. */
    val isPlaying: Boolean = true,
    val isBuffering: Boolean = true,
    val message: String = "Connecting to stream…",
    val audioTracks: List<TrackOption> = emptyList(),
    val textTracks: List<TrackOption> = emptyList(),
)

/** Declaration order is the fallback order. */
enum class EngineKind(val label: String) {
    EXO("Standard"),
    VLC("Compatibility (VLC)"),
    VLC_SOFTWARE("Software decoding");

    fun next(): EngineKind? = entries.getOrNull(ordinal + 1)
}

enum class Failure {
    /** This engine cannot show the file; the next one might. */
    UNSUPPORTED,
    /** The source could not be read; another decoder will not help. */
    SOURCE,
}

/**
 * The player screen talks only to this, so every button and gesture works on every engine.
 * All methods must be called on the main thread.
 */
interface PlayerEngine {
    val state: StateFlow<EngineState>
    fun load(url: String, startMs: Long)
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun setSpeed(speed: Float)
    fun setMuted(muted: Boolean)
    fun selectAudio(id: String?)
    fun selectText(id: String?)
    /** Copies the current position into [state]. Call about twice a second. */
    fun refresh()
    fun release()

    @Composable
    fun Surface(modifier: Modifier)
}

fun createEngine(
    kind: EngineKind,
    context: Context,
    preferredAudio: String,
    onFailure: (Failure, String) -> Unit,
): PlayerEngine = when (kind) {
    EngineKind.EXO -> ExoEngine(context, preferredAudio, onFailure)
    EngineKind.VLC -> VlcEngine(context, preferredAudio, hardware = true, onFailure)
    EngineKind.VLC_SOFTWARE -> VlcEngine(context, preferredAudio, hardware = false, onFailure)
}
