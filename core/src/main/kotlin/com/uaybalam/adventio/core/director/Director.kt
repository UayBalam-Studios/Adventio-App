package com.uaybalam.adventio.core.director

import com.uaybalam.adventio.core.config.PlaybackConfig
import com.uaybalam.adventio.core.content.ClipIds

enum class BeatKind { SETTING, GATE, PRELUDE, SCENARIO, SAFE, DANGER, LOSS, EPILOGUE, BREACH, CONSOLE, CONSOLE_CUT, CONSOLE_WON }

data class Beat(val kind: BeatKind, val scene: Int? = null, val optionId: String? = null)

object Director {
    fun cue(beat: Beat, storyId: String): ClipCue =
        when (beat.kind) {
            BeatKind.SETTING -> ClipCue(ClipIds.storyClip(storyId, ClipIds.INTRO), loop = false)
            BeatKind.GATE -> ClipCue(ClipIds.storyClip(storyId, ClipIds.GATE_OFFER), loop = false)
            BeatKind.BREACH -> ClipCue(ClipIds.storyClip(storyId, ClipIds.BREACH_OFFER), loop = false)
            BeatKind.CONSOLE -> ClipCue(ClipIds.storyClip(storyId, ClipIds.CONSOLE_OFFER), loop = false)
            BeatKind.CONSOLE_CUT -> ClipCue(ClipIds.storyClip(storyId, ClipIds.CONSOLE_CUT), loop = false)
            BeatKind.CONSOLE_WON -> ClipCue(ClipIds.storyClip(storyId, ClipIds.CONSOLE_WIN), loop = false)
            BeatKind.PRELUDE -> ClipCue(ClipIds.storyClip(storyId, ClipIds.PRELUDE), loop = false)
            BeatKind.SCENARIO -> ClipCue(ClipIds.storyClip(storyId, "s${requireNotNull(beat.scene) + 1}"), loop = false)
            BeatKind.SAFE -> ClipCue(ClipIds.storyClip(storyId, requireNotNull(beat.optionId)), loop = false)
            BeatKind.DANGER -> ClipCue(ClipIds.storyClip(storyId, requireNotNull(beat.optionId)), loop = false)
            BeatKind.LOSS -> ClipCue(ClipIds.storyClip(storyId, requireNotNull(beat.optionId)), loop = false, fadeToBlackMs = PlaybackConfig.LOSS_FADE_MS)
            BeatKind.EPILOGUE -> ClipCue(ClipIds.storyClip(storyId, ClipIds.EPILOGUE), loop = false, grayAtEnd = false)
        }
}
