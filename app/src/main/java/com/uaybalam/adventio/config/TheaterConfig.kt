package com.uaybalam.adventio.config

import com.uaybalam.adventio.core.config.TheaterConfigCore

object TheaterConfig {
    const val SCALE = 1.0f
    const val VIDEO_Z_M = TheaterConfigCore.VIDEO_Z_M

    const val VIDEO_PLANE_Z_M = 0.001f

    const val VIDEO_SORT_BIAS_M = -0.05f
    const val PROP_FADE_MS = 400L

    const val PROP_CACHE_MAX = 8

    const val SWING_START_S = 1.0f
    const val SWING_SETTLE_S = 1.5f
    const val SWING_PHASE_STEP = 0.3f

    const val FRONT_ALLOWED = true
    const val LIT_PROPS = true

    const val BEHIND_ALLOWED = false

    fun videoZ(): Float = if (BEHIND_ALLOWED) VIDEO_Z_M else VIDEO_PLANE_Z_M

    fun windowWidthDp(): Float = TheaterConfigCore.WINDOW_WIDTH_DP * SCALE

    fun windowHeightDp(): Float = TheaterConfigCore.WINDOW_HEIGHT_DP * SCALE
}
