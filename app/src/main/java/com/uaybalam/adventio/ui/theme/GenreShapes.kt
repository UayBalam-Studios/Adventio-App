package com.uaybalam.adventio.ui.theme

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

data class ChamferShape(val cut: Dp) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val c = with(density) { cut.toPx() }.coerceAtMost(minOf(size.width, size.height) / 2)
        val path =
            Path().apply {
                moveTo(c, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width, size.height - c)
                lineTo(size.width - c, size.height)
                lineTo(0f, size.height)
                lineTo(0f, c)
                close()
            }
        return Outline.Generic(path)
    }
}

data class ParallelogramShape(val slant: Dp) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val s = with(density) { slant.toPx() }.coerceAtMost(size.width / 2)
        val path =
            Path().apply {
                moveTo(s, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width - s, size.height)
                lineTo(0f, size.height)
                close()
            }
        return Outline.Generic(path)
    }
}

data class FractionPolygonShape(val points: List<Pair<Float, Float>>) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path =
            Path().apply {
                points.forEachIndexed { index, (x, y) ->
                    if (index == 0) moveTo(x * size.width, y * size.height) else lineTo(x * size.width, y * size.height)
                }
                close()
            }
        return Outline.Generic(path)
    }
}

object GenreShapes {
    val Hexagon =
        FractionPolygonShape(
            listOf(0.25f to 0.03f, 0.75f to 0.03f, 1f to 0.5f, 0.75f to 0.97f, 0.25f to 0.97f, 0f to 0.5f),
        )

    val Slant = FractionPolygonShape(listOf(0.12f to 0f, 1f to 0f, 0.88f to 1f, 0f to 1f))
}
