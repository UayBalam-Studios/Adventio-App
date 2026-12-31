package com.uaybalam.adventio.core.minigame.stopword

import com.uaybalam.adventio.core.config.StopWordConfigCore
import com.uaybalam.adventio.core.minigame.MinigameResult
import com.uaybalam.adventio.core.run.Rng
import kotlin.math.ceil
import kotlin.math.min

sealed interface StopWordInput {
    val label: String

    data class Word(val index: Int) : StopWordInput {
        override val label = "word_$index"
    }

    data object Speak : StopWordInput {
        override val label = "speak"
    }

    data object Scan : StopWordInput {
        override val label = "scan"
    }

    data object Truth : StopWordInput {
        override val label = "truth"
    }

    data object Glass : StopWordInput {
        override val label = "glass"
    }

    data class Lever(val on: Boolean) : StopWordInput {
        override val label = if (on) "lever_hold" else "lever_release"
    }

    data class Pull(val deg: Float) : StopWordInput {
        override val label = "lever_pull"
    }
}

enum class StopWordPhase(val label: String) {
    SPEAK("speak"),
    GLASS("glass"),
    LEVER("lever"),
    OVER("over"),
}

enum class StrikeBy(val label: String) {
    SCAN("scan"),
    TRUTH("truth"),
}

data class SpokenWord(val word: Int, val inPlace: Int, val atS: Float)

data class StruckWord(val word: Int, val by: StrikeBy, val atS: Float)

sealed interface StopWordEvent {
    data class Chosen(val word: Int, val fromWord: Int?) : StopWordEvent

    data class Wrong(val word: Int, val inPlace: Int, val triesLeft: Int, val cables: Int) : StopWordEvent

    data class Stopped(val word: Int, val tries: Int) : StopWordEvent

    data class Struck(val words: List<Int>, val by: StrikeBy) : StopWordEvent

    data object GlassBroke : StopWordEvent

    data class LeverLetGo(val atDeg: Float) : StopWordEvent

    data class Slam(val atS: Float) : StopWordEvent

    data class Tick(val leftS: Int) : StopWordEvent

    data class Rejected(val input: String, val reason: String) : StopWordEvent

    data class Over(val result: MinigameResult, val atS: Float, val tries: Int, val leftS: Float) : StopWordEvent
}

data class StopWordState(
    val board: StopWordBoard,
    val rules: StopWordRules,
    val timeS: Float = 0f,
    val leftS: Float = rules.timeS,
    val phase: StopWordPhase = StopWordPhase.SPEAK,
    val phaseAtS: Float = 0f,
    val brokeAtS: Float? = null,
    val chosen: Int? = null,
    val chosenAtS: Float = 0f,
    val spoken: List<SpokenWord> = emptyList(),
    val struck: List<StruckWord> = emptyList(),
    val scansLeft: Int = rules.scans,
    val truthsLeft: Int = rules.truths,
    val held: Boolean = false,
    val leverDeg: Float = StopWordConfigCore.LEVER_REST_DEG,
    val result: MinigameResult? = null,
    val endedAtS: Float? = null,
    val rngState: Long,
    val rngDraws: Int,
) {
    val wrong: List<SpokenWord> get() = spoken.filter { it.word != board.stop }

    val triesLeft: Int get() = (rules.tries - wrong.size).coerceAtLeast(0)

    val fluency: Float get() = wrong.size.toFloat() / rules.tries

    val open: List<Int> get() = board.words.indices.filter { i -> spoken.none { it.word == i } && struck.none { it.word == i } }

    val cables: Int get() = StopWordClues.cables(wrong.size, rules.tries)

    val live: Boolean get() = phase == StopWordPhase.SPEAK
}

data class StopWordFrame(val state: StopWordState, val events: List<StopWordEvent>)

object StopWordClues {
    fun consistent(state: StopWordState): List<Int> =
        state.open.filter { i -> state.wrong.all { StopWordBoards.inPlace(state.board.words[i], state.board.words[it.word]) == it.inPlace } }

    fun sharedWith(
        state: StopWordState,
        word: Int,
    ): Map<Int, List<Int>> = state.wrong.associate { it.word to StopWordBoards.shared(state.board.words[word], state.board.words[it.word]) }

