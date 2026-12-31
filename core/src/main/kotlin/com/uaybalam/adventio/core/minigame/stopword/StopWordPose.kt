package com.uaybalam.adventio.core.minigame.stopword

import com.uaybalam.adventio.core.config.StopWordConfigCore
import com.uaybalam.adventio.core.minigame.MinigameResult
import com.uaybalam.adventio.core.minigame.gate.Ease
import com.uaybalam.adventio.core.minigame.gate.Quat4
import com.uaybalam.adventio.core.minigame.length
import com.uaybalam.adventio.core.minigame.minus
import com.uaybalam.adventio.core.minigame.normalizedOr
import com.uaybalam.adventio.core.minigame.plus
import com.uaybalam.adventio.core.minigame.times
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.core.run.Rng
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class StopWordLamp { LIVE, SAFE, DARK }

data class CablePiece(val at: Vec3, val turn: Quat4)

data class CablePose(val rise: Float, val lunge: Float, val points: List<Vec3>, val head: CablePiece, val links: List<CablePiece>)

data class ShardPose(val offset: Vec3, val turn: Quat4, val opacity: Float)

data class StopWordPose(
    val eyeOpen: Float,
    val leverDeg: Float,
    val lamp: StopWordLamp,
    val alarm: Boolean,
    val beacon: Float,
    val power: Float,
    val breakup: Int?,
    val paneWhole: Boolean,
    val sinceBreakS: Float?,
    val cables: List<CablePose>,
)

object StopWordPoses {
    fun of(
        state: StopWordState,
        setup: StopWordSetup,
    ): StopWordPose {
        val armed = state.phase == StopWordPhase.GLASS || state.phase == StopWordPhase.LEVER
        val slam = state.endedAtS?.takeIf { state.result == MinigameResult.WIN }
        val sinceSlam = slam?.let { state.timeS - it }
        return StopWordPose(
            eyeOpen = eyeOpen(state),
            leverDeg = state.leverDeg,
            lamp =
                when {
                    slam != null -> StopWordLamp.DARK
                    state.live || state.result == MinigameResult.LOSE -> StopWordLamp.LIVE
                    else -> StopWordLamp.SAFE
                },
            alarm = armed,
            beacon = if (armed) beacon(state.timeS) else 0f,
            power = sinceSlam?.let(::power) ?: 1f,
            breakup = sinceSlam?.let { (it / StopWordConfigCore.BREAKUP_STEP_S).toInt() },
            paneWhole = state.brokeAtS == null,
            sinceBreakS = state.brokeAtS?.let { state.timeS - it },
            cables = (0 until StopWordConfigCore.CABLES).map { cable(state, it, setup) },
        )
    }

    fun beacon(timeS: Float): Float = 0.5f + 0.5f * sin(timeS * StopWordConfigCore.BEACON_HZ * 2f * PI.toFloat())

    fun power(sinceS: Float): Float = StopWordConfigCore.SLAM_POWER.last { it.first <= max(0f, sinceS) }.second

    private fun eyeOpen(state: StopWordState): Float {
        val rest = StopWordConfigCore.EYE_REST
        val wide = { wrong: Int -> rest + (StopWordConfigCore.EYE_FULL - rest) * wrong / state.rules.tries }
        val stopped = state.spoken.lastOrNull()?.takeIf { it.word == state.board.stop }
        val (from, to, at) =
            when {
                stopped != null -> Triple(wide(state.wrong.size), StopWordConfigCore.EYE_STOPPED, stopped.atS)
                state.wrong.isNotEmpty() -> Triple(wide(state.wrong.size - 1), wide(state.wrong.size), state.wrong.last().atS)
                else -> return rest
            }
        return from + (to - from) * Ease.inOutSine(((state.timeS - at) / StopWordConfigCore.EYE_MOVE_S).coerceIn(0f, 1f))
    }

    private fun cable(
        state: StopWordState,
        index: Int,
        setup: StopWordSetup,
    ): CablePose {
        val raised = state.wrong.getOrNull(StopWordClues.raisedBy(index, state.rules.tries) - 1)?.atS
        val stopped = state.spoken.lastOrNull()?.takeIf { it.word == state.board.stop }?.atS
        val up = raised?.let { Ease.inOutSine(((state.timeS - it) / StopWordConfigCore.CABLE_RISE_S).coerceIn(0f, 1f)) } ?: 0f
        val down = stopped?.let { Ease.inOutSine(((state.timeS - it) / StopWordConfigCore.CABLE_SINK_S).coerceIn(0f, 1f)) } ?: 0f
        val lost = state.endedAtS?.takeIf { state.result == MinigameResult.LOSE }
        val lunge = lost?.let { Ease.inCubic(((state.timeS - it - StopWordConfigCore.LUNGE_AFTER_S) / StopWordConfigCore.LUNGE_S).coerceIn(0f, 1f)) } ?: 0f
        val rise = if (lost == null) up * (1f - down) else max(up, Ease.inOutSine(((state.timeS - lost) / StopWordConfigCore.LUNGE_AFTER_S).coerceIn(0f, 1f)))
        return Cables.pose(index, rise, lunge, state.timeS, setup.eye)
    }
}

