package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.content.Companion
import com.uaybalam.adventio.core.content.MinigameKind
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.minigame.MinigameStatus

enum class CardFace { FRONT, SAFE, LOSING }

data class CardUi(
    val optionId: String,
    val text: String,
    val enabled: Boolean,
    val marked: Boolean,
    val face: CardFace,
    val dimmed: Boolean,
)

data class RescueUi(val companionName: String, val abilityName: String)

data class TimerUi(val remainingMs: Long, val warning: Boolean)

enum class RunOutcome { WON, LOST }

data class MinigameUi(val kind: MinigameKind, val status: MinigameStatus, val enabled: Boolean, val lever: Boolean = false)

data class RunUi(
    val phase: String,
    val scene: Int?,
    val narration: String,
    val rescue: RescueUi?,
    val hint: String?,
    val losingChoice: String?,
    val cards: List<CardUi>,
    val continueVisible: Boolean,
    val continueEnabled: Boolean,
    val abilityVisible: Boolean,
    val abilityEnabled: Boolean,
    val abilityReady: Boolean,
    val charges: Int,
    val maxCharges: Int,
    val timer: TimerUi?,
    val paused: Boolean,
    val userPaused: Boolean,
    val outcome: RunOutcome?,
    val minigame: MinigameUi? = null,
)

object RunUiProjection {
    fun project(
        state: RunState,
        story: Story,
        companion: Companion,
        nowMs: Long,
        minigame: MinigameStatus? = null,
        gate: MinigameStatus? = null,
        voiceHolds: Boolean = false,
        breach: MinigameStatus? = null,
        console: MinigameStatus? = null,
    ): RunUi {
        val phase = state.phase
        val scene = phase.scene
        val atBreach = phase.atBreach || phase.atConsole || state.consoleLost
        val game = minigameUi(state, minigame) ?: gateUi(state, gate) ?: breachUi(state, breach) ?: consoleUi(state, console)
        val sceneData = scene?.let { story.scene(it) }
        val chosenOption = scene?.let { state.chosen[it] }?.let { story.option(it) }
        val effectiveNow = state.pausedAtMs ?: nowMs
        val minContinue = RunEngine.minContinueMs(phase)
        val narration =
            when (phase) {
                RunPhase.Idle, RunPhase.Intro, is RunPhase.Abandoned -> story.setting.intro
                RunPhase.Gate -> story.gate?.offer.orEmpty()
                is RunPhase.Breach -> story.breach?.offer.orEmpty()
                is RunPhase.Console -> story.console?.offer.orEmpty()
                is RunPhase.ConsoleCut -> story.console?.cut.orEmpty()
                is RunPhase.ConsoleWon -> story.console?.win.orEmpty()
                RunPhase.Prelude -> story.prelude?.text.orEmpty()
                is RunPhase.Present, is RunPhase.Choose, is RunPhase.Flip -> sceneData?.situation.orEmpty()
                is RunPhase.Safe -> chosenOption?.outcome.orEmpty()
                is RunPhase.Danger -> outcome(story, phase.scene, phase.optionId)
                is RunPhase.Lost -> outcome(story, phase.scene, phase.optionId)
                is RunPhase.Rescue -> companion.ability.rescueLine.orEmpty()
                RunPhase.Epilogue, RunPhase.Won -> story.epilogue.text
            }
        val showHint = state.script.hints && scene != null && scene in state.hinted && (phase is RunPhase.Present || phase is RunPhase.Choose)
        val byGame = scene != null && scene in state.minigamePicks
        val ability = state.script.abilityKind != AbilityKind.TIME && scene != null && !atBreach && phase !is RunPhase.Lost && game == null && !byGame
        return RunUi(
            phase = phase.label,
            scene = scene,
            narration = narration,
            rescue = if (phase is RunPhase.Rescue) RescueUi(companion.name, companion.ability.name) else null,
            hint = if (showHint) sceneData?.hint else null,
            losingChoice = if ((phase is RunPhase.Danger || phase is RunPhase.Lost) && scene != null && !byGame && !atBreach) chosenOption?.text else null,
            cards = if (game != null || byGame || atBreach) emptyList() else cards(state, story),
            continueVisible = minContinue != null,
            continueEnabled = minContinue != null && !state.paused && nowMs - state.phaseAtMs >= minContinue && !voiceHolds,
            abilityVisible = ability,
            abilityEnabled = ability && AbilityRules.canUse(state),
            abilityReady = ability && AbilityRules.guardReady(state),
            charges = state.charges,
            maxCharges = state.script.charges,
            timer =
                if (phase is RunPhase.Choose) {
                    state.deadlineAtMs?.let { deadline ->
                        val remaining = (deadline - effectiveNow).coerceAtLeast(0L)
                        TimerUi(remaining, remaining <= RunConfig.TIMER_WARNING_MS)
                    }
                } else {
                    null
                },
            paused = state.paused,
            userPaused = PauseReason.USER in state.pauses,
            outcome =
                when (phase) {
                    RunPhase.Won -> RunOutcome.WON
                    is RunPhase.Lost -> RunOutcome.LOST
                    else -> null
                },
            minigame = game,
        )
    }

