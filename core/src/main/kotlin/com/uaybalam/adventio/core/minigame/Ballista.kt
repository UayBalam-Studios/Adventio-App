package com.uaybalam.adventio.core.minigame

import com.uaybalam.adventio.core.config.BallistaConfigCore
import com.uaybalam.adventio.core.creature.CreatureStaging
import com.uaybalam.adventio.core.props.TheaterPose
import com.uaybalam.adventio.core.props.Vec3
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

data class Aim(val yawDeg: Float, val pitchDeg: Float) {
    val direction: Vec3 get() = turn(Vec3(0f, 0f, -1f))

    fun turn(v: Vec3): Vec3 {
        val p = rad(pitchDeg)
        val w = rad(yawDeg)
        val y1 = v.y * cos(p) - v.z * sin(p)
        val z1 = v.y * sin(p) + v.z * cos(p)
        return Vec3(v.x * cos(w) - z1 * sin(w), y1, v.x * sin(w) + z1 * cos(w))
    }

    fun clamped(): Aim =
        Aim(
            yawDeg.coerceIn(-BallistaConfigCore.YAW_LIMIT_DEG, BallistaConfigCore.YAW_LIMIT_DEG),
            pitchDeg.coerceIn(BallistaConfigCore.PITCH_MIN_DEG, BallistaConfigCore.PITCH_MAX_DEG),
        )

    val withinLimits: Boolean get() = this == clamped()

    companion object {
        val REST = Aim(0f, BallistaConfigCore.PITCH_REST_DEG)
    }
}

object Tiller {
    fun swing(
        aim: Aim,
        dxM: Float,
        dyM: Float,
        rig: BallistaRig = BallistaRig.DEFAULT,
    ): Aim {
        val sign = if (BallistaConfigCore.TILLER_INVERTED) -1f else 1f
        val gain = BallistaConfigCore.TILLER_GAIN / rig.handleBackM
        return Aim(aim.yawDeg + sign * deg(dxM * gain), aim.pitchDeg + sign * deg(dyM * gain)).clamped()
    }
}

data class Crank(val turns: Float = 0f) {
    val cocked: Boolean get() = turns >= BallistaConfigCore.TURNS_TO_COCK
    val clicks: Int get() = floor(turns * BallistaConfigCore.CLICKS_PER_TURN + CLICK_EPSILON).toInt()

    val draw: Float get() = (turns / BallistaConfigCore.TURNS_TO_COCK).coerceIn(0f, 1f)

    fun wind(byTurns: Float): Crank = if (byTurns <= 0f) this else Crank((turns + byTurns).coerceAtMost(BallistaConfigCore.TURNS_TO_COCK))

    private companion object {
        const val CLICK_EPSILON = 1e-4f
    }
}

data class BallistaRig(val pivotHeightM: Float, val muzzle: Vec3, val handleBackM: Float) {
    val pivot: Vec3 get() = Vec3(0f, pivotHeightM, 0f)

    fun muzzleAt(aim: Aim): Vec3 = pivot + aim.turn(muzzle)

    companion object {
        val DEFAULT =
            BallistaRig(
                BallistaConfigCore.PIVOT_HEIGHT_M,
                Vec3(0f, BallistaConfigCore.MUZZLE_UP_M, -BallistaConfigCore.MUZZLE_FORWARD_M),
                BallistaConfigCore.HANDLE_BACK_M,
            )
    }
}

@Serializable
data class BallistaInfo(
    val scale: Float,
    val hingeHeightM: Float,
    val restPitchDeg: Float,
    val muzzleGroove: List<Float>,
    val handleBackM: Float,
    val carriage: Map<String, List<Float>>,
    val grips: Map<String, List<Float>>,
    val rearSupport: BallistaRearSupport,
    val boltLengthM: Float,
    val nodes: BallistaNodes,
    val footprint: BallistaFootprint? = null,
) {
    val rig: BallistaRig get() = BallistaRig(hingeHeightM, vec(muzzleGroove), handleBackM)

    fun point(name: String): Vec3? = carriage[name]?.let(::vec)

    fun grip(name: String): Vec3? = grips[name]?.let(::vec)

    private fun vec(v: List<Float>): Vec3 = Vec3(v[0], v[1], v[2])
}

