package com.uaybalam.adventio.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.core.theme.UiTheme

@Immutable
data class GenreTheme(
    val id: UiTheme,
    val type: GenreType,
    val roles: GenreRoles,
    val accentSoft: Color,
    val accentLine: Color,
    val panel: PanelLook,
    val screenBorder: Color,
    val screenBorderWidth: Dp,
    val button: ButtonLook,
    val card: CardLook,
    val avatarShape: Shape,
    val dots: DotLook,
    val chipShape: Shape,
    val pauseScrim: Color,
) {
    val text: Color get() = roles.labelPrimary
    val muted: Color get() = roles.labelSecondary
    val accent: Color get() = roles.interaction
    val border: Color get() = roles.dividerLine
}

@Immutable
data class GenreRoles(
    val labelPrimary: Color,
    val labelSecondary: Color,
    val interaction: Color,
    val dividerLine: Color,
    val error: Color,
    val alert: Color,
    val passable: Color,
)

@Immutable
data class Band(val color: Color, val from: Dp, val to: Dp)

enum class PanelPattern { NONE, SCAN_LINES, HATCHING }

enum class PanelDecoration { DIAMOND, BRACKETS, SLASHES }

@Immutable
data class PanelLook(
    val corner: Dp,
    val tint: List<Color>,
    val pattern: PanelPattern = PanelPattern.NONE,
    val patternColor: Color = Color.Transparent,
    val patternPeriod: Dp = 0.dp,
    val patternStripe: Dp = 0.dp,
    val bands: List<Band> = emptyList(),
    val innerGlow: Color? = null,
    val innerGlowWidth: Dp = 0.dp,
    val decoration: PanelDecoration,
    val diamond: List<Color> = emptyList(),
)

@Immutable
data class ButtonLook(
    val shape: Shape,
    val fill: List<Color>,
    val content: Color,
    val rings: List<Band> = emptyList(),
    val highlight: Color? = null,
    val secondaryFill: Color,
    val secondaryBorder: Color?,
    val iconShape: Shape,
)

@Immutable
data class CardLook(
    val shape: Shape,
    val fill: List<Color>,
    val border: Color,
    val dimFill: Color,
    val hoverFill: List<Color>,
    val hoverBorder: Color,
    val hoverBorderWidth: Dp,
    val hoverScale: Float,
    val hoverRing: Band? = null,
    val hoverGlow: Color? = null,
    val hoverGlowWidth: Dp = 0.dp,
    val hoverInnerGlow: Color? = null,
    val hoverInnerGlowWidth: Dp = 0.dp,
    val hoverShadow: Color? = null,
    val hoverShadowOffset: Dp = 0.dp,
)

@Immutable
data class DotLook(
    val width: Dp,
    val height: Dp,
    val shape: Shape,
    val gap: Dp,
    val rotation: Float,
    val on: Color,
    val off: Color,
)

@Immutable
data class ThemedStyle(val style: TextStyle, val upper: Boolean = false) {
    fun text(value: String): String = if (upper) value.uppercase() else value
}

@Immutable
data class GenreFontSpec(
    val display: FontFamily,
    val displayWeight: FontWeight,
    val displaySpacing: Float,
    val displayUpper: Boolean,
    val body: FontFamily,
    val bodyWeight: FontWeight,
    val label: FontFamily,
    val labelWeight: FontWeight,
    val labelSpacing: Float,
    val labelUpper: Boolean,
    val button: FontFamily,
    val buttonWeight: FontWeight,
    val button2Weight: FontWeight,
    val buttonSpacing: Float,
    val buttonUpper: Boolean,
    val cardWeight: FontWeight,
    val namePx: Float,
    val headPx: Float,
    val narrPx: Float,
    val cardPx: Float,
    val buttonPx: Float,
)