    fun cables(
        wrong: Int,
        tries: Int,
    ): Int = min(StopWordConfigCore.CABLES, ceil(wrong * StopWordConfigCore.CABLES / tries.toFloat()).toInt())

    fun raisedBy(
        cable: Int,
        tries: Int,
    ): Int = (1..tries).first { cables(it, tries) > cable }
}

object StopWordGame {
    fun start(
        seed: Long,
        rules: StopWordRules,
    ): StopWordState {
        val rng = Rng.seeded(seed xor StopWordConfigCore.SEED_SALT)
        val board = StopWordBoards.draw(rng, rules)
        return StopWordState(board = board, rules = rules, rngState = rng.state, rngDraws = rng.draws)
    }

    fun stopped(state: StopWordState): StopWordState =
        if (!state.live && state.result == null) {
            state
        } else {
            state.copy(phase = StopWordPhase.GLASS, phaseAtS = state.timeS, chosen = null, result = null, endedAtS = null, spoken = state.spoken.filter { it.word != state.board.stop } + SpokenWord(state.board.stop, state.rules.length, state.timeS))
        }

    fun step(
        state: StopWordState,
        inputs: List<StopWordInput>,
        dtS: Float,
    ): StopWordFrame {
        val h = dtS.coerceIn(0f, StopWordConfigCore.MAX_FRAME_S)
        if (state.result != null) return StopWordFrame(state.copy(timeS = state.timeS + h), emptyList())
        val run = StopWordStepper(state)
        inputs.forEach(run::apply)
        run.advance(h)
        return StopWordFrame(run.state, run.events)
    }
}

private class StopWordStepper(var state: StopWordState) {
    val events = mutableListOf<StopWordEvent>()
    private val rng = Rng.restore(state.rngState, state.rngDraws)

    fun apply(input: StopWordInput) {
        if (state.phase == StopWordPhase.OVER) return reject(input, "over")
        when (input) {
            is StopWordInput.Word -> word(input)
            StopWordInput.Speak -> {
                val chosen = state.chosen
                when {
                    state.phase != StopWordPhase.SPEAK -> reject(input, "done")
                    chosen == null -> reject(input, "none_chosen")
                    else -> confirm(input, chosen)
                }
            }
            StopWordInput.Scan ->
                when {
                    state.phase != StopWordPhase.SPEAK -> reject(input, "done")
                    state.scansLeft <= 0 -> reject(input, "no_scan")
                    strike(input, state.rules.scanStrikes, StrikeBy.SCAN) -> state = state.copy(scansLeft = state.scansLeft - 1)
                }
            StopWordInput.Truth ->
                when {
                    state.phase != StopWordPhase.SPEAK -> reject(input, "done")
                    state.truthsLeft <= 0 -> reject(input, "no_truth")
                    strike(input, state.rules.truthStrikes, StrikeBy.TRUTH) -> state = state.copy(truthsLeft = state.truthsLeft - 1)
                }
            StopWordInput.Glass ->
                when (state.phase) {
                    StopWordPhase.SPEAK -> reject(input, "live")
                    StopWordPhase.GLASS -> {
                        state = state.copy(phase = StopWordPhase.LEVER, phaseAtS = state.timeS, brokeAtS = state.timeS)
                        events += StopWordEvent.GlassBroke
                    }
                    else -> reject(input, "done")
                }
            is StopWordInput.Lever ->
                when {
                    !input.on -> letGo()
                    state.phase != StopWordPhase.LEVER -> reject(input, if (state.phase == StopWordPhase.SPEAK) "live" else "not_yet")
                    else -> state = state.copy(held = true)
                }
            is StopWordInput.Pull ->
                if (state.phase != StopWordPhase.LEVER) {
                    reject(input, if (state.phase == StopWordPhase.SPEAK) "live" else "not_yet")
                } else {
                    state = state.copy(leverDeg = (state.leverDeg + input.deg).coerceIn(StopWordConfigCore.LEVER_REST_DEG, StopWordConfigCore.LEVER_THROW_DEG))
                    if (state.leverDeg >= StopWordConfigCore.LEVER_THROW_DEG) slam(state.timeS)
                }
        }
        save()
    }

