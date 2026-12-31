package com.uaybalam.adventio.core.minigame

import com.uaybalam.adventio.core.creature.MinigameCreature
import com.uaybalam.adventio.core.log.Evt
import com.uaybalam.adventio.core.run.PauseReason
import com.uaybalam.adventio.core.run.RunPhase

enum class MinigamePhase {
    IDLE,
    OFFERED,

    STARTING,
    RUNNING,

    ENDING,

    DONE,

    FALLBACK,
}

enum class GameMoment { NONE, PRESENT, CHOOSE }

object MinigameMoments {
    fun of(
        phase: RunPhase,
        scene: Int,
    ): GameMoment =
        when {
            phase is RunPhase.Present && phase.scene == scene -> GameMoment.PRESENT
            phase is RunPhase.Choose && phase.scene == scene && !phase.again -> GameMoment.CHOOSE
            else -> GameMoment.NONE
        }
}

data class MinigameContext(val moment: GameMoment = GameMoment.NONE, val paused: Boolean = false, val blocked: String? = null)

data class MinigameLife(
    val phase: MinigamePhase = MinigamePhase.IDLE,
    val context: MinigameContext = MinigameContext(),
    val result: MinigameResult? = null,
    val minimized: Boolean = false,
    val windowHidden: Boolean = false,
    val placed: Boolean = false,
    val restoring: Boolean = false,
    val userPaused: Boolean = false,
    val roomPaused: Boolean = false,
    val attempt: Int = 0,
    val startedAtMs: Long = 0L,
    val endReason: String? = null,
) {
    val status: MinigameStatus?
        get() =
            when (phase) {
                MinigamePhase.OFFERED -> MinigameStatus.OFFERED
                MinigamePhase.STARTING -> MinigameStatus.PREPARING
                MinigamePhase.RUNNING -> MinigameStatus.RUNNING
                MinigamePhase.ENDING -> MinigameStatus.ENDING
                else -> null
            }

    val creature: MinigameCreature
        get() =
            when {
                result == MinigameResult.WIN -> MinigameCreature.FELLED
                result == MinigameResult.LOSE -> MinigameCreature.SURVIVED
                phase == MinigamePhase.STARTING || phase == MinigamePhase.RUNNING -> MinigameCreature.RUNNING
                else -> MinigameCreature.NONE
            }

    val ownsWindow: Boolean get() = windowHidden || restoring || phase == MinigamePhase.STARTING

    val playing: Boolean get() = phase == MinigamePhase.RUNNING && !context.paused

    val view: MinigameView get() = MinigameView(status, creature, holdsWindow = windowHidden || restoring, result = result)
}

data class MinigameView(
    val status: MinigameStatus? = null,
    val creature: MinigameCreature = MinigameCreature.NONE,
    val holdsWindow: Boolean = false,
    val result: MinigameResult? = null,
    val readying: Boolean = false,
) {
    val holdsNarration: Boolean
        get() = !readying && (status == MinigameStatus.PREPARING || status == MinigameStatus.RUNNING || status == MinigameStatus.ENDING)
}

sealed interface MinigameInput {
    data class Context(val context: MinigameContext) : MinigameInput

    data object Start : MinigameInput

    data class Minimized(val ok: Boolean?, val hidden: Boolean) : MinigameInput

    data object Placed : MinigameInput

    data class Ended(val result: MinigameResult, val reason: String) : MinigameInput

    data class Stop(val reason: String) : MinigameInput

    data class Restored(val ok: Boolean?) : MinigameInput

    data class Window(val foreground: Boolean) : MinigameInput

    data class Room(val foreground: Boolean) : MinigameInput

    data class RestoreExpired(val attempt: Int) : MinigameInput
}

sealed interface MinigameEffect {
    data object MinimizeWindow : MinigameEffect

    data object RestoreWindow : MinigameEffect

    data object Place : MinigameEffect

    data object Begin : MinigameEffect

    data object Halt : MinigameEffect

    data object Remove : MinigameEffect

