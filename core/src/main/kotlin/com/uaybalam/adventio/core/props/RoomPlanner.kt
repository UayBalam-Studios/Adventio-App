package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.config.RoomConfigCore
import com.uaybalam.adventio.core.content.PropAsset
import com.uaybalam.adventio.core.content.PropCatalog
import com.uaybalam.adventio.core.content.PropRef
import com.uaybalam.adventio.core.content.RoomSpot
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class TheaterPose(
    val center: Vec3,
    val right: Vec3,
    val facing: Vec3,
    val source: String,
    val reason: String? = null,
)

object RoomPlanner {
    const val SOURCE_WINDOW = "window"
    const val SOURCE_FALLBACK = "fallback"

    fun theaterPose(
        center: Vec3,
        plusX: Vec3,
        plusZ: Vec3,
        user: Vec3 = Vec3.ZERO,
    ): TheaterPose {
        if (!center.isFinite() || !plusX.isFinite() || !plusZ.isFinite()) return fallbackPose("nan")
        val rightRaw = plusX - center
        val forwardRaw = plusZ - center
        val axis = RoomConfigCore.POSE_AXIS_MIN_M..RoomConfigCore.POSE_AXIS_MAX_M
        if (rightRaw.length() !in axis || forwardRaw.length() !in axis) return fallbackPose("scale")
        val flat = Vec3(rightRaw.x, 0f, rightRaw.z)
        if (flat.length() < RoomConfigCore.POSE_MIN_LEVEL * rightRaw.length()) return fallbackPose("tilt")
        val right = flat.normalized()
        val facing = Vec3(-right.z, 0f, right.x)
        if (facing.dot(forwardRaw) <= 0f) return fallbackPose("mirrored")
        val toUser = Vec3(user.x - center.x, 0f, user.z - center.z)
        val distance = toUser.length()
        if (distance !in RoomConfigCore.POSE_MIN_DISTANCE_M..RoomConfigCore.POSE_MAX_DISTANCE_M) return fallbackPose("distance")
        if (center.y !in RoomConfigCore.POSE_MIN_HEIGHT_M..RoomConfigCore.POSE_MAX_HEIGHT_M) return fallbackPose("height")
        if (facing.dot(toUser) / distance < RoomConfigCore.POSE_MIN_FACING_COS) return fallbackPose("facing")
        return TheaterPose(center, right, facing, SOURCE_WINDOW)
    }

    fun fallbackPose(reason: String): TheaterPose =
        TheaterPose(
            center = Vec3(0f, RoomConfigCore.FALLBACK_HEIGHT_M, -RoomConfigCore.FALLBACK_DISTANCE_M),
            right = Vec3(1f, 0f, 0f),
            facing = Vec3(0f, 0f, 1f),
            source = SOURCE_FALLBACK,
            reason = reason,
        )

    fun plan(
        props: List<PropRef>,
        catalog: PropCatalog,
        pose: TheaterPose,
        heightScaleM: Float,
        user: Vec3 = Vec3.ZERO,
    ): List<PropPlacement> =
        props.mapIndexedNotNull { index, ref ->
            val spot = spotOf(ref) ?: return@mapIndexedNotNull null
            val asset = catalog.asset(ref.asset) ?: return@mapIndexedNotNull null
            val scale = asset.heightDp * heightScaleM / PropPlanner.NOMINAL_HEIGHT_M
            val r = asset.halfWidthFrac * scale
            val floorSpot = floor(pose.center) + pose.right * spot.x + pose.facing * keepAhead(spot.z, pose, user)
            PropPlacement(
                assetId = asset.id,
                slot = ref.theaterSlot,
                index = index,
                label = propLabel(props, index),
                position = keepClear(floorSpot, r, user),
                yawDeg = normalizedYaw(yawDeg(pose) + spot.yawDeg),
                scale = scale,
                fit = 1f,
            )
        }

    fun spotOf(ref: PropRef): RoomSpot? {
        if (ref.slot == null) return ref.room
        val slot = ref.theaterSlot ?: return null
        return ref.room ?: RoomConfigCore.defaultSpot(slot, ref.yawDeg)
    }

    fun yawDeg(pose: TheaterPose): Float = Math.toDegrees(atan2(pose.facing.x.toDouble(), pose.facing.z.toDouble())).toFloat()

    private fun keepAhead(
        z: Float,
        pose: TheaterPose,
        user: Vec3,
    ): Float = min(z, (floor(user) - floor(pose.center)).dot(pose.facing) - RoomConfigCore.AHEAD_MARGIN_M)

    fun blocksPanels(
        p: PropPlacement,
        asset: PropAsset,
        pose: TheaterPose,
        panelHalfWidthM: Float,
        user: Vec3 = Vec3.ZERO,
    ): Boolean {
        val r = asset.halfWidthFrac * p.scale
        val c = floor(pose.center)
        val lat = (p.position - c).dot(pose.right)
        val depth = (p.position - c).dot(pose.facing)
        val userLat = (floor(user) - c).dot(pose.right)
        val userDepth = (floor(user) - c).dot(pose.facing)
        val near = min(depth + r, userDepth - EPSILON_M)
        val far = max(depth - r, 0f)
        if (near <= far) return false
        val projected = listOf(lat - r, lat + r).flatMap { x -> listOf(far, near).map { d -> userLat + (x - userLat) * userDepth / (userDepth - d) } }
        val limit = panelHalfWidthM + RoomConfigCore.PANEL_MARGIN_M
        return projected.min() < limit && projected.max() > -limit
    }

    private fun keepClear(
        spot: Vec3,
        r: Float,
        user: Vec3,
    ): Vec3 {
        val away = spot - floor(user)
        val distance = away.length()
        val needed = RoomConfigCore.USER_CLEARANCE_M + r
        if (distance >= needed) return spot
        val direction = if (distance > EPSILON_M) away * (1f / distance) else Vec3(0f, 0f, -1f)
        return floor(user) + direction * needed
    }

    private fun floor(v: Vec3) = Vec3(v.x, 0f, v.z)

    private fun normalizedYaw(deg: Float): Float {
        val d = deg % FULL_TURN
        return when {
            d > HALF_TURN -> d - FULL_TURN
            d <= -HALF_TURN -> d + FULL_TURN
            else -> d
        }
    }

    private const val EPSILON_M = 0.001f
    private const val HALF_TURN = 180f
    private const val FULL_TURN = 360f
}

private operator fun Vec3.plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)

private operator fun Vec3.minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)

private operator fun Vec3.times(k: Float) = Vec3(x * k, y * k, z * k)

private fun Vec3.dot(o: Vec3) = x * o.x + y * o.y + z * o.z

private fun Vec3.length() = sqrt(dot(this))

private fun Vec3.normalized() = this * (1f / length())

private fun Vec3.isFinite() = x.isFinite() && y.isFinite() && z.isFinite()