@Immutable
class GenreType(spec: GenreFontSpec) {
    val narration = TextStyle(fontFamily = spec.body, fontWeight = spec.bodyWeight, fontSize = consoleSp(spec.narrPx), lineHeight = consoleSp(spec.narrPx * NARRATION_LINE))
    val notice = narration.copy(fontWeight = FontWeight.Bold)

    val hint = TextStyle(fontFamily = spec.body, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Italic, fontSize = consoleSp(HINT_PX))

    val abilityLine = body(spec, ABILITY_LINE_PX)

    val note = body(spec, NOTE_PX)

    val caption = body(spec, CAPTION_PX)
    val armedCaption = body(spec, ARMED_CAPTION_PX)

    val option = TextStyle(fontFamily = spec.body, fontWeight = spec.cardWeight, fontSize = consoleSp(spec.cardPx), lineHeight = consoleSp(spec.cardPx * OPTION_LINE))
    val faceText = TextStyle(fontFamily = spec.body, fontWeight = FontWeight.SemiBold, fontSize = consoleSp(FACE_TEXT_PX))

    val countdown = TextStyle(fontFamily = GenreFonts.JetBrainsMono, fontWeight = FontWeight.Medium, fontSize = consoleSp(COUNTDOWN_PX))

    val name = display(spec, spec.namePx)
    val headline = display(spec, spec.headPx).let { it.copy(style = it.style.copy(lineHeight = consoleSp(spec.headPx * HEADLINE_LINE))) }
    val paused = display(spec, PAUSED_PX)

    val faceSafe = display(spec, FACE_SAFE_PX, spacing = 0f)
    val faceLosing = display(spec, FACE_LOSING_PX, spacing = 0f)

    val monogram = display(spec, MONOGRAM_PX, spacing = 0f).style

    val label = label(spec, LABEL_PX)
    val hintLabel = label(spec, HINT_LABEL_PX)

    val button = button(spec, spec.buttonPx, spec.buttonWeight)
    val button2 = button(spec, spec.buttonPx, spec.button2Weight)
    val ability = button(spec, ABILITY_PX, spec.button2Weight)
    val armed = button(spec, ARMED_PX, spec.buttonWeight)

    val danger = button(spec, DANGER_PX, spec.buttonWeight, spacing = 0f)
    val hurry = button(spec, HURRY_PX, spec.buttonWeight, spacing = 0f)

    val screenPaused = ThemedStyle(TextStyle(fontFamily = spec.display, fontWeight = spec.displayWeight, fontSize = screenSp(SCREEN_PAUSED_PX)), spec.displayUpper)
    val titleChip =
        ThemedStyle(
            TextStyle(fontFamily = spec.label, fontWeight = spec.labelWeight, fontSize = screenSp(TITLE_CHIP_PX), letterSpacing = spec.labelSpacing.em),
            spec.labelUpper,
        )

    private fun body(
        spec: GenreFontSpec,
        px: Float,
    ) = TextStyle(fontFamily = spec.body, fontWeight = FontWeight.Medium, fontSize = consoleSp(px))

    private fun display(
        spec: GenreFontSpec,
        px: Float,
        spacing: Float = spec.displaySpacing,
    ) = ThemedStyle(TextStyle(fontFamily = spec.display, fontWeight = spec.displayWeight, fontSize = consoleSp(px), letterSpacing = spacing.em), spec.displayUpper)

    private fun label(
        spec: GenreFontSpec,
        px: Float,
    ) = ThemedStyle(TextStyle(fontFamily = spec.label, fontWeight = spec.labelWeight, fontSize = consoleSp(px), letterSpacing = spec.labelSpacing.em), spec.labelUpper)

    private fun button(
        spec: GenreFontSpec,
        px: Float,
        weight: FontWeight,
        spacing: Float = spec.buttonSpacing,
    ) = ThemedStyle(TextStyle(fontFamily = spec.button, fontWeight = weight, fontSize = consoleSp(px), letterSpacing = spacing.em), spec.buttonUpper)

