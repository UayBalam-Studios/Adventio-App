package com.uaybalam.adventio.core.audio

import com.uaybalam.adventio.core.config.SoundConfigCore
import com.uaybalam.adventio.core.content.PropAsset
import com.uaybalam.adventio.core.props.DisplayState
import com.uaybalam.adventio.core.props.SwingState

data class PropSounds(val swing: String?, val effect: String?, val display: String?, val displayOff: String?) {
    val any: Boolean get() = swing != null || effect != null || display != null || displayOff != null
}

object ObjectSoundPlan {
    fun of(asset: PropAsset): PropSounds =
        PropSounds(
            swing = asset.swing?.let { SoundConfigCore.SWING_BELL },
            effect = asset.effect?.let { SoundConfigCore.EFFECT_SOUNDS[it] },
            display = asset.display?.let { SoundConfigCore.DISPLAY_SOUNDS[it] },
            displayOff = asset.display?.let { SoundConfigCore.DISPLAY_OFF_SOUNDS[it] },
        )

    fun bell(state: SwingState): Boolean = state.moving

    fun effect(state: SwingState): Boolean = !state.paused && !state.reduceMotion

    fun hum(state: DisplayState): Boolean = state.on

    fun shutdown(
        from: DisplayState,
        to: DisplayState,
    ): Boolean = from.on && !to.on

    fun wings(clip: String?): Boolean = clip in SoundConfigCore.FLYING_CLIPS
}
