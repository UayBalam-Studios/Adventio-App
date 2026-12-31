package com.uaybalam.adventio.core.config

import com.uaybalam.adventio.core.run.Difficulty

object RunConfig {
    const val DECISION_MS = 20_000L

    const val TIME_BONUS_S = 15f

    const val INTRO_MIN_MS = 4_000L
    const val BEAT_MIN_MS = 2_500L
    const val PRESENT_MS = 2_500L
    const val FLIP_MS = 900L
    const val DANGER_MS = 3_500L
    const val EPILOGUE_MIN_MS = 4_000L

    const val TIMER_WARNING_MS = 5_000L

    const val SCENES = 3

    const val RESUME_MAX_AGE_MS = 86_400_000L

    const val AUTOPLAY_CHOOSE_DELAY_MS = 1_000L

    fun charges(difficulty: Difficulty): Int = if (difficulty == Difficulty.EASY) 2 else 1

    fun hintsShown(difficulty: Difficulty): Boolean = difficulty == Difficulty.EASY

    fun decisionMs(difficulty: Difficulty): Long? = if (difficulty == Difficulty.HARD) DECISION_MS else null
}