    private fun word(input: StopWordInput.Word) {
        val s = state
        when {
            s.phase != StopWordPhase.SPEAK -> reject(input, "done")
            input.index !in s.board.words.indices -> reject(input, "no_word")
            s.spoken.any { it.word == input.index } -> reject(input, "spoken")
            s.struck.any { it.word == input.index } -> reject(input, "struck")
            s.chosen == input.index -> confirm(input, input.index)
            else -> {
                state = s.copy(chosen = input.index, chosenAtS = s.timeS)
                events += StopWordEvent.Chosen(input.index, s.chosen)
                if (s.rules.confirmS <= 0f) speak(input.index)
            }
        }
    }

    private fun confirm(
        input: StopWordInput,
        word: Int,
    ) {
        if (state.timeS - state.chosenAtS < state.rules.confirmS) reject(input, "too_soon") else speak(word)
    }

    private fun speak(word: Int) {
        val s = state
        val inPlace = s.board.inPlace(word)
        state = s.copy(chosen = null, spoken = s.spoken + SpokenWord(word, inPlace, s.timeS))
        if (word == s.board.stop) {
            state = state.copy(phase = StopWordPhase.GLASS, phaseAtS = s.timeS)
            events += StopWordEvent.Stopped(word, state.spoken.size)
            return
        }
        events += StopWordEvent.Wrong(word, inPlace, state.triesLeft, state.cables)
        if (state.triesLeft == 0) over(MinigameResult.LOSE, s.timeS)
    }

    private fun strike(
        input: StopWordInput,
        count: Int,
        by: StrikeBy,
    ): Boolean {
        val s = state
        val room = (s.open.size - StopWordConfigCore.MIN_OPEN).coerceAtLeast(0)
        val gone = rng.shuffled(s.open.filter { it != s.board.stop }).take(min(count, room)).sorted()
        if (gone.isEmpty()) {
            reject(input, "nothing_left")
            return false
        }
        state = s.copy(struck = s.struck + gone.map { StruckWord(it, by, s.timeS) }, chosen = s.chosen.takeIf { it !in gone })
        events += StopWordEvent.Struck(gone, by)
        return true
    }

    private fun letGo() {
        if (!state.held) return
        state = state.copy(held = false)
        events += StopWordEvent.LeverLetGo(state.leverDeg)
    }

    fun advance(h: Float) {
        val start = state.timeS
        when (state.phase) {
            StopWordPhase.SPEAK -> if (state.rules.timed) patience(start, h)
            StopWordPhase.LEVER -> lever(start, h)
            else -> Unit
        }
        state = state.copy(timeS = start + h)
        save()
    }

    private fun patience(
        start: Float,
        h: Float,
    ) {
        val before = state.leftS
        val after = (before - h).coerceAtLeast(0f)
        state = state.copy(leftS = after)
        for (second in StopWordConfigCore.TICK_FROM_S downTo 1) if (before > second && after <= second) events += StopWordEvent.Tick(second)
        if (after <= 0f && before > 0f) over(MinigameResult.LOSE, start + before)
    }

    private fun lever(
        start: Float,
        h: Float,
    ) {
        val deg = state.leverDeg
        if (!state.held) {
            state = state.copy(leverDeg = (deg - StopWordConfigCore.LEVER_BACK_DEG_PER_S * h).coerceAtLeast(StopWordConfigCore.LEVER_REST_DEG))
            return
        }
        val home = (StopWordConfigCore.LEVER_THROW_DEG - deg) / state.rules.leverDegPerS
        if (home <= h) slam(start + home) else state = state.copy(leverDeg = deg + state.rules.leverDegPerS * h)
    }

    private fun slam(at: Float) {
        state = state.copy(leverDeg = StopWordConfigCore.LEVER_THROW_DEG, held = false)
        events += StopWordEvent.Slam(at)
        over(MinigameResult.WIN, at)
    }

    private fun over(
        result: MinigameResult,
        at: Float,
    ) {
        state = state.copy(phase = StopWordPhase.OVER, phaseAtS = at, chosen = null, held = false, result = result, endedAtS = at)
        events += StopWordEvent.Over(result, at, state.spoken.size, state.leftS)
    }

    private fun reject(
        input: StopWordInput,
        reason: String,
    ) {
        events += StopWordEvent.Rejected(input.label, reason)
    }

    private fun save() {
        state = state.copy(rngState = rng.state, rngDraws = rng.draws)
    }
}