    private companion object {
        const val NARRATION_LINE = 1.45f
        const val OPTION_LINE = 1.3f
        const val HEADLINE_LINE = 1.05f
        const val HINT_PX = 20f
        const val ABILITY_LINE_PX = 15f
        const val NOTE_PX = 17f
        const val CAPTION_PX = 15f
        const val ARMED_CAPTION_PX = 13f
        const val FACE_TEXT_PX = 17f
        const val COUNTDOWN_PX = 20f
        const val PAUSED_PX = 42f
        const val FACE_SAFE_PX = 25f
        const val FACE_LOSING_PX = 24f
        const val MONOGRAM_PX = 26f
        const val LABEL_PX = 15f
        const val HINT_LABEL_PX = 14f
        const val ABILITY_PX = 17f
        const val ARMED_PX = 18f
        const val DANGER_PX = 15f
        const val HURRY_PX = 16f
        const val SCREEN_PAUSED_PX = 28f
        const val TITLE_CHIP_PX = 16f
    }
}

object GenreFixed {
    val DangerFill = Color(0x52742E2B)
    val DangerChip = Color(0xFFD33A3C)
    val SafeFill = Color(0x99185B37)
    val LosingFill = Color(0xB26F191A)
    val HurryFill = Color(0x8CB45000)
    val NoteIcon = Color(0xFFFF6F69)
    val ArmedFill = Color(0xBFB02A2D)
    val ArmedBorder = Color(0xFFFD736D)
    val ArmedCaption = Color(0xE0FFFFFF)
    val AvatarRing = Color(0x59FFFFFF)
    val ScreenDim = Color(0x8C080A0C)
    val RingTrack = Color(0x40FFFFFF)
    val OnDanger = Color(0xFFFFFFFF)

    val Hairline = consoleDp(1f)
    val StateBorderWidth = consoleDp(2f)
    val AvatarRingWidth = consoleDp(2f)
    val HoverLift = consoleDp(10f)

    val AbilityPadding = consoleDp(24f)
}

object GenreThemes {
    fun of(theme: UiTheme): GenreTheme? =
        when (theme) {
            UiTheme.LOBBY -> null
            UiTheme.FANTASY -> Fantasy
            UiTheme.SCIFI -> Scifi
            UiTheme.ACTION -> Action
        }

