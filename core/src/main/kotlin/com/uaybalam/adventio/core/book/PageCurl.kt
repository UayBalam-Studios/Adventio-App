package com.uaybalam.adventio.core.book

import com.uaybalam.adventio.core.config.BookConfigCore
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

object PageCurl {
    fun ease(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return if (c < 0.5f) 4 * c * c * c else 1 - (-2 * c + 2).pow(3) / 2
    }

    fun profile(
        p: Float,
        width: Float = BookConfigCore.PAGE_W_DP,
        segments: Int = BookConfigCore.CURL_SEGMENTS,
        out: FloatArray = FloatArray((segments + 1) * 3),
    ): FloatArray {
        require(out.size >= (segments + 1) * 3) { "out holds ${out.size} floats, needs ${(segments + 1) * 3}" }
        val e = ease(p)
        val bend = BookConfigCore.CURL_BEND * sin(2 * PI.toFloat() * p.coerceIn(0f, 1f))
        val ds = width / segments
        fun angle(t: Float): Float = PI.toFloat() * e + bend * t.pow(BookConfigCore.CURL_BEND_POWER)
        var x = 0f
        var z = 0f
        out[0] = 0f
        out[1] = 0f
        out[2] = angle(0f)
        for (i in 1..segments) {
            val mid = angle((i - 0.5f) / segments)
            x += cos(mid) * ds
            z += sin(mid) * ds
            out[i * 3] = x
            out[i * 3 + 1] = z
            out[i * 3 + 2] = angle(i.toFloat() / segments)
        }
        return out
    }
}
