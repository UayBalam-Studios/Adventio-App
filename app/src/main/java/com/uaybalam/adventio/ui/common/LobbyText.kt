package com.uaybalam.adventio.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.uaybalam.adventio.R
import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.AbilityKind
import com.uaybalam.adventio.core.content.Companion
import com.uaybalam.adventio.core.run.Difficulty
import kotlin.math.roundToInt

@Composable
fun difficultyName(difficulty: Difficulty): String =
    stringResource(
        when (difficulty) {
            Difficulty.EASY -> R.string.easy
            Difficulty.NORMAL -> R.string.normal
            Difficulty.HARD -> R.string.hard
        },
    )

@Composable
fun abilityKindName(kind: AbilityKind): String =
    stringResource(
        when (kind) {
            AbilityKind.REVEAL -> R.string.ability_kind_reveal
            AbilityKind.GUARD -> R.string.ability_kind_guard
            AbilityKind.TIME -> R.string.ability_kind_time
        },
    )

@Composable
fun abilityEffect(
    kind: AbilityKind,
    charges: Int,
    timedGame: Boolean,
): String =
    when (kind) {
        AbilityKind.REVEAL -> pluralStringResource(R.plurals.ability_effect_reveal, charges, charges)
        AbilityKind.GUARD -> pluralStringResource(R.plurals.ability_effect_guard, charges, charges)
        AbilityKind.TIME -> {
            val seconds = RunConfig.TIME_BONUS_S.roundToInt()
            pluralStringResource(if (timedGame) R.plurals.ability_effect_time else R.plurals.ability_effect_time_none, seconds, seconds)
        }
    }

val Companion.abilityKindOrReveal: AbilityKind get() = ability.abilityKind ?: AbilityKind.REVEAL
