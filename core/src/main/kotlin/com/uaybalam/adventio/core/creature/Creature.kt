package com.uaybalam.adventio.core.creature

import com.uaybalam.adventio.core.config.CreatureConfigCore
import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.content.StoryCreature
import com.uaybalam.adventio.core.props.RoomPlanner
import com.uaybalam.adventio.core.props.TheaterPose
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.core.run.RunPhase
import com.uaybalam.adventio.core.run.atBreach
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class CreatureAct {
    NONE,

    ROAM,

    BREATH,

    HOVER,

    FALL,

    DOWN,

    DIRECTED,
}

enum class MinigameCreature {
    NONE,
    RUNNING,
    FELLED,
    SURVIVED,
}

object CreatureMoments {
    fun act(
        phase: RunPhase,
        chosen: Collection<String>,
        creature: StoryCreature?,
        game: MinigameCreature = MinigameCreature.NONE,
    ): CreatureAct {
        if (creature == null || phase is RunPhase.Abandoned) return CreatureAct.NONE
        if (stage(phase) < arrivalStage(creature.arrives)) return CreatureAct.NONE
        if (CreatureConfigCore.AWAY_AT_BREACH && phase.atBreach) return CreatureAct.NONE
        when (game) {
            MinigameCreature.NONE -> Unit
            MinigameCreature.RUNNING -> if (phase is RunPhase.Choose) return CreatureAct.DIRECTED
            MinigameCreature.FELLED -> return if (phase is RunPhase.Choose) CreatureAct.FALL else CreatureAct.DOWN
            MinigameCreature.SURVIVED -> if (phase is RunPhase.Choose || phase is RunPhase.Flip) return CreatureAct.HOVER
        }
        val before = if (phase is RunPhase.Flip) chosen.filterNot { it == phase.optionId } else chosen
        val idle = if (before.any { it in creature.fallOn }) CreatureAct.DOWN else CreatureAct.ROAM
        return when (phase) {
            is RunPhase.Safe -> if (phase.optionId in creature.fallOn) CreatureAct.FALL else idle
            is RunPhase.Danger -> if (phase.optionId in creature.breatheOn) CreatureAct.BREATH else idle
            is RunPhase.Lost -> if (phase.optionId in creature.breatheOn) CreatureAct.HOVER else idle
            else -> idle
        }
    }

    private fun stage(phase: RunPhase): Int =
        when (phase) {
            is RunPhase.Prelude -> PRELUDE_STAGE
            is RunPhase.Epilogue, is RunPhase.Won -> Int.MAX_VALUE
            else -> phase.scene?.let { FIRST_SCENE_STAGE + it } ?: INTRO_STAGE
        }

    fun arrivalStage(arrives: String): Int =
        when (arrives) {
            ClipIds.INTRO -> INTRO_STAGE
            ClipIds.PRELUDE -> PRELUDE_STAGE
            else -> arrives.removePrefix(SCENE_PREFIX).toIntOrNull()?.let { FIRST_SCENE_STAGE + it - 1 } ?: INTRO_STAGE
        }

    private const val INTRO_STAGE = 0
    private const val PRELUDE_STAGE = 1
    private const val FIRST_SCENE_STAGE = 2
    private const val SCENE_PREFIX = "s"
}

data class CreatureState(val act: CreatureAct = CreatureAct.NONE, val paused: Boolean = false, val reduceMotion: Boolean = false) {
    val shown: CreatureAct
        get() =
            when {
                !reduceMotion || act == CreatureAct.NONE || act == CreatureAct.DIRECTED -> act
                act == CreatureAct.FALL || act == CreatureAct.DOWN -> CreatureAct.DOWN
                else -> CreatureAct.HOVER
            }

    val frozen: Boolean get() = paused || reduceMotion
}

sealed interface CreatureCommand {
    data class Show(val act: CreatureAct, val from: CreatureAct, val still: Boolean) : CreatureCommand

    data object Freeze : CreatureCommand

    data object Unfreeze : CreatureCommand
}

