package com.uaybalam.adventio.core.settings

import com.uaybalam.adventio.core.config.ScreenSize
import com.uaybalam.adventio.core.config.SettingsConfig
import kotlin.math.abs

data class Settings(
    val soundEffects: Boolean = true,
    val textScale: Float = SettingsConfig.DEFAULT_TEXT_SCALE,
    val reduceMotion: Boolean = false,
    val narration: Boolean = true,
    val music: Boolean = true,
    val screenSize: ScreenSize = ScreenSize.DEFAULT,
) {
    companion object {
        fun textScaleOrNull(value: Float): Float? = SettingsConfig.TEXT_SCALES.firstOrNull { abs(it - value) < SettingsConfig.TEXT_SCALE_TOLERANCE }

        fun textScaleOf(value: Float): Float = textScaleOrNull(value) ?: SettingsConfig.DEFAULT_TEXT_SCALE
    }
}
