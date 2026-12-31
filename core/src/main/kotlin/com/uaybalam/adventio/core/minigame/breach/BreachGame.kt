package com.uaybalam.adventio.core.minigame.breach

import com.uaybalam.adventio.core.config.BreachConfigCore
import com.uaybalam.adventio.core.minigame.MinigameResult
import com.uaybalam.adventio.core.run.Rng
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class BreachCause(val label: String) {
    RAM("ram"),
    AXE("axe"),
    TEST("test"),
}

sealed interface BreachInput {
    val label: String

    data class Press(val target: BreachTarget, val on: Boolean) : BreachInput {
        override val label = "${if (on) "press" else "release"}_${target.id}"
    }

    data class Hit(val target: BreachTarget) : BreachInput {
        override val label = "hit_${target.id}"
    }

    data object Ram : BreachInput {
        override val label = "ram"
    }

    data class Fix(val target: BreachTarget) : BreachInput {
        override val label = "fix_${target.id}"
    }

    data class Time(val s: Float) : BreachInput {
        override val label = "time"
    }

    data class Integrity(val value: Float) : BreachInput {
        override val label = "integrity"
    }
}

sealed interface BreachEvent {
    data class Blow(val parts: Int) : BreachEvent

    data class Damaged(val target: BreachTarget, val level: Int, val cause: BreachCause) : BreachEvent

    data class BoardBroke(val target: BreachTarget, val cause: BreachCause) : BreachEvent

    data class OverHit(val target: BreachTarget) : BreachEvent

    data class Axe(val target: BreachTarget) : BreachEvent

    data class Hold(val target: BreachTarget, val pressed: BreachTarget) : BreachEvent

    data class Sound(val target: BreachTarget) : BreachEvent

    data class Strike(val target: BreachTarget) : BreachEvent

    data class Repaired(val target: BreachTarget, val level: Int) : BreachEvent

    data class Boarded(val target: BreachTarget) : BreachEvent

    data class BoardDown(val target: BreachTarget) : BreachEvent

    data class Nail(val target: BreachTarget, val index: Int) : BreachEvent

    data class Tick(val leftS: Int) : BreachEvent

    data class Over(val result: MinigameResult, val atS: Float, val integrity: Float, val at: BreachTarget?) : BreachEvent
}

data class BreachPart(
    val level: Int = 0,
    val progress: Float = 0f,
    val touchedAtS: Float = NEVER,
    val changedAtS: Float = NEVER,
    val fromLevel: Int = 0,
    val boarded: Boolean = false,
    val boardAtS: Float = NEVER,
    val brokeAtS: Float = NEVER,
    val boardSeq: Int = 0,
) {
    companion object {
        const val NEVER = Float.NEGATIVE_INFINITY
    }
}

enum class BreachBand { GOOD, WARN, BAD }

enum class BreachRating(val label: String) {
    UNBREAKABLE("unbreakable"),
    WELL_HELD("well_held"),
    BARELY_HELD("barely_held"),
}

data class BreachRules(
    val timeS: Float = BreachConfigCore.TIME_S,
    val firstHitS: Float = BreachConfigCore.FIRST_HIT_S,
    val pace: Float = 1f,
    val hitIntegrity: Float = BreachConfigCore.HIT_INTEGRITY,
    val overHitIntegrity: Float = BreachConfigCore.OVER_HIT_INTEGRITY,
    val axeFromS: Float = BreachConfigCore.AXE_FROM_S,
    val repairScale: Float = 1f,
    val drainScale: Float = 1f,
    val snap: Boolean = true,
) {
    companion object {
        val DEFAULT = BreachRules()
    }
}

data class BreachState(
    val timeS: Float = 0f,
    val integrity: Float = BreachConfigCore.INTEGRITY,
    val parts: List<BreachPart> = BreachTarget.entries.map { BreachPart() },
    val nextHitS: Float,
    val nextAxeS: Float,
    val holding: BreachTarget? = null,
    val strikePhase: Float = BreachConfigCore.STRIKE_REST_PHASE,
    val repairs: Int = 0,
    val boards: Int = 0,
    val lastTick: Int = -1,
    val joltAtS: Float = BreachPart.NEVER,
    val joltAmp: Float = 0f,
    val result: MinigameResult? = null,
    val endedAtS: Float? = null,
    val breachAt: BreachTarget? = null,
    val rngState: Long,
    val rngDraws: Int,
    val rules: BreachRules = BreachRules.DEFAULT,
    val neighbours: Map<BreachTarget, List<BreachTarget>> = emptyMap(),
) {
    fun part(target: BreachTarget): BreachPart = parts[target.ordinal]

    val leftS: Float get() = max(0f, rules.timeS - timeS)

    val damaged: List<BreachTarget> get() = BreachTarget.entries.filter { part(it).level > 0 }

    fun severity(target: BreachTarget): Int = BreachGame.severity(target, part(target).level)

    val held: BreachTarget? get() = holding?.takeIf { result == null && part(it).level > 0 }

    val percent: Int get() = max(0f, integrity).roundToInt()

    val band: BreachBand
        get() =
            when {
                integrity <= BreachConfigCore.BAD_AT -> BreachBand.BAD
                integrity <= BreachConfigCore.WARN_AT -> BreachBand.WARN
                else -> BreachBand.GOOD
            }

    val rating: BreachRating?
        get() =
            when {
                result != MinigameResult.WIN -> null
                percent >= BreachConfigCore.RATING_UNBREAKABLE -> BreachRating.UNBREAKABLE
                percent >= BreachConfigCore.RATING_WELL -> BreachRating.WELL_HELD
                else -> BreachRating.BARELY_HELD
            }
}

