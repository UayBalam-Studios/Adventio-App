package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.content.SceneMinigame
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.director.Beat
import com.uaybalam.adventio.core.log.Evt

data class RunSetup(
    val runId: String,
    val storyId: String,
    val companionId: String,
    val difficulty: Difficulty,
    val seed: Long,
    val runNumber: Int,
)

enum class PauseReason { USER, SYSTEM }

sealed interface RunPhase {
    val label: String
    val scene: Int? get() = null

    data object Idle : RunPhase {
        override val label = "IDLE"
    }

    data object Intro : RunPhase {
        override val label = "INTRO"
    }

    data object Gate : RunPhase {
        override val label = "GATE"
    }

    data class Breach(override val scene: Int) : RunPhase {
        override val label = "BREACH"
    }

    data class Console(override val scene: Int) : RunPhase {
        override val label = "CONSOLE"
    }

    data class ConsoleCut(override val scene: Int, val skipped: Boolean = false) : RunPhase {
        override val label = "CONSOLE_CUT"
    }

    data class ConsoleWon(override val scene: Int) : RunPhase {
        override val label = "CONSOLE_WON"
    }

    data object Prelude : RunPhase {
        override val label = "PRELUDE"
    }

    data class Present(override val scene: Int) : RunPhase {
        override val label = "PRESENT"
    }

    data class Choose(override val scene: Int, val again: Boolean = false) : RunPhase {
        override val label = "CHOOSE"
    }

    data class Flip(override val scene: Int, val optionId: String) : RunPhase {
        override val label = "FLIP"
    }

    data class Safe(override val scene: Int, val optionId: String) : RunPhase {
        override val label = "SAFE"
    }

    data class Danger(override val scene: Int?, val optionId: String) : RunPhase {
        override val label = "DANGER"
    }

    data class Rescue(override val scene: Int, val optionId: String) : RunPhase {
        override val label = "RESCUE"
    }

    data object Epilogue : RunPhase {
        override val label = "EPILOGUE"
    }

    data object Won : RunPhase {
        override val label = "WON"
    }

    data class Lost(override val scene: Int?, val optionId: String) : RunPhase {
        override val label = "LOST"
    }

    data class Abandoned(val reason: String) : RunPhase {
        override val label = "ABANDONED"
    }
}

sealed interface RunAction {
    val nowMs: Long
    val label: String

    data class Start(override val nowMs: Long) : RunAction {
        override val label = "start"
    }

    data class Tick(override val nowMs: Long) : RunAction {
        override val label = "tick"
    }

    data class Continue(override val nowMs: Long) : RunAction {
        override val label = "continue"
    }

    data class Choose(val optionId: String, override val nowMs: Long, val by: ChoiceBy = ChoiceBy.USER) : RunAction {
        override val label = "choose"
    }

    data class UseAbility(override val nowMs: Long) : RunAction {
        override val label = "ability"
    }

    data class GateEnded(val outcome: GateOutcome, override val nowMs: Long) : RunAction {
        override val label = "gate"
    }

    data class BreachEnded(val outcome: GateOutcome, override val nowMs: Long) : RunAction {
        override val label = "breach"
    }

    data class ConsoleEnded(val outcome: GateOutcome, override val nowMs: Long) : RunAction {
        override val label = "console"
    }

    data class Pause(val reason: PauseReason, override val nowMs: Long) : RunAction {
        override val label = "pause"
    }

    data class Resume(val reason: PauseReason, override val nowMs: Long) : RunAction {
        override val label = "resume"
    }

    data class Exit(val reason: String, override val nowMs: Long) : RunAction {
        override val label = "exit"

        companion object {
            const val USER = "user"

            const val WINDOW_CLOSED = "window_closed"
        }
    }
}

enum class GateOutcome { WIN, LOSE, SKIPPED }

val RunPhase.atBreach: Boolean
    get() =
        when (this) {
            is RunPhase.Breach -> true
            is RunPhase.Danger -> optionId == ClipIds.BREACH
            is RunPhase.Lost -> optionId == ClipIds.BREACH
            else -> false
        }

val RunPhase.atConsole: Boolean get() = this is RunPhase.Console || this is RunPhase.ConsoleCut || this is RunPhase.ConsoleWon

enum class ChoiceBy {
    USER,
    TIMEOUT,
    MINIGAME,
}

