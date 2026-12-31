package com.uaybalam.adventio.core.minigame.gate

import com.uaybalam.adventio.core.config.GateConfigCore
import com.uaybalam.adventio.core.props.Vec3
import java.util.Locale

data class GateTuning(
    val timeS: Float = GateConfigCore.TIME_S,
    val penaltyS: Float = GateConfigCore.WRONG_KEY_PENALTY_S,
    val hurryS: Float = GateConfigCore.HURRY_S,
    val windTurns: Float = GateConfigCore.WIND_TURNS,
    val crankTurns: Float = GateConfigCore.CRANK_TURNS,
    val windTurnsPerS: Float = GateConfigCore.WIND_TURNS_PER_S,
    val crankTurnsPerS: Float = GateConfigCore.CRANK_TURNS_PER_S,
    val aheadM: Float = GateConfigCore.GATE_AHEAD_M,
    val windlassXM: Float = GateConfigCore.WINDLASS_X_M,
    val windlassZM: Float = GateConfigCore.WINDLASS_Z_M,
    val trayOutM: Float = GateConfigCore.TRAY_OUT_M,
    val hudXM: Float = GateConfigCore.HUD_X_M,
    val hudYM: Float = GateConfigCore.HUD_Y_M,
    val hudZM: Float = GateConfigCore.HUD_Z_M,
    val hudScale: Float = GateConfigCore.HUD_SCALE,
    val targetGrow: Float = GateConfigCore.TARGET_GROW,
    val targetMinM: Float = GateConfigCore.TARGET_MIN_M,
    val keyTargetMinM: Float = GateConfigCore.KEY_TARGET_MIN_M,
    val drumsFarM: Float = GateConfigCore.DRUMS_FAR_M,
    val drumsNearM: Float = GateConfigCore.DRUMS_NEAR_M,
) {
    val rules: GateRules get() = GateRules(timeS, penaltyS, windTurns, crankTurns, windTurnsPerS, crankTurnsPerS)

    val windlass: Vec3 get() = GateStaging.windlass(windlassXM, windlassZM)

    val hud: Vec3 get() = Vec3(hudXM, hudYM, hudZM)

    companion object {
        val DEFAULT = GateTuning()
    }
}

class GateKnob(
    val key: String,
    val get: (GateTuning) -> Float,
    val set: (GateTuning, Float) -> GateTuning,
) {
    val range: ClosedFloatingPointRange<Float> get() = requireNotNull(GateConfigCore.TUNE_RANGES[key]) { "no range for gate_tune's $key" }
}

sealed interface GateTune {
    data class Applied(val tuning: GateTuning, val changed: List<String>) : GateTune

    data class Refused(val reason: String, val key: String?) : GateTune
}

object GateTunings {
    const val RESET = "reset"
    const val SHOW = "show"
    const val NONE = "-"

    const val REASON_UNKNOWN = "unknown_key"
    const val REASON_VALUE = "bad_value"
    const val REASON_RANGE = "out_of_range"
    const val REASON_DRUMS = "near_beyond_far"

    private const val PAIR_SEPARATOR = ","
    private const val KEY_SEPARATOR = "="

    val knobs: List<GateKnob> =
        listOf(
            GateKnob("time", { it.timeS }) { t, v -> t.copy(timeS = v) },
            GateKnob("penalty", { it.penaltyS }) { t, v -> t.copy(penaltyS = v) },
            GateKnob("hurry", { it.hurryS }) { t, v -> t.copy(hurryS = v) },
            GateKnob("wind_turns", { it.windTurns }) { t, v -> t.copy(windTurns = v) },
            GateKnob("crank_turns", { it.crankTurns }) { t, v -> t.copy(crankTurns = v) },
            GateKnob("wind_speed", { it.windTurnsPerS }) { t, v -> t.copy(windTurnsPerS = v) },
            GateKnob("crank_speed", { it.crankTurnsPerS }) { t, v -> t.copy(crankTurnsPerS = v) },
            GateKnob("ahead", { it.aheadM }) { t, v -> t.copy(aheadM = v) },
            GateKnob("windlass_x", { it.windlassXM }) { t, v -> t.copy(windlassXM = v) },
            GateKnob("windlass_z", { it.windlassZM }) { t, v -> t.copy(windlassZM = v) },
            GateKnob("tray_out", { it.trayOutM }) { t, v -> t.copy(trayOutM = v) },
            GateKnob("hud_x", { it.hudXM }) { t, v -> t.copy(hudXM = v) },
            GateKnob("hud_y", { it.hudYM }) { t, v -> t.copy(hudYM = v) },
            GateKnob("hud_z", { it.hudZM }) { t, v -> t.copy(hudZM = v) },
            GateKnob("hud_scale", { it.hudScale }) { t, v -> t.copy(hudScale = v) },
            GateKnob("target_grow", { it.targetGrow }) { t, v -> t.copy(targetGrow = v) },
            GateKnob("target_min", { it.targetMinM }) { t, v -> t.copy(targetMinM = v) },
            GateKnob("key_target_min", { it.keyTargetMinM }) { t, v -> t.copy(keyTargetMinM = v) },
            GateKnob("drums_far", { it.drumsFarM }) { t, v -> t.copy(drumsFarM = v) },
            GateKnob("drums_near", { it.drumsNearM }) { t, v -> t.copy(drumsNearM = v) },
        )

    private val byKey = knobs.associateBy { it.key }

    fun parse(
        current: GateTuning,
        arg: String,
    ): GateTune {
        val text = arg.trim().lowercase(Locale.US)
        if (text == RESET) return GateTune.Applied(GateTuning.DEFAULT, changed(current, GateTuning.DEFAULT))
        if (text.isEmpty() || text == SHOW || text == NONE) return GateTune.Applied(current, emptyList())
        var next = current
        for (pair in text.split(PAIR_SEPARATOR)) {
            val parts = pair.split(KEY_SEPARATOR, limit = 2)
            val key = parts[0].trim()
            val knob = byKey[key] ?: return GateTune.Refused(REASON_UNKNOWN, key)
            val value = parts.getOrNull(1)?.trim()?.toFloatOrNull()?.takeIf { it.isFinite() } ?: return GateTune.Refused(REASON_VALUE, key)
            if (value !in knob.range) return GateTune.Refused(REASON_RANGE, key)
            next = knob.set(next, value)
        }
        if (next.drumsNearM > next.drumsFarM) return GateTune.Refused(REASON_DRUMS, "drums_near")
        return GateTune.Applied(next, changed(current, next))
    }

    fun describe(
        tuning: GateTuning,
        onlyTuned: Boolean = false,
    ): String {
        val shown = if (onlyTuned) knobs.filter { it.get(tuning) != it.get(GateTuning.DEFAULT) } else knobs
        return if (shown.isEmpty()) NONE else shown.joinToString(PAIR_SEPARATOR) { "${it.key}=${number(it.get(tuning))}" }
    }

    fun changed(
        a: GateTuning,
        b: GateTuning,
    ): List<String> = knobs.filter { it.get(a) != it.get(b) }.map { it.key }

    private fun number(value: Float): String = String.format(Locale.US, "%.3f", value).trimEnd('0').trimEnd('.')
}