    data class Pick(val result: MinigameResult) : MinigameEffect

    data class PauseRun(val reason: PauseReason) : MinigameEffect

    data class ResumeRun(val reason: PauseReason) : MinigameEffect

    data class ExpireRestore(val attempt: Int) : MinigameEffect

    data class Log(val evt: Evt) : MinigameEffect
}

data class MinigameStep(val state: MinigameLife, val effects: List<MinigameEffect>, val handled: Boolean = true)

object MinigameMachine {
    const val BLOCK_NO_ROOM = "no_room"
    const val BLOCK_LOADING = "loading"
    const val BLOCK_REDUCE_MOTION = "reduce_motion"
    const val BLOCK_DISABLED = "disabled"

    const val STOP_USER = "user"
    const val STOP_RUN_MOVED = "run_moved"
    const val STOP_EXIT = "exit"
    const val STOP_MINIMIZE_FAILED = "minimize_failed"

    fun reduce(
        state: MinigameLife,
        input: MinigameInput,
        nowMs: Long,
    ): MinigameStep {
        val step = Reducer(state, nowMs)
        step.handle(input)
        return MinigameStep(step.state, step.effects, step.handled)
    }

    internal fun log(
        name: String,
        vararg fields: Pair<String, Any?>,
    ): MinigameEffect = MinigameEffect.Log(Evt(name, *fields))
}

private class Reducer(var state: MinigameLife, private val now: Long) {
    val effects = mutableListOf<MinigameEffect>()
    var handled = true

    fun handle(input: MinigameInput) {
        when (input) {
            is MinigameInput.Context -> context(input.context)
            MinigameInput.Start -> start()
            is MinigameInput.Minimized -> minimized(input.ok, input.hidden)
            MinigameInput.Placed -> placed()
            is MinigameInput.Ended -> ended(input.result, input.reason)
            is MinigameInput.Stop -> stop(input.reason)
            is MinigameInput.Restored -> restored(input.ok)
            is MinigameInput.Window -> window(input.foreground)
            is MinigameInput.Room -> room(input.foreground)
            is MinigameInput.RestoreExpired ->
                if (state.restoring && input.attempt == state.attempt) {
                    effects += log("minigame_window", "action" to "restore_wait", "result" to "expired")
                    state = state.copy(restoring = false, windowHidden = false)
                    settle()
                }
        }
    }

    private fun context(next: MinigameContext) {
        val before = state.context
        state = state.copy(context = next)
        when (state.phase) {
            MinigamePhase.IDLE -> offer(announceBlock = before.moment == GameMoment.NONE || before.blocked != next.blocked)
            MinigamePhase.OFFERED ->
                when {
                    next.moment == GameMoment.NONE -> to(MinigamePhase.IDLE, "left_scene")
                    next.blocked != null -> {
                        to(MinigamePhase.IDLE, next.blocked)
                        effects += offerLog(false, next.blocked)
                    }
                }
            MinigamePhase.STARTING, MinigamePhase.RUNNING ->
                when {
                    next.moment != GameMoment.CHOOSE -> stop(MinigameMachine.STOP_RUN_MOVED)
                    next.blocked != null -> stop(next.blocked)
                    before.paused && !next.paused && state.userPaused && state.phase == MinigamePhase.RUNNING -> {
                        state = state.copy(userPaused = false)
                        effects += MinigameEffect.MinimizeWindow
                    }
                }
            MinigamePhase.ENDING -> settle()
            MinigamePhase.DONE, MinigamePhase.FALLBACK -> Unit
        }
    }

    private fun offer(announceBlock: Boolean) {
        val c = state.context
        if (state.phase != MinigamePhase.IDLE || c.moment == GameMoment.NONE) return
        val blocked = c.blocked
        if (blocked == null) {
            to(MinigamePhase.OFFERED, "offer")
            effects += offerLog(true, null)
        } else if (announceBlock) {
            effects += offerLog(false, blocked)
        }
    }

