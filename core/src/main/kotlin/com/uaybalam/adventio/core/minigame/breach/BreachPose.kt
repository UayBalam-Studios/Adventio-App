package com.uaybalam.adventio.core.minigame.breach

import com.uaybalam.adventio.core.config.BreachConfigCore
import com.uaybalam.adventio.core.minigame.MinigameResult
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

data class BreachPanelPose(
    val crack: Int,
    val hole: Float,
    val board: BreachBoardPose?,
    val falling: BreachBoardPose?,
    val axe: BreachAxePose?,
)

data class BreachBoardPose(
    val seq: Int,
    val tiltDeg: Float,
    val shift: Float,
    val dropM: Float,
    val nails: Int,
    val fallen: Float = 0f,
    val spin: Float = 0f,
)

data class BreachAxePose(val thrust: Float, val yawDeg: Float)

data class BreachBeaconPose(val severity: Int, val scaleM: Float, val opacity: Float)

data class BreachHammerPose(val target: BreachTarget, val swingDeg: Float)

data class BreachPose(
    val leafLDeg: Float,
    val leafRDeg: Float,
    val topBoltM: Float,
    val drawbarM: Float,
    val crankDeg: Float,
    val floorLM: Float,
    val floorLDeg: Float,
    val floorRM: Float,
    val floorRDeg: Float,
    val pins: Map<BreachTarget, Float>,
    val panels: Map<BreachTarget, BreachPanelPose>,
    val beacons: Map<BreachTarget, BreachBeaconPose>,
    val hammer: BreachHammerPose?,
)

object BreachPoses {
    fun of(
        state: BreachState,
        knock: BreachKnock,
    ): BreachPose {
        val t = state.timeS
        val jolt = jolt(state)
        val top = knocked(state, BreachTarget.TOP_BOLT, BreachConfigCore.BOLT_MOVE_S, ::easeOutCubic, ::easeOutCubic)
        val bar = knocked(state, BreachTarget.DRAWBAR, BreachConfigCore.DRAWBAR_MOVE_S, ::easeOutCubic, ::easeOutCubic)
        val floorL = knocked(state, BreachTarget.FLOOR_L, BreachConfigCore.FLOOR_MOVE_S, ::easeOutBack, ::easeInQuad)
        val floorR = knocked(state, BreachTarget.FLOOR_R, BreachConfigCore.FLOOR_MOVE_S, ::easeOutBack, ::easeInQuad)
        return BreachPose(
            leafLDeg = -max(-BreachConfigCore.JOLT_BACK_DEG, jolt),
            leafRDeg = max(-BreachConfigCore.JOLT_BACK_DEG, jolt),
            topBoltM = knock.topBoltM * top,
            drawbarM = knock.drawbarM * bar,
            crankDeg = knock.crankDeg * bar,
            floorLM = knock.floorM * floorL,
            floorLDeg = -knock.floorDeg * floorL,
            floorRM = knock.floorM * floorR,
            floorRDeg = knock.floorDeg * floorR,
            pins = BreachTarget.entries.filter { it.kind == BreachKind.HINGE }.associateWith { pin(state, it, knock) },
            panels = BreachTarget.PANELS.associateWith { panel(state, it, t) },
            beacons = beacons(state, t),
            hammer = state.held?.let { BreachHammerPose(it, BreachConfigCore.HAMMER_SWING_DEG * lift(state.strikePhase)) },
        )
    }

    private fun jolt(state: BreachState): Float {
        val dt = state.timeS - state.joltAtS
        if (!dt.isFinite() || dt < 0f) return 0f
        return state.joltAmp * exp(-BreachConfigCore.JOLT_DECAY * dt) * cos(BreachConfigCore.JOLT_FREQ * dt) * BreachConfigCore.JOLT_DEG
    }

    private fun knocked(
        state: BreachState,
        target: BreachTarget,
        seconds: Float,
        out: (Float) -> Float,
        back: (Float) -> Float,
    ): Float {
        val p = state.part(target)
        val to = if (p.level > 0) 1f else 0f
        val from = if (p.fromLevel > 0) 1f else 0f
        val k = progress(state.timeS - p.changedAtS, seconds)
        return from + (to - from) * (if (to > from) out(k) else back(k))
    }

    private fun pin(
        state: BreachState,
        target: BreachTarget,
        knock: BreachKnock,
    ): Float {
        val p = state.part(target)
        val rise = knock.pinRiseM
        val to = rise[p.level.coerceIn(0, rise.lastIndex)]
        val from = rise[p.fromLevel.coerceIn(0, rise.lastIndex)]
        val moved = from + (to - from) * easeOutCubic(progress(state.timeS - p.changedAtS, BreachConfigCore.PIN_MOVE_S))
        return if (target.drops) -moved else moved
    }

