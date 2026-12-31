package com.uaybalam.adventio.config

object DisplayConfig {
    const val FRAME_MS = 16L

    const val ZOOM_TWEEN = true

    const val PARAM_UV_SCALE = "uv_scale"
    const val PARAM_POWER = "power"
    const val PARAM_GLOW = "glow"
    const val PARAM_LIFT = "lift"
    val PARAMS = listOf(PARAM_UV_SCALE, PARAM_POWER, PARAM_GLOW, PARAM_LIFT)

    const val GLOW = 3.0f

    const val LIFT = 1.5f

    const val GLOW_SUFFIX = "_glow"
    const val HALO = 1.0f

    const val GLOW_PARAM_COLOR = "color"
    const val GLOW_PARAM_BIAS = "bias"
    val GLOW_PARAMS = listOf(GLOW_PARAM_COLOR, GLOW_PARAM_BIAS, PARAM_POWER)

    const val HALO_BIAS = 0.03f

    fun materialPath(display: String): String = "$display/Root/$display/DefaultMaterial"

    fun glowMaterialPath(display: String): String = "$display/Root/$display$GLOW_SUFFIX/DefaultMaterial"
}