    val Fantasy =
        GenreTheme(
            id = UiTheme.FANTASY,
            type =
                GenreType(
                    GenreFontSpec(
                        display = GenreFonts.Cinzel,
                        displayWeight = FontWeight.Bold,
                        displaySpacing = 0.02f,
                        displayUpper = false,
                        body = GenreFonts.AlegreyaSans,
                        bodyWeight = FontWeight.Medium,
                        label = GenreFonts.Cinzel,
                        labelWeight = FontWeight.Bold,
                        labelSpacing = 0.06f,
                        labelUpper = false,
                        button = GenreFonts.Cinzel,
                        buttonWeight = FontWeight.Bold,
                        button2Weight = FontWeight.Bold,
                        buttonSpacing = 0.04f,
                        buttonUpper = false,
                        cardWeight = FontWeight.Bold,
                        namePx = 20f,
                        headPx = 42f,
                        narrPx = 24f,
                        cardPx = 23f,
                        buttonPx = 20f,
                    ),
                ),
            roles =
                GenreRoles(
                    labelPrimary = Color(0xFFF8EEDB),
                    labelSecondary = Color(0xCCF8EEDB),
                    interaction = Color(0xFFF2CC7A),
                    dividerLine = Color(0x99E6BD77),
                    error = Color(0xFFFA6863),
                    alert = Color(0xB2FFA659),
                    passable = Color(0xFF63D18F),
                ),
            accentSoft = Color(0x38C69449),
            accentLine = Color(0x99EBC573),
            panel =
                PanelLook(
                    corner = UiConfig.FANTASY_CONSOLE_CORNER_DP.dp,
                    tint =
                        listOf(
                            Color(0xB83E2A16),
                            Color(0xCC22160C),
                        ),
                    bands =
                        listOf(
                            Band(Color(0x40E6BD77), 0.dp, consoleDp(8f)),
                            Band(Color(0x59180F06), 0.dp, consoleDp(7f)),
                        ),
                    decoration = PanelDecoration.DIAMOND,
                    diamond =
                        listOf(
                            Color(0xFFFCE39F),
                            Color(0xFFBD853F),
                            Color(0xEB22160C),
                            Color(0xA6E6BD77),
                        ),
                ),
            screenBorder = Color(0x99E6BD77),
            screenBorderWidth = screenDp(2f),
            button =
                ButtonLook(
                    shape = RoundedCornerShape(consoleDp(14f)),
                    fill =
                        listOf(
                            Color(0xFFFADB90),
                            Color(0xFFD39747),
                        ),
                    content = Color(0xFF2A1907),
                    rings =
                        listOf(
                            Band(Color(0x8CEBC573), 0.dp, consoleDp(3f)),
                            Band(Color(0xB2221406), 0.dp, consoleDp(2f)),
                        ),
                    highlight = Color(0x8CFFFFFF),
                    secondaryFill = Color(0x14FFE2AA),
                    secondaryBorder = Color(0x8CE6BD77),
                    iconShape = CircleShape,
                ),
            card =
                CardLook(
                    shape = RoundedCornerShape(consoleDp(18f)),
                    fill =
                        listOf(
                            Color(0x1AFFE8BE),
                            Color(0x0AFFE8BE),
                        ),
                    border = Color(0x61E6BD77),
                    dimFill = Color(0x08FFE8BE),
                    hoverFill =
                        listOf(
                            Color(0x42FFD282),
                            Color(0x1AFFD282),
                        ),
                    hoverBorder = Color(0xFFF5CB70),
                    hoverBorderWidth = consoleDp(2f),
                    hoverScale = HOVER_SCALE,
                    hoverRing = Band(Color(0x24E8BE62), 0.dp, consoleDp(6f)),
                    hoverGlow = Color(0x59E9B452),
                    hoverGlowWidth = consoleDp(34f),
                ),
            avatarShape = CircleShape,
            dots =
                DotLook(
                    width = consoleDp(13f),
                    height = consoleDp(13f),
                    shape = RoundedCornerShape(consoleDp(3f)),
                    gap = consoleDp(12f),
                    rotation = DIAMOND_TURN,
                    on = Color(0xFFF2CC7A),
                    off = Color(0x38F8EEDB),
                ),
            chipShape = RoundedCornerShape(consoleDp(10f)),
            pauseScrim = Color(0xD61E1309),
        )