    private fun panel(
        state: BreachState,
        target: BreachTarget,
        t: Float,
    ): BreachPanelPose {
        val p = state.part(target)
        val breached = state.breachAt == target
        val board =
            if (p.boarded) {
                val dropped = easeInQuad(progress(t - p.boardAtS, BreachConfigCore.BOARD_DROP_S))
                val nails = (0 until BreachConfigCore.NAILS).count { t >= BreachGame.nailAtS(p.boardAtS, it) }
                boardPose(target, p.boardSeq, BreachConfigCore.BOARD_DROP_M * (1f - dropped), nails)
            } else {
                null
            }
        val sinceBreak = t - p.brokeAtS
        val falling =
            if (!p.boarded && p.boardSeq > 0 && sinceBreak >= 0f && sinceBreak < BreachConfigCore.BOARD_BREAK_S) {
                val pose = boardPose(target, p.boardSeq, 0f, BreachConfigCore.NAILS)
                pose.copy(fallen = sinceBreak / BreachConfigCore.BOARD_BREAK_S, spin = if (hash(target.ordinal, p.boardSeq, SALT_SPIN) < 0.5f) -1f else 1f)
            } else {
                null
            }
        val axe =
            if (p.level >= target.max || breached) {
                val phase = ((t - p.changedAtS) / BreachConfigCore.AXE_CYCLE_S + hash(target.ordinal, 0, SALT_AXE)).mod(1f)
                val yaw = if (hash(target.ordinal, 1, SALT_AXE) < 0.5f) -BreachConfigCore.AXE_YAW_DEG else BreachConfigCore.AXE_YAW_DEG
                BreachAxePose(thrust(phase), yaw)
            } else {
                null
            }
        return BreachPanelPose(
            crack = if (breached) BreachKind.PANEL.max else min(p.level, BreachKind.PANEL.max),
            hole = if (breached) BreachConfigCore.BREACH_HOLE_SCALE else if (p.level >= BreachKind.PANEL.max) 1f else 0f,
            board = board,
            falling = falling,
            axe = axe,
        )
    }

    private fun boardPose(
        target: BreachTarget,
        seq: Int,
        dropM: Float,
        nails: Int,
    ): BreachBoardPose =
        BreachBoardPose(
            seq = seq,
            tiltDeg = (hash(target.ordinal, seq, SALT_TILT) * 2f - 1f) * BreachConfigCore.BOARD_TILT_DEG,
            shift = (hash(target.ordinal, seq, SALT_SHIFT) * 2f - 1f) * BreachConfigCore.BOARD_SHIFT,
            dropM = dropM,
            nails = nails,
        )

    private fun beacons(
        state: BreachState,
        t: Float,
    ): Map<BreachTarget, BreachBeaconPose> {
        if (state.result == MinigameResult.WIN) return emptyMap()
        return BreachTarget.entries.mapNotNull { target ->
            val severity = state.severity(target)
            if (severity == 0) return@mapNotNull null
            val pulse = 0.5f + 0.5f * sin(t * pulseRate(severity))
            val size = if (target.kind == BreachKind.PANEL) BreachConfigCore.BEACON_PANEL_M else BreachConfigCore.BEACON_PART_M
            target to BreachBeaconPose(severity, size * (BEACON_SCALE_MIN + BEACON_SCALE_SPAN * pulse), BEACON_OPACITY_MIN + BEACON_OPACITY_SPAN * pulse)
        }.toMap()
    }

    fun pulseRate(severity: Int): Float = BreachConfigCore.BEACON_PULSE + BreachConfigCore.BEACON_PULSE_PER_SEVERITY * severity

    fun lift(phase: Float): Float {
        val p = phase.coerceIn(0f, 1f)
        val share = BreachConfigCore.HAMMER_LIFT_SHARE
        return if (p < share) easeOutCubic(p / share) else 1f - easeInQuad((p - share) / (1f - share))
    }

    fun thrust(phase: Float): Float =
        when {
            phase < AXE_OUT -> easeOutCubic(phase / AXE_OUT)
            phase < AXE_HOLD -> 1f
            phase < AXE_BACK -> 1f - easeInQuad((phase - AXE_HOLD) / (AXE_BACK - AXE_HOLD))
            else -> 0f
        }

    private fun progress(
        dt: Float,
        seconds: Float,
    ): Float = if (!dt.isFinite()) 1f else (dt / seconds).coerceIn(0f, 1f)

    private fun easeOutCubic(t: Float): Float = 1f - (1f - t).pow(3)

    private fun easeInQuad(t: Float): Float = t * t

    private fun easeOutBack(t: Float): Float {
        val c1 = 1.70158f
        val c3 = c1 + 1f
        return 1f + c3 * (t - 1f).pow(3) + c1 * (t - 1f).pow(2)
    }

    private fun hash(
        a: Int,
        b: Int,
        salt: Int,
    ): Float {
        var x = (a * 73_856_093) xor (b * 19_349_663) xor (salt * 83_492_791)
        x = (x xor (x ushr 13)) * 1_274_126_177
        x = x xor (x ushr 16)
        return (x and 0xFFFFFF) / 16_777_216f
    }

    private const val SALT_TILT = 1
    private const val SALT_SHIFT = 2
    private const val SALT_SPIN = 3
    private const val SALT_AXE = 4
    private const val AXE_OUT = 0.12f
    private const val AXE_HOLD = 0.3f
    private const val AXE_BACK = 0.6f
    private const val BEACON_SCALE_MIN = 0.9f
    private const val BEACON_SCALE_SPAN = 0.2f
    private const val BEACON_OPACITY_MIN = 0.35f
    private const val BEACON_OPACITY_SPAN = 0.35f
}
