package com.uaybalam.adventio.ui.common

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import com.uaybalam.adventio.ui.theme.Band
import com.uaybalam.adventio.ui.theme.CardLook
import com.uaybalam.adventio.ui.theme.GenreOrnaments
import com.uaybalam.adventio.ui.theme.GenreTheme
import com.uaybalam.adventio.ui.theme.PanelDecoration
import com.uaybalam.adventio.ui.theme.PanelLook
import com.uaybalam.adventio.ui.theme.PanelPattern
import kotlin.math.sqrt

fun fillBrush(colors: List<Color>): Brush = if (colors.size == 1) SolidColor(colors.first()) else Brush.verticalGradient(colors)

fun Modifier.genrePanel(
    look: GenreTheme,
    paused: Boolean,
): Modifier =
    drawBehind {
        val panel = look.panel
        val radius = CornerRadius(panel.corner.toPx())
        drawRoundRect(brush = fillBrush(panel.tint), cornerRadius = radius)
        patternBrush(panel)?.let { drawRoundRect(brush = it, cornerRadius = radius) }
        panel.innerGlow?.let { innerGlow(it, panel.innerGlowWidth.toPx()) }
        panel.bands.forEach { insetBand(it, radius.x) }
        if (paused) drawRoundRect(color = look.pauseScrim, cornerRadius = radius)
    }

fun Modifier.genreOrnaments(look: GenreTheme): Modifier = drawBehind { ornaments(look) }

fun Modifier.genreOrnamentsOnPanel(look: GenreTheme): Modifier =
    drawWithContent {
        drawContent()
        ornaments(look)
    }

fun Modifier.buttonRings(
    rings: List<Band>,
    highlight: Color?,
    shape: Shape,
): Modifier =
    if (rings.isEmpty() && highlight == null) {
        this
    } else {
        drawBehind {
            val radius = shape.cornerPx(size, this)
            rings.forEach { outsetBand(it, radius) }
        }.then(
            if (highlight == null) {
                Modifier
            } else {
                Modifier.drawWithClip(shape) { drawRect(color = highlight, size = Size(size.width, GenreOrnaments.LineWidth.toPx())) }
            },
        )
    }

fun Modifier.cardOuterHover(card: CardLook): Modifier =
    drawBehind {
        val outline = card.shape.createOutline(size, layoutDirection, this)
        val cardPath = Path().apply { addOutline(outline) }
        clipPath(cardPath, ClipOp.Difference) {
            card.hoverShadow?.let { shadow ->
                val offset = card.hoverShadowOffset.toPx()
                translate(offset, offset) { drawOutline(outline, shadow) }
            }
            val radius = card.shape.cornerPx(size, this)
            card.hoverGlow?.let { outerGlow(it, card.hoverGlowWidth.toPx(), radius) }
            card.hoverRing?.let { outsetBand(it, radius) }
        }
    }

fun Modifier.cardInnerHover(card: CardLook): Modifier =
    drawBehind {
        drawRect(brush = fillBrush(card.hoverFill))
        card.hoverInnerGlow?.let { innerGlow(it, card.hoverInnerGlowWidth.toPx()) }
    }

private fun Modifier.drawWithClip(
    shape: Shape,
    block: DrawScope.() -> Unit,
): Modifier =
    drawBehind {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }
        clipPath(path) { block() }
    }

private fun Shape.cornerPx(
    size: Size,
    density: androidx.compose.ui.unit.Density,
): Float = (this as? RoundedCornerShape)?.topStart?.toPx(size, density) ?: 0f

private fun DrawScope.patternBrush(panel: PanelLook): Brush? {
    val period = panel.patternPeriod.toPx()
    if (panel.pattern == PanelPattern.NONE || period <= 0f) return null
    val line = panel.patternColor
    val clear = line.copy(alpha = 0f)
    val stripe = (panel.patternStripe.toPx() / period).coerceIn(0f, 1f)
    val stops = arrayOf(0f to line, stripe to line, stripe to clear, 1f to clear)
    return when (panel.pattern) {
        PanelPattern.SCAN_LINES -> Brush.linearGradient(*stops, start = Offset(0f, size.height), end = Offset(0f, size.height - period), tileMode = TileMode.Repeated)
        PanelPattern.HATCHING -> {
            val step = period / sqrt(2f)
            Brush.linearGradient(*stops, start = Offset(size.width, size.height), end = Offset(size.width - step, size.height - step), tileMode = TileMode.Repeated)
        }
        PanelPattern.NONE -> null
    }
}

private fun DrawScope.innerGlow(
    color: Color,
    width: Float,
) {
    if (width <= 0f) return
    val edge = color.copy(alpha = color.alpha * GenreOrnaments.GLOW_EDGE_ALPHA)
    val clear = color.copy(alpha = 0f)
    drawRect(Brush.verticalGradient(listOf(edge, clear), startY = 0f, endY = width), size = Size(size.width, width))
    drawRect(
        Brush.verticalGradient(listOf(clear, edge), startY = size.height - width, endY = size.height),
        topLeft = Offset(0f, size.height - width),
        size = Size(size.width, width),
    )
    drawRect(Brush.horizontalGradient(listOf(edge, clear), startX = 0f, endX = width), size = Size(width, size.height))
    drawRect(
        Brush.horizontalGradient(listOf(clear, edge), startX = size.width - width, endX = size.width),
        topLeft = Offset(size.width - width, 0f),
        size = Size(width, size.height),
    )
}