@Serializable
data class BallistaRearSupport(val origin: List<Float>, val restHeightM: Float)

@Serializable
data class BallistaNodes(val yaw: String, val pitch: String, val windlass: String, val drum: String, val rearSupport: String, val levers: List<String>)

@Serializable
data class BallistaFootprint(val pitchDeg: List<Float>, val points: List<List<Float>>)

object BallistaCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun info(text: String): BallistaInfo = json.decodeFromString(BallistaInfo.serializer(), text)
}

data class Bolt(
    val id: Int,
    val start: Vec3,
    val velocity: Vec3,
    val legAtS: Float,
    val firedAtS: Float,
    val spent: Boolean = false,
    val nearestHeadM: Float = Float.POSITIVE_INFINITY,
) {
    fun at(timeS: Float): Vec3 = Flight.at(start, velocity, timeS - legAtS)

    fun velocityAt(timeS: Float): Vec3 = Flight.velocityAt(velocity, timeS - legAtS)
}

object TriggerPull {
    fun angleDeg(sinceS: Float): Float {
        val pull = BallistaConfigCore.TRIGGER_PULL_S
        val back = BallistaConfigCore.TRIGGER_RETURN_S
        return when {
            sinceS <= 0f || sinceS >= pull + back -> 0f
            sinceS < pull -> BallistaConfigCore.TRIGGER_PULL_DEG * sinceS / pull
            else -> {
                val u = (sinceS - pull) / back
                BallistaConfigCore.TRIGGER_PULL_DEG * (1f - u * u * (3f - 2f * u))
            }
        }
    }
}

object Flight {
    fun at(
        start: Vec3,
        velocity: Vec3,
        t: Float,
    ): Vec3 = Vec3(start.x + velocity.x * t, start.y + velocity.y * t - 0.5f * BallistaConfigCore.GRAVITY_MPS2 * t * t, start.z + velocity.z * t)

    fun velocityAt(
        velocity: Vec3,
        t: Float,
    ): Vec3 = Vec3(velocity.x, velocity.y - BallistaConfigCore.GRAVITY_MPS2 * t, velocity.z)

    fun landS(
        start: Vec3,
        velocity: Vec3,
    ): Float {
        val g = BallistaConfigCore.GRAVITY_MPS2
        return (velocity.y + sqrt(velocity.y * velocity.y + 2f * g * start.y.coerceAtLeast(0f))) / g
    }

    fun pitchFor(
        across: Float,
        up: Float,
        speed: Float = BallistaConfigCore.BOLT_SPEED_MPS,
    ): Float? {
        val g = BallistaConfigCore.GRAVITY_MPS2
        val v2 = speed * speed
        val disc = v2 * v2 - g * (g * across * across + 2f * up * v2)
        if (disc < 0f || across <= 0f) return null
        return deg(atan((v2 - sqrt(disc)) / (g * across)))
    }

    fun upright(dir: Vec3): List<Float> {
        val length = sqrt(dir.dot(dir))
        if (length < 1e-6f) return listOf(0f, 0f, 0f, 1f)
        val d = dir * (1f / length)
        val yaw = atan2(d.x, d.z)
        val pitch = -asin(d.y.coerceIn(-1f, 1f))
        val cy = cos(yaw / 2f)
        val sy = sin(yaw / 2f)
        val cp = cos(pitch / 2f)
        val sp = sin(pitch / 2f)
        return listOf(cy * sp, sy * cp, -sy * sp, cy * cp)
    }

    fun closest(
        a: Vec3,
        b: Vec3,
        center: Vec3,
    ): Vec3 {
        val ab = b - a
        val len2 = ab.dot(ab)
        val u = if (len2 < 1e-12f) 0f else ((center - a).dot(ab) / len2).coerceIn(0f, 1f)
        return a + ab * u
    }
}

