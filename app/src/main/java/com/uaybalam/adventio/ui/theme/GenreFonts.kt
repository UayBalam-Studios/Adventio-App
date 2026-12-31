package com.uaybalam.adventio.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.uaybalam.adventio.R

object GenreFonts {
    val Cinzel = FontFamily(variable(R.font.cinzel_variable, FontWeight.Bold))

    val AlegreyaSans =
        FontFamily(
            Font(R.font.alegreya_sans_medium, FontWeight.Medium),
            Font(R.font.alegreya_sans_bold, FontWeight.Bold),
            Font(R.font.alegreya_sans_medium_italic, FontWeight.Medium, FontStyle.Italic),
        )

    val ChakraPetch =
        FontFamily(
            Font(R.font.chakra_petch_semibold, FontWeight.SemiBold),
            Font(R.font.chakra_petch_bold, FontWeight.Bold),
        )

    val IbmPlexSans =
        FontFamily(
            variable(R.font.ibm_plex_sans_variable, FontWeight.Medium),
            variable(R.font.ibm_plex_sans_variable, FontWeight.SemiBold),
            variable(R.font.ibm_plex_sans_variable, FontWeight.Bold),
            variable(R.font.ibm_plex_sans_italic_variable, FontWeight.Medium, FontStyle.Italic),
        )

    val JetBrainsMono = FontFamily(variable(R.font.jetbrains_mono_variable, FontWeight.Medium))

    val Anton = FontFamily(Font(R.font.anton_regular, FontWeight.Normal))

    val BarlowSemiCondensed =
        FontFamily(
            Font(R.font.barlow_semi_condensed_medium, FontWeight.Medium),
            Font(R.font.barlow_semi_condensed_semibold, FontWeight.SemiBold),
            Font(R.font.barlow_semi_condensed_bold, FontWeight.Bold),
            Font(R.font.barlow_semi_condensed_semibold_italic, FontWeight.SemiBold, FontStyle.Italic),
        )

    @OptIn(ExperimentalTextApi::class)
    private fun variable(
        resId: Int,
        weight: FontWeight,
        style: FontStyle = FontStyle.Normal,
    ): Font = Font(resId, weight, style, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
}