    private fun minigameUi(
        state: RunState,
        status: MinigameStatus?,
    ): MinigameUi? {
        val phase = state.phase
        if (status == null || (phase !is RunPhase.Present && phase !is RunPhase.Choose)) return null
        val kind = state.script.scenes[phase.scene ?: return null].minigame?.game ?: return null
        return MinigameUi(kind, status, enabled = phase is RunPhase.Choose && !state.paused && status == MinigameStatus.OFFERED)
    }

    private fun gateUi(
        state: RunState,
        status: MinigameStatus?,
    ): MinigameUi? {
        if (status == null || state.phase != RunPhase.Gate) return null
        return MinigameUi(MinigameKind.GATE, status, enabled = !state.paused && status == MinigameStatus.OFFERED)
    }

    private fun breachUi(
        state: RunState,
        status: MinigameStatus?,
    ): MinigameUi? {
        if (status == null || state.phase !is RunPhase.Breach) return null
        return MinigameUi(MinigameKind.BREACH, status, enabled = !state.paused && status == MinigameStatus.OFFERED)
    }

    private fun consoleUi(
        state: RunState,
        status: MinigameStatus?,
    ): MinigameUi? {
        val phase = state.phase
        if (status == null || !(phase is RunPhase.Console || phase is RunPhase.ConsoleCut && !phase.skipped)) return null
        return MinigameUi(MinigameKind.STOPWORD, status, enabled = !state.paused && status == MinigameStatus.OFFERED, lever = phase is RunPhase.ConsoleCut)
    }

    private fun outcome(
        story: Story,
        scene: Int?,
        optionId: String,
    ): String =
        when {
            scene == null -> story.gate?.outcome.orEmpty()
            optionId == ClipIds.BREACH -> story.breach?.outcome.orEmpty()
            else -> story.option(optionId)?.outcome.orEmpty()
        }

    private fun cards(state: RunState, story: Story): List<CardUi> {
        val phase = state.phase
        val scene = phase.scene ?: return emptyList()
        if (phase is RunPhase.Lost) return emptyList()
        val chosen = state.chosen[scene]
        val caught = state.caught[scene]
        val choosing = phase is RunPhase.Choose && !state.paused
        val marked = state.revealedCard(scene)
        return state.order[scene].map { optionId ->
            val isChosen = optionId == chosen
            CardUi(
                optionId = optionId,
                text = requireNotNull(story.option(optionId)).text,
                enabled = choosing && optionId != caught,
                marked = optionId == marked,
                face =
                    when {
                        isChosen -> if (state.isLosing(scene, optionId)) CardFace.LOSING else CardFace.SAFE
                        optionId == caught -> CardFace.LOSING
                        else -> CardFace.FRONT
                    },
                dimmed = chosen != null && !isChosen,
            )
        }
    }
}