    val Scifi =
        GenreTheme(
            id = UiTheme.SCIFI,
            type =
                GenreType(
                    GenreFontSpec(
                        display = GenreFonts.ChakraPetch,
                        displayWeight = FontWeight.Bold,
                        displaySpacing = 0.04f,
                        displayUpper = true,
                        body = GenreFonts.IbmPlexSans,
                        bodyWeight = FontWeight.Medium,
                        label = GenreFonts.JetBrainsMono,
                        labelWeight = FontWeight.Medium,
                        labelSpacing = 0.12f,
                        labelUpper = true,
                        button = GenreFonts.ChakraPetch,
                        buttonWeight = FontWeight.Bold,
                        button2Weight = FontWeight.SemiBold,
                        buttonSpacing = 0.1f,
                        buttonUpper = true,
                        cardWeight = FontWeight.SemiBold,
                        namePx = 19f,
                        headPx = 40f,
                        narrPx = 22f,
                        cardPx = 21f,
                        buttonPx = 19f,
                    ),
                ),
            roles =
                GenreRoles(
                    labelPrimary = Color(0xFFE8F7FF),
                    labelSecondary = Color(0xCCCCEAFF),
                    interaction = Color(0xFF5FE6FC),
                    dividerLine = Color(0x806ADDF7),
                    error = Color(0xFFFA6863),
                    alert = Color(0xB2FFA659),
                    passable = Color(0xFF63D18F),
                ),
            accentSoft = Color(0x3325AFD2),
            accentLine = Color(0x9958E0F6),
            panel =
                PanelLook(
                    corner = UiConfig.SCIFI_CONSOLE_CORNER_DP.dp,
                    tint =
                        listOf(
                            Color(0xB8081E32),
                            Color(0xD104101C),
                        ),
                    pattern = PanelPattern.SCAN_LINES,
                    patternColor = Color(0x0978DCFF),
                    patternPeriod = consoleDp(4f),
                    patternStripe = consoleDp(1f),
                    innerGlow = Color(0x1A3CB4FF),
                    innerGlowWidth = consoleDp(40f),
                    decoration = PanelDecoration.BRACKETS,
                ),
            screenBorder = Color(0x996ADDF7),
            screenBorderWidth = screenDp(1f),
            button =
                ButtonLook(
                    shape = ChamferShape(consoleDp(14f)),
                    fill = listOf(Color(0xFF5FE6FC)),
                    content = Color(0xFF03141F),
                    secondaryFill = Color(0x1A78DCFF),
                    secondaryBorder = Color(0xA66ADDF7),
                    iconShape = ChamferShape(consoleDp(12f)),
                ),
            card =
                CardLook(
                    shape = ChamferShape(consoleDp(20f)),
                    fill = listOf(Color(0x0F78D2FF)),
                    border = Color(0x596ADDF7),
                    dimFill = Color(0x0878D2FF),
                    hoverFill =
                        listOf(
                            Color(0x3D78DCFF),
                            Color(0x1A78DCFF),
                        ),
                    hoverBorder = Color(0xFF65EEFD),
                    hoverBorderWidth = consoleDp(2f),
                    hoverScale = 1f,
                    hoverInnerGlow = Color(0x595AD2FF),
                    hoverInnerGlowWidth = consoleDp(28f),
                ),
            avatarShape = GenreShapes.Hexagon,
            dots =
                DotLook(
                    width = consoleDp(30f),
                    height = consoleDp(6f),
                    shape = RectangleShape,
                    gap = consoleDp(4f),
                    rotation = 0f,
                    on = Color(0xFF5FE6FC),
                    off = Color(0x38A0DCFF),
                ),
            chipShape = RectangleShape,
            pauseScrim = Color(0xE0040E18),
        )

