package com.uaybalam.adventio.core.run

import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.ClipIds
import com.uaybalam.adventio.core.director.Beat
import com.uaybalam.adventio.core.director.BeatKind
import com.uaybalam.adventio.core.log.Evt

object RunEngine {
    fun restore(setup: RunSetup, script: RunScript, start: SceneStart, nowMs: Long): RunStep {
        require(start.scene in script.scenes.indices) { "scene ${start.scene} is out of range" }
        val step = Reduction(RunState.initial(setup, script))
        step.restore(start, nowMs)
        return RunStep(step.state, step.effects)
    }

    fun reduce(state: RunState, action: RunAction): RunStep {
        val step = Reduction(state)
        when (action) {
            is RunAction.Start -> if (state.phase == RunPhase.Idle) step.start(action.nowMs) else step.ignore(action)
            is RunAction.Pause -> step.pause(action)
            is RunAction.Resume -> step.resume(action)
            is RunAction.Exit -> step.exit(action)
            is RunAction.Tick -> if (!state.paused && !state.finished) step.tick(action.nowMs)
            is RunAction.Continue -> step.guarded(action) { continueRun(action.nowMs) }
            is RunAction.Choose -> step.guarded(action) { choose(action.optionId, action.nowMs, action.by) }
            is RunAction.UseAbility -> step.guarded(action) { useAbility() }
            is RunAction.GateEnded -> step.guarded(action) { gateEnded(action.outcome, action.nowMs) }
            is RunAction.BreachEnded -> step.guarded(action) { breachEnded(action.outcome, action.nowMs) }
            is RunAction.ConsoleEnded -> step.guarded(action) { consoleEnded(action.outcome, action.nowMs) }
        }
        return RunStep(step.state, step.effects)
    }

    fun minContinueMs(phase: RunPhase): Long? =
        when (phase) {
            RunPhase.Intro, RunPhase.Prelude -> RunConfig.INTRO_MIN_MS
            is RunPhase.Safe, is RunPhase.Rescue, is RunPhase.ConsoleWon -> RunConfig.BEAT_MIN_MS
            is RunPhase.ConsoleCut -> if (phase.skipped) RunConfig.BEAT_MIN_MS else null
            RunPhase.Epilogue -> RunConfig.EPILOGUE_MIN_MS
            else -> null
        }
}

private class Reduction(var state: RunState) {
    val effects = mutableListOf<RunEffect>()
    private val run: String get() = state.setup.runId

    fun ignore(action: RunAction) = log("run_ignored", "action" to action.label, "phase" to state.phase.label)

    fun guarded(action: RunAction, block: Reduction.() -> Boolean) {
        if (state.paused || state.finished || state.phase == RunPhase.Idle || !block()) ignore(action)
    }

    fun start(now: Long) {
        saveRng(drawOrders(now))
        log(
            "run_started",
            "run" to run,
            "story" to state.setup.storyId,
            "companion" to state.setup.companionId,
            "difficulty" to state.setup.difficulty.name,
            "seed" to state.setup.seed,
        )
        enter(RunPhase.Intro, now)
    }

    fun restore(start: SceneStart, now: Long) {
        val rng = drawOrders(now)
        repeat(start.rngDraws) { rng.nextLong() }
        saveRng(rng)
        state = state.copy(charges = start.charges.coerceIn(0, state.script.charges), revealed = start.revealed)
        log("snapshot_restored", "run" to run, "scene" to start.scene)
        enter(RunPhase.Present(start.scene), now)
    }

    private fun drawOrders(now: Long): Rng {
        val rng = Rng.seeded(state.setup.seed)
        val order = state.script.scenes.map { rng.shuffled(it.optionIds) }
        state = state.copy(order = order, orderDraws = rng.draws, startedAtMs = now)
        return rng
    }

    fun tick(now: Long) {
        val deadline = state.deadlineAtMs ?: return
        if (now < deadline) {
            effects += RunEffect.ScheduleTick(deadline)
            return
        }
        when (val phase = state.phase) {
            is RunPhase.Present -> enter(RunPhase.Choose(phase.scene), now)
            is RunPhase.Choose -> timeout(phase.scene, now)
            is RunPhase.Flip -> flipped(phase, now)
            is RunPhase.Danger -> enter(RunPhase.Lost(phase.scene, phase.optionId), now)
            else -> state = state.copy(deadlineAtMs = null)
        }
    }

