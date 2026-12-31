package com.uaybalam.adventio.config

import androidx.compose.ui.graphics.Color
import com.pico.spatial.core.math.Color4

object StopWordConfig {
    const val FOLDER = GateConfig.FOLDER
    const val FACTS = "stopword.json"

    const val FADE_MS = 600L
    const val FADE_STEP_MS = 30L

    const val BEACON_LOW = 0.25f
    const val BEACON_HIGH = 1.2f
    const val BEACON_OFF = 0.06f

    val LAMP_LIVE = Color4(1f, 0.045f, 0.02f, 1f)
    val LAMP_SAFE = Color4(0.10f, 1f, 0.35f, 1f)
    val LAMP_DARK = Color4(0.02f, 0.02f, 0.02f, 1f)

    const val LIGHT_STEP = 0.02f

    val RING_TINT = Color4(0.35f, 0.85f, 1f, 1f)
    const val RING_M = 0.34f
    const val RING_GROW_M = 0.03f
    const val RING_TOWARD_EYE_M = 0.06f
    const val RING_LOW = 0.35f
    const val RING_HIGH = 0.95f

    const val RING_HZ = 0.5f

    const val CABLE_VOICE_X_M = 0.75f
    const val CABLE_VOICE_Y_M = 0.8f
    const val CABLE_VOICE_Z_M = 0.0f

    const val SCREEN_W_DP = 1180
    const val SCREEN_H_DP = 520
    const val SCREEN_CUT_DP = 55

    const val WORDS_TOP_DP = 150
    const val WORDS_H_DP = 310
    const val WORDS_SIDE_DP = 50
    const val COLUMNS = 3
    const val CELL_GAP_DP = 10
    const val CELL_PAD_H_DP = 14
    const val CELL_PAD_V_DP = 7
    const val CELL_CUT_DP = 12

    const val GLYPH_MAX_H_DP = 58
    const val GLYPH_GAP_DP = 8
    const val PIP_DP = 9
    const val PIP_GAP_DP = 4
    const val PIP_COLUMN_DP = 12
    const val ANSWER_H_DP = 50
    const val ANSWER_BOTTOM_DP = 8
    const val STROKE_SHARE = 0.11f

    const val EYE_Y_DP = 78
    const val EYE_HALF_W_DP = 132
    const val EYE_HALF_H_DP = 62
    const val EYE_RINGS = 5

    const val EYE_LID_DP = 2.5f
    const val EYE_RING_DP = 1.6f
    const val EYE_LINE_DP = 1.5f
    const val EYE_LINE_FROM = 1.1f
    const val EYE_LINE_TO = 2.6f
    const val EYE_LINE_FALL_DP = 8f

    const val EYE_IRIS = 0.92f
    const val EYE_PUPIL = 0.22f
    const val EYE_PUPIL_MIN_DP = 2f
    const val EYE_RING_SWEEP_DEG = 250f
    const val EYE_RING_SWEEP_LESS_DEG = 22f
    const val EYE_RING_TURN_DEG = 37f
    const val EYE_RING_ALPHA = 0.35f
    const val EYE_RING_ALPHA_MORE = 0.1f

    const val EYE_GLOW_SHUT = 0.7f
    const val EYE_GLOW_OPEN = 0.8f

    const val EDGE_DP = 1
    const val EDGE_CHOSEN_DP = 2
    const val SCRATCH_DP = 2f
    const val SCRATCH_FROM = 0.62f
    const val SCRATCH_TO = 0.38f

    const val EYE_STEP = 0.02f

    const val BARS = 13
    const val BAR_SHARE = 0.6f
    const val BAR_MIN_W = 0.25f
    const val BAR_MIN_ALPHA = 0.10f
    const val BAR_MORE_ALPHA = 0.38f

    val SCREEN_DARK = Color(0xFF02090F)
    val SCREEN_DEEP = Color(0xFF06202E)
    val SCREEN_LINE = Color(0x5536B8E8)
    val GLYPH = Color(0xFFBDF3FF)
    val GLYPH_DIM = Color(0x99A8C4CC)
    val GLYPH_STRUCK = Color(0x55A8C4CC)
    val GLYPH_LIT = Color(0xFFFFC46B)
    val GLYPH_STOP = Color(0xFF7CFFB0)
    val CELL = Color(0x2236B8E8)
    val CELL_CHOSEN = Color(0x5536B8E8)
    val CELL_EDGE = Color(0x6636B8E8)
    val CELL_EDGE_CHOSEN = Color(0xFF9BEBFF)
    val CELL_WRONG = Color(0x22FF5A4D)
    val CELL_EDGE_WRONG = Color(0x88FF6A5A)
    val EYE = Color(0xFF8FE9FF)
    val EYE_GLOW = Color(0x5528A8E0)
    val BAR = Color(0xFF3CC8F4)

    const val HUD_WIDTH_DP = 600
    const val HUD_PADDING_DP = 18
    const val HUD_GAP_DP = 10
    const val HUD_METER_HEIGHT_DP = 10
    val HUD_METER_TRACK = Color(0x33FFFFFF)
    val HUD_FLUENCY = listOf(Color(0xFF5FE6FC), Color(0xFFFFC46B), Color(0xFFFF9A4D), Color(0xFFFA6863))
    val HUD_HURRY = Color(0xFFFF6A4D)

    const val NOTICE_S = 4.5f

    const val READY_WAIT_MS = GateConfig.READY_WAIT_MS

    const val PROPS_BACK_MS = 3_500L

    const val TAP_AFTER_PRESS_MS = 700L
}
