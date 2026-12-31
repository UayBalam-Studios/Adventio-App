package com.uaybalam.adventio.config

import androidx.compose.ui.graphics.Color
import com.pico.spatial.core.math.Color4

object GateConfig {
    const val FOLDER = "minigame"
    const val FACTS = "gate.json"

    const val FADE_MS = 600L
    const val FADE_STEP_MS = 30L

    val BEACON_TINT = Color4(1f, 0.6f, 0.28f, 1f)

    const val GATE_VOICE_X_M = 0.05f
    const val GATE_VOICE_Y_M = 1.0f
    const val GATE_VOICE_Z_M = 0.15f

    const val HUD_WIDTH_DP = 500
    const val HUD_PADDING_DP = 20
    const val HUD_GAP_DP = 10
    const val HUD_STEP_GAP_DP = 6
    const val HUD_MARK_DP = 26
    const val HUD_METER_HEIGHT_DP = 8

    const val HUD_METER_STEP = 0.02f

    val HUD_DONE = Color(0xFF8FD18B)
    val HUD_ACTIVE = Color(0xFFFFC060)
    val HUD_TODO = Color(0x66FFFFFF)
    val HUD_METER_FILL = Color(0xFFFFC060)
    val HUD_METER_TRACK = Color(0x33FFFFFF)
    val HUD_HURRY = Color(0xFFFF6A4D)

    const val NOTICE_S = 1.8f

    const val BONUS_NOTICE_S = 4f

    const val READY_WAIT_MS = 60_000L

    const val TAP_AFTER_PRESS_MS = 700L

    const val TICK_LOG_EVERY = 12
}
