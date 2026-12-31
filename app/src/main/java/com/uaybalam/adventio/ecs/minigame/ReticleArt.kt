package com.uaybalam.adventio.ecs.minigame

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import com.uaybalam.adventio.config.BallistaConfig

object ReticleArt {
    fun ring(): Bitmap {
        val px = BallistaConfig.RETICLE_TEXTURE_PX
        val bitmap = createBitmap(px, px)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)
        val half = px / 2f
        val paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(half, half, half, BallistaConfig.RETICLE_COLORS, BallistaConfig.RETICLE_STOPS, Shader.TileMode.CLAMP)
            }
        canvas.drawCircle(half, half, half, paint)
        return bitmap
    }
}
