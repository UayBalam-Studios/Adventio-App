package com.uaybalam.adventio.data.video

import kotlinx.coroutines.flow.SharedFlow

sealed interface VideoBackendEvent {
    val loadId: Int

    data class Prepared(override val loadId: Int, val durationMs: Long) : VideoBackendEvent

    data class FirstFrame(override val loadId: Int) : VideoBackendEvent

    data class Completed(override val loadId: Int, val viaError: Boolean, val viaStall: Boolean = false) : VideoBackendEvent

    data class Error(override val loadId: Int, val code: Int) : VideoBackendEvent

    data class LoopGap(override val loadId: Int, val gapMs: Long) : VideoBackendEvent
}

interface VideoBackend {
    val events: SharedFlow<VideoBackendEvent>

    fun load(source: ClipSource, loadId: Int)

    fun play()

    fun pause()

    fun resume()

    fun seekTo(positionMs: Long)

    fun setVolume(volume: Float)

    fun positionMs(): Long

    fun release()

    companion object {
        const val ERROR_SOURCE = -1001
        const val ERROR_PREPARE = -1002
        const val ERROR_PLAYER = -1003
    }
}
