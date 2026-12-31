package com.uaybalam.adventio.core.video

import com.uaybalam.adventio.core.director.ClipCue

sealed interface PlaybackInput {
    data class Cue(val cue: ClipCue, val media: ClipMedia) : PlaybackInput

    data class Prepared(val loadId: Int, val durationMs: Long) : PlaybackInput

    data class FirstFrame(val loadId: Int) : PlaybackInput

    data class Completed(val loadId: Int, val viaError: Boolean) : PlaybackInput

    data class Error(val loadId: Int, val code: Int) : PlaybackInput

    data class LoopRestarted(val loadId: Int, val gapMs: Long) : PlaybackInput

    data object Tick : PlaybackInput

    data class Pause(val reason: String) : PlaybackInput

    data class Resume(val reason: String) : PlaybackInput

    data object Stop : PlaybackInput
}