data class RangePlacement(val origin: Vec3, val right: Vec3, val back: Vec3, val eye: Vec3, val head: String) {
    fun toStage(p: Vec3): Vec3 = Vec3(origin.x + right.x * p.x + back.x * p.z, origin.y + p.y, origin.z + right.z * p.x + back.z * p.z)

    fun yawToStage(yawDeg: Float): Float = CreatureStaging.normalizedYaw(yawDeg + CreatureStaging.yawOf(back))
}

object BallistaStaging {
    const val HEAD_HMD = "hmd"
    const val HEAD_ORIGIN = "origin"

    const val LEFT = 0
    const val MIDDLE = 1
    const val RIGHT = 2
    const val SPOTS = 3

    fun place(
        window: TheaterPose,
        head: Vec3?,
    ): RangePlacement {
        val eye = head ?: Vec3(0f, BallistaConfigCore.FALLBACK_EYE_HEIGHT_M, 0f)
        val toWindow = Vec3(window.center.x - eye.x, 0f, window.center.z - eye.z)
        val distance = toWindow.length()
        val downrange =
            if (distance >= BallistaConfigCore.MIN_WINDOW_DISTANCE_M) toWindow * (1f / distance) else Vec3(-window.facing.x, 0f, -window.facing.z).normalizedOr(Vec3(0f, 0f, -1f))
        val back = downrange * -1f
        val right = Vec3(-downrange.z, 0f, downrange.x)
        val origin = Vec3(eye.x + downrange.x * BallistaConfigCore.AHEAD_M, 0f, eye.z + downrange.z * BallistaConfigCore.AHEAD_M)
        return RangePlacement(origin, right, back, Vec3(0f, eye.y, BallistaConfigCore.AHEAD_M), if (head != null) HEAD_HMD else HEAD_ORIGIN)
    }

    fun spot(index: Int): Vec3 {
        val azimuth = rad((index - MIDDLE) * BallistaConfigCore.SPOT_AZIMUTH_DEG)
        val height = BallistaConfigCore.SPOT_HEIGHT_M + if (index == MIDDLE) BallistaConfigCore.MIDDLE_LIFT_M else 0f
        return Vec3(BallistaConfigCore.SPOT_DISTANCE_M * sin(azimuth), height, -BallistaConfigCore.SPOT_DISTANCE_M * cos(azimuth))
    }

    fun facing(
        from: Vec3,
        eye: Vec3,
    ): Float = CreatureStaging.yawOf(Vec3(eye.x - from.x, 0f, eye.z - from.z))

    val rack: Vec3 = Vec3(BallistaConfigCore.RACK_X_M, 0f, BallistaConfigCore.RACK_Z_M)

    fun rackYawDeg(eye: Vec3): Float = facing(rack, eye)

    fun burstTurn(
        eye: Vec3,
        at: Vec3,
    ): List<Float> = Flight.upright(at - eye)

    fun spotName(index: Int): String =
        when (index) {
            LEFT -> "left"
            MIDDLE -> "middle"
            RIGHT -> "right"
            else -> "spot$index"
        }
}

internal operator fun Vec3.plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)

internal operator fun Vec3.minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)

internal operator fun Vec3.times(k: Float) = Vec3(x * k, y * k, z * k)

internal fun Vec3.dot(o: Vec3) = x * o.x + y * o.y + z * o.z

internal fun Vec3.length() = sqrt(dot(this))

internal fun Vec3.normalizedOr(fallback: Vec3): Vec3 = length().let { if (it < 1e-6f) fallback else this * (1f / it) }

internal fun lerp(
    a: Vec3,
    b: Vec3,
    u: Float,
): Vec3 = a + (b - a) * u

internal fun rad(deg: Float): Float = Math.toRadians(deg.toDouble()).toFloat()

internal fun deg(rad: Float): Float = Math.toDegrees(rad.toDouble()).toFloat()

internal fun aimYawOf(d: Vec3): Float = deg(atan2(d.x, -d.z))