object Cables {
    private val SOCKET_X = listOf(-0.49f, 0.49f, -0.37f, 0.37f)
    private const val SOCKET_Y = 0.585f
    private const val SOCKET_Z = -0.03f

    private const val FIRST_PIECE = 0.25f

    fun pose(
        index: Int,
        rise: Float,
        lunge: Float,
        timeS: Float,
        eye: Vec3,
    ): CablePose = if (rise == 0f && lunge == 0f) lying[index] else strung(index, rise, lunge, timeS, eye)

    private val lying: List<CablePose> by lazy { SOCKET_X.indices.map { strung(it, 0f, 0f, 0f, Vec3.ZERO) } }

    private fun strung(
        index: Int,
        rise: Float,
        lunge: Float,
        timeS: Float,
        eye: Vec3,
    ): CablePose {
        val points = points(index, rise, lunge, timeS, eye)
        val curve = CableCurve(points)
        val end = (curve.lengthM - StopWordConfigCore.CABLE_HEAD_BACK_M).coerceAtLeast(0f)
        val links = mutableListOf<CablePiece>()
        for (k in 1..StopWordConfigCore.CABLE_LINKS) {
            val s = end - StopWordConfigCore.LINK_PITCH_M * (k - FIRST_PIECE)
            if (s < 0f) break
            links += curve.piece(s)
        }
        return CablePose(rise, lunge, points, curve.piece(end), links)
    }

    fun points(
        index: Int,
        rise: Float,
        lunge: Float,
        timeS: Float,
        eye: Vec3,
    ): List<Vec3> {
        val x = SOCKET_X[index]
        val s = if (x < 0f) -1f else 1f
        val inner = index / 2
        val phase = index * StopWordConfigCore.SWAY_PHASE
        val sway = sin(timeS * StopWordConfigCore.SWAY_RATE + phase) * StopWordConfigCore.SWAY_M * rise
        val bob = sin(timeS * StopWordConfigCore.BOB_RATE + phase * 2f) * StopWordConfigCore.BOB_M * rise
        val lying =
            listOf(
                Vec3(x, SOCKET_Y, SOCKET_Z),
                Vec3(x + s * 0.02f, 0.34f, 0.06f),
                Vec3(x + s * 0.10f, 0.05f, 0.14f),
                Vec3(x + s * 0.34f, 0.025f, 0.12f),
                Vec3(x + s * 0.60f, 0.030f, 0.06f),
            )
        val reared =
            listOf(
                Vec3(x, SOCKET_Y, SOCKET_Z),
                Vec3(x + s * 0.22f, 0.50f, 0.26f),
                Vec3(s * (1.04f - 0.02f * inner) + sway, 0.77f, 0.10f + 0.04f * inner),
                Vec3(s * (0.97f - 0.04f * inner) + sway * 1.6f, 1.10f - 0.16f * inner + bob, -0.18f + 0.12f * inner),
                Vec3(s * (0.82f - 0.02f * inner) + sway * 2f, 1.23f - 0.26f * inner + bob * 1.6f, -0.14f + 0.10f * inner),
            )
        val at = lying.indices.map { lying[it] + (reared[it] - lying[it]) * rise }.toMutableList()
        val over = StopWordConfigCore.CABLE_UNCOIL_M * 4f * rise * (1f - rise)
        at[4] = at[4] + Vec3(0f, over, over)
        if (lunge > 0f) {
            val away = (reared[4] - eye).normalizedOr(Vec3(0f, 0f, -1f))
            val reach = eye + away * StopWordConfigCore.LUNGE_STOP_M
            val struck =
                listOf(
                    at[0],
                    Vec3(x + s * 0.18f, 0.60f, 0.12f),
                    Vec3(s * 0.75f, SOCKET_Y + (reach.y - SOCKET_Y) * 0.6f, 0.15f),
                    reach + away * 0.16f,
                    reach,
                )
            for (i in at.indices) at[i] = at[i] + (struck[i] - at[i]) * lunge
        }
        return at
    }
}

class CableCurve(private val points: List<Vec3>) {
    private val steps = StopWordConfigCore.CABLE_STEPS
    private val samples: List<Vec3> = (0..steps).map { at(it / steps.toFloat()) }
    private val lengths: List<Float> = samples.zipWithNext { a, b -> (b - a).length() }.runningFold(0f) { sum, l -> sum + l }
    val lengthM: Float get() = lengths.last()