private fun DrawScope.outerGlow(
    color: Color,
    width: Float,
    radius: Float,
) {
    val rings = GenreOrnaments.GLOW_RINGS
    val ring = width / rings
    for (i in 0 until rings) {
        val fade = 1f - (i + HALF) / rings
        val tint = color.copy(alpha = color.alpha * GenreOrnaments.GLOW_EDGE_ALPHA * fade)
        val d = ring * i + ring / 2
        drawRoundRect(tint, Offset(-d, -d), Size(size.width + 2 * d, size.height + 2 * d), CornerRadius(radius + d), Stroke(ring))
    }
}

private fun DrawScope.insetBand(
    band: Band,
    radius: Float,
) {
    val width = band.to.toPx() - band.from.toPx()
    val d = band.from.toPx() + width / 2
    drawRoundRect(band.color, Offset(d, d), Size(size.width - 2 * d, size.height - 2 * d), CornerRadius((radius - d).coerceAtLeast(0f)), Stroke(width))
}

private fun DrawScope.outsetBand(
    band: Band,
    radius: Float,
) {
    val width = band.to.toPx() - band.from.toPx()
    val d = band.from.toPx() + width / 2
    drawRoundRect(band.color, Offset(-d, -d), Size(size.width + 2 * d, size.height + 2 * d), CornerRadius(radius + d), Stroke(width))
}

private fun DrawScope.ornaments(look: GenreTheme) {
    when (look.panel.decoration) {
        PanelDecoration.DIAMOND -> diamond(look, size)
        PanelDecoration.BRACKETS -> brackets(look.accent, size)
        PanelDecoration.SLASHES -> slashes(look.accent)
    }
}

private fun DrawScope.diamond(
    look: GenreTheme,
    panel: Size,
) {
    val o = GenreOrnaments
    val colors = look.panel.diamond
    val center = panel.width / 2
    val lineGap = o.LineGap.toPx()
    val lineLength = o.LineLength.toPx()
    val lineWidth = o.LineWidth.toPx()
    val clear = look.accent.copy(alpha = 0f)
    val leftStart = center - lineGap - lineLength
    drawRect(Brush.horizontalGradient(listOf(clear, look.accent), startX = leftStart, endX = leftStart + lineLength), Offset(leftStart, -lineWidth), Size(lineLength, lineWidth))
    val rightStart = center + lineGap
    drawRect(Brush.horizontalGradient(listOf(look.accent, clear), startX = rightStart, endX = rightStart + lineLength), Offset(rightStart, -lineWidth), Size(lineLength, lineWidth))
    if (colors.size < DIAMOND_COLORS) return
    val side = o.DiamondSize.toPx()
    val topLeft = Offset(center - side / 2, o.DiamondTop.toPx())
    val dark = o.DiamondDarkRing.toPx()
    val gold = o.DiamondGoldRing.toPx()
    rotate(DIAMOND_TURN, pivot = Offset(center, topLeft.y + side / 2)) {
        drawRect(colors[GOLD_RING], Offset(topLeft.x - gold, topLeft.y - gold), Size(side + 2 * gold, side + 2 * gold))
        drawRect(colors[DARK_RING], Offset(topLeft.x - dark, topLeft.y - dark), Size(side + 2 * dark, side + 2 * dark))
        drawRect(Brush.linearGradient(listOf(colors[0], colors[1]), start = topLeft, end = Offset(topLeft.x + side, topLeft.y + side)), topLeft, Size(side, side))
    }
}

private fun DrawScope.brackets(
    color: Color,
    panel: Size,
) {
    val o = GenreOrnaments
    val arm = o.BracketSize.toPx()
    val width = o.BracketWidth.toPx()
    val out = o.BracketOutset.toPx()
    val left = -out
    val top = -out
    val right = panel.width + out
    val bottom = panel.height + out
    drawRect(color, Offset(left, top), Size(arm, width))
    drawRect(color, Offset(left, top), Size(width, arm))
    drawRect(color, Offset(right - arm, top), Size(arm, width))
    drawRect(color, Offset(right - width, top), Size(width, arm))
    drawRect(color, Offset(left, bottom - width), Size(arm, width))
    drawRect(color, Offset(left, bottom - arm), Size(width, arm))
    drawRect(color, Offset(right - arm, bottom - width), Size(arm, width))
    drawRect(color, Offset(right - width, bottom - arm), Size(width, arm))
}

private fun DrawScope.slashes(color: Color) {
    val o = GenreOrnaments
    val top = o.SlashTop.toPx()
    val height = o.SlashHeight.toPx()
    val shift = height / 2 * GenreOrnaments.SLASH_SKEW
    o.Slashes.forEach { (start, length) ->
        val x = start.toPx()
        val w = length.toPx()
        val path =
            Path().apply {
                moveTo(x + shift, top)
                lineTo(x + w + shift, top)
                lineTo(x + w - shift, top + height)
                lineTo(x - shift, top + height)
                close()
            }
        drawPath(path, color)
    }
}

private const val HALF = 0.5f
private const val DIAMOND_TURN = 45f
private const val DIAMOND_COLORS = 4
private const val DARK_RING = 2
private const val GOLD_RING = 3