data class BreachFrame(val state: BreachState, val events: List<BreachEvent>)

object BreachGame {
    fun start(
        seed: Long,
        rules: BreachRules = BreachRules.DEFAULT,
        neighbours: Map<BreachTarget, List<BreachTarget>> = emptyMap(),
    ): BreachState {
        val rng = Rng.seeded(seed xor BreachConfigCore.SEED_SALT)
        return BreachState(
            nextHitS = rules.firstHitS,
            nextAxeS = rules.axeFromS + 1f,
            rngState = rng.state,
            rngDraws = rng.draws,
            rules = rules,
            neighbours = neighbours,
        )
    }

    fun step(
        state: BreachState,
        inputs: List<BreachInput>,
        dtS: Float,
    ): BreachFrame {
        val h = dtS.coerceIn(0f, BreachConfigCore.MAX_FRAME_S)
        if (state.result != null) return BreachFrame(state.copy(timeS = state.timeS + h), emptyList())
        val run = BreachStepper(state)
        inputs.forEach(run::apply)
        run.advance(h)
        return BreachFrame(run.state, run.events)
    }

    fun severity(
        target: BreachTarget,
        level: Int,
    ): Int =
        when (target.kind) {
            BreachKind.PANEL -> min(3, level)
            BreachKind.HINGE -> if (level >= 2) 3 else if (level == 1) 2 else 0
            BreachKind.LOCK -> if (level > 0) 2 else 0
        }

    fun drain(state: BreachState): Float =
        BreachTarget.entries.sumOf { target ->
            val table = drainTable(target.kind)
            table[state.part(target).level.coerceIn(0, table.lastIndex)].toDouble()
        }.toFloat()

    fun gapS(atS: Float): Float {
        val i = BreachConfigCore.RAM_UNTIL_S.indexOfFirst { atS < it }
        return if (i < 0) BreachConfigCore.RAM_GAP_S.last() else BreachConfigCore.RAM_GAP_S[i]
    }

    fun repairS(kind: BreachKind): Float =
        when (kind) {
            BreachKind.PANEL -> BreachConfigCore.REPAIR_PANEL_S
            BreachKind.HINGE -> BreachConfigCore.REPAIR_HINGE_S
            BreachKind.LOCK -> BreachConfigCore.REPAIR_LOCK_S
        }

    private fun drainTable(kind: BreachKind): List<Float> =
        when (kind) {
            BreachKind.PANEL -> BreachConfigCore.DRAIN_PANEL
            BreachKind.HINGE -> BreachConfigCore.DRAIN_HINGE
            BreachKind.LOCK -> BreachConfigCore.DRAIN_LOCK
        }

    fun weight(target: BreachTarget): Float = if (target.kind == BreachKind.PANEL) BreachConfigCore.PANEL_ROW_WEIGHT[target.row - 1] else 1f

    fun kindWeight(kind: BreachKind): Float =
        when (kind) {
            BreachKind.PANEL -> BreachConfigCore.WEIGHT_PANEL
            BreachKind.HINGE -> BreachConfigCore.WEIGHT_HINGE
            BreachKind.LOCK -> BreachConfigCore.WEIGHT_LOCK
        }

    fun boardDownAtS(boardAtS: Float): Float = boardAtS + BreachConfigCore.BOARD_DROP_S

    fun nailAtS(
        boardAtS: Float,
        index: Int,
    ): Float = boardDownAtS(boardAtS) + BreachConfigCore.NAIL_FIRST_S + index * BreachConfigCore.NAIL_EVERY_S
}

private class BreachStepper(var state: BreachState) {
    val events = mutableListOf<BreachEvent>()
    private val rng = Rng.restore(state.rngState, state.rngDraws)

    private fun part(target: BreachTarget): BreachPart = state.part(target)

    private fun set(
        target: BreachTarget,
        part: BreachPart,
    ) {
        state = state.copy(parts = state.parts.toMutableList().also { it[target.ordinal] = part })
    }