    fun continueRun(now: Long): Boolean {
        val phase = state.phase
        val min = RunEngine.minContinueMs(phase) ?: return false
        if (now - state.phaseAtMs < min) return false
        when (phase) {
            RunPhase.Intro -> afterIntro(now)
            RunPhase.Prelude -> enter(RunPhase.Present(0), now)
            is RunPhase.Safe -> afterScene(phase.scene, now)
            is RunPhase.Rescue -> dealAgain(phase, now)
            is RunPhase.ConsoleCut -> enter(RunPhase.ConsoleWon(phase.scene), now)
            is RunPhase.ConsoleWon -> next(phase.scene, now)
            RunPhase.Epilogue -> enter(RunPhase.Won, now)
            else -> return false
        }
        return true
    }

    fun choose(optionId: String, now: Long, by: ChoiceBy): Boolean {
        val phase = state.phase as? RunPhase.Choose ?: return false
        val scene = phase.scene
        if (optionId !in state.order[scene] || optionId == state.caught[scene]) return false
        if (by == ChoiceBy.MINIGAME) {
            if (phase.again) return false
            val game = state.script.scenes[scene].minigame ?: return false
            if (optionId != game.win && optionId != game.lose) return false
            state = state.copy(minigamePicks = state.minigamePicks + scene)
        }
        state = state.copy(chosen = state.chosen + (scene to optionId))
        log(
            "choice_made",
            "run" to run,
            "scene" to scene,
            "option" to optionId,
            "losing" to state.isLosing(scene, optionId),
            "by" to by.name.lowercase(),
        )
        enter(RunPhase.Flip(scene, optionId), now)
        return true
    }

    fun gateEnded(outcome: GateOutcome, now: Long): Boolean {
        if (state.phase != RunPhase.Gate) return false
        log("gate_ended", "run" to run, "outcome" to outcome.name.lowercase())
        when (outcome) {
            GateOutcome.WIN, GateOutcome.SKIPPED -> enter(storyStart(), now)
            GateOutcome.LOSE -> enter(RunPhase.Danger(null, ClipIds.GATE), now)
        }
        return true
    }

    fun breachEnded(outcome: GateOutcome, now: Long): Boolean {
        val phase = state.phase as? RunPhase.Breach ?: return false
        log("breach_ended", "run" to run, "scene" to phase.scene, "outcome" to outcome.name.lowercase())
        when (outcome) {
            GateOutcome.WIN, GateOutcome.SKIPPED -> next(phase.scene, now)
            GateOutcome.LOSE -> enter(RunPhase.Danger(phase.scene, ClipIds.BREACH), now)
        }
        return true
    }

    fun consoleEnded(outcome: GateOutcome, now: Long): Boolean {
        val phase = state.phase
        val scene = phase.scene ?: return false
        val part = if (phase is RunPhase.Console) "words" else "lever"
        if (phase !is RunPhase.Console && !(phase is RunPhase.ConsoleCut && !phase.skipped)) return false
        if (phase is RunPhase.ConsoleCut && outcome == GateOutcome.LOSE) return false
        log("console_ended", "run" to run, "scene" to scene, "part" to part, "outcome" to outcome.name.lowercase())
        when {
            outcome == GateOutcome.LOSE -> enter(RunPhase.Danger(scene, requireNotNull(state.script.consoleLose)), now)
            outcome == GateOutcome.SKIPPED -> enter(RunPhase.ConsoleCut(scene, skipped = true), now)
            phase is RunPhase.Console -> enter(RunPhase.ConsoleCut(scene), now)
            else -> enter(RunPhase.ConsoleWon(scene), now)
        }
        return true
    }

    fun useAbility(): Boolean {
        val scene = (state.phase as? RunPhase.Choose)?.scene ?: return false
        state =
            when {
                AbilityRules.canReveal(state) -> state.copy(charges = state.charges - 1, revealed = state.revealed + scene)
                AbilityRules.canGuard(state) -> state.copy(charges = state.charges - 1, guardedScene = scene)
                else -> return false
            }
        log("ability_used", "run" to run, "kind" to state.script.abilityKind.name, "scene" to scene, "charges_left" to state.charges)
        return true
    }

