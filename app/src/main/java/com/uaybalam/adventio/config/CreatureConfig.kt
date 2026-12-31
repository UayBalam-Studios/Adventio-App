package com.uaybalam.adventio.config

import com.pico.spatial.core.math.Color4

object CreatureConfig {
    const val FOLDER = "creatures"

    const val FIRE_EFFECT = "_fire"
    const val BUNDLE = ".bundle"

    val BAKED_FIRE_CLEAR = Color4(0f, 0f, 0f, 0f)

    const val APPROACH_S = 1.3f
    const val RETURN_S = 1.5f

    const val BREATH_FADE_S = 0.25f
    const val HOVER_FADE_S = 0.4f
    const val DOWN_FADE_S = 0.2f

    const val CLIP_FADE_S = 0.3f

    const val APPEAR_FADE_MS = TheaterConfig.PROP_FADE_MS
    const val APPEAR_STEP_MS = 16L

    const val POLL_MS = 100L

    const val FIRE_POLL_MS = 50L

    const val END_GRACE_MS = 500L
}
