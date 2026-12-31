package com.uaybalam.adventio.core.run

class Rng private constructor(state: Long, draws: Int) {
    var state: Long = state
        private set
    var draws: Int = draws
        private set

    fun nextLong(): Long {
        var x = state
        x = x xor (x ushr 12)
        x = x xor (x shl 25)
        x = x xor (x ushr 27)
        state = x
        draws++
        return x * MULTIPLIER
    }

    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive" }
        return ((nextLong() ushr 33) % bound).toInt()
    }

    fun nextDouble(): Double = (nextLong() ushr 11) * DOUBLE_UNIT

    fun <T> shuffled(items: List<T>): List<T> {
        val result = items.toMutableList()
        for (i in result.lastIndex downTo 1) {
            val j = nextInt(i + 1)
            val swap = result[i]
            result[i] = result[j]
            result[j] = swap
        }
        return result
    }

    companion object {
        private const val MULTIPLIER = 0x2545F4914F6CDD1DL
        private val GOLDEN = 0x9E3779B97F4A7C15UL.toLong()
        private const val DOUBLE_UNIT = 1.0 / (1L shl 53)

        fun seeded(seed: Long): Rng = Rng((seed xor GOLDEN).takeIf { it != 0L } ?: 1L, 0)

        fun restore(state: Long, draws: Int): Rng = Rng(state, draws)
    }
}
