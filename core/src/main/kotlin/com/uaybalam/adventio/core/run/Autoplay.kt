package com.uaybalam.adventio.core.run

enum class AutoplayMode {
    SAFE,
    LOSING,
    ;

    companion object {
        fun parse(value: String): AutoplayMode? = entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) }
    }
}

sealed interface AutoplayMove {
    val atMs: Long

    data class Choose(val optionId: String, override val atMs: Long, val by: ChoiceBy = ChoiceBy.USER) : AutoplayMove

    data class Continue(override val atMs: Long) : AutoplayMove

    data class Gate(val outcome: GateOutcome, override val atMs: Long) : AutoplayMove

    data class Breach(val outcome: GateOutcome, override val atMs: Long) : AutoplayMove

    data class Console(val outcome: GateOutcome, override val atMs: Long) : AutoplayMove
}

object Autoplay {
    fun next(state: RunState, mode: AutoplayMode, chooseDelayMs: Long): AutoplayMove? {
        if (state.paused || state.finished) return null
        return when (val phase = state.phase) {
            is RunPhase.Choose -> {
                val at = state.phaseAtMs + chooseDelayMs
                val losing = mode == AutoplayMode.LOSING
                val game = state.script.scenes[phase.scene].minigame
                if (game != null && !phase.again) {
                    AutoplayMove.Choose(if (losing) game.lose else game.win, at, ChoiceBy.MINIGAME)
                } else {
                    val cards = state.pickable(phase.scene)
                    AutoplayMove.Choose(cards.firstOrNull { state.isLosing(phase.scene, it) == losing } ?: cards.first(), at)
                }
            }
            RunPhase.Gate -> AutoplayMove.Gate(if (mode == AutoplayMode.LOSING) GateOutcome.LOSE else GateOutcome.WIN, state.phaseAtMs + chooseDelayMs)
            is RunPhase.Breach -> AutoplayMove.Breach(if (mode == AutoplayMode.LOSING) GateOutcome.LOSE else GateOutcome.WIN, state.phaseAtMs + chooseDelayMs)
            is RunPhase.Console -> AutoplayMove.Console(if (mode == AutoplayMode.LOSING) GateOutcome.LOSE else GateOutcome.WIN, state.phaseAtMs + chooseDelayMs)
            is RunPhase.ConsoleCut ->
                if (phase.skipped) RunEngine.minContinueMs(phase)?.let { AutoplayMove.Continue(state.phaseAtMs + it) } else AutoplayMove.Console(GateOutcome.WIN, state.phaseAtMs + chooseDelayMs)
            else -> RunEngine.minContinueMs(phase)?.let { AutoplayMove.Continue(state.phaseAtMs + it) }
        }
    }
}
