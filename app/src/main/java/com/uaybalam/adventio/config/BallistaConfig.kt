package com.uaybalam.adventio.config

import androidx.compose.ui.graphics.Color
import com.pico.spatial.core.math.Color4

object BallistaConfig {
    const val FOLDER = "minigame"
    const val MODEL = "ballista"
    const val BOLT_MODEL = "bolt"
    const val RACK_MODEL = "bolt_rack"
    const val TRIGGER_MODEL = "trigger"

    const val FADE_MS = 450L
    const val FADE_STEP_MS = 30L

    const val DRUM_RATIO = 1f

    const val SUPPORT_MIN_STRETCH = 0.3f
    const val SUPPORT_MAX_STRETCH = 2f

    const val STRING_THICKNESS_M = 0.012f
    val STRING_COLOR = Color4(0.78f, 0.68f, 0.5f, 1f)

    const val BOLTS_IN_FLIGHT = 4

    const val GUIDE_DOT_DEG = 0.45f
    val GUIDE_COLOR = Color4(1f, 0.82f, 0.45f, 1f)
    const val GUIDE_OPACITY = 0.75f

    const val RETICLE_TEXTURE_PX = 256
    val RETICLE_STOPS = floatArrayOf(0f, 0.56f, 0.714f, 0.802f, 1f)
    val RETICLE_COLORS = intArrayOf(0x00FFDC8C, 0x00FFDC8C, 0xF2FFDC8C.toInt(), 0x80FFBE5A.toInt(), 0x00FF963C)
    val RETICLE_TINT = Color4(1f, 0.886f, 0.627f, 1f)

    const val RETICLE_RING_SHARE = 0.714f

    const val RETICLE_CLEAR = 1f
    const val RETICLE_EDGE_FADE = 0.6f

    val DEBUG_HEAD_COLOR = Color4(1f, 0.35f, 0.2f, 1f)
    val DEBUG_CHEST_COLOR = Color4(0.3f, 0.6f, 1f, 1f)
    const val DEBUG_SPHERE_OPACITY = 0.35f

    const val FIREBALL_BUNDLE = "fireball"
    const val FIREBALL_SCENE = "fireball"
    const val FIREBALL_BURST_SCENE = "fireball_burst"
    const val FIREBALL_POOL = 2
    const val FIREBALL_LINGER_MS = 1200L
    const val BURST_EMIT_MS = 120L

    const val FIREBALL_CORE_M = 0.13f
    const val FIREBALL_SHELL_M = 0.24f
    val FIREBALL_CORE_COLOR = Color4(1f, 0.78f, 0.35f, 1f)
    val FIREBALL_SHELL_COLOR = Color4(1f, 0.32f, 0.06f, 1f)
    const val FIREBALL_SHELL_OPACITY = 0.55f
    const val FIREBALL_PULSE = 0.12f
    const val FIREBALL_PULSE_HZ = 2.5f

    const val SPARK_START_M = 0.06f
    const val SPARK_END_M = 0.42f
    const val SPARK_MS = 350L
    val SPARK_HEAD_COLOR = Color4(1f, 0.92f, 0.6f, 1f)
    val SPARK_CHEST_COLOR = Color4(0.7f, 0.8f, 1f, 1f)
    const val SPARKS = 3

    const val HUD_X_M = -0.6f
    const val HUD_Y_M = 1.2f
    const val HUD_Z_M = 0.85f
    const val HUD_YAW_DEG = 34f

    const val HUD_SCALE = 1f

    const val HUD_WIDTH_DP = 520
    const val HUD_PADDING_DP = 20
    const val HUD_GAP_DP = 12
    const val HUD_PIP_DP = 16

    val HUD_FLARE = Color(0x66FF5A1F)

    val HUD_PIP_BURNT = Color(0xFFFF7A2A)
    val HUD_PIP_LEFT = Color(0x40FFFFFF)

    const val HUD_POLL_MS = 100L
    const val HUD_POLLS = 40
}