    private fun start() {
        val c = state.context
        val refusal =
            when {
                state.phase != MinigamePhase.OFFERED -> "not_offered"
                c.moment != GameMoment.CHOOSE -> "not_choosing"
                c.paused -> "paused"
                else -> null
            }
        if (refusal != null) {
            effects += MinigameMachine.log("minigame_rejected", "action" to "start", "reason" to refusal, "phase" to state.phase.name.lowercase())
            return
        }
        state =
            state.copy(
                phase = MinigamePhase.STARTING,
                result = null,
                minimized = false,
                windowHidden = false,
                placed = false,
                restoring = false,
                userPaused = false,
                attempt = state.attempt + 1,
                startedAtMs = now,
                endReason = null,
            )
        effects += stateLog(MinigamePhase.OFFERED, MinigamePhase.STARTING, "start")
        effects += MinigameEffect.MinimizeWindow
        effects += MinigameEffect.Place
    }

    private fun minimized(
        ok: Boolean?,
        hidden: Boolean,
    ) {
        effects += MinigameMachine.log("minigame_window", "action" to "minimize", "ok" to ok, "hidden" to hidden, "phase" to state.phase.name.lowercase())
        when (state.phase) {
            MinigamePhase.STARTING ->
                if (ok == true) {
                    state = state.copy(minimized = true, windowHidden = hidden)
                    run()
                } else {
                    effects += MinigameEffect.Remove
                    effects += MinigameMachine.log("minigame_fallback", "reason" to if (ok == null) "no_window" else MinigameMachine.STOP_MINIMIZE_FAILED)
                    to(MinigamePhase.FALLBACK, MinigameMachine.STOP_MINIMIZE_FAILED)
                }
            MinigamePhase.RUNNING ->
                if (ok == true) {
                    state = state.copy(windowHidden = hidden)
                } else {
                    effects += MinigameMachine.log("minigame_fallback", "reason" to MinigameMachine.STOP_MINIMIZE_FAILED)
                    stop(MinigameMachine.STOP_MINIMIZE_FAILED)
                }
            else -> Unit
        }
    }

    private fun placed() {
        if (state.phase != MinigamePhase.STARTING) return
        state = state.copy(placed = true)
        run()
    }

    private fun run() {
        if (state.phase != MinigamePhase.STARTING || !state.minimized || !state.placed) return
        to(MinigamePhase.RUNNING, "ready")
        effects += MinigameEffect.Begin
    }

    private fun ended(
        result: MinigameResult,
        why: String,
    ) {
        if (state.phase != MinigamePhase.RUNNING && state.phase != MinigamePhase.STARTING) {
            effects += MinigameMachine.log("minigame_rejected", "action" to "end", "reason" to "not_running", "phase" to state.phase.name.lowercase())
            return
        }
        effects += MinigameMachine.log("minigame_end", "result" to result.name.lowercase(), "reason" to why, "ms" to now - state.startedAtMs)
        state = state.copy(result = result, endReason = why)
        leave(why, releaseRoomPause = false)
    }

    private fun stop(why: String) {
        when (state.phase) {
            MinigamePhase.OFFERED -> to(MinigamePhase.IDLE, why)
            MinigamePhase.STARTING, MinigamePhase.RUNNING -> {
                effects += MinigameMachine.log("minigame_end", "result" to "none", "reason" to why, "ms" to now - state.startedAtMs)
                state = state.copy(result = null, endReason = why)
                leave(why, releaseRoomPause = true)
            }
            MinigamePhase.ENDING -> {
                state = state.copy(result = null, endReason = why)
                settle()
            }
            else -> Unit
        }
    }

    private fun leave(
        why: String,
        releaseRoomPause: Boolean,
    ) {
        effects += MinigameEffect.Halt
        effects += MinigameEffect.Remove
        if (releaseRoomPause && state.roomPaused) {
            state = state.copy(roomPaused = false)
            effects += MinigameEffect.ResumeRun(PauseReason.SYSTEM)
        }
        to(MinigamePhase.ENDING, why)
        if (state.windowHidden) {
            state = state.copy(restoring = true)
            effects += MinigameEffect.RestoreWindow
            effects += MinigameEffect.ExpireRestore(state.attempt)
        }
        settle()
    }