object CreatureControl {
    fun commands(
        from: CreatureState,
        to: CreatureState,
    ): List<CreatureCommand> =
        buildList {
            if (from.shown != to.shown) add(CreatureCommand.Show(to.shown, from.shown, to.reduceMotion))
            if (!from.frozen && to.frozen) add(CreatureCommand.Freeze)
            if (from.frozen && !to.frozen) add(CreatureCommand.Unfreeze)
        }
}

@Serializable
data class CreatureInfo(
    val fps: Int,
    val clips: List<CreatureClip>,
    val roam: RoamTrack,
    val fall: CreatureFall,
    val breath: CreatureBreath,
) {
    fun clip(name: String): CreatureClip? = clips.firstOrNull { it.name == name }
}

@Serializable
data class CreatureClip(val name: String, val frames: Int, val seconds: Float, val loop: Boolean)

@Serializable
data class CreatureFall(val dropStartS: Float, val impactS: Float, val restingHeightM: Float)

@Serializable
data class CreatureBreath(
    val fireStartS: Float,
    val fireFullS: Float,
    val fireFadeS: Float,
    val fireGoneS: Float,
    val fireLengthM: Float,
    val mouthAtFireM: List<Float>,
    val aim: List<Float>,
)

enum class FireWindow {
    STREAM,
    FLARE,
    ;

    fun endS(breath: CreatureBreath): Float =
        when (this) {
            STREAM -> breath.fireFadeS
            FLARE -> minOf(breath.fireFadeS, breath.fireFullS + CreatureConfigCore.FLARE_TAIL_S)
        }

    fun burning(
        breath: CreatureBreath,
        t: Float,
    ): Boolean = burning(breath, t, t)

    fun burning(
        breath: CreatureBreath,
        from: Float,
        to: Float,
    ): Boolean = to >= breath.fireStartS && minOf(from, to) < endS(breath)
}

data class RoamSample(val position: Vec3, val yawDeg: Float)

@Serializable
data class RoamTrack(val samples: List<List<Float>>) {
    val seconds: Float get() = samples.last()[T]

    fun at(t: Float): RoamSample {
        val loop = seconds
        val time = ((t % loop) + loop) % loop
        val i = samples.indexOfLast { it[T] <= time }.coerceIn(0, samples.size - 2)
        val a = samples[i]
        val b = samples[i + 1]
        val u = ((time - a[T]) / (b[T] - a[T])).coerceIn(0f, 1f)
        fun lerp(k: Int) = a[k] + (b[k] - a[k]) * u
        return RoamSample(Vec3(lerp(X), lerp(Y), lerp(Z)), CreatureStaging.normalizedYaw(lerp(YAW)))
    }

    private companion object {
        const val T = 0
        const val X = 1
        const val Y = 2
        const val Z = 3
        const val YAW = 4
    }
}

object CreatureCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun info(text: String): CreatureInfo = json.decodeFromString(CreatureInfo.serializer(), text)
}

data class CreaturePlace(val position: Vec3, val yawDeg: Float)

object CreatureStaging {
    fun lift(pose: TheaterPose): Float = (pose.center.y - CreatureConfigCore.PATH_WINDOW_HEIGHT_M).coerceIn(0f, CreatureConfigCore.MAX_LIFT_M)

    fun toStage(
        pose: TheaterPose,
        point: Vec3,
        lifted: Boolean = true,
    ): Vec3 {
        val up = point.y + if (lifted) lift(pose) else 0f
        return Vec3(
            pose.center.x + pose.right.x * point.x + pose.facing.x * point.z,
            up,
            pose.center.z + pose.right.z * point.x + pose.facing.z * point.z,
        )
    }

    fun roamHolder(pose: TheaterPose): CreaturePlace = CreaturePlace(toStage(pose, Vec3.ZERO), RoomPlanner.yawDeg(pose))

    fun onPath(
        pose: TheaterPose,
        sample: RoamSample,
    ): CreaturePlace = CreaturePlace(toStage(pose, sample.position), normalizedYaw(RoomPlanner.yawDeg(pose) + sample.yawDeg))

