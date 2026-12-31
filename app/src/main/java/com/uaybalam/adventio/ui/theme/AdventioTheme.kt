package com.uaybalam.adventio.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Typography
import com.uaybalam.adventio.core.config.SettingsConfig
import com.uaybalam.adventio.data.art.BitmapCache
import com.uaybalam.adventio.ui.common.LocalBitmapCache

@Composable
fun AdventioTheme(content: @Composable () -> Unit) {
    PicoTheme {
        val picoTypography = PicoTheme.typography
        val typography = remember(picoTypography) { picoTypography.scaledBy(AdventioType.THEATER_SCALE) }
        val console = remember(picoTypography) { picoTypography.consoleSized() }
        CompositionLocalProvider(LocalConsoleTypography provides console) {
            PicoTheme(typography = typography, content = content)
        }
    }
}

val LocalConsoleTypography = staticCompositionLocalOf<Typography?> { null }

@Composable
fun ConsoleTheme(content: @Composable () -> Unit) {
    val console = LocalConsoleTypography.current
    if (console == null) content() else PicoTheme(colorScheme = PicoTheme.colorScheme, typography = console, content = content)
}

val LocalTextScale = compositionLocalOf { SettingsConfig.DEFAULT_TEXT_SCALE }

val LocalReduceMotion = compositionLocalOf { false }

@Composable
fun AdventioReading(
    textScale: Float,
    reduceMotion: Boolean,
    bitmaps: BitmapCache,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalTextScale provides textScale,
        LocalReduceMotion provides reduceMotion,
        LocalBitmapCache provides bitmaps,
        content = content,
    )
}

object AdventioType {
    const val THEATER_SCALE = 1.625f

    const val WORDMARK_SCALE = 3f

    fun wordmark(display: TextStyle): TextStyle = display.scaledBy(WORDMARK_SCALE)

    object ConsoleSp {
        const val DISPLAY_LARGE = 74f

        const val DISPLAY_MEDIUM = 58f

        const val DISPLAY_SMALL = 41f

        const val TITLE_LARGE = 34f

        const val TITLE_MEDIUM = 32f

        const val BODY_LARGE = 35f

        const val BODY_MEDIUM = 26f
        const val BODY_SMALL = 22f

        const val LABEL_LARGE = 25f

        const val LABEL_MEDIUM = 22f

        const val OTHER_SCALE = BODY_LARGE / 16f
    }

    @Composable
    @ReadOnlyComposable
    fun reading(style: TextStyle): TextStyle = style.scaledBy(LocalTextScale.current)
}

private fun Typography.consoleSized(): Typography =
    Typography(
        bodyLarge = bodyLarge.sizedTo(AdventioType.ConsoleSp.BODY_LARGE),
        bodyLargeMultiline = bodyLargeMultiline.sizedTo(AdventioType.ConsoleSp.BODY_LARGE),
        bodyMedium = bodyMedium.sizedTo(AdventioType.ConsoleSp.BODY_MEDIUM),
        bodyMediumMultiline = bodyMediumMultiline.sizedTo(AdventioType.ConsoleSp.BODY_MEDIUM),
        bodySmall = bodySmall.sizedTo(AdventioType.ConsoleSp.BODY_SMALL),
        bodyTiny = bodyTiny.scaledBy(AdventioType.ConsoleSp.OTHER_SCALE),
        displayLarge = displayLarge.sizedTo(AdventioType.ConsoleSp.DISPLAY_LARGE),
        displayMedium = displayMedium.sizedTo(AdventioType.ConsoleSp.DISPLAY_MEDIUM),
        displaySmall = displaySmall.sizedTo(AdventioType.ConsoleSp.DISPLAY_SMALL),
        headlineLarge = headlineLarge.scaledBy(AdventioType.ConsoleSp.OTHER_SCALE),
        headlineMedium = headlineMedium.scaledBy(AdventioType.ConsoleSp.OTHER_SCALE),
        headlineSmall = headlineSmall.scaledBy(AdventioType.ConsoleSp.OTHER_SCALE),
        labelLarge = labelLarge.sizedTo(AdventioType.ConsoleSp.LABEL_LARGE),
        labelMedium = labelMedium.sizedTo(AdventioType.ConsoleSp.LABEL_MEDIUM),
        labelSmall = labelSmall.scaledBy(AdventioType.ConsoleSp.OTHER_SCALE),
        titleLarge = titleLarge.sizedTo(AdventioType.ConsoleSp.TITLE_LARGE),
        titleMedium = titleMedium.sizedTo(AdventioType.ConsoleSp.TITLE_MEDIUM),
        titleSmall = titleSmall.scaledBy(AdventioType.ConsoleSp.OTHER_SCALE),
    )

private fun TextStyle.sizedTo(sp: Float): TextStyle = if (fontSize.type == TextUnitType.Sp) scaledBy(sp / fontSize.value) else this

private fun Typography.scaledBy(factor: Float): Typography =
    Typography(
        bodyLarge = bodyLarge.scaledBy(factor),
        bodyLargeMultiline = bodyLargeMultiline.scaledBy(factor),
        bodyMedium = bodyMedium.scaledBy(factor),
        bodyMediumMultiline = bodyMediumMultiline.scaledBy(factor),
        bodySmall = bodySmall.scaledBy(factor),
        bodyTiny = bodyTiny.scaledBy(factor),
        displayLarge = displayLarge.scaledBy(factor),
        displayMedium = displayMedium.scaledBy(factor),
        displaySmall = displaySmall.scaledBy(factor),
        headlineLarge = headlineLarge.scaledBy(factor),
        headlineMedium = headlineMedium.scaledBy(factor),
        headlineSmall = headlineSmall.scaledBy(factor),
        labelLarge = labelLarge.scaledBy(factor),
        labelMedium = labelMedium.scaledBy(factor),
        labelSmall = labelSmall.scaledBy(factor),
        titleLarge = titleLarge.scaledBy(factor),
        titleMedium = titleMedium.scaledBy(factor),
        titleSmall = titleSmall.scaledBy(factor),
    )

private fun TextStyle.scaledBy(factor: Float): TextStyle =
    if (factor == 1f) this else copy(fontSize = fontSize.scaledBy(factor), lineHeight = lineHeight.scaledBy(factor), letterSpacing = letterSpacing.scaledBy(factor))

private fun TextUnit.scaledBy(factor: Float): TextUnit = if (type == TextUnitType.Sp) this * factor else this
