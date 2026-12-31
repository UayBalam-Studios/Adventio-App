package com.uaybalam.adventio.core.minigame

import com.uaybalam.adventio.core.config.BallistaConfigCore
import com.uaybalam.adventio.core.creature.CreatureInfo
import com.uaybalam.adventio.core.creature.CreatureStaging
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.core.run.Rng
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

enum class RukulMove { HOVER, GLIDE, BREATH, FELLED }

object RukulClips {
    const val HOVER = "hover"
    const val GLIDE = "glide"
    const val BREATH = "breath"
    const val FALL = "fall"
}

data class RukulTiming(val fireS: Float, val clipS: Float, val mouth: Vec3) {
    companion object {
        val DEFAULT =
            RukulTiming(
                BallistaConfigCore.BREATH_FIRE_S,
                BallistaConfigCore.BREATH_CLIP_S,
                Vec3(BallistaConfigCore.MOUTH_X_M, BallistaConfigCore.MOUTH_Y_M, BallistaConfigCore.MOUTH_Z_M),
            )

        fun of(info: CreatureInfo): RukulTiming =
            RukulTiming(
                fireS = info.breath.fireFullS,
                clipS = info.clip(RukulClips.BREATH)?.seconds ?: BallistaConfigCore.BREATH_CLIP_S,
                mouth = info.breath.mouthAtFireM.let { Vec3(it[0], it[1], it[2]) },
            )
    }
}

enum class HitPart { HEAD, CHEST }

data class HitSphere(val part: HitPart, val center: Vec3, val radius: Float)

@Serializable
data class HitClip(
    val seconds: Float,
    val loop: Boolean,
    val headRadiusM: Float,
    val chestRadiusM: Float,
    val lowestM: Float = 0f,
    val head: List<List<Float>>,
    val chest: List<List<Float>>,
) {
    fun center(
        part: HitPart,
        t: Float,
        fps: Float,
    ): Vec3 {
        val points = if (part == HitPart.HEAD) head else chest
        val last = points.size - 1
        if (last <= 0) return vec(points.first())
        val frame = t * fps
        val f = if (loop) ((frame % last) + last) % last else frame.coerceIn(0f, last.toFloat())
        val i = floor(f).toInt().coerceIn(0, last - 1)
        return lerp(vec(points[i]), vec(points[i + 1]), f - i)
    }

    private fun vec(p: List<Float>) = Vec3(p[0], p[1], p[2])
}

@Serializable
data class HitTrack(val fps: Float, val clips: Map<String, HitClip>) {
    fun spheres(pose: RukulPose): List<HitSphere> {
        val clip = clips[pose.clip] ?: clips[RukulClips.HOVER] ?: clips.values.first()
        val head = clip.center(HitPart.HEAD, pose.clipS, fps)
        val chest = clip.center(HitPart.CHEST, pose.clipS, fps)
        return listOf(
            HitSphere(HitPart.HEAD, pose.position + CreatureStaging.turn(head, pose.yawDeg), clip.headRadiusM),
            HitSphere(HitPart.CHEST, pose.position + CreatureStaging.turn(chest, pose.yawDeg), clip.chestRadiusM),
        )
    }

    companion object {
        val DEFAULT =
            HitTrack(
                fps = 1f,
                clips =
                    mapOf(
                        RukulClips.HOVER to
                            HitClip(
                                seconds = 0f,
                                loop = true,
                                headRadiusM = BallistaConfigCore.HEAD_RADIUS_M,
                                chestRadiusM = BallistaConfigCore.CHEST_RADIUS_M,
                                head = listOf(listOf(BallistaConfigCore.HEAD_X_M, BallistaConfigCore.HEAD_Y_M, BallistaConfigCore.HEAD_Z_M)),
                                chest = listOf(listOf(BallistaConfigCore.CHEST_X_M, BallistaConfigCore.CHEST_Y_M, BallistaConfigCore.CHEST_Z_M)),
                            ),
                    ),
            )
    }
}

object HitTrackCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun track(text: String): HitTrack {
        val track = json.decodeFromString(HitTrack.serializer(), text)
        require(track.fps > 0f && track.clips.isNotEmpty()) { "no clips" }
        for ((name, clip) in track.clips) {
            require(clip.head.isNotEmpty() && clip.head.size == clip.chest.size) { "$name: head and chest frames differ" }
            require((clip.head + clip.chest).all { it.size == 3 }) { "$name: a point isn't x, y, z" }
            require(clip.headRadiusM > 0f && clip.chestRadiusM > 0f) { "$name: a radius isn't positive" }
        }
        return track
    }
}

data class RukulPose(val position: Vec3, val yawDeg: Float, val clip: String, val clipS: Float)

data class Rukul(
    val spot: Int = BallistaStaging.MIDDLE,
    val from: Int = BallistaStaging.MIDDLE,
    val move: RukulMove = RukulMove.HOVER,
    val sinceS: Float = 0f,
    val moveAtS: Float,
    val attackAtS: Float,
    val fired: Boolean = false,
    val felledAt: Vec3? = null,
    val held: Boolean = false,
)

data class Fireball(val id: Int, val from: Vec3, val to: Vec3, val launchedAtS: Float) {
    val burstAtS: Float get() = launchedAtS + BallistaConfigCore.FIREBALL_FLIGHT_S

    fun at(timeS: Float): Vec3 = lerp(from, to, ((timeS - launchedAtS) / BallistaConfigCore.FIREBALL_FLIGHT_S).coerceIn(0f, 1f))
}

object RukulBrain {
    fun start(rng: Rng): Rukul = Rukul(moveAtS = hoverS(rng), attackAtS = attackS(rng))

    fun pose(
        rukul: Rukul,
        timeS: Float,
        eye: Vec3,
    ): RukulPose {
        val since = (timeS - rukul.sinceS).coerceAtLeast(0f)
        val bob = Vec3(0f, BallistaConfigCore.BOB_M * sin(2f * PI.toFloat() * timeS / BallistaConfigCore.BOB_PERIOD_S), 0f)
        val (position, clip) =
            when (rukul.move) {
                RukulMove.HOVER -> BallistaStaging.spot(rukul.spot) + bob to RukulClips.HOVER
                RukulMove.BREATH -> BallistaStaging.spot(rukul.spot) + bob to RukulClips.BREATH
                RukulMove.GLIDE -> {
                    val u = smoothstep(since / BallistaConfigCore.GLIDE_S)
                    val arc = Vec3(0f, BallistaConfigCore.GLIDE_ARC_M * sin(PI.toFloat() * u), 0f)
                    lerp(BallistaStaging.spot(rukul.from), BallistaStaging.spot(rukul.spot), u) + arc + bob to RukulClips.GLIDE
                }
                RukulMove.FELLED -> (rukul.felledAt ?: BallistaStaging.spot(rukul.spot)) to RukulClips.FALL
            }
        return RukulPose(position, BallistaStaging.facing(position, eye), clip, since)
    }

    fun mouth(
        pose: RukulPose,
        timing: RukulTiming,
    ): Vec3 = pose.position + CreatureStaging.turn(timing.mouth, pose.yawDeg)

    fun hoverS(rng: Rng): Float = between(rng, BallistaConfigCore.HOVER_MIN_S, BallistaConfigCore.HOVER_MAX_S)

    fun attackS(rng: Rng): Float = between(rng, BallistaConfigCore.ATTACK_MIN_S, BallistaConfigCore.ATTACK_MAX_S)

    fun neighbour(
        spot: Int,
        rng: Rng,
    ): Int = if (spot == BallistaStaging.MIDDLE) (if (rng.nextInt(2) == 0) BallistaStaging.LEFT else BallistaStaging.RIGHT) else BallistaStaging.MIDDLE

    private fun between(
        rng: Rng,
        min: Float,
        max: Float,
    ): Float = min + (max - min) * rng.nextDouble().toFloat()

    private fun smoothstep(u: Float): Float {
        val t = u.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
