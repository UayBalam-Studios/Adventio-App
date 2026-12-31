package com.uaybalam.adventio.config

import androidx.compose.ui.graphics.Color
import com.pico.spatial.core.math.Color4

object BreachConfig {
    const val FOLDER = GateConfig.FOLDER
    const val FACTS = "breach.json"

    const val FADE_MS = 600L
    const val FADE_STEP_MS = 30L

    val BEACON_TINTS =
        listOf(
            Color4(1f, 0.70f, 0.28f, 1f),
            Color4(1f, 0.48f, 0.16f, 1f),
            Color4(1f, 0.23f, 0.12f, 1f),
        )

    const val BEACON_TOWARD_EYE_M = 0.04f

    const val GATE_VOICE_X_M = 0f
    const val GATE_VOICE_Y_M = 1.3f
    const val GATE_VOICE_Z_M = 0.1f

    const val HUD_WIDTH_DP = 560
    const val HUD_PADDING_DP = 20
    const val HUD_GAP_DP = 10
    const val HUD_BAR_HEIGHT_DP = 12
    const val HUD_METER_HEIGHT_DP = 8

    const val HUD_METER_STEP = 0.05f

    val HUD_GOOD = Color(0xFF9CC07D)
    val HUD_WARN = Color(0xFFE9B44C)
    val HUD_BAD = Color(0xFFE0573F)
    val HUD_TRACK = Color(0x33FFFFFF)
    val HUD_FINAL = Color(0xFFE9B44C)
    val HUD_SEVERITY = listOf(Color(0xFFFFB347), Color(0xFFFF7A2A), Color(0xFFFF3B1F))

    const val NOTICE_S = 2.4f

    const val BONUS_NOTICE_S = 4f

    const val READY_WAIT_MS = 60_000L

    const val TAP_AFTER_PRESS_MS = 700L
}
