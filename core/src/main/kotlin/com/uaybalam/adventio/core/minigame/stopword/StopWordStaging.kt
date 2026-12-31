package com.uaybalam.adventio.core.minigame.stopword

import com.uaybalam.adventio.core.config.StopWordConfigCore
import com.uaybalam.adventio.core.minigame.RangePlacement
import com.uaybalam.adventio.core.minigame.gate.GateStaging
import com.uaybalam.adventio.core.minigame.gate.Quat4
import com.uaybalam.adventio.core.minigame.plus
import com.uaybalam.adventio.core.minigame.times
import com.uaybalam.adventio.core.props.TheaterPose
import com.uaybalam.adventio.core.props.Vec3
import kotlin.math.cos
import kotlin.math.sin

data class StopWordSetup(val eye: Vec3)

data class ScreenPoint(val x: Float, val y: Float)

object StopWordStaging {
    fun place(
        window: TheaterPose,
        head: Vec3?,
        aheadM: Float = StopWordConfigCore.AHEAD_M,
    ): RangePlacement = GateStaging.place(window, head, aheadM)

    fun lever(
        xM: Float = StopWordConfigCore.LEVER_X_M,
        zM: Float = StopWordConfigCore.LEVER_Z_M,
    ): Vec3 = Vec3(xM, 0f, zM)

    fun fromLever(
        p: Vec3,
        at: Vec3 = lever(),
        yawDeg: Float = StopWordConfigCore.LEVER_YAW_DEG,
    ): Vec3 = at + Quat4.yaw(yawDeg).rotate(p)

    fun handle(deg: Float): Vec3 {
        val a = Math.toRadians(deg.toDouble())
        val up = StopWordConfigCore.HANDLE_UP_M
        return Vec3(StopWordConfigCore.AXLE_X_M, StopWordConfigCore.AXLE_Y_M + up * cos(a).toFloat(), StopWordConfigCore.AXLE_Z_M + up * sin(a).toFloat())
    }

    val screenNormal: Vec3
        get() {
            val lean = Math.toRadians(StopWordConfigCore.SCREEN_LEAN_DEG.toDouble())
            return Vec3(0f, sin(lean).toFloat(), cos(lean).toFloat())
        }

    private val screenUp: Vec3
        get() {
            val lean = Math.toRadians(StopWordConfigCore.SCREEN_LEAN_DEG.toDouble())
            return Vec3(0f, cos(lean).toFloat(), -sin(lean).toFloat())
        }

    val screenMiddle: Vec3 get() = Vec3(0f, StopWordConfigCore.SCREEN_Y_M, StopWordConfigCore.SCREEN_Z_M)

    val wordsPanel: Vec3 get() = screenMiddle + screenNormal * StopWordConfigCore.WORDS_PANEL_OUT_M

    const val SCREEN_PITCH_DEG = -StopWordConfigCore.SCREEN_LEAN_DEG

    fun onScreen(p: ScreenPoint): Vec3 = screenMiddle + Vec3(1f, 0f, 0f) * p.x + screenUp * p.y

    fun seenOnScreen(
        eye: Vec3,
        point: Vec3,
    ): ScreenPoint? {
        val n = screenNormal
        val m = screenMiddle
        val toEye = (eye.x - m.x) * n.x + (eye.y - m.y) * n.y + (eye.z - m.z) * n.z
        val toPoint = (point.x - m.x) * n.x + (point.y - m.y) * n.y + (point.z - m.z) * n.z
        if (toPoint <= 0f || toPoint >= toEye) return null
        val t = toEye / (toEye - toPoint)
        val at = Vec3(eye.x + (point.x - eye.x) * t, eye.y + (point.y - eye.y) * t, eye.z + (point.z - eye.z) * t)
        val up = screenUp
        return ScreenPoint(at.x - m.x, (at.y - m.y) * up.y + (at.z - m.z) * up.z)
    }

    fun overWords(p: ScreenPoint): Boolean =
        p.x > -StopWordConfigCore.WORDS_HALF_W_M && p.x < StopWordConfigCore.WORDS_HALF_W_M && p.y > StopWordConfigCore.WORDS_BOTTOM_M && p.y < StopWordConfigCore.WORDS_TOP_M
}
