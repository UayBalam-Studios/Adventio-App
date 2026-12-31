package com.uaybalam.adventio.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Constraints
import com.uaybalam.adventio.data.art.BitmapCache

val LocalBitmapCache = staticCompositionLocalOf<BitmapCache?> { null }

@Composable
fun AssetImage(
    assetPath: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    fallback: @Composable () -> Unit = {},
) {
    BoxWithConstraints(modifier = modifier) {
        val cache = LocalBitmapCache.current
        val widthPx = constraints.maxWidth.takeIf { it != Constraints.Infinity } ?: 0
        val heightPx = constraints.maxHeight.takeIf { it != Constraints.Infinity } ?: 0
        val bitmap by produceState<ImageBitmap?>(initialValue = null, assetPath, cache, widthPx, heightPx) {
            value = if (assetPath == null || cache == null) null else cache.load(assetPath, widthPx, heightPx)
        }
        val image = bitmap
        if (image == null) {
            fallback()
        } else {
            Image(bitmap = image, contentDescription = contentDescription, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}