    fun pause(action: RunAction.Pause) {
        if (state.finished || state.phase == RunPhase.Idle || action.reason in state.pauses) {
            ignore(action)
            return
        }
        val first = state.pauses.isEmpty()
        state = state.copy(pauses = state.pauses + action.reason, pausedAtMs = if (first) action.nowMs else state.pausedAtMs)
        log("run_paused", "run" to run, "reason" to action.reason.name)
        if (first) {
            effects += RunEffect.CancelTick
            effects += RunEffect.PauseMedia(action.reason)
        }
    }

    fun resume(action: RunAction.Resume) {
        if (action.reason !in state.pauses) {
            ignore(action)
            return
        }
        val remaining = state.pauses - action.reason
        log("run_resumed", "run" to run, "reason" to action.reason.name)
        if (remaining.isNotEmpty()) {
            state = state.copy(pauses = remaining)
            return
        }
        val shift = action.nowMs - (state.pausedAtMs ?: action.nowMs)
        state =
            state.copy(
                pauses = remaining,
                pausedAtMs = null,
                pausedTotalMs = state.pausedTotalMs + shift,
                phaseAtMs = state.phaseAtMs + shift,
                deadlineAtMs = state.deadlineAtMs?.plus(shift),
            )
        if (!state.finished) {
            effects += RunEffect.ResumeMedia
            state.deadlineAtMs?.let { effects += RunEffect.ScheduleTick(it) }
        }
    }

    fun exit(action: RunAction.Exit) {
        if (state.finished || state.phase == RunPhase.Idle) {
            ignore(action)
            return
        }
        val from = state.phase
        state = state.copy(phase = RunPhase.Abandoned(action.reason), phaseAtMs = action.nowMs, deadlineAtMs = null)
        log("run_phase", "run" to run, "from" to from.label, "to" to state.phase.label, "scene" to from.scene)
        log("run_abandoned", "run" to run, "reason" to action.reason)
        effects += RunEffect.CancelTick
        if (action.reason == RunAction.Exit.USER && state.sceneStart != null) effects += RunEffect.DeleteSnapshot(DELETED_ON_EXIT)
    }

    private fun timeout(scene: Int, now: Long) {
        val rng = rng()
        val options = state.pickable(scene)
        val pick = options[rng.nextInt(options.size)]
        saveRng(rng)
        choose(pick, now, ChoiceBy.TIMEOUT)
    }

    private fun flipped(phase: RunPhase.Flip, now: Long) {
        val guarded = state.guardedScene == phase.scene
        state = state.copy(guardedScene = null)
        when {
            !state.isLosing(phase.scene, phase.optionId) -> enter(RunPhase.Safe(phase.scene, phase.optionId), now)
            guarded && phase.scene !in state.minigamePicks -> {
                log("rescue", "run" to run, "scene" to phase.scene, "option" to phase.optionId, "kind" to state.script.abilityKind.name)
                enter(RunPhase.Rescue(phase.scene, phase.optionId), now)
            }
            else -> enter(RunPhase.Danger(phase.scene, phase.optionId), now)
        }
    }

    private fun dealAgain(phase: RunPhase.Rescue, now: Long) {
        state = state.copy(chosen = state.chosen - phase.scene, caught = state.caught + (phase.scene to phase.optionId))
        enter(RunPhase.Choose(phase.scene, again = true), now)
    }

    private fun afterIntro(now: Long) = enter(if (state.script.gate) RunPhase.Gate else storyStart(), now)

    private fun storyStart(): RunPhase = if (state.script.prelude) RunPhase.Prelude else RunPhase.Present(0)

    private fun afterScene(scene: Int, now: Long) {
        when (scene) {
            state.script.breachAfter -> enter(RunPhase.Breach(scene), now)
            state.script.consoleAfter -> enter(RunPhase.Console(scene), now)
            else -> next(scene, now)
        }
    }

    private fun next(scene: Int, now: Long) = enter(if (scene + 1 < state.script.scenes.size) RunPhase.Present(scene + 1) else RunPhase.Epilogue, now)