    fun breath(
        pose: TheaterPose,
        breath: CreatureBreath,
        user: Vec3 = Vec3.ZERO,
    ): CreaturePlace {
        val eye = Vec3(user.x, pose.center.y, user.z)
        val toScreen = Vec3(-pose.facing.x, 0f, -pose.facing.z)
        val side = turn(toScreen, CreatureConfigCore.BREATH_SIDE_DEG)
        val yaw = yawOf(Vec3(-side.x, 0f, -side.z))
        val mouth = vec(breath.mouthAtFireM)
        val aim = vec(breath.aim)
        val reach = turn(Vec3(mouth.x + aim.x * CreatureConfigCore.BREATH_REACH_M, mouth.y + aim.y * CreatureConfigCore.BREATH_REACH_M, mouth.z + aim.z * CreatureConfigCore.BREATH_REACH_M), yaw)
        return CreaturePlace(Vec3(eye.x - reach.x, eye.y - reach.y, eye.z - reach.z), yaw)
    }

    fun fireTurn(aim: List<Float>): List<Float> {
        val length = sqrt(aim[0] * aim[0] + aim[1] * aim[1] + aim[2] * aim[2])
        if (length < 1e-6f) return listOf(0f, 0f, 0f, 1f)
        val (x, y, z) = aim.map { it / length }
        val ax = -y
        val ay = x
        val across = sqrt(ax * ax + ay * ay)
        if (across < 1e-6f) return if (z > 0f) listOf(0f, 0f, 0f, 1f) else listOf(0f, 1f, 0f, 0f)
        val half = acos(z.coerceIn(-1f, 1f)) / 2f
        val s = sin(half) / across
        return listOf(ax * s, ay * s, 0f, cos(half))
    }

    fun aimToward(
        place: CreaturePlace,
        breath: CreatureBreath,
        target: Vec3,
    ): List<Float> {
        val mouth = turn(vec(breath.mouthAtFireM), place.yawDeg)
        val toTarget = Vec3(target.x - place.position.x - mouth.x, target.y - place.position.y - mouth.y, target.z - place.position.z - mouth.z)
        val local = turn(toTarget, -place.yawDeg)
        return listOf(local.x, local.y, local.z)
    }

    fun perch(pose: TheaterPose): CreaturePlace =
        CreaturePlace(
            toStage(pose, Vec3(CreatureConfigCore.PERCH_X_M, CreatureConfigCore.PERCH_Y_M, CreatureConfigCore.PERCH_Z_M)),
            normalizedYaw(RoomPlanner.yawDeg(pose) + CreatureConfigCore.PERCH_YAW_DEG),
        )

    fun down(
        pose: TheaterPose,
        fall: CreatureFall,
    ): CreaturePlace =
        CreaturePlace(
            toStage(pose, Vec3(CreatureConfigCore.DOWN_X_M, fall.restingHeightM, CreatureConfigCore.DOWN_Z_M), lifted = false),
            normalizedYaw(RoomPlanner.yawDeg(pose) + CreatureConfigCore.DOWN_YAW_DEG),
        )

    fun landing(
        from: CreaturePlace,
        fall: CreatureFall,
    ): CreaturePlace = CreaturePlace(Vec3(from.position.x, fall.restingHeightM, from.position.z), from.yawDeg)

    fun turn(
        v: Vec3,
        deg: Float,
    ): Vec3 {
        val r = Math.toRadians(deg.toDouble())
        val c = cos(r).toFloat()
        val s = sin(r).toFloat()
        return Vec3(v.x * c + v.z * s, v.y, -v.x * s + v.z * c)
    }

    fun yawOf(direction: Vec3): Float = Math.toDegrees(atan2(direction.x.toDouble(), direction.z.toDouble())).toFloat()

    fun normalizedYaw(deg: Float): Float {
        val d = deg % 360f
        return when {
            d > 180f -> d - 360f
            d <= -180f -> d + 360f
            else -> d
        }
    }

    private fun vec(values: List<Float>): Vec3 = Vec3(values[0], values[1], values[2])
}
