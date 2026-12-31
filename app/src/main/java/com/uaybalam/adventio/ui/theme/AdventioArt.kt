package com.uaybalam.adventio.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.core.graphics.toColorInt

data class ArtGradient(val light: Color, val dark: Color)

object AdventioArt {
    val Backdrop = Color(0xFF101018)

    val Black = Color(0xFF000000)

    val FadeMask =
        listOf(
            Color(0xFF000000),
            Color(0x00000000),
        )

    val Scrim = Color(0xA60F0F14)

    val LogoInk = Color(0xFF18171B)

    val LogoStops =
        listOf(
            Color(0xFFEBBD57),
            Color(0xFF4FA6E9),
            Color(0xFFEE8545),
        )

    private val Neutral = ArtGradient(Color(0xFF55504B), Backdrop)
    private val CompanionFallback = ArtGradient(Color(0xFF7A6FB0), Backdrop)

    private val genres =
        mapOf(
            "FANTASY" to ArtGradient(Color(0xFFE4B750), Color(0xFF502F08)),
            "SCIFI" to ArtGradient(Color(0xFF6BB9F8), Color(0xFF132E50)),
            "ACTION" to ArtGradient(Color(0xFFFF9858), Color(0xFF592715)),
        )

    private val companions =
        mapOf(
            "aldric" to ArtGradient(Color(0xFFE8BE62), Color(0xFF794819)),
            "rook" to ArtGradient(Color(0xFFFFA167), Color(0xFF833E2D)),
            "mara" to ArtGradient(Color(0xFF86C5FA), Color(0xFF285077)),
        )

    private val stories =
        mapOf(
            "fantasy-sunlit-grove" to ArtGradient(Color(0xFFDECC60), Color(0xFF244D26)),
        )

    fun genre(id: String?, accent: String? = null): ArtGradient {
        val known = genres[id]
        val light = accent?.let(::parseAccent) ?: return known ?: Neutral
        return ArtGradient(light, known?.dark ?: Backdrop)
    }

    fun companion(id: String?): ArtGradient = companions[id] ?: CompanionFallback

    fun story(id: String?, genreId: String?, accent: String? = null): ArtGradient = stories[id] ?: genre(genreId, accent)

    private fun parseAccent(value: String): Color? = runCatching { Color(value.toColorInt()) }.getOrNull()
}
