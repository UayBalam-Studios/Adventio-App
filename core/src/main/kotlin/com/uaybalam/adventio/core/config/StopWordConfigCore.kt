package com.uaybalam.adventio.core.config

object StopWordConfigCore {

    const val GLYPHS = 12

    const val MAX_REPEAT = 2

    const val COPY_SHARE = 0.55

    const val MIN_DIFFERENCE = 2

    const val DECOY_TRIES = 400

    const val EASY_LENGTH = 4
    const val EASY_ALPHABET = 8
    const val EASY_TRIES = 4
    val EASY_NEAR = listOf(0, 1, 1, 1, 1, 2, 2, 2)

    const val NORMAL_LENGTH = 5
    const val NORMAL_ALPHABET = 10
    const val NORMAL_TRIES = 4
    val NORMAL_NEAR = listOf(1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 2)

    const val HARD_LENGTH = 6
    const val HARD_ALPHABET = 12
    const val HARD_TRIES = 3
    val HARD_NEAR = listOf(0, 1, 1, 1, 2, 2, 2, 2, 2, 3, 3)

    const val NO_CLOCK_S = 0f
    const val HARD_TIME_S = 120f

    const val SCANS = 1
    const val SCAN_STRIKES = 2
    const val TRUTH_STRIKES = 1

    const val MIN_OPEN = 2

    const val CONFIRM_MIN_S = 0.35f

    const val TICK_FROM_S = 5
    const val HURRY_S = 20f

    const val LEVER_REST_DEG = 8f
    const val LEVER_THROW_DEG = 92f
    const val LEVER_DEG_PER_S = 190f
    const val LEVER_BACK_DEG_PER_S = 260f

    const val STOP_HOLD_S = 2.6f

    const val FADE_BEFORE_END_S = 0.75f

    const val WIN_HOLD_S = 2.2f

    const val LOSE_HOLD_S = 2.6f

    const val MAX_FRAME_S = 0.1f

    const val SEED_SALT = 0x510E527FL

    const val EYE_REST = 0.30f
    const val EYE_FULL = 1f
    const val EYE_STOPPED = 0.12f
    const val EYE_MOVE_S = 1.1f

    const val CABLES = 4
    const val CABLE_RISE_S = 2.2f
    const val CABLE_SINK_S = 1.2f
    const val LUNGE_AFTER_S = 0.9f
    const val LUNGE_S = 0.55f

    const val LUNGE_STOP_M = 0.8f
    const val SWAY_M = 0.05f
    const val BOB_M = 0.03f
    const val SWAY_RATE = 0.9f
    const val BOB_RATE = 1.3f
    const val SWAY_PHASE = 1.7f

    const val CABLE_LINKS = 16
    const val CABLE_STEPS = 64

    const val LIT_LINK_EVERY = 2

    const val CABLE_UNCOIL_M = 0.10f

    const val CABLE_HEAD_BACK_M = 0.03f

    const val BEACON_HZ = 0.9f

    val SLAM_POWER = listOf(0f to 0.35f, 0.12f to 0.95f, 0.47f to 0.4f, 0.59f to 0.9f)

    const val BREAKUP_STEP_S = 0.36f

    const val SHARD_OUT = 2.0f
    const val SHARD_UP_M_S = 0.5f
    const val SHARD_BACK_M_S = 0.35f
    const val SHARD_FORWARD_M_S = 0.45f
    const val SHARD_SPIN_DEG_S = 420f
    const val SHARD_GRAVITY = 6.5f
    const val SHARD_FLOOR_M = 0.012f
    const val SHARD_SHOW_S = 3.5f
    const val SHARD_FADE_S = 0.8f

    const val AHEAD_M = 1.0f
    const val DESK_FRONT_M = 0.135f

    const val LEVER_X_M = 1.44f
    const val LEVER_Z_M = -0.22f
    const val LEVER_YAW_DEG = -24f

    const val HUD_X_M = 0f
    const val HUD_Y_M = 1.84f
    const val HUD_Z_M = -0.62f
    const val HUD_SCALE = 1.4f
    const val HUD_HALF_WIDTH_M = 0.30f
    const val HUD_HALF_HEIGHT_M = 0.15f

    val EYES_M = listOf(1.1f, 1.5f, 1.9f)

    const val WORDS_PANEL_OUT_M = 0.006f
    const val WORDS_PANEL_SCALE = 1f

    const val TARGET_GROW = 1.1f
    const val TARGET_MIN_M = 0.16f

    const val SCREEN_Y_M = 1.1622f
    const val SCREEN_Z_M = -0.5703f
    const val SCREEN_W_M = 1.18f
    const val SCREEN_H_M = 0.52f
    const val SCREEN_LEAN_DEG = 28f

    const val WORDS_HALF_W_M = 0.54f
    const val WORDS_BOTTOM_M = -0.20f
    const val WORDS_TOP_M = 0.11f

    const val AXLE_X_M = 0.035f
    const val AXLE_Y_M = 0.742f
    const val AXLE_Z_M = 0f
    const val HANDLE_UP_M = 0.222f
    const val STRIKE_X_M = 0.045f
    const val STRIKE_Y_M = 0.9f
    const val STRIKE_Z_M = 0.225f
    const val LINK_PITCH_M = 0.124f
    const val HEAD_LENGTH_M = 0.156f

    const val CONSOLE_HALF_W_M = 1.03f
    const val PEDESTAL_HALF_W_M = 0.287f
    const val PEDESTAL_HOSES_HALF_W_M = 0.362f
    const val PEDESTAL_HOSES_Z_M = -0.05f
    const val PEDESTAL_BACK_M = 0.332f
    const val PEDESTAL_FRONT_M = 0.286f

    val TUNE_RANGES: Map<String, ClosedFloatingPointRange<Float>> =
        mapOf(
            "time" to 0f..600f,
            "tries" to 1f..8f,
            "scans" to 0f..5f,
            "scan_strikes" to 1f..8f,
            "confirm" to 0f..2f,
            "lever_speed" to 20f..720f,
            "ahead" to 0.7f..4f,
            "lever_x" to -3f..3f,
            "lever_z" to -3f..2f,
            "lever_yaw" to -90f..90f,
            "hud_x" to -3f..3f,
            "hud_y" to 0.2f..3f,
            "hud_z" to -3f..2f,
            "hud_scale" to 0.25f..4f,
            "words_scale" to 0.25f..4f,
            "target_grow" to 1f..2f,
            "target_min" to 0.02f..0.6f,
        )
}
