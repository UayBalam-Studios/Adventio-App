package com.uaybalam.adventio.core.director

data class ClipCue(val clipId: String, val loop: Boolean, val fadeToBlackMs: Long = 0L, val grayAtEnd: Boolean = true)
