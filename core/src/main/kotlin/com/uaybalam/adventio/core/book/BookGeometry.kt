package com.uaybalam.adventio.core.book

import com.uaybalam.adventio.core.config.BookConfigCore
import com.uaybalam.adventio.core.config.TheaterConfigCore
import com.uaybalam.adventio.core.config.TheaterLayout
import com.uaybalam.adventio.core.props.Vec3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class BookPose(
    val open: Float,
    val tilt: Float,
    val scale: Float,
    val topY: Float,
    val rootX: Float,
)

data class BookSize(val k: Float) {
    val pageW: Float get() = BookConfigCore.PAGE_W_DP * k
    val pageH: Float get() = BookConfigCore.PAGE_H_DP * k
    val overhang: Float get() = BookConfigCore.OVERHANG_DP * k
    val board: Float get() = BookConfigCore.BOARD_DP * k
    val block: Float get() = BookConfigCore.BLOCK_DP * k
    val spineZ: Float get() = BookConfigCore.SPINE_Z_DP * k
    val leafLift: Float get() = BookConfigCore.LEAF_LIFT_DP * k
    val panelLift: Float get() = BookConfigCore.PANEL_LIFT_DP * k

    val halfW: Float get() = pageW + overhang
    val thick: Float get() = block + board
}

object BookGeometry {
    private const val HALF_TURN_DEG = 180f

    fun standingTopY(
        layout: TheaterLayout,
        k: Float,
    ): Float = layout.screenCenterYDp * k + BookSize(k).pageH / 2

    fun lyingTopY(
        layout: TheaterLayout,
        k: Float,
    ): Float = layout.groundLineYDp * k

    fun awayTopY(k: Float): Float = -(TheaterConfigCore.WINDOW_HEIGHT_DP / 2 + BookConfigCore.AWAY_MARGIN_DP) * k

    fun closedRootX(k: Float): Float = -BookSize(k).halfW / 2

    fun closed(
        layout: TheaterLayout,
        k: Float,
    ) = BookPose(open = 0f, tilt = 0f, scale = 1f, topY = standingTopY(layout, k), rootX = closedRootX(k))

    fun open(
        layout: TheaterLayout,
        k: Float,
    ) = BookPose(open = 1f, tilt = 0f, scale = 1f, topY = standingTopY(layout, k), rootX = 0f)

    fun lying(
        layout: TheaterLayout,
        k: Float,
    ) = BookPose(open = 1f, tilt = 1f, scale = BookConfigCore.LYING_SCALE, topY = lyingTopY(layout, k), rootX = 0f)

    fun away(k: Float) = BookPose(open = 1f, tilt = 1f, scale = BookConfigCore.LYING_SCALE, topY = awayTopY(k), rootX = 0f)

    fun lerp(
        a: BookPose,
        b: BookPose,
        f: Float,
    ) = BookPose(
        open = a.open + (b.open - a.open) * f,
        tilt = a.tilt + (b.tilt - a.tilt) * f,
        scale = a.scale + (b.scale - a.scale) * f,
        topY = a.topY + (b.topY - a.topY) * f,
        rootX = a.rootX + (b.rootX - a.rootX) * f,
    )

    fun yawDeg(open: Float): Float = BookConfigCore.CLOSED_YAW_DEG * (1 - open)

    fun leftSwingDeg(open: Float): Float = HALF_TURN_DEG * (1 - open)

    fun tiltDeg(tilt: Float): Float = -BookConfigCore.LYING_TILT_DEG * tilt

    fun points(
        pose: BookPose,
        k: Float,
        leafP: Float? = null,
    ): List<Vec3> {
        val size = BookSize(k)
        val halfH = size.pageH / 2 + size.overhang
        val local = mutableListOf<Vec3>()
        for (y in floatArrayOf(-halfH, halfH)) for (z in floatArrayOf(-size.thick, 0f)) {
            local += Vec3(size.halfW, y, z)
            local += Vec3(0f, y, z)
            local += rotateY(Vec3(-size.halfW, y, z), leftSwingDeg(pose.open))
        }
        if (leafP != null) {
            val profile = PageCurl.profile(leafP, width = size.pageW)
            for (i in 0..BookConfigCore.CURL_SEGMENTS) {
                for (y in floatArrayOf(-size.pageH / 2, size.pageH / 2)) {
                    local += Vec3(profile[i * 3], y, profile[i * 3 + 1] + size.leafLift)
                }
            }
        }
        return local.map { toWindow(it, pose, k) }
    }

    fun toWindow(
        spinePoint: Vec3,
        pose: BookPose,
        k: Float,
    ): Vec3 {
        val size = BookSize(k)
        val yawed = rotateY(spinePoint, yawDeg(pose.open))
        val hung = Vec3(yawed.x, yawed.y - size.pageH / 2, yawed.z)
        val tipped = rotateX(hung, tiltDeg(pose.tilt))
        return Vec3(pose.rootX + tipped.x * pose.scale, pose.topY + tipped.y * pose.scale, size.spineZ + tipped.z * pose.scale)
    }

    fun rotateY(
        p: Vec3,
        degrees: Float,
    ): Vec3 {
        val r = degrees * PI.toFloat() / HALF_TURN_DEG
        return Vec3(p.x * cos(r) + p.z * sin(r), p.y, -p.x * sin(r) + p.z * cos(r))
    }

    fun rotateX(
        p: Vec3,
        degrees: Float,
    ): Vec3 {
        val r = degrees * PI.toFloat() / HALF_TURN_DEG
        return Vec3(p.x, p.y * cos(r) - p.z * sin(r), p.y * sin(r) + p.z * cos(r))
    }
}
