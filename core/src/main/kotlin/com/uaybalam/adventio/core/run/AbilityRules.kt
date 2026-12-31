package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.config.BreachConfigCore
import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.minigame.breach.BreachRules
import com.uaybalam.adventio.core.minigame.gate.GateRules
import com.uaybalam.adventio.core.minigame.stopword.StopWordRules
import kotlin.math.max

object AbilityRules {
    fun charges(
        kind: AbilityKind,
        difficulty: Difficulty,
    ): Int = if (kind == AbilityKind.TIME) 0 else RunConfig.charges(difficulty)

    fun hintsShown(difficulty: Difficulty): Boolean = RunConfig.hintsShown(difficulty)

    fun canReveal(state: RunState): Boolean {
        val phase = state.phase as? RunPhase.Choose ?: return false
        return state.script.abilityKind == AbilityKind.REVEAL && state.charges > 0 && phase.scene !in state.revealed && !state.paused
    }

    fun canGuard(state: RunState): Boolean {
        val phase = state.phase as? RunPhase.Choose ?: return false
        return state.script.abilityKind == AbilityKind.GUARD && state.charges > 0 && state.guardedScene == null &&
            phase.scene !in state.caught && !state.paused
    }

    fun canUse(state: RunState): Boolean = canReveal(state) || canGuard(state)

    fun guardReady(state: RunState): Boolean = state.guardedScene != null && state.guardedScene == state.phase.scene

    fun timeBonusS(kind: AbilityKind): Float = if (kind == AbilityKind.TIME) RunConfig.TIME_BONUS_S else 0f

    fun gateRules(
        rules: GateRules,
        kind: AbilityKind,
    ): GateRules = if (kind == AbilityKind.TIME) rules.copy(timeS = rules.timeS + timeBonusS(kind)) else rules

    fun breachRules(
        rules: BreachRules,
        kind: AbilityKind,
    ): BreachRules = if (kind == AbilityKind.TIME) rules.copy(timeS = max(BreachConfigCore.MIN_TIME_S, rules.timeS - timeBonusS(kind))) else rules

    fun stopWordRules(
        rules: StopWordRules,
        kind: AbilityKind,
    ): StopWordRules = if (kind == AbilityKind.TIME && rules.timed) rules.copy(timeS = rules.timeS + timeBonusS(kind)) else rules
}
