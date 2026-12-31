package com.uaybalam.adventio.core.config

object GateConfigCore {

    const val TIME_S = 90f

    const val WRONG_KEY_PENALTY_S = 5f

    const val HURRY_S = 15f

    const val WIND_TURNS = 2f
    const val CRANK_TURNS = 2f

    const val WIND_TURNS_PER_S = 0.5f
    const val CRANK_TURNS_PER_S = 0.6f

    const val TICKS_PER_TURN = 12

    const val DRUM_SIGN = 1f
    const val CRANK_SIGN = -1f

    const val SHUT_S = 0.3f
    const val BAR_HOME_S = 0.25f

    const val BOLT_SLIDE_S = 0.56f

    const val LOCK_LIFT_S = 0.3f
    const val HASP_CLOSE_S = 0.56f
    const val LOCK_LOWER_S = 0.32f

    const val TRAY_KEY_S = 0.48f
    const val TRAY_STAGGER_S = 0.08f

    const val KEY_LEAVE_S = 0.38f
    const val KEY_FLY_S = 0.72f
    const val KEY_IN_S = 0.3f
    const val KEY_TURN_S = 0.36f
    const val LATCH_S = 0.22f
    const val LATCH_HOLD_S = 0.26f
    const val KEY_BACK_S = 0.26f
    const val KEY_OUT_S = 0.44f

    const val WRONG_KEY_S = 0.52f

    const val FLOOR_LIFT_S = 0.16f
    const val FLOOR_TURN_S = 0.36f
    const val FLOOR_DROP_S = 0.26f
    const val FLOOR_BOUNCE_S = 0.12f
    const val FLOOR_BOUNCE_M = 0.012f

    const val BREACH_S = 0.6f
    const val BREACH_BARS_S = 0.15f

    const val END_HOLD_S = 2.5f

    const val TRAY_OUT_M = 0.4f
    const val TRAY_NEAREST_EYES_M = 0.3f
    const val TRAY_SPACING_M = 0.105f
    const val TRAY_GAP_M = 0.12f

    const val KEY_HEIGHT_M = 0.1546f

    const val TRAY_RISE_M = 0.32f

    const val TRAY_BOB_M = 0.005f
    const val TRAY_BOB_RATE = 2.1f
    const val TRAY_BOB_PHASE = 1.3f
    const val TRAY_WOBBLE_DEG = 10.3f
    const val TRAY_WOBBLE_RATE = 0.9f
    const val KEY_SHAKE_DEG = 11.5f
    const val KEY_SHAKE_RATE = 48f

    const val BEACON_PULSE_RATE = 3.2f
    const val BEACON_PULSE_SCALE = 0.12f
    const val BEACON_OPACITY = 0.55f
    const val BEACON_OPACITY_SWING = 0.25f

    const val BEACON_TOWARD_EYE_M = 0.03f

    const val GATE_AHEAD_M = 2.8f

    const val MIN_WINDOW_DISTANCE_M = 0.3f

    const val FALLBACK_EYE_HEIGHT_M = RoomConfigCore.FALLBACK_HEIGHT_M

    const val WINDLASS_X_M = -1.95f
    const val WINDLASS_Z_M = 1.3f
    const val WINDLASS_YAW_DEG = 180f

    const val DRUMS_FAR_M = 12f
    const val DRUMS_NEAR_M = 3.5f
    const val DRUMS_HEIGHT_M = 1.2f

    const val HUD_X_M = 2.0f
    const val HUD_Y_M = 1.35f
    const val HUD_Z_M = 0.85f
    const val HUD_SCALE = 2f
    const val HUD_HALF_WIDTH_M = 0.25f
    const val HUD_HALF_HEIGHT_M = 0.25f
    val HUD_CLEAR_EYES_M = listOf(1.1f, 1.6f, 1.9f)

    const val TARGET_GROW = 1.3f
    const val TARGET_MIN_M = 0.18f
    const val KEY_TARGET_MIN_M = 0.08f

    val TUNE_RANGES: Map<String, ClosedFloatingPointRange<Float>> =
        mapOf(
            "time" to 10f..600f,
            "penalty" to 0f..60f,
            "hurry" to 0f..120f,
            "wind_turns" to 0.25f..10f,
            "crank_turns" to 0.25f..10f,
            "wind_speed" to 0.05f..5f,
            "crank_speed" to 0.05f..5f,
            "ahead" to 2.1f..8f,
            "windlass_x" to -5f..5f,
            "windlass_z" to 0f..5f,
            "tray_out" to 0.25f..2.5f,
            "hud_x" to -4f..4f,
            "hud_y" to 0.2f..3f,
            "hud_z" to -1f..5f,
            "hud_scale" to 0.25f..4f,
            "target_grow" to 1f..4f,
            "target_min" to 0.02f..0.8f,
            "key_target_min" to 0.02f..0.4f,
            "drums_far" to 1f..40f,
            "drums_near" to 0.5f..40f,
        )

    const val MAX_FRAME_S = 0.1f

    const val SEED_SALT = 0x6A09E667L

    const val LEAF_OPEN_DEG = 78f
    const val HASP_OPEN_DEG = -165f
    const val BOLT_TURN_DEG = 90f

    const val TOP_BOLT_M = 0.18f
    const val DRAWBAR_M = 0.69f
    const val FLOOR_RAISE_M = 0.18f

    const val LATCH_DROP_M = 0.024f

    const val LOCK_LIFT_Y_M = 0.042f
    const val LOCK_LIFT_Z_M = 0.114f
    const val FLOOR_LIFT_M = 0.024f

    const val KEY_FRONT_M = 0.075f
    const val KEY_IN_M = 0.012f
    const val KEY_OUT_M = 0.1f
    const val KEY_LOCK_SCALE = 1.5f

    const val UPPER_KEYHOLE_X_M = 0.051f
    const val UPPER_KEYHOLE_Y_M = 1.3365f
    const val UPPER_KEYHOLE_Z_M = 0.0735f
    const val LOWER_KEYHOLE_X_M = 0.051f
    const val LOWER_KEYHOLE_Y_M = 0.2715f
    const val LOWER_KEYHOLE_Z_M = 0.0735f
}
