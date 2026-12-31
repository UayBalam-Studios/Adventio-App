package com.uaybalam.adventio.core.config

object BallistaConfigCore {

    const val AHEAD_M = 1.75f

    const val MIN_WINDOW_DISTANCE_M = 0.3f

    const val FALLBACK_EYE_HEIGHT_M = RoomConfigCore.FALLBACK_HEIGHT_M

    const val PIVOT_HEIGHT_M = 0.6336f
    const val MUZZLE_FORWARD_M = 0.5004f
    const val MUZZLE_UP_M = 0.2988f

    const val HANDLE_BACK_M = 1.1405f

    const val YAW_LIMIT_DEG = 34f
    const val PITCH_MIN_DEG = 0f
    const val PITCH_MAX_DEG = 20f

    const val PITCH_REST_DEG = 8.454f

    const val TILLER_GAIN = 1f
    const val TILLER_INVERTED = true

    const val TURNS_TO_COCK = 2f
    const val CLICKS_PER_TURN = 12

    const val WIND_TURNS_PER_S = 1.1f

    const val GRIP_TARGET_M = 0.24f

    const val TRIGGER_WIDTH_M = 0.12f
    const val TRIGGER_HEIGHT_M = 0.23f
    const val TRIGGER_DEPTH_M = 0.09f
    const val TRIGGER_TARGET_X_M = 0.045f
    const val TRIGGER_TARGET_Y_M = 0.088f
    const val TRIGGER_TARGET_Z_M = 0.022f
    const val TRIGGER_TARGET_GROW = 1.6f

    const val TRIGGER_PULL_DEG = 32f
    const val TRIGGER_PULL_S = 0.08f
    const val TRIGGER_RETURN_S = 0.4f

    const val RACK_X_M = 1.85f
    const val RACK_Z_M = 1.2f

    const val RACK_WIDTH_M = 0.59f
    const val RACK_DEPTH_M = 0.3f
    const val RACK_HEIGHT_M = 1.54f

    const val RACK_BOLT_NODE = "rack_bolt_"
    const val RACK_BOLTS = 3

    const val RACK_SWING_GAP_M = 0.35f

    const val RACK_VIEW_GAP_DEG = 2f

    const val RACK_MAX_TURN_DEG = 80f

    const val SPOT_DISTANCE_M = 6.5f
    const val MOCKUP_SPOT_DISTANCE = 35f
    const val MOCKUP_BOLT_SPEED = 74f
    const val MOCKUP_GRAVITY = 5.4f
    const val FLIGHT_SCALE = SPOT_DISTANCE_M / MOCKUP_SPOT_DISTANCE
    const val BOLT_SPEED_MPS = MOCKUP_BOLT_SPEED * FLIGHT_SCALE
    const val GRAVITY_MPS2 = MOCKUP_GRAVITY * FLIGHT_SCALE

    const val BOLT_LIFE_S = 2.5f
    const val BOLT_RADIUS_M = 0.03f

    const val RICOCHET_SPEED = 0.35f

    const val AIM_GUIDE_DOTS = 16

    const val AIM_GUIDE_FLOW_HZ = 2f

    const val SUBSTEP_S = 1f / 120f
    const val MAX_FRAME_S = 0.1f

    const val SPOT_AZIMUTH_DEG = 24f
    const val SPOT_HEIGHT_M = 2.0f
    const val MIDDLE_LIFT_M = 0f

    const val HOVER_MIN_S = 3f
    const val HOVER_MAX_S = 6f
    const val GLIDE_S = 2.2f
    const val GLIDE_ARC_M = 0.35f

    const val BOB_M = 0.08f
    const val BOB_PERIOD_S = 2.5f

    const val ATTACK_MIN_S = 10f
    const val ATTACK_MAX_S = 13f
    const val CHEST_HIT_ATTACK_S = 3f

    const val HEAD_HIT_INTERRUPTS = true

    const val HEAD_HITS_TO_WIN = 3
    const val BURNS_TO_LOSE = 5

    const val HEAD_X_M = 0f
    const val HEAD_Y_M = 0.54f
    const val HEAD_Z_M = 0.64f
    const val HEAD_RADIUS_M = 0.28f
    const val CHEST_X_M = 0f
    const val CHEST_Y_M = 0.17f
    const val CHEST_Z_M = 0.17f
    const val CHEST_RADIUS_M = 0.32f

    const val FIREBALL_FLIGHT_S = 1.4f
    const val BURST_SHORT_M = 0.6f

    const val BREATH_FIRE_S = 1.22f
    const val BREATH_CLIP_S = 3.4167f

    const val MOUTH_X_M = 0f
    const val MOUTH_Y_M = 0.015f
    const val MOUTH_Z_M = 0.937f

    const val SEED_SALT = 0x5DEECE66DL
}