sealed interface RunEffect {
    data class Cue(val beat: Beat) : RunEffect

    data class ScheduleTick(val atMs: Long) : RunEffect

    data object CancelTick : RunEffect

    data class Log(val evt: Evt) : RunEffect

    data class Finished(val won: Boolean, val scene: Int?) : RunEffect

    data class PauseMedia(val reason: PauseReason) : RunEffect

    data object ResumeMedia : RunEffect

    data class SaveSnapshot(val start: SceneStart) : RunEffect

    data class DeleteSnapshot(val reason: String) : RunEffect
}

data class SceneStart(val scene: Int, val charges: Int, val revealed: Set<Int>, val rngDraws: Int)

data class SceneScript(val optionIds: List<String>, val losingIds: Set<String>, val hasHint: Boolean, val minigame: SceneMinigame? = null)

data class RunScript(
    val scenes: List<SceneScript>,
    val abilityKind: AbilityKind,
    val charges: Int,
    val hints: Boolean,
    val decisionMs: Long?,
    val prelude: Boolean = false,
    val gate: Boolean = false,
    val breachAfter: Int? = null,
    val consoleAfter: Int? = null,
    val consoleLose: String? = null,
) {
    companion object {
        fun of(story: Story, abilityKind: AbilityKind): RunScript {
            val difficulty = requireNotNull(story.level) { "unknown difficulty ${story.difficulty}" }
            return RunScript(
                scenes =
                    story.scenes.map { scene ->
                        SceneScript(
                            optionIds = scene.options.map { it.id },
                            losingIds = scene.options.filter { it.losing }.map { it.id }.toSet(),
                            hasHint = scene.hint.isNotBlank(),
                            minigame = scene.minigame,
                        )
                    },
                abilityKind = abilityKind,
                charges = AbilityRules.charges(abilityKind, difficulty),
                hints = AbilityRules.hintsShown(difficulty),
                decisionMs = RunConfig.decisionMs(difficulty),
                prelude = story.prelude != null,
                gate = story.gate != null,
                breachAfter = story.breachScene,
                consoleAfter = story.consoleScene,
                consoleLose = story.console?.lose,
            )
        }
    }
}

data class RunState(
    val setup: RunSetup,
    val script: RunScript,
    val phase: RunPhase = RunPhase.Idle,
    val phaseAtMs: Long = 0L,
    val deadlineAtMs: Long? = null,
    val startedAtMs: Long = 0L,
    val order: List<List<String>> = emptyList(),
    val chosen: Map<Int, String> = emptyMap(),
    val charges: Int = script.charges,
    val revealed: Set<Int> = emptySet(),
    val hinted: Set<Int> = emptySet(),
    val pauses: Set<PauseReason> = emptySet(),
    val pausedAtMs: Long? = null,
    val pausedTotalMs: Long = 0L,
    val rngState: Long = Rng.seeded(setup.seed).state,
    val rngDraws: Int = 0,
    val orderDraws: Int = 0,
    val sceneStart: SceneStart? = null,
    val minigamePicks: Set<Int> = emptySet(),
    val guardedScene: Int? = null,
    val caught: Map<Int, String> = emptyMap(),
) {
    val paused: Boolean get() = pauses.isNotEmpty()

    val finished: Boolean get() = phase is RunPhase.Won || phase is RunPhase.Lost || phase is RunPhase.Abandoned

    val consoleLost: Boolean
        get() {
            val lost =
                when (val p = phase) {
                    is RunPhase.Danger -> p.scene to p.optionId
                    is RunPhase.Lost -> p.scene to p.optionId
                    else -> return false
                }
            return script.consoleAfter != null && lost.first == script.consoleAfter && lost.second == script.consoleLose && chosen[script.consoleAfter] != lost.second
        }

    fun isLosing(scene: Int, optionId: String): Boolean = optionId in script.scenes[scene].losingIds

    fun revealedCard(scene: Int): String? = if (scene in revealed) order[scene].firstOrNull { isLosing(scene, it) } else null

    fun pickable(scene: Int): List<String> = order[scene].filterNot { it == caught[scene] }

    companion object {
        fun initial(setup: RunSetup, script: RunScript): RunState = RunState(setup = setup, script = script)
    }
}

data class RunStep(val state: RunState, val effects: List<RunEffect>)