    private fun enter(phase: RunPhase, now: Long) {
        val from = state.phase
        state = state.copy(phase = phase, phaseAtMs = now, deadlineAtMs = null)
        log("run_phase", "run" to run, "from" to from.label, "to" to phase.label, "scene" to phase.scene)
        when (phase) {
            RunPhase.Intro -> cueWithDeadline(Beat(BeatKind.SETTING), now + RunConfig.INTRO_MIN_MS)
            RunPhase.Gate -> effects += RunEffect.Cue(Beat(BeatKind.GATE))
            is RunPhase.Breach -> effects += RunEffect.Cue(Beat(BeatKind.BREACH, phase.scene))
            is RunPhase.Console -> effects += RunEffect.Cue(Beat(BeatKind.CONSOLE, phase.scene))
            is RunPhase.ConsoleCut -> {
                effects += RunEffect.Cue(Beat(BeatKind.CONSOLE_CUT, phase.scene))
                if (phase.skipped) deadline(now + RunConfig.BEAT_MIN_MS)
            }
            is RunPhase.ConsoleWon -> cueWithDeadline(Beat(BeatKind.CONSOLE_WON, phase.scene), now + RunConfig.BEAT_MIN_MS)
            RunPhase.Prelude -> cueWithDeadline(Beat(BeatKind.PRELUDE), now + RunConfig.INTRO_MIN_MS)
            is RunPhase.Present -> {
                state = state.copy(sceneStart = SceneStart(phase.scene, state.charges, state.revealed, state.rngDraws - state.orderDraws))
                effects += RunEffect.Cue(Beat(BeatKind.SCENARIO, phase.scene))
                log("options_shown", "run" to run, "scene" to phase.scene, "order" to state.order[phase.scene].joinToString(","))
                showHint(phase.scene)
                deadline(now + RunConfig.PRESENT_MS)
            }
            is RunPhase.Choose -> if (state.script.scenes[phase.scene].minigame == null) state.script.decisionMs?.let { deadline(now + it) }
            is RunPhase.Flip -> deadline(now + RunConfig.FLIP_MS)
            is RunPhase.Safe -> cueWithDeadline(Beat(BeatKind.SAFE, phase.scene, phase.optionId), now + RunConfig.BEAT_MIN_MS)
            is RunPhase.Danger -> cueWithDeadline(Beat(BeatKind.DANGER, phase.scene, phase.optionId), now + RunConfig.DANGER_MS)
            is RunPhase.Rescue -> deadline(now + RunConfig.BEAT_MIN_MS)
            RunPhase.Epilogue -> cueWithDeadline(Beat(BeatKind.EPILOGUE), now + RunConfig.EPILOGUE_MIN_MS)
            RunPhase.Won -> {
                log("run_won", "run" to run, "story" to state.setup.storyId, "ms" to activeMs(now))
                effects += RunEffect.Finished(won = true, scene = null)
                effects += RunEffect.DeleteSnapshot(DELETED_ON_WIN)
            }
            is RunPhase.Lost -> {
                effects += RunEffect.Cue(Beat(BeatKind.LOSS, phase.scene, phase.optionId))
                log("run_lost", "run" to run, "story" to state.setup.storyId, "scene" to phase.scene, "ms" to activeMs(now))
                effects += RunEffect.Finished(won = false, scene = phase.scene)
                effects += RunEffect.DeleteSnapshot(DELETED_ON_LOSS)
            }
            else -> Unit
        }
        if (!state.finished) state.sceneStart?.let { effects += RunEffect.SaveSnapshot(it) }
        if (state.deadlineAtMs == null) effects += RunEffect.CancelTick
    }

    private fun cueWithDeadline(beat: Beat, deadlineAtMs: Long) {
        effects += RunEffect.Cue(beat)
        deadline(deadlineAtMs)
    }

    private fun deadline(atMs: Long) {
        state = state.copy(deadlineAtMs = atMs)
        effects += RunEffect.ScheduleTick(atMs)
    }

    private fun showHint(scene: Int) {
        if (!state.script.hints || scene in state.hinted || !state.script.scenes[scene].hasHint) return
        state = state.copy(hinted = state.hinted + scene)
        log("hint_shown", "run" to run, "scene" to scene)
    }

    private fun activeMs(now: Long): Long = now - state.startedAtMs - state.pausedTotalMs

    private fun rng(): Rng = Rng.restore(state.rngState, state.rngDraws)

    private fun saveRng(rng: Rng) {
        state = state.copy(rngState = rng.state, rngDraws = rng.draws)
    }

    private fun log(name: String, vararg fields: Pair<String, Any?>) {
        effects += RunEffect.Log(Evt(name, *fields))
    }
}

private const val DELETED_ON_WIN = "won"
private const val DELETED_ON_LOSS = "lost"
private const val DELETED_ON_EXIT = "exit"
