package com.uaybalam.adventio.core.minigame.breach

import com.uaybalam.adventio.core.config.BreachConfigCore
import com.uaybalam.adventio.core.config.GateConfigCore
import com.uaybalam.adventio.core.props.Vec3
import java.util.Locale

data class BreachTuning(
    val timeS: Float = BreachConfigCore.TIME_S,
    val firstHitS: Float = BreachConfigCore.FIRST_HIT_S,
    val pace: Float = 1f,
    val hit: Float = BreachConfigCore.HIT_INTEGRITY,
    val overHit: Float = BreachConfigCore.OVER_HIT_INTEGRITY,
    val axeFromS: Float = BreachConfigCore.AXE_FROM_S,
    val repair: Float = 1f,
    val drain: Float = 1f,
    val aheadM: Float = GateConfigCore.GATE_AHEAD_M,
    val hudXM: Float = BreachConfigCore.HUD_X_M,
    val hudYM: Float = BreachConfigCore.HUD_Y_M,
    val hudZM: Float = BreachConfigCore.HUD_Z_M,
    val hudScale: Float = BreachConfigCore.HUD_SCALE,
    val targetGrow: Float = BreachConfigCore.TARGET_GROW,
    val targetMinM: Float = BreachConfigCore.TARGET_MIN_M,
    val snap: Float = 1f,
) {
    val rules: BreachRules
        get() = BreachRules(timeS, firstHitS, pace, hit, overHit, axeFromS, repair, drain, snap >= SNAP_ON)

    val hud: Vec3 get() = Vec3(hudXM, hudYM, hudZM)

    companion object {
        val DEFAULT = BreachTuning()
        private const val SNAP_ON = 0.5f
    }
}

class BreachKnob(
    val key: String,
    val get: (BreachTuning) -> Float,
    val set: (BreachTuning, Float) -> BreachTuning,
) {
    val range: ClosedFloatingPointRange<Float> get() = requireNotNull(BreachConfigCore.TUNE_RANGES[key]) { "no range for breach_tune's $key" }
}

sealed interface BreachTune {
    data class Applied(val tuning: BreachTuning, val changed: List<String>) : BreachTune

    data class Refused(val reason: String, val key: String?) : BreachTune
}

object BreachTunings {
    const val RESET = "reset"
    const val SHOW = "show"
    const val NONE = "-"

    const val REASON_UNKNOWN = "unknown_key"
    const val REASON_VALUE = "bad_value"
    const val REASON_RANGE = "out_of_range"

    private const val PAIR_SEPARATOR = ","
    private const val KEY_SEPARATOR = "="

    val knobs: List<BreachKnob> =
        listOf(
            BreachKnob("time", { it.timeS }) { t, v -> t.copy(timeS = v) },
            BreachKnob("first_hit", { it.firstHitS }) { t, v -> t.copy(firstHitS = v) },
            BreachKnob("pace", { it.pace }) { t, v -> t.copy(pace = v) },
            BreachKnob("hit", { it.hit }) { t, v -> t.copy(hit = v) },
            BreachKnob("over_hit", { it.overHit }) { t, v -> t.copy(overHit = v) },
            BreachKnob("axe_from", { it.axeFromS }) { t, v -> t.copy(axeFromS = v) },
            BreachKnob("repair", { it.repair }) { t, v -> t.copy(repair = v) },
            BreachKnob("drain", { it.drain }) { t, v -> t.copy(drain = v) },
            BreachKnob("ahead", { it.aheadM }) { t, v -> t.copy(aheadM = v) },
            BreachKnob("hud_x", { it.hudXM }) { t, v -> t.copy(hudXM = v) },
            BreachKnob("hud_y", { it.hudYM }) { t, v -> t.copy(hudYM = v) },
            BreachKnob("hud_z", { it.hudZM }) { t, v -> t.copy(hudZM = v) },
            BreachKnob("hud_scale", { it.hudScale }) { t, v -> t.copy(hudScale = v) },
            BreachKnob("target_grow", { it.targetGrow }) { t, v -> t.copy(targetGrow = v) },
            BreachKnob("target_min", { it.targetMinM }) { t, v -> t.copy(targetMinM = v) },
            BreachKnob("snap", { it.snap }) { t, v -> t.copy(snap = v) },
        )

    private val byKey = knobs.associateBy { it.key }

    fun parse(
        current: BreachTuning,
        arg: String,
    ): BreachTune {
        val text = arg.trim().lowercase(Locale.US)
        if (text == RESET) return BreachTune.Applied(BreachTuning.DEFAULT, changed(current, BreachTuning.DEFAULT))
        if (text.isEmpty() || text == SHOW || text == NONE) return BreachTune.Applied(current, emptyList())
        var next = current
        for (pair in text.split(PAIR_SEPARATOR)) {
            val parts = pair.split(KEY_SEPARATOR, limit = 2)
            val key = parts[0].trim()
            val knob = byKey[key] ?: return BreachTune.Refused(REASON_UNKNOWN, key)
            val value = parts.getOrNull(1)?.trim()?.toFloatOrNull()?.takeIf { it.isFinite() } ?: return BreachTune.Refused(REASON_VALUE, key)
            if (value !in knob.range) return BreachTune.Refused(REASON_RANGE, key)
            next = knob.set(next, value)
        }
        return BreachTune.Applied(next, changed(current, next))
    }

    fun describe(
        tuning: BreachTuning,
        onlyTuned: Boolean = false,
    ): String {
        val shown = if (onlyTuned) knobs.filter { it.get(tuning) != it.get(BreachTuning.DEFAULT) } else knobs
        return if (shown.isEmpty()) NONE else shown.joinToString(PAIR_SEPARATOR) { "${it.key}=${number(it.get(tuning))}" }
    }

    fun changed(
        a: BreachTuning,
        b: BreachTuning,
    ): List<String> = knobs.filter { it.get(a) != it.get(b) }.map { it.key }

    private fun number(value: Float): String = String.format(Locale.US, "%.3f", value).trimEnd('0').trimEnd('.')
}
