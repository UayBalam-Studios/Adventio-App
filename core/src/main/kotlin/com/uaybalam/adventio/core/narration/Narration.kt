package com.uaybalam.adventio.core.narration

import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.minigame.MinigameView
import com.uaybalam.adventio.core.run.RunAction
import com.uaybalam.adventio.core.run.RunPhase

object NarrationBeats {
    fun of(phase: RunPhase, story: Story): String? =
        when (phase) {
            RunPhase.Intro -> ClipIds.INTRO
            RunPhase.Gate -> ClipIds.GATE_OFFER
            is RunPhase.Breach -> ClipIds.BREACH_OFFER
            is RunPhase.Console -> ClipIds.CONSOLE_OFFER
            is RunPhase.ConsoleCut -> ClipIds.CONSOLE_CUT
            is RunPhase.ConsoleWon -> ClipIds.CONSOLE_WIN
            RunPhase.Prelude -> ClipIds.PRELUDE
            is RunPhase.Present -> story.scenes.getOrNull(phase.scene)?.id
            is RunPhase.Choose -> if (phase.again) null else story.scenes.getOrNull(phase.scene)?.id
            is RunPhase.Safe -> phase.optionId
            is RunPhase.Danger -> phase.optionId
            is RunPhase.Lost -> phase.optionId
            RunPhase.Epilogue -> ClipIds.EPILOGUE
            else -> null
        }
}

object NarrationHold {
    fun held(
        minigame: MinigameView,
        gate: MinigameView,
        phase: RunPhase,
        breach: MinigameView = MinigameView(),
        console: MinigameView = MinigameView(),
    ): Boolean =
        minigame.holdsNarration || gate.holdsNarration || breach.holdsNarration || console.holdsNarration || (minigame.result != null && phase is RunPhase.Choose) ||
            (gate.result != null && phase == RunPhase.Gate) || (breach.result != null && phase is RunPhase.Breach) ||
            (console.result != null && (phase is RunPhase.Console || phase is RunPhase.ConsoleCut && !phase.skipped))
}

data class NarrationState(val track: String? = null, val paused: Boolean = false)

data class VoiceStatus(
    val owner: String? = null,
    val storyId: String? = null,
    val track: String? = null,
    val pending: Boolean = false,
)

object NarrationGate {
    fun holdsContinue(
        runId: String,
        narrated: NarrationState,
        voice: VoiceStatus,
        heardBefore: Boolean,
    ): Boolean = narrated.track != null && !heardBefore && voice.owner == runId && voice.track == narrated.track && voice.pending
}

sealed interface NarrationCommand {
    data class Play(val track: String, val paused: Boolean) : NarrationCommand

    data class Stop(val reason: String) : NarrationCommand

    data object Pause : NarrationCommand

    data object Resume : NarrationCommand
}

object NarrationControl {
    const val REASON_CONTINUE = "continue"
    const val REASON_CHOICE = "choice"
    const val REASON_EXIT = "exit"
    const val REASON_NEXT = "next"
    const val REASON_OFF = "off"
    const val REASON_RUN_ENDED = "run_ended"

    const val REASON_MINIGAME = "minigame"

    fun commands(
        from: NarrationState,
        to: NarrationState,
        reason: String,
    ): List<NarrationCommand> =
        when {
            from.track != to.track ->
                listOfNotNull(
                    from.track?.let { NarrationCommand.Stop(reason) },
                    to.track?.let { NarrationCommand.Play(it, to.paused) },
                )
            to.track == null -> emptyList()
            !from.paused && to.paused -> listOf(NarrationCommand.Pause)
            from.paused && !to.paused -> listOf(NarrationCommand.Resume)
            else -> emptyList()
        }

    fun reasonFor(action: RunAction?): String =
        when (action) {
            is RunAction.Continue -> REASON_CONTINUE
            is RunAction.Choose -> REASON_CHOICE
            is RunAction.Exit -> REASON_EXIT
            else -> REASON_NEXT
        }
}
