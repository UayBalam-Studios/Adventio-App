package com.uaybalam.adventio.core.book

import com.uaybalam.adventio.core.config.BookConfigCore
import kotlin.math.roundToLong

sealed interface BookMotion {
    data class Open(val to: BookView) : BookMotion

    data class Close(val from: BookView) : BookMotion

    data class Turn(val from: BookView, val to: BookView) : BookMotion {
        val forward: Boolean get() = to.order > from.order
    }

    data class Crossfade(val from: BookView, val to: BookView) : BookMotion

    data object LayDown : BookMotion

    data object SlideAway : BookMotion

    data object SlideBack : BookMotion

    data object StandUp : BookMotion

    val name: String
        get() =
            when (this) {
                is Open -> "open"
                is Close -> "close"
                is Turn -> if (forward) "turn_forward" else "turn_back"
                is Crossfade -> "crossfade"
                LayDown -> "lay_down"
                SlideAway -> "slide_away"
                SlideBack -> "slide_back"
                StandUp -> "stand_up"
            }
}

object BookPlan {
    fun motions(
        from: BookView,
        to: BookView,
        reduceMotion: Boolean,
    ): List<BookMotion> {
        if (from == to) return emptyList()
        return when {
            to == BookView.AWAY -> away(from, reduceMotion)
            from == BookView.AWAY -> back(to, reduceMotion)
            from == BookView.COVER -> listOf(BookMotion.Open(to))
            to == BookView.COVER -> listOf(BookMotion.Close(from))
            else -> listOf(page(from, to, reduceMotion))
        }
    }

    fun durationMs(
        motion: BookMotion,
        reduceMotion: Boolean,
    ): Long {
        val base =
            when (motion) {
                is BookMotion.Open -> BookConfigCore.OPEN_MS
                is BookMotion.Close -> BookConfigCore.CLOSE_MS
                is BookMotion.Turn -> BookConfigCore.TURN_MS
                is BookMotion.Crossfade -> return BookConfigCore.CROSSFADE_MS
                BookMotion.LayDown -> BookConfigCore.LAY_DOWN_MS
                BookMotion.SlideAway, BookMotion.SlideBack -> BookConfigCore.SLIDE_MS
                BookMotion.StandUp -> BookConfigCore.STAND_UP_MS
            }
        return if (reduceMotion) (base * BookConfigCore.REDUCED_FACTOR).roundToLong() else base
    }

    fun screenFadeMs(
        fadeIn: Boolean,
        reduceMotion: Boolean,
    ): Long {
        val base = if (fadeIn) BookConfigCore.SCREEN_IN_MS else BookConfigCore.SCREEN_OUT_MS
        return if (reduceMotion) (base * BookConfigCore.REDUCED_FACTOR).roundToLong() else base
    }

    fun endsAt(
        from: BookView,
        motions: List<BookMotion>,
    ): BookView =
        motions.fold(from) { view, motion ->
            when (motion) {
                is BookMotion.Open -> motion.to
                is BookMotion.Close -> BookView.COVER
                is BookMotion.Turn -> motion.to
                is BookMotion.Crossfade -> motion.to
                BookMotion.LayDown, BookMotion.SlideBack -> BookView.BLANK
                BookMotion.SlideAway -> BookView.AWAY
                BookMotion.StandUp -> BookView.BLANK
            }
        }

    private fun page(
        from: BookView,
        to: BookView,
        reduceMotion: Boolean,
    ): BookMotion = if (reduceMotion) BookMotion.Crossfade(from, to) else BookMotion.Turn(from, to)

    private fun away(
        from: BookView,
        reduceMotion: Boolean,
    ): List<BookMotion> {
        val toBlank =
            when (from) {
                BookView.COVER -> listOf(BookMotion.Open(BookView.BLANK))
                BookView.BLANK -> emptyList()
                else -> listOf(page(from, BookView.BLANK, reduceMotion))
            }
        return toBlank + BookMotion.LayDown + BookMotion.SlideAway
    }

    private fun back(
        to: BookView,
        reduceMotion: Boolean,
    ): List<BookMotion> {
        val fromBlank =
            when (to) {
                BookView.COVER -> listOf(BookMotion.Close(BookView.BLANK))
                BookView.BLANK -> emptyList()
                else -> listOf(page(BookView.BLANK, to, reduceMotion))
            }
        return listOf(BookMotion.SlideBack, BookMotion.StandUp) + fromBlank
    }
}
