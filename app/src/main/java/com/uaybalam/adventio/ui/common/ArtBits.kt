package com.uaybalam.adventio.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.ui.theme.AdventioArt
import com.uaybalam.adventio.ui.theme.AdventioShapes

fun monogramOf(text: String): String = text.removePrefix("The ").trim().take(1).uppercase()

@Composable
fun CompanionAvatar(
    companionId: String,
    size: Dp,
    modifier: Modifier = Modifier,
    art: String? = null,
    monogramStyle: TextStyle = PicoTheme.typography.headlineLarge,
    shape: Shape = CircleShape,
    ring: Color = PicoTheme.colorScheme.dividerLine,
    ringWidth: Dp = 2.dp,
) {
    AssetImage(
        assetPath = art,
        modifier = modifier.size(size).clip(shape).border(ringWidth, ring, shape),
    ) {
        PlaceholderArt(
            monogram = monogramOf(companionId),
            gradient = AdventioArt.companion(companionId),
            modifier = Modifier.fillMaxSize(),
            monogramStyle = monogramStyle,
        )
    }
}
