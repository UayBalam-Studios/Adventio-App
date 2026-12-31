package com.uaybalam.adventio.core.music

import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.run.RunAction
import com.uaybalam.adventio.core.run.RunPhase

object MusicMoments {
    fun on(phase: RunPhase): Boolean = phase !is RunPhase.Idle && phase !is RunPhase.Abandoned

    fun opening(phase: RunPhase): Boolean =
        when (phase) {
            RunPhase.Intro, RunPhase.Gate -> true
            is RunPhase.Danger, is RunPhase.Lost -> phase.scene == null
            else -> false
        }
}

data class MusicState(val track: String? = null, val paused: Boolean = false) {
    companion object {
        fun of(
            phase: RunPhase,
            story: Story,
            paused: Boolean,
            musicOn: Boolean,
        ): MusicState {
            if (!musicOn || !MusicMoments.on(phase)) return MusicState(null, paused)
            return MusicState(story.openingMusic?.takeIf { MusicMoments.opening(phase) } ?: story.music, paused)
        }
    }
}

sealed interface MusicCommand {
    data class Play(val track: String, val paused: Boolean) : MusicCommand

    data class Stop(val reason: String) : MusicCommand

    data object Pause : MusicCommand

    data object Resume : MusicCommand
}

object MusicControl {
    const val REASON_EXIT = "exit"
    const val REASON_NEXT = "next"
    const val REASON_OFF = "off"
    const val REASON_RUN_ENDED = "run_ended"

    fun commands(
        from: MusicState,
        to: MusicState,
        reason: String,
    ): List<MusicCommand> =
        when {
            from.track != null && to.track != null && from.track != to.track -> listOf(MusicCommand.Play(to.track, to.paused))
            from.track != to.track ->
                listOfNotNull(
                    from.track?.let { MusicCommand.Stop(reason) },
                    to.track?.let { MusicCommand.Play(it, to.paused) },
                )
            to.track == null -> emptyList()
            !from.paused && to.paused -> listOf(MusicCommand.Pause)
            from.paused && !to.paused -> listOf(MusicCommand.Resume)
            else -> emptyList()
        }

    fun reasonFor(action: RunAction?): String = if (action is RunAction.Exit) REASON_EXIT else REASON_NEXT
}
