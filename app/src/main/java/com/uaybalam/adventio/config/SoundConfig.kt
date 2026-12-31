package com.uaybalam.adventio.config

object SoundConfig {
    const val DEFAULT_VOLUME = 0.8f
    val VOLUMES =
        mapOf(
            "rukul_wings" to 0.7f,
            "rukul_roar" to 1f,
            "rukul_fire" to 1f,
            "rukul_thud" to 1f,
            "ballista_click" to 0.5f,
            "ballista_lock" to 0.8f,
            "ballista_load" to 0.7f,
            "ballista_twang" to 1f,
            "bolt_head" to 1f,
            "bolt_chest" to 0.9f,
            "fireball_flight" to 0.8f,
            "fireball_burst" to 1f,
            "gate_tick" to 0.5f,
            "gate_click" to 0.7f,
            "gate_clunk" to 1f,
            "gate_latch" to 0.8f,
            "gate_buzz" to 0.7f,
            "gate_thud" to 1f,
            "gate_chime" to 0.8f,
            "gate_drums" to 1f,
            "breach_ram" to 1f,
            "breach_crack" to 0.8f,
            "breach_creak" to 0.6f,
            "breach_clink" to 0.45f,
            "breach_knock" to 0.7f,
            "breach_chop" to 0.7f,
            "breach_burst" to 1f,
            "stopword_pick" to 0.5f,
            "stopword_wrong" to 0.9f,
            "stopword_scan" to 0.7f,
            "stopword_silence" to 0.9f,
            "stopword_cable" to 0.7f,
            "stopword_lunge" to 1f,
            "stopword_glass" to 1f,
            "stopword_slam" to 1f,
            "swing_bell" to 0.5f,
            "fireflies" to 0.35f,
            "a9_hum" to 0.45f,
            "a9_power_down" to 0.8f,
        )

    const val DUCKED_SHARE = 0.4f

    const val REVERB = 0.6f
    const val DIRECTIVITY_PATTERN = 0f
    const val DIRECTIVITY_SHARPNESS = 1f

    const val MAX_CONTROLLERS = 32

    const val STOP_FADE_MS = 300L

    const val FOLLOW_MS = 50L

    const val IMPACT_POLL_MS = 30L
}
