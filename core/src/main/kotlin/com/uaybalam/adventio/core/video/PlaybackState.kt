package com.uaybalam.adventio.core.video

import com.uaybalam.adventio.core.director.ClipCue

sealed interface PlaybackPhase {
    data object Idle : PlaybackPhase

    data class Preparing(val deadlineMs: Long) : PlaybackPhase

    data class Playing(val firstFrame: Boolean) : PlaybackPhase

    data class Holding(val viaError: Boolean) : PlaybackPhase

    data class Failed(val reason: FailReason) : PlaybackPhase
}

data class PlaybackState(
    val phase: PlaybackPhase = PlaybackPhase.Idle,
    val cue: ClipCue? = null,
    val media: ClipMedia? = null,
    val cuedAtMs: Long = 0L,
    val loadId: Int = 0,
    val paused: Boolean = false,
    val playDeferred: Boolean = false,
    val reloading: Boolean = false,
)
