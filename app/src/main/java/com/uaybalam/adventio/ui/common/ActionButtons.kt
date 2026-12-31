package com.uaybalam.adventio.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonColors
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.LocalDisableAlpha
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.ui.theme.AdventioShapes
import com.uaybalam.adventio.ui.theme.GenreFixed
import com.uaybalam.adventio.ui.theme.GenreTheme
import com.uaybalam.adventio.ui.theme.LocalGenreTheme
import com.uaybalam.adventio.ui.theme.StoryType

@Composable
fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: Painter? = null,
    height: Dp = UiConfig.ACTION_BUTTON_HEIGHT_DP.dp,
) {
    val look = LocalGenreTheme.current
    if (look == null) {
        ActionButton(text, onClick, modifier, enabled, icon, ButtonDefaults.buttonColors(), height)
    } else {
        GenreActionButton(text, onClick, modifier, enabled, icon, height, look, primary = true)
    }
}

@Composable
fun SecondaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: Painter? = null,
    subtitle: String? = null,
    height: Dp = UiConfig.ACTION_BUTTON_HEIGHT_DP.dp,
) {
    val look = LocalGenreTheme.current
    if (look == null) {
        val colors =
            ButtonDefaults.buttonColors(
                containerColor = PicoTheme.colorScheme.fillTertiary,
                contentColor = PicoTheme.colorScheme.labelPrimary,
            )
        ActionButton(text, onClick, modifier, enabled, icon, colors, height, subtitle)
    } else {
        GenreActionButton(text, onClick, modifier, enabled, icon, height, look, primary = false)
    }
}

fun Modifier.genreButtonSurface(
    fill: Brush,
    shape: Shape,
    border: Color?,
    borderWidth: Dp,
    alpha: Float,
): Modifier =
    drawBehind {
        val outline = shape.createOutline(size, layoutDirection, this)
        drawOutline(outline, fill, alpha = alpha)
        if (border != null) drawOutline(outline, border, alpha = alpha, style = Stroke(borderWidth.toPx()))
    }

@Composable
private fun GenreActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    icon: Painter?,
    height: Dp,
    look: GenreTheme,
    primary: Boolean,
) {
    val button = look.button
    val alpha = if (enabled) 1f else LocalDisableAlpha.current
    val style = if (primary) StoryType.button else StoryType.button2
    val surface =
        if (primary) {
            Modifier
                .buttonRings(button.rings, button.highlight.takeIf { enabled }, button.shape)
                .genreButtonSurface(fillBrush(button.fill), button.shape, null, GenreFixed.Hairline, alpha)
        } else {
            Modifier.genreButtonSurface(fillBrush(listOf(button.secondaryFill)), button.shape, button.secondaryBorder, GenreFixed.Hairline, alpha)
        }
    val colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = if (primary) button.content else look.text)
    ActionButton(style.text(text), onClick, modifier.then(surface), enabled, icon, colors, height, shape = button.shape, textStyle = style.style)
}

@Composable
private fun ActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    icon: Painter?,
    colors: ButtonColors,
    height: Dp,
    subtitle: String? = null,
    shape: Shape = AdventioShapes.Pill,
    textStyle: androidx.compose.ui.text.TextStyle = PicoTheme.typography.titleLarge,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        size =
            ButtonDefaults.buttonSize(
                minWidth = UiConfig.ACTION_BUTTON_MIN_WIDTH_DP.dp,
                height = height,
            ),
        colors = colors,
        shape = shape,
    ) {
        if (icon != null) {
            Icon(painter = icon, contentDescription = null, modifier = Modifier.size(UiConfig.ACTION_ICON_DP.dp))
            Spacer(Modifier.width(UiConfig.ACTION_ICON_GAP_DP.dp))
        }
        if (subtitle == null) {
            Text(text = text, style = textStyle)
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = text, style = PicoTheme.typography.titleMedium, maxLines = 1)
                Text(text = subtitle, color = PicoTheme.colorScheme.labelSecondary, style = PicoTheme.typography.labelMedium, maxLines = 1)
            }
        }
    }
}