    val Action =
        GenreTheme(
            id = UiTheme.ACTION,
            type =
                GenreType(
                    GenreFontSpec(
                        display = GenreFonts.Anton,
                        displayWeight = FontWeight.Normal,
                        displaySpacing = 0.03f,
                        displayUpper = true,
                        body = GenreFonts.BarlowSemiCondensed,
                        bodyWeight = FontWeight.SemiBold,
                        label = GenreFonts.BarlowSemiCondensed,
                        labelWeight = FontWeight.Bold,
                        labelSpacing = 0.12f,
                        labelUpper = true,
                        button = GenreFonts.Anton,
                        buttonWeight = FontWeight.Normal,
                        button2Weight = FontWeight.Normal,
                        buttonSpacing = 0.06f,
                        buttonUpper = true,
                        cardWeight = FontWeight.Bold,
                        namePx = 22f,
                        headPx = 56f,
                        narrPx = 25f,
                        cardPx = 23f,
                        buttonPx = 22f,
                    ),
                ),
            roles =
                GenreRoles(
                    labelPrimary = Color(0xFFFFFFFF),
                    labelSecondary = Color(0xC7FFFFFF),
                    interaction = Color(0xFFFF8A2B),
                    dividerLine = Color(0x24FFFFFF),
                    error = Color(0xFFFA6863),
                    alert = Color(0xB2FFA659),
                    passable = Color(0xFF63D18F),
                ),
            accentSoft = Color(0x38EF7926),
            accentLine = Color(0xB2FF8A2B),
            panel =
                PanelLook(
                    corner = UiConfig.ACTION_CONSOLE_CORNER_DP.dp,
                    tint =
                        listOf(
                            Color(0xD11C1814),
                            Color(0xE00C0A08),
                        ),
                    pattern = PanelPattern.HATCHING,
                    patternColor = Color(0x06FFFFFF),
                    patternPeriod = consoleDp(28f),
                    patternStripe = consoleDp(14f),
                    decoration = PanelDecoration.SLASHES,
                ),
            screenBorder = Color(0x33FFFFFF),
            screenBorderWidth = screenDp(1f),
            button =
                ButtonLook(
                    shape = ParallelogramShape(consoleDp(16f)),
                    fill = listOf(Color(0xFFFF8A2B)),
                    content = Color(0xFF140C04),
                    secondaryFill = Color(0x29FFFFFF),
                    secondaryBorder = null,
                    iconShape = RoundedCornerShape(consoleDp(4f)),
                ),
            card =
                CardLook(
                    shape = RoundedCornerShape(consoleDp(4f)),
                    fill = listOf(Color(0x0FFFFFFF)),
                    border = Color(0x24FFFFFF),
                    dimFill = Color(0x08FFFFFF),
                    hoverFill = listOf(Color(0x29FF8C28)),
                    hoverBorder = Color(0xFFFF8A2B),
                    hoverBorderWidth = consoleDp(3f),
                    hoverScale = HOVER_SCALE,
                    hoverShadow = Color(0x99F0772D),
                    hoverShadowOffset = consoleDp(7f),
                ),
            avatarShape = GenreShapes.Slant,
            dots =
                DotLook(
                    width = consoleDp(34f),
                    height = consoleDp(8f),
                    shape = ParallelogramShape(consoleDp(8f * SKEW_24)),
                    gap = consoleDp(6f),
                    rotation = 0f,
                    on = Color(0xFFFF8A2B),
                    off = Color(0x38FFFFFF),
                ),
            chipShape = RectangleShape,
            pauseScrim = Color(0xE60C0A08),
        )
}

object GenreOrnaments {
    val DiamondSize = consoleDp(20f)
    val DiamondTop = consoleDp(-11f)
    val DiamondDarkRing = consoleDp(3f)
    val DiamondGoldRing = consoleDp(4f)

    val LineGap = consoleDp(30f)
    val LineLength = consoleDp(160f)
    val LineWidth = consoleDp(1f)

    val BracketSize = consoleDp(36f)
    val BracketWidth = consoleDp(3f)
    val BracketOutset = consoleDp(7f)

    val SlashTop = consoleDp(-4f)
    val SlashHeight = consoleDp(8f)
    val Slashes = listOf(consoleDp(44f) to consoleDp(150f), consoleDp(204f) to consoleDp(26f))

    const val SLASH_SKEW = 0.5774f

    const val GLOW_RINGS = 12
    const val GLOW_EDGE_ALPHA = 0.5f
}

fun consoleDp(px: Float): Dp = (px * CONSOLE_SCALE).dp

fun consoleSp(px: Float): TextUnit = (px * CONSOLE_SCALE).sp

fun screenDp(px: Float): Dp = (px * SCREEN_SCALE).dp

fun screenSp(px: Float): TextUnit = (px * SCREEN_SCALE).sp

private const val CONSOLE_SCALE = 1.6f
private const val SCREEN_SCALE = 1600f / 1120f

private const val HOVER_SCALE = 1.03f

private const val DIAMOND_TURN = 45f

private const val SKEW_24 = 0.4452f
