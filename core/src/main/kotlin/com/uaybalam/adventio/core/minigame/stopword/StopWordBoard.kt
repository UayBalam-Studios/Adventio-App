package com.uaybalam.adventio.core.minigame.stopword

import com.uaybalam.adventio.core.config.StopWordConfigCore
import com.uaybalam.adventio.core.run.Difficulty
import com.uaybalam.adventio.core.run.Rng

typealias NineWord = List<Int>

data class StopWordRules(
    val length: Int,
    val alphabet: Int,
    val near: List<Int>,
    val tries: Int,
    val scans: Int = StopWordConfigCore.SCANS,
    val scanStrikes: Int = StopWordConfigCore.SCAN_STRIKES,
    val truths: Int = 0,
    val truthStrikes: Int = StopWordConfigCore.TRUTH_STRIKES,
    val timeS: Float = StopWordConfigCore.NO_CLOCK_S,
    val confirmS: Float = StopWordConfigCore.CONFIRM_MIN_S,
    val leverDegPerS: Float = StopWordConfigCore.LEVER_DEG_PER_S,
    val showPlaces: Boolean = false,
    val showShared: Boolean = true,
) {
    val words: Int get() = near.size + 1

    val timed: Boolean get() = timeS > 0f

    companion object {
        fun of(difficulty: Difficulty): StopWordRules =
            when (difficulty) {
                Difficulty.EASY ->
                    StopWordRules(
                        length = StopWordConfigCore.EASY_LENGTH,
                        alphabet = StopWordConfigCore.EASY_ALPHABET,
                        near = StopWordConfigCore.EASY_NEAR,
                        tries = StopWordConfigCore.EASY_TRIES,
                        showPlaces = true,
                    )
                Difficulty.NORMAL ->
                    StopWordRules(
                        length = StopWordConfigCore.NORMAL_LENGTH,
                        alphabet = StopWordConfigCore.NORMAL_ALPHABET,
                        near = StopWordConfigCore.NORMAL_NEAR,
                        tries = StopWordConfigCore.NORMAL_TRIES,
                    )
                Difficulty.HARD ->
                    StopWordRules(
                        length = StopWordConfigCore.HARD_LENGTH,
                        alphabet = StopWordConfigCore.HARD_ALPHABET,
                        near = StopWordConfigCore.HARD_NEAR,
                        tries = StopWordConfigCore.HARD_TRIES,
                        timeS = StopWordConfigCore.HARD_TIME_S,
                        showShared = false,
                    )
            }
    }
}

data class StopWordBoard(val words: List<NineWord>, val stop: Int) {
    val stopWord: NineWord get() = words[stop]

    fun inPlace(i: Int): Int = StopWordBoards.inPlace(words[i], stopWord)
}

object StopWordBoards {
    fun inPlace(
        a: NineWord,
        b: NineWord,
    ): Int = a.indices.count { a[it] == b[it] }

    fun shared(
        a: NineWord,
        b: NineWord,
    ): List<Int> = a.indices.filter { a[it] == b[it] }

    fun draw(
        rng: Rng,
        rules: StopWordRules,
    ): StopWordBoard {
        val alphabet = rng.shuffled((0 until StopWordConfigCore.GLYPHS).toList()).take(rules.alphabet)
        val stop = word(rng, alphabet, rules.length)
        val words = mutableListOf(stop)
        for (near in rng.shuffled(rules.near)) words += decoy(rng, alphabet, words, near)
        val order = rng.shuffled(words.indices.toList())
        return StopWordBoard(order.map { words[it] }, order.indexOf(0))
    }

    private fun word(
        rng: Rng,
        alphabet: List<Int>,
        length: Int,
    ): NineWord {
        val word = mutableListOf<Int>()
        while (word.size < length) {
            val glyph = alphabet[rng.nextInt(alphabet.size)]
            if (word.count { it == glyph } < StopWordConfigCore.MAX_REPEAT) word += glyph
        }
        return word
    }

    private fun decoy(
        rng: Rng,
        alphabet: List<Int>,
        words: List<NineWord>,
        near: Int,
    ): NineWord {
        val stop = words.first()
        var tries = 0
        while (true) {
            val kept = rng.shuffled(stop.indices.toList()).take(near).toSet()
            val candidate = stop.indices.map { if (it in kept) stop[it] else other(rng, alphabet, words, it) }
            tries++
            val strict = tries <= StopWordConfigCore.DECOY_TRIES
            val apart = words.all { it.size - inPlace(it, candidate) >= if (strict) StopWordConfigCore.MIN_DIFFERENCE else 1 }
            val plain = candidate.groupingBy { it }.eachCount().values.all { it <= StopWordConfigCore.MAX_REPEAT }
            if (apart && (plain || !strict)) return candidate
        }
    }

    private fun other(
        rng: Rng,
        alphabet: List<Int>,
        words: List<NineWord>,
        place: Int,
    ): Int {
        val stop = words.first()[place]
        while (true) {
            val copy = words.size > 1 && rng.nextDouble() < StopWordConfigCore.COPY_SHARE
            val glyph = if (copy) words[1 + rng.nextInt(words.size - 1)][place] else alphabet[rng.nextInt(alphabet.size)]
            if (glyph != stop) return glyph
        }
    }
}
