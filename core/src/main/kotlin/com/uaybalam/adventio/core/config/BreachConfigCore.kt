package com.uaybalam.adventio.core.config

object BreachConfigCore {
    const val TIME_S = 60f

    const val MIN_TIME_S = 10f
    const val INTEGRITY = 100f

    const val FIRST_HIT_S = 1.6f
    val RAM_UNTIL_S = listOf(15f, 30f, 45f)
    val RAM_GAP_S = listOf(3.2f, 2.7f, 2.3f, 1.9f)

    const val RAM_JITTER = 0.15f

    const val SECOND_TARGET_FROM_S = 30f
    const val SECOND_TARGET_CHANCE = 0.35f

    const val HIT_INTEGRITY = 0.8f
    const val OVER_HIT_INTEGRITY = 3f

    const val WEIGHT_PANEL = 0.6f
    const val WEIGHT_HINGE = 0.2f
    const val WEIGHT_LOCK = 0.2f

    val PANEL_ROW_WEIGHT = listOf(1.2f, 2f, 2f, 1f)

    const val AXE_FROM_S = 25f
    const val AXE_EVERY_MIN_S = 4f
    const val AXE_EVERY_MAX_S = 6f

    val DRAIN_PANEL = listOf(0f, 0.3f, 0.75f, 1.6f)
    val DRAIN_HINGE = listOf(0f, 0.45f, 1f)
    val DRAIN_LOCK = listOf(0f, 0.8f)

    const val REPAIR_PANEL_S = 0.6f
    const val REPAIR_HINGE_S = 0.5f
    const val REPAIR_LOCK_S = 0.7f

    const val KEEP_PROGRESS_S = 2f
    const val PROGRESS_DECAY_PER_S = 0.5f

    const val STRIKE_EVERY_S = 0.23f
    const val STRIKE_REST_PHASE = 0.55f

    const val WARN_AT = 60f
    const val BAD_AT = 30f

    const val TICK_FROM_S = 5
    const val FINAL_S = 10

    const val RATING_UNBREAKABLE = 70
    const val RATING_WELL = 40

    const val END_HOLD_S = 2.5f

    const val MAX_FRAME_S = 0.05f

    const val SEED_SALT = 0x3C6EF372L

    const val PIN_MOVE_S = 0.18f
    const val BOLT_MOVE_S = 0.26f
    const val DRAWBAR_MOVE_S = 0.38f
    const val FLOOR_MOVE_S = 0.38f

    const val JOLT_DECAY = 6f
    const val JOLT_FREQ = 21f
    const val JOLT_DEG = 1.4f
    const val JOLT_BACK_DEG = 0.6f
    const val JOLT_BLOW = 1f
    const val JOLT_BREACH = 2.4f

    const val AXE_CYCLE_S = 1.5f
    const val AXE_YAW_DEG = 38f

    const val HAMMER_SWING_DEG = 38f
    const val HAMMER_LIFT_SHARE = 0.6f
    const val HAMMER_CONTACT = 0.92f

    const val BOARD_DROP_S = 0.16f
    const val BOARD_DROP_M = 0.13f
    const val NAIL_FIRST_S = 0.07f
    const val NAIL_EVERY_S = 0.08f
    const val NAILS = 4
    const val BOARD_TILT_DEG = 8f
    const val BOARD_SHIFT = 0.15f
    const val BOARD_BREAK_S = 0.62f

    const val BREACH_HOLE_SCALE = 2.07f

    const val BEACON_PULSE = 2.5f
    const val BEACON_PULSE_PER_SEVERITY = 1.6f
    const val BEACON_PANEL_M = 0.24f
    const val BEACON_PART_M = 0.17f

    const val HUD_X_M = GateConfigCore.HUD_X_M
    const val HUD_Y_M = GateConfigCore.HUD_Y_M
    const val HUD_Z_M = GateConfigCore.HUD_Z_M
    const val HUD_SCALE = GateConfigCore.HUD_SCALE
    const val HUD_HALF_WIDTH_M = 0.28f
    const val HUD_HALF_HEIGHT_M = 0.15f
    val HUD_CLEAR_EYES_M = GateConfigCore.HUD_CLEAR_EYES_M

    const val HAMMER_HANDLE_X = -0.42f
    const val HAMMER_HANDLE_Y = 0.72f
    const val HAMMER_HANDLE_Z = -0.55f

    const val HAMMER_OUT_M = 0.012f

    const val TARGET_GROW = 1.2f
    const val TARGET_MIN_M = 0.16f

    const val RAM_HEIGHT_M = 1.2f
    const val RAM_BEHIND_M = 1.5f

    val TUNE_RANGES: Map<String, ClosedFloatingPointRange<Float>> =
        mapOf(
            "time" to MIN_TIME_S..600f,
            "first_hit" to 0f..30f,
            "pace" to 0.25f..4f,
            "hit" to 0f..20f,
            "over_hit" to 0f..40f,
            "axe_from" to 0f..600f,
            "repair" to 0.1f..5f,
            "drain" to 0f..5f,
            "ahead" to 2.1f..8f,
            "hud_x" to -4f..4f,
            "hud_y" to 0.2f..5f,
            "hud_z" to -1f..5f,
            "hud_scale" to 0.25f..4f,
            "target_grow" to 1f..4f,
            "target_min" to 0.02f..0.8f,
            "snap" to 0f..1f,
        )
}
