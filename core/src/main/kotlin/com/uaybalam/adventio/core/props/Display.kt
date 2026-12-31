package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.config.DisplayConfigCore
import com.uaybalam.adventio.core.run.RunPhase

object DisplayMoments {
    fun on(phase: RunPhase): Boolean = phase != RunPhase.Epilogue && phase != RunPhase.Won && phase !is RunPhase.ConsoleWon
}

data class DisplayState(val on: Boolean = true, val paused: Boolean = false, val reduceMotion: Boolean = false) {
    val zooming: Boolean get() = on && !paused && !reduceMotion
}

enum class PowerCurve(val target: Float) { FADE_IN(1f), FLICKER_OFF(0f), FADE_OFF(0f) }

sealed interface DisplayCommand {
    data class Power(val curve: PowerCurve) : DisplayCommand

    data object ZoomPause : DisplayCommand

    data object ZoomResume : DisplayCommand
}

object DisplayControl {
    fun commands(from: DisplayState, to: DisplayState): List<DisplayCommand> =
        buildList {
            if (from.zooming && !to.zooming) add(DisplayCommand.ZoomPause)
            when {
                from.on != to.on -> add(DisplayCommand.Power(curve(to)))
                !to.on && to.reduceMotion && !from.reduceMotion -> add(DisplayCommand.Power(PowerCurve.FADE_OFF))
            }
            if (!from.zooming && to.zooming) add(DisplayCommand.ZoomResume)
        }

    fun curve(to: DisplayState): PowerCurve =
        when {
            to.on -> PowerCurve.FADE_IN
            to.reduceMotion -> PowerCurve.FADE_OFF
            else -> PowerCurve.FLICKER_OFF
        }

    fun durationMs(curve: PowerCurve): Long =
        when (curve) {
            PowerCurve.FADE_IN -> DisplayConfigCore.POWER_ON_MS
            PowerCurve.FADE_OFF -> DisplayConfigCore.FADE_OFF_MS
            PowerCurve.FLICKER_OFF -> DisplayConfigCore.FLICKER_OFF.last().first
        }

    fun power(curve: PowerCurve, from: Float, elapsedMs: Long): Float = curve.target + (from - curve.target) * shape(curve, elapsedMs)

    fun zoom(elapsedS: Float): Float {
        val sweeps = (elapsedS / DisplayConfigCore.ZOOM_SWEEP_S) % 2f
        val t = if (sweeps <= 1f) sweeps else 2f - sweeps
        return DisplayConfigCore.ZOOM_MIN + (DisplayConfigCore.ZOOM_MAX - DisplayConfigCore.ZOOM_MIN) * eased(t)
    }

    fun uvScale(zoom: Float): Float = 1f / zoom

    private fun shape(curve: PowerCurve, elapsedMs: Long): Float {
        val duration = durationMs(curve)
        return when {
            elapsedMs <= 0L -> 1f
            elapsedMs >= duration -> 0f
            curve == PowerCurve.FLICKER_OFF -> keyframes(DisplayConfigCore.FLICKER_OFF, elapsedMs)
            else -> 1f - eased(elapsedMs.toFloat() / duration)
        }
    }

    private fun keyframes(keys: List<Pair<Long, Float>>, ms: Long): Float {
        val next = keys.indexOfFirst { it.first >= ms }
        if (next <= 0) return if (next == 0) keys[0].second else keys.last().second
        val (t0, l0) = keys[next - 1]
        val (t1, l1) = keys[next]
        return l0 + (l1 - l0) * (ms - t0).toFloat() / (t1 - t0)
    }

    private fun eased(t: Float): Float = t * t * (3f - 2f * t)
}
