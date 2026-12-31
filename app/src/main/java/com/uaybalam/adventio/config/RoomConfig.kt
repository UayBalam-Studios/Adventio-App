package com.uaybalam.adventio.config

import com.pico.spatial.ui.platform.ability.UpperLimbRenderMode

object RoomConfig {
    const val STAGE_ID = "room"

    val UPPER_LIMB = UpperLimbRenderMode.Visible

    const val ENABLED = true

    const val SCALE = 2.5f
    const val SCALE_MIN = 0.5f
    const val SCALE_MAX = 5f

    const val HOLD_MS = 2500L

    const val POSE_SETTLE_MIN_MS = 1500L
    const val POSE_SAMPLE_MS = 100L
    const val POSE_SETTLE_MAX_MS = 3000L
    const val POSE_AGREE_M = 0.01f

    const val POSE_WATCH_MS = 2000L
    const val POSE_MOVED_M = 0.05f

    const val FALLBACK_METERS_PER_DP = 0.0008f

    const val SPATIAL_VIEW_DP = 1

    const val ERROR_EXCEPTION = -1
    const val ERROR_NO_WINDOW = -2
}
