package com.uaybalam.adventio.ui.stages.room

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun HudMeter(
    progress: Float,
    fill: Color,
    track: Color,
    heightDp: Int,
) {
    Box(modifier = Modifier.fillMaxWidth().height(heightDp.dp).clip(CircleShape).background(track)) {
        Box(modifier = Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(heightDp.dp).background(fill))
    }
}