    fun apply(input: BreachInput) {
        when (input) {
            is BreachInput.Press -> if (input.on) press(input.target) else if (state.holding != null) state = state.copy(holding = null)
            is BreachInput.Hit -> damage(input.target, BreachCause.TEST)
            BreachInput.Ram -> blow()
            is BreachInput.Fix -> fix(input.target)
            is BreachInput.Time ->
                state =
                    state.copy(
                        timeS = input.s.coerceAtLeast(0f),
                        nextHitS = max(state.nextHitS, input.s + RESCHEDULE_S),
                        nextAxeS = max(state.nextAxeS, input.s + RESCHEDULE_S),
                    )
            is BreachInput.Integrity -> state = state.copy(integrity = input.value.coerceIn(0f, BreachConfigCore.INTEGRITY))
        }
        saveRng()
    }

    private fun press(target: BreachTarget) {
        val chosen =
            when {
                part(target).level > 0 -> target
                state.rules.snap -> state.neighbours[target].orEmpty().filter { part(it).level > 0 }.maxByOrNull { state.severity(it) }
                else -> null
            }
        if (chosen == null) events += BreachEvent.Sound(target)
        val holding = chosen ?: target
        if (state.holding != holding) {
            state = state.copy(holding = holding, strikePhase = BreachConfigCore.STRIKE_REST_PHASE)
            if (chosen != null) events += BreachEvent.Hold(chosen, target)
        }
    }

    fun advance(h: Float) {
        val before = state.timeS
        val now = before + h
        state = state.copy(timeS = now)
        if (now >= state.nextHitS) {
            blow()
            val jitter = 1f + (rng.nextDouble().toFloat() * 2f - 1f) * BreachConfigCore.RAM_JITTER
            state = state.copy(nextHitS = state.nextHitS + BreachGame.gapS(now) * state.rules.pace * jitter)
        }
        if (now >= state.rules.axeFromS && now >= state.nextAxeS) {
            val panels = BreachTarget.PANELS
            val target = panels[rng.nextInt(panels.size)]
            events += BreachEvent.Axe(target)
            damage(target, BreachCause.AXE)
            val span = BreachConfigCore.AXE_EVERY_MAX_S - BreachConfigCore.AXE_EVERY_MIN_S
            state = state.copy(nextAxeS = now + BreachConfigCore.AXE_EVERY_MIN_S + rng.nextDouble().toFloat() * span)
        }
        state = state.copy(integrity = state.integrity - BreachGame.drain(state) * state.rules.drainScale * h)
        decay(now, h)
        hammer(now, h)
        boards(before, now)
        tick(now)
        saveRng()
        when {
            state.integrity <= 0f -> breach(now)
            now >= state.rules.timeS -> held()
        }
    }

    private fun blow() {
        state = state.copy(integrity = state.integrity - state.rules.hitIntegrity, joltAtS = state.timeS, joltAmp = BreachConfigCore.JOLT_BLOW)
        val two = state.timeS >= BreachConfigCore.SECOND_TARGET_FROM_S && rng.nextDouble() < BreachConfigCore.SECOND_TARGET_CHANCE
        val parts = if (two) 2 else 1
        events += BreachEvent.Blow(parts)
        val hit = mutableSetOf<BreachTarget>()
        repeat(parts) {
            val target = victim(hit) ?: return
            hit += target
            damage(target, BreachCause.RAM)
        }
    }

    private fun victim(exclude: Set<BreachTarget>): BreachTarget? {
        val pool =
            BreachTarget.entries.filter {
                it !in exclude && (it.kind != BreachKind.LOCK || part(it).level == 0) && (it.kind != BreachKind.HINGE || part(it).level < it.max)
            }
        if (pool.isEmpty()) return null
        val kinds = BreachKind.entries.filter { kind -> pool.any { it.kind == kind } }
        var r = rng.nextDouble() * kinds.sumOf { BreachGame.kindWeight(it).toDouble() }
        var kind = kinds.first()
        for (k in kinds) {
            r -= BreachGame.kindWeight(k)
            if (r <= 0.0) {
                kind = k
                break
            }
        }
        val list = pool.filter { it.kind == kind }
        var q = rng.nextDouble() * list.sumOf { BreachGame.weight(it).toDouble() }
        for (target in list) {
            q -= BreachGame.weight(target)
            if (q <= 0.0) return target
        }
        return list.last()
    }

