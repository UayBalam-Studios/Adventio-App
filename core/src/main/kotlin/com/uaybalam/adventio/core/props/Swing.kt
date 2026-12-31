package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.run.RunPhase

object SwingMoments {
    fun of(phase: RunPhase, story: Story): String? =
        when (phase) {
            RunPhase.Intro, RunPhase.Gate -> ClipIds.INTRO
            RunPhase.Prelude -> ClipIds.PRELUDE
            RunPhase.Epilogue -> ClipIds.EPILOGUE
            is RunPhase.Lost -> null
            else -> phase.scene?.let { story.scenes.getOrNull(it)?.id }
        }

    fun on(phase: RunPhase, story: Story, during: List<String> = story.swingDuring): Boolean = of(phase, story)?.let { it in during } ?: false
}

data class SwingState(val wanted: Boolean = false, val reduceMotion: Boolean = false, val paused: Boolean = false) {
    val moving: Boolean get() = wanted && !reduceMotion
}

enum class SwingCommand { START, SETTLE, PAUSE, RESUME }

object SwingControl {
    fun commands(from: SwingState, to: SwingState): List<SwingCommand> =
        when {
            !from.moving && to.moving -> if (to.paused) listOf(SwingCommand.START, SwingCommand.PAUSE) else listOf(SwingCommand.START)
            from.moving && !to.moving -> listOf(SwingCommand.SETTLE)
            to.moving && !from.paused && to.paused -> listOf(SwingCommand.PAUSE)
            to.moving && from.paused && !to.paused -> listOf(SwingCommand.RESUME)
            else -> emptyList()
        }

    fun pivot(min: Vec3, max: Vec3): Vec3 = Vec3((min.x + max.x) / 2f, max.y, (min.z + max.z) / 2f)

    fun offsetS(index: Int, periodS: Float, step: Float): Float = (index * step % 1f) * periodS / 2f
}
