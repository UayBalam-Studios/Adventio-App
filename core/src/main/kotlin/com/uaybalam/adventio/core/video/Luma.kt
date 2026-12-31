package com.uaybalam.adventio.core.video

object Luma {
    private const val LIMITED_BLACK = 16
    private const val LIMITED_SPAN = 219
    private const val FULL_SPAN = 255

    fun gray(y: Int, limited: Boolean): Int {
        if (!limited) return y.coerceIn(0, FULL_SPAN)
        val scaled = ((y - LIMITED_BLACK) * FULL_SPAN + LIMITED_SPAN / 2) / LIMITED_SPAN
        return scaled.coerceIn(0, FULL_SPAN)
    }

    fun table(limited: Boolean): IntArray = IntArray(FULL_SPAN + 1) { gray(it, limited) }
}