    private fun damage(
        target: BreachTarget,
        cause: BreachCause,
    ) {
        val p = part(target)
        val now = state.timeS
        if (target.kind == BreachKind.PANEL && p.boarded) {
            set(target, p.copy(boarded = false, brokeAtS = now))
            events += BreachEvent.BoardBroke(target, cause)
            return
        }
        if (p.level >= target.max) {
            if (target.kind == BreachKind.PANEL) {
                state = state.copy(integrity = state.integrity - state.rules.overHitIntegrity)
                events += BreachEvent.OverHit(target)
            }
            return
        }
        set(target, p.copy(level = p.level + 1, progress = 0f, fromLevel = p.level, changedAtS = now))
        events += BreachEvent.Damaged(target, p.level + 1, cause)
    }

    private fun fix(target: BreachTarget) {
        val p = part(target)
        if (p.level == 0) return
        set(target, p.copy(level = 0, progress = 0f, fromLevel = p.level, changedAtS = state.timeS))
        state = state.copy(repairs = state.repairs + p.level)
        events += BreachEvent.Repaired(target, 0)
        if (target.kind == BreachKind.PANEL) board(target)
    }

    private fun decay(
        now: Float,
        h: Float,
    ) {
        for (target in BreachTarget.entries) {
            val p = part(target)
            if (target == state.holding || p.progress <= 0f || now - p.touchedAtS <= BreachConfigCore.KEEP_PROGRESS_S) continue
            set(target, p.copy(progress = max(0f, p.progress - BreachConfigCore.PROGRESS_DECAY_PER_S * h)))
        }
    }

    private fun hammer(
        now: Float,
        h: Float,
    ) {
        val held = state.holding?.takeIf { part(it).level > 0 }
        if (held == null) {
            if (state.strikePhase != BreachConfigCore.STRIKE_REST_PHASE) state = state.copy(strikePhase = BreachConfigCore.STRIKE_REST_PHASE)
            return
        }
        val before = state.strikePhase
        val turned = before + h / BreachConfigCore.STRIKE_EVERY_S
        val phase = turned % 1f
        if (before < BreachConfigCore.HAMMER_CONTACT && turned >= BreachConfigCore.HAMMER_CONTACT) events += BreachEvent.Strike(held)
        state = state.copy(strikePhase = phase)
        var p = part(held).copy(touchedAtS = now)
        p = p.copy(progress = p.progress + h / (BreachGame.repairS(held.kind) * state.rules.repairScale))
        if (p.progress >= 1f) {
            val level = p.level - 1
            p = p.copy(progress = 0f, level = level, fromLevel = p.level, changedAtS = now)
            state = state.copy(repairs = state.repairs + 1)
            events += BreachEvent.Repaired(held, level)
            set(held, p)
            if (level == 0 && held.kind == BreachKind.PANEL) board(held)
            return
        }
        set(held, p)
    }

    private fun board(target: BreachTarget) {
        val p = part(target)
        set(target, p.copy(boarded = true, boardAtS = state.timeS, boardSeq = p.boardSeq + 1))
        state = state.copy(boards = state.boards + 1)
        events += BreachEvent.Boarded(target)
    }

    private fun boards(
        before: Float,
        now: Float,
    ) {
        for (target in BreachTarget.PANELS) {
            val p = part(target)
            if (!p.boarded) continue
            val down = BreachGame.boardDownAtS(p.boardAtS)
            if (down > before && down <= now) events += BreachEvent.BoardDown(target)
            repeat(BreachConfigCore.NAILS) { i ->
                val at = BreachGame.nailAtS(p.boardAtS, i)
                if (at > before && at <= now) events += BreachEvent.Nail(target, i)
            }
        }
    }

    private fun tick(now: Float) {
        val left = state.rules.timeS - now
        if (left <= 0f || left > BreachConfigCore.TICK_FROM_S) return
        val second = ceil(left).toInt()
        if (second != state.lastTick) {
            state = state.copy(lastTick = second)
            events += BreachEvent.Tick(second)
        }
    }

    private fun breach(now: Float) {
        val worst = BreachTarget.PANELS.maxByOrNull { part(it).level } ?: BreachTarget.PANELS.first()
        val p = part(worst)
        set(worst, p.copy(boarded = false, brokeAtS = if (p.boarded) now else p.brokeAtS))
        state =
            state.copy(
                integrity = 0f,
                result = MinigameResult.LOSE,
                endedAtS = now,
                breachAt = worst,
                holding = null,
                joltAtS = now,
                joltAmp = BreachConfigCore.JOLT_BREACH,
            )
        events += BreachEvent.Over(MinigameResult.LOSE, now, 0f, worst)
    }

    private fun held() {
        val end = state.rules.timeS
        state = state.copy(timeS = end, result = MinigameResult.WIN, endedAtS = end, holding = null)
        events += BreachEvent.Over(MinigameResult.WIN, end, state.integrity, null)
    }

    private fun saveRng() {
        if (rng.state != state.rngState || rng.draws != state.rngDraws) state = state.copy(rngState = rng.state, rngDraws = rng.draws)
    }

    private companion object {
        const val RESCHEDULE_S = 0.5f
    }
}