    fun piece(s: Float): CablePiece {
        val i = (lengths.indexOfFirst { it >= s }.takeIf { it > 0 } ?: 1) - 1
        val span = (lengths[i + 1] - lengths[i]).coerceAtLeast(MIN_LENGTH)
        val u = ((s - lengths[i]) / span).coerceIn(0f, 1f)
        return CablePiece(samples[i] + (samples[i + 1] - samples[i]) * u, turnTo(direction(i, u)))
    }

    private fun direction(
        i: Int,
        u: Float,
    ): Vec3 {
        fun at(k: Int) = samples[k.coerceIn(0, steps - 1) + 1] - samples[k.coerceIn(0, steps - 1)]
        val here = at(i).normalizedOr(UP)
        val other = (if (u < 0.5f) at(i - 1) else at(i + 1)).normalizedOr(here)
        val blend = abs(u - 0.5f)
        return (here * (1f - blend) + other * blend).normalizedOr(here)
    }

    private fun at(t: Float): Vec3 {
        val spans = points.size - 1
        val p = min(t * spans, spans - MIN_LENGTH)
        val i = p.toInt()
        val u = p - i
        val p1 = points[i]
        val p2 = points[i + 1]
        val p0 = points.getOrNull(i - 1) ?: (p1 * 2f - p2)
        val p3 = points.getOrNull(i + 2) ?: (p2 * 2f - p1)
        val d1 = sqrt((p2 - p1).length()).coerceAtLeast(MIN_LENGTH)
        val d0 = sqrt((p1 - p0).length()).takeIf { it > MIN_LENGTH } ?: d1
        val d2 = sqrt((p3 - p2).length()).takeIf { it > MIN_LENGTH } ?: d1

        fun axis(
            a: Float,
            b: Float,
            c: Float,
            d: Float,
        ): Float {
            val t1 = ((b - a) / d0 - (c - a) / (d0 + d1) + (c - b) / d1) * d1
            val t2 = ((c - b) / d1 - (d - b) / (d1 + d2) + (d - c) / d2) * d1
            return b + t1 * u + (-3f * b + 3f * c - 2f * t1 - t2) * u.pow(2) + (2f * b - 2f * c + t1 + t2) * u.pow(3)
        }
        return Vec3(axis(p0.x, p1.x, p2.x, p3.x), axis(p0.y, p1.y, p2.y, p3.y), axis(p0.z, p1.z, p2.z, p3.z))
    }

    companion object {
        private const val MIN_LENGTH = 1e-5f
        private val UP = Vec3(0f, 1f, 0f)

        fun turnTo(d: Vec3): Quat4 {
            val w = 1f + d.y
            if (w < MIN_LENGTH) return Quat4(1f, 0f, 0f, 0f)
            val l = sqrt(d.z * d.z + d.x * d.x + w * w)
            return Quat4(d.z / l, 0f, -d.x / l, w / l)
        }
    }
}

object Shards {
    fun pose(
        index: Int,
        home: Vec3,
        strike: Vec3,
        sinceS: Float,
    ): ShardPose {
        val rng = Rng.seeded(index.toLong() * SPREAD + 1L)

        fun spread() = (rng.nextDouble() * 2.0 - 1.0).toFloat()
        val vx = (home.x - strike.x) * StopWordConfigCore.SHARD_OUT + spread() * 0.2f
        val vy = (home.y - strike.y) * StopWordConfigCore.SHARD_OUT * 0.9f + StopWordConfigCore.SHARD_UP_M_S + spread() * 0.2f
        val forward = StopWordConfigCore.SHARD_FORWARD_M_S + StopWordConfigCore.SHARD_BACK_M_S
        val vz = -StopWordConfigCore.SHARD_BACK_M_S + (spread() * 0.5f + 0.5f) * forward
        val fall = home.y - StopWordConfigCore.SHARD_FLOOR_M
        val g = StopWordConfigCore.SHARD_GRAVITY
        val land = (vy + sqrt((vy * vy + 2f * g * fall).coerceAtLeast(0f))) / g
        val t = min(sinceS.coerceAtLeast(0f), land)
        val axis = Vec3(spread(), spread(), spread()).normalizedOr(Vec3(1f, 0f, 0f))
        val turn = Quat4.axisAngle(axis.x, axis.y, axis.z, StopWordConfigCore.SHARD_SPIN_DEG_S * (0.4f + 0.6f * abs(spread())) * t)
        val left = StopWordConfigCore.SHARD_SHOW_S - sinceS
        return ShardPose(Vec3(vx * t, vy * t - g * t * t / 2f, vz * t), turn, (left / StopWordConfigCore.SHARD_FADE_S).coerceIn(0f, 1f))
    }

    private const val SPREAD = 0x9E37L
}