    private fun restored(ok: Boolean?) {
        effects += MinigameMachine.log("minigame_window", "action" to "restore", "ok" to ok, "phase" to state.phase.name.lowercase())
        if (ok != true && state.restoring) {
            state = state.copy(restoring = false, windowHidden = false)
            settle()
        }
    }

    private fun settle() {
        if (state.phase != MinigamePhase.ENDING || state.restoring) return
        val result = state.result
        val c = state.context
        when {
            result == null ->
                if (state.endReason == MinigameMachine.STOP_MINIMIZE_FAILED) {
                    to(MinigamePhase.FALLBACK, MinigameMachine.STOP_MINIMIZE_FAILED)
                } else {
                    to(MinigamePhase.IDLE, state.endReason)
                    offer(announceBlock = true)
                }
            c.moment != GameMoment.CHOOSE -> {
                state = state.copy(result = null)
                to(MinigamePhase.DONE, MinigameMachine.STOP_RUN_MOVED)
            }
            c.paused -> Unit
            else -> {
                to(MinigamePhase.DONE, "pick")
                effects += MinigameEffect.Pick(result)
            }
        }
    }

    private fun window(foreground: Boolean) {
        val s = state
        if (!foreground) {
            if (s.ownsWindow) {
                effects += lifecycle("theater", "stop", "expected")
            } else {
                handled = false
            }
            return
        }
        when {
            s.restoring -> {
                effects += lifecycle("theater", "start", "restored")
                state = s.copy(restoring = false, windowHidden = false)
                settle()
            }
            s.windowHidden && (s.phase == MinigamePhase.STARTING || s.phase == MinigamePhase.RUNNING) -> {
                effects += lifecycle("theater", "start", "user_restore")
                state = s.copy(windowHidden = false, userPaused = true)
                effects += MinigameEffect.PauseRun(PauseReason.USER)
            }
            else -> handled = false
        }
    }

    private fun room(foreground: Boolean) {
        val s = state
        val ours = s.windowHidden && (s.phase == MinigamePhase.STARTING || s.phase == MinigamePhase.RUNNING || s.phase == MinigamePhase.ENDING)
        when {
            !foreground && ours && !s.roomPaused -> {
                effects += lifecycle("room", "stop", "pause")
                state = s.copy(roomPaused = true)
                effects += MinigameEffect.PauseRun(PauseReason.SYSTEM)
            }
            foreground && s.roomPaused -> {
                effects += lifecycle("room", "start", "resume")
                state = s.copy(roomPaused = false)
                effects += MinigameEffect.ResumeRun(PauseReason.SYSTEM)
            }
            else -> handled = false
        }
    }

    private fun to(
        phase: MinigamePhase,
        why: String?,
    ) {
        if (state.phase == phase) return
        effects += stateLog(state.phase, phase, why)
        state = state.copy(phase = phase)
    }

    private fun stateLog(
        from: MinigamePhase,
        to: MinigamePhase,
        why: String?,
    ): MinigameEffect = MinigameMachine.log("minigame_state", "from" to from.name.lowercase(), "to" to to.name.lowercase(), "reason" to why, "attempt" to state.attempt)

    private fun offerLog(
        offered: Boolean,
        blocked: String?,
    ): MinigameEffect = MinigameMachine.log("minigame_offer", "offered" to offered, "reason" to blocked, "moment" to state.context.moment.name.lowercase())

    private fun lifecycle(
        container: String,
        event: String,
        action: String,
    ): MinigameEffect = MinigameMachine.log("minigame_lifecycle", "container" to container, "event" to event, "action" to action, "phase" to state.phase.name.lowercase())

    private fun log(
        name: String,
        vararg fields: Pair<String, Any?>,
    ): MinigameEffect = MinigameMachine.log(name, *fields)
}
