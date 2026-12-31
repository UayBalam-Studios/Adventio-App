package com.uaybalam.adventio.core.config

object DisplayConfigCore {
    const val ZOOM_MIN = 1.0f
    const val ZOOM_MAX = 1.3f
    const val ZOOM_SWEEP_S = 8f

    const val POWER_ON_MS = 400L

    const val FADE_OFF_MS = 800L

    val FLICKER_OFF: List<Pair<Long, Float>> =
        listOf(0L to 1f, 70L to 0.15f, 170L to 1f, 350L to 1f, 420L to 0.1f, 540L to 0.8f, 1000L to 0f)

    const val MAX_FLASH_HZ = 3f
    const val FLASH_DELTA = 0.1f
}
