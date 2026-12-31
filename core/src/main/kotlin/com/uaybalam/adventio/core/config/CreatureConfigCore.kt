package com.uaybalam.adventio.core.config

object CreatureConfigCore {
    const val AWAY_AT_BREACH = true

    const val PATH_WINDOW_HEIGHT_M = RoomConfigCore.FALLBACK_HEIGHT_M

    const val MAX_LIFT_M = 0.4f

    const val BREATH_SIDE_DEG = 35f
    const val BREATH_REACH_M = 1.5f

    const val FLARE_TAIL_S = 0.35f

    const val PERCH_X_M = -2.3f
    const val PERCH_Y_M = 1.95f
    const val PERCH_Z_M = 0.35f
    const val PERCH_YAW_DEG = 35f

    const val DOWN_X_M = 2.5f
    const val DOWN_Z_M = 0.8f
    const val DOWN_YAW_DEG = -90f

    const val FIRE_MATERIAL_PREFIX = "Rukul_fire_"
    const val FIRE_MATERIALS = 7

    val CLIPS = listOf("roam", "hover", "glide", "breath", "fall", "down")
}
