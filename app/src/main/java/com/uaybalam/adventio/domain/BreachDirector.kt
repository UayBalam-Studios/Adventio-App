package com.uaybalam.adventio.domain

import androidx.annotation.MainThread
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.config.BreachConfig
import com.uaybalam.adventio.config.MinigameConfig
import com.uaybalam.adventio.core.config.BreachConfigCore
import com.uaybalam.adventio.core.log.Evt
import com.uaybalam.adventio.core.minigame.GameMoment
import com.uaybalam.adventio.core.minigame.MinigameClock
import com.uaybalam.adventio.core.minigame.MinigameContext
import com.uaybalam.adventio.core.minigame.MinigameEffect
import com.uaybalam.adventio.core.minigame.MinigameInput
import com.uaybalam.adventio.core.minigame.MinigameLife
import com.uaybalam.adventio.core.minigame.MinigameMachine
import com.uaybalam.adventio.core.minigame.MinigamePhase
import com.uaybalam.adventio.core.minigame.MinigameResult
import com.uaybalam.adventio.core.minigame.MinigameStatus
import com.uaybalam.adventio.core.minigame.MinigameView
import com.uaybalam.adventio.core.minigame.RangePlacement
import com.uaybalam.adventio.core.minigame.breach.BreachBand
import com.uaybalam.adventio.core.minigame.breach.BreachCause
import com.uaybalam.adventio.core.minigame.breach.BreachEvent
import com.uaybalam.adventio.core.minigame.breach.BreachGame
import com.uaybalam.adventio.core.minigame.breach.BreachInput
import com.uaybalam.adventio.core.minigame.breach.BreachRating
import com.uaybalam.adventio.core.minigame.breach.BreachState
import com.uaybalam.adventio.core.minigame.breach.BreachTarget
import com.uaybalam.adventio.core.minigame.breach.BreachTuning
import com.uaybalam.adventio.core.minigame.breach.BreachTunings
import com.uaybalam.adventio.core.minigame.gate.GateStaging
import com.uaybalam.adventio.core.props.RoomPlanner
import com.uaybalam.adventio.core.props.TheaterPose
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.core.run.AbilityRules
import com.uaybalam.adventio.core.run.GateOutcome
import com.uaybalam.adventio.core.run.RunPhase
import com.uaybalam.adventio.ecs.awaitFrameNanos
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.platform.HeadPose
import com.uaybalam.adventio.platform.RoomStageDoor
import com.uaybalam.adventio.ui.stages.room.BreachHudPanel
import com.uaybalam.adventio.ui.stages.room.RoomSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

enum class BreachNoticeKind { START, DAMAGED, BOARD_BROKE, OVER_HIT, REPAIRED, SOUND, HOLD }

data class BreachNotice(
    val kind: BreachNoticeKind,
    val target: BreachTarget? = null,
    val level: Int = 0,
    val axe: Boolean = false,
    val bonusS: Int = 0,
    val bonusBy: String = "",
)

data class BreachHudUi(
    val leftS: Int,
    val final: Boolean,
    val integrity: Int,
    val band: BreachBand,
    val notice: BreachNotice?,
    val held: BreachTarget?,
    val progress: Float,
    val severity: Int,
    val result: MinigameResult?,
    val rating: BreachRating?,
    val paused: Boolean,
)

class BreachDirector(
    private val run: StoryDirector,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val door: RoomStageDoor,
    private val blocked: () -> GateBlock?,
    private val minimizeMode: () -> MinimizeMode,
    private val windowPose: () -> TheaterPose?,
    private val holdLayout: (Boolean) -> Unit,
    private val room: () -> RoomSession?,
    private val hud: MutableStateFlow<BreachHudUi?>,
    private val tuning: () -> BreachTuning = { BreachTuning.DEFAULT },
) {
    private var life = MinigameLife()
    private var holdsWindow = false
    private var published = MinigameView()
    private val inputs = ArrayDeque<MinigameInput>()
    private var reducing = false
    private var disposed = false
    private var skipped = false
    private var waitJob: Job? = null
    private var restoreJob: Job? = null
    private var placeJob: Job? = null
    private var frameJob: Job? = null
    private var placement: RangePlacement? = null

    private var played = BreachTuning.DEFAULT
    private var game: BreachState? = null
    private val pending = ArrayDeque<BreachInput>()
    private var notice: BreachNotice? = null
    private var noticeUntilS = 0f
    private var pressedAtMs = Long.MIN_VALUE / 2
    private var frames = 0
    private var framesS = 0f
    private var firstFrameNanos = 0L
    private var lastFrameNanos = 0L

    val phase: MinigamePhase get() = life.phase

    val active: Boolean get() = life.phase == MinigamePhase.STARTING || life.phase == MinigamePhase.RUNNING || life.phase == MinigamePhase.ENDING

    val summary: String
        get() {
            val head = "${life.phase.name.lowercase()},hidden=${life.windowHidden}${if (skipped) ",skipped" else ""}"
            val play =
                game?.let {
                    val damage = it.damaged.joinToString("|") { t -> "${t.id}:${it.part(t).level}" }.ifEmpty { "-" }
                    ",left=${fmt(it.leftS)},integrity=${fmt(it.integrity)},damage=$damage,held=${it.held?.id ?: "-"},repairs=${it.repairs}," +
                        "boards=${it.boards},${it.result?.name?.lowercase() ?: "-"},t=${fmt(it.timeS)}"
                }
            return head + play.orEmpty()
        }

    fun start() = feed(MinigameInput.Start)

    fun end(result: MinigameResult) = feed(MinigameInput.Ended(result, REASON_DBG))

    fun stop(reason: String) = feed(MinigameInput.Stop(reason))

    fun refresh() {
        feed(MinigameInput.Context(context()))
        settleBlock()
    }

    fun onWindow(foreground: Boolean): Boolean = feedHandled(MinigameInput.Window(foreground))

    fun onRoom(foreground: Boolean): Boolean = feedHandled(MinigameInput.Room(foreground))

    fun input(input: BreachInput): Boolean {
        if (!life.playing) {
            CyLog.evt("breach_rejected", "action" to input.label, "reason" to "not_playing", "phase" to life.phase.name.lowercase())
            return false
        }
        pending.addLast(input)
        return true
    }

    fun onGesture(
        target: BreachTarget,
        gesture: BallistaGesture,
    ) {
        if (!life.playing) return
        val now = clock()
        when (gesture) {
            is BallistaGesture.Press -> {
                if (gesture.down) pressedAtMs = now
                pending.addLast(BreachInput.Press(target, gesture.down))
            }
            BallistaGesture.Tap -> if (now - pressedAtMs >= BreachConfig.TAP_AFTER_PRESS_MS) game?.let { notify(BreachNotice(BreachNoticeKind.HOLD, target), it) }
            is BallistaGesture.Drag -> Unit
        }
    }

    fun dispose(reason: String) {
        if (disposed) return
        stop(reason)
        disposed = true
        waitJob?.cancel()
        frameJob?.cancel()
        placeJob?.cancel()
        restoreJob?.cancel()
        if (holdsWindow) holdLayout(false)
        hud.value = null
    }

    private val atBreach: Boolean get() = run.phase is RunPhase.Breach

    private fun context(): MinigameContext = MinigameContext(if (atBreach) GameMoment.CHOOSE else GameMoment.NONE, run.paused, blocked()?.reason)

    private fun settleBlock() {
        if (disposed || skipped || !atBreach) {
            waitJob?.cancel()
            publish()
            return
        }
        val block = blocked()
        when {
            life.phase == MinigamePhase.FALLBACK -> skip(MinigameMachine.STOP_MINIMIZE_FAILED)
            life.phase != MinigamePhase.IDLE || block == null -> waitJob?.cancel()
            block.final -> skip(block.reason)
            waitJob?.isActive != true ->
                waitJob =
                    scope.launch {
                        delay(BreachConfig.READY_WAIT_MS)
                        if (!skipped && atBreach && life.phase == MinigamePhase.IDLE) skip(REASON_TIMEOUT)
                    }
        }
        publish()
    }

    private fun skip(reason: String) {
        if (skipped) return
        skipped = true
        waitJob?.cancel()
        CyLog.evt("breach_skipped", "run" to run.setup.runId, "reason" to reason)
        run.breachEnded(GateOutcome.SKIPPED)
    }

    private fun publish() {
        val view = life.view
        val waiting = !skipped && atBreach && life.phase == MinigamePhase.IDLE && blocked()?.final == false
        val shown = if (view.status == null && waiting) view.copy(status = MinigameStatus.PREPARING, readying = true) else view
        if (shown == published) return
        published = shown
        run.setBreach(shown)
    }

    private fun feedHandled(input: MinigameInput): Boolean {
        if (disposed) return false
        val handled = MinigameMachine.reduce(life, input, clock()).handled
        feed(input)
        return handled
    }

    @MainThread
    private fun feed(input: MinigameInput) {
        if (disposed) return
        inputs.addLast(input)
        if (reducing) return
        reducing = true
        try {
            while (inputs.isNotEmpty()) {
                val step = MinigameMachine.reduce(life, inputs.removeFirst(), clock())
                life = step.state
                val holds = life.view.holdsWindow
                if (holds != holdsWindow) {
                    holdsWindow = holds
                    holdLayout(holds)
                }
                publish()
                step.effects.forEach(::execute)
            }
        } finally {
            reducing = false
        }
    }

    private fun execute(effect: MinigameEffect) {
        when (effect) {
            MinigameEffect.MinimizeWindow -> minimize()
            MinigameEffect.RestoreWindow -> feed(MinigameInput.Restored(door.restoreWindow()))
            MinigameEffect.Place -> place()
            MinigameEffect.Begin -> begin()
            MinigameEffect.Halt -> halt()
            MinigameEffect.Remove -> {
                placeJob?.cancel()
                room()?.breach?.hide()
                hud.value = null
            }
            is MinigameEffect.Pick -> {
                CyLog.evt("breach_result", "result" to effect.result.name.lowercase(), "run" to run.setup.runId)
                run.breachEnded(if (effect.result == MinigameResult.WIN) GateOutcome.WIN else GateOutcome.LOSE)
            }
            is MinigameEffect.PauseRun -> run.pause(effect.reason)
            is MinigameEffect.ResumeRun -> run.resume(effect.reason)
            is MinigameEffect.ExpireRestore -> {
                restoreJob?.cancel()
                restoreJob =
                    scope.launch {
                        delay(MinigameConfig.RESTORE_WAIT_MS)
                        feed(MinigameInput.RestoreExpired(effect.attempt))
                    }
            }
            is MinigameEffect.Log -> CyLog.evt(renamed(effect.evt))
        }
    }

    private fun renamed(evt: Evt): Evt = if (evt.name.startsWith(MACHINE_PREFIX)) evt.copy(name = BREACH_PREFIX + evt.name.removePrefix(MACHINE_PREFIX)) else evt

    private fun minimize() {
        val answer =
            when (minimizeMode()) {
                MinimizeMode.ON -> door.minimizeWindow().let { MinigameInput.Minimized(it, hidden = it == true) }
                MinimizeMode.OFF -> MinigameInput.Minimized(ok = true, hidden = false)
                MinimizeMode.FAIL -> MinigameInput.Minimized(ok = false, hidden = false)
            }
        feed(answer)
    }

    private fun place() {
        placeJob?.cancel()
        placeJob =
            scope.launch {
                val head = HeadPose.read()
                val window = windowPose() ?: RoomPlanner.fallbackPose(NO_POSE)
                val t = tuning()
                played = t
                val at = GateStaging.place(window, head, t.aheadM)
                placement = at
                CyLog.evt(
                    "breach_place",
                    "origin" to fmt(at.origin),
                    "facing_deg" to fmt(at.yawToStage(0f)),
                    "eye" to fmt(at.eye),
                    "head" to at.head,
                    "window" to window.source,
                    "hud" to fmt(at.toStage(t.hud)),
                    "tuned" to BreachTunings.describe(t, onlyTuned = true),
                )
                room()?.let {
                    it.breach?.show(at, t)
                    it.hangHud(BreachHudPanel.PANEL_ID, Vector3(t.hudXM, t.hudYM, t.hudZM), GateStaging.hudYawDeg(at.eye, t.hud), t.hudScale, it.breach?.anchor)
                }
                feed(MinigameInput.Placed)
            }
    }

    private fun begin() {
        val at = placement ?: return
        val seed = run.setup.seed
        val rules = run.companion.ability.abilityKind?.let { AbilityRules.breachRules(played.rules, it) } ?: played.rules
        val bonusS = (played.rules.timeS - rules.timeS).roundToInt()
        val first = BreachGame.start(seed, rules, room()?.breach?.neighbours.orEmpty())
        game = first
        notice = null
        noticeUntilS = 0f
        if (bonusS > 0) {
            notify(BreachNotice(BreachNoticeKind.START, bonusS = bonusS, bonusBy = run.companion.ability.name), first)
            noticeUntilS = first.timeS + BreachConfig.BONUS_NOTICE_S
        } else {
            notify(BreachNotice(BreachNoticeKind.START), first)
        }
        pending.clear()
        frames = 0
        framesS = 0f
        firstFrameNanos = 0L
        CyLog.evt("breach_start", "run" to run.setup.runId, "seed" to seed, "attempt" to life.attempt, "time_s" to rules.timeS, "bonus_s" to bonusS, "tuned" to BreachTunings.describe(played, onlyTuned = true))
        frameJob?.cancel()
        frameJob =
            scope.launch {
                var last: Long? = null
                while (isActive) {
                    val now = awaitFrameNanos()
                    val playing = life.playing
                    val dt = MinigameClock.dt(last, now, playing)
                    last = now
                    val state = game ?: break
                    if (!playing) {
                        room()?.breach?.setPaused(life.context.paused)
                        publishHud(state)
                        continue
                    }
                    room()?.breach?.setPaused(false)
                    if (dt > 0f) {
                        frames++
                        framesS += dt
                        if (firstFrameNanos == 0L) firstFrameNanos = now
                        lastFrameNanos = now
                    }
                    val batch = buildList { while (pending.isNotEmpty()) add(pending.removeFirst()) }
                    val frame = BreachGame.step(state, batch, dt)
                    game = frame.state
                    frame.events.forEach { report(it, frame.state) }
                    room()?.breach?.update(frame.state, frame.events, at.eye)
                    publishHud(frame.state)
                    val result = frame.state.result ?: continue
                    val ended = frame.state.endedAtS ?: frame.state.timeS
                    if (frame.state.timeS - ended < BreachConfigCore.END_HOLD_S) continue
                    logFrames()
                    feed(MinigameInput.Ended(result, if (result == MinigameResult.WIN) REASON_HELD else REASON_BREACHED))
                    break
                }
            }
    }

    private fun publishHud(state: BreachState) {
        if (state.timeS >= noticeUntilS && state.result == null) notice = null
        val held = state.held
        val next =
            BreachHudUi(
                leftS = ceil(state.leftS).toInt(),
                final = state.result == null && state.leftS <= BreachConfigCore.FINAL_S,
                integrity = state.percent,
                band = state.band,
                notice = notice,
                held = held,
                progress = held?.let { floor(state.part(it).progress / BreachConfig.HUD_METER_STEP) * BreachConfig.HUD_METER_STEP } ?: 0f,
                severity = held?.let { state.severity(it) } ?: 0,
                result = state.result,
                rating = state.rating,
                paused = life.context.paused,
            )
        if (hud.value != next) hud.value = next
    }

    private fun notify(
        next: BreachNotice,
        state: BreachState,
    ) {
        notice = next
        noticeUntilS = state.timeS + BreachConfig.NOTICE_S
    }

    private fun halt() {
        if (frameJob?.isActive == true) logFrames()
        frameJob?.cancel()
        frameJob = null
    }

    private fun logFrames() {
        if (frames == 0) return
        val realS = (lastFrameNanos - firstFrameNanos) / NANOS_PER_S
        CyLog.evt("breach_frames", "frames" to frames, "fps_real" to fmt(if (realS > 0f) frames / realS else 0f), "game_per_real" to fmt(if (realS > 0f) framesS / realS else 0f))
        frames = 0
        framesS = 0f
        firstFrameNanos = 0L
    }

    private fun report(
        event: BreachEvent,
        state: BreachState,
    ) {
        when (event) {
            is BreachEvent.Blow -> CyLog.evt("breach_blow", "parts" to event.parts, "at_s" to fmt(state.timeS), "integrity" to fmt(state.integrity))
            is BreachEvent.Damaged -> {
                notify(BreachNotice(BreachNoticeKind.DAMAGED, event.target, event.level, axe = event.cause == BreachCause.AXE), state)
                CyLog.evt("breach_damage", "part" to event.target.id, "level" to event.level, "cause" to event.cause.label)
            }
            is BreachEvent.BoardBroke -> {
                notify(BreachNotice(BreachNoticeKind.BOARD_BROKE, event.target), state)
                CyLog.evt("breach_board", "part" to event.target.id, "state" to "broke", "cause" to event.cause.label)
            }
            is BreachEvent.OverHit -> {
                notify(BreachNotice(BreachNoticeKind.OVER_HIT, event.target), state)
                CyLog.evt("breach_damage", "part" to event.target.id, "level" to "over", "integrity" to fmt(state.integrity))
            }
            is BreachEvent.Axe -> CyLog.evt("breach_axe", "part" to event.target.id, "at_s" to fmt(state.timeS))
            is BreachEvent.Hold -> CyLog.evt("breach_hold", "part" to event.target.id, "pressed" to event.pressed.id)
            is BreachEvent.Sound -> notify(BreachNotice(BreachNoticeKind.SOUND, event.target), state)
            is BreachEvent.Strike -> Unit
            is BreachEvent.Repaired -> {
                if (event.level == 0) notify(BreachNotice(BreachNoticeKind.REPAIRED, event.target), state)
                CyLog.evt("breach_repair", "part" to event.target.id, "level" to event.level, "repairs" to state.repairs)
            }
            is BreachEvent.Boarded -> CyLog.evt("breach_board", "part" to event.target.id, "state" to "on", "boards" to state.boards)
            is BreachEvent.BoardDown, is BreachEvent.Nail -> Unit
            is BreachEvent.Tick -> Unit
            is BreachEvent.Over ->
                CyLog.evt(
                    "breach_over",
                    "result" to event.result.name.lowercase(),
                    "at_s" to fmt(event.atS),
                    "integrity" to fmt(event.integrity),
                    "at" to (event.at?.id ?: "-"),
                    "repairs" to state.repairs,
                    "boards" to state.boards,
                    "rating" to (state.rating?.label ?: "-"),
                )
        }
    }

    private companion object {
        const val NO_POSE = "no_pose"
        const val REASON_DBG = "dbg"
        const val REASON_HELD = "held"
        const val REASON_BREACHED = "breached"
        const val REASON_TIMEOUT = "timeout"
        const val MACHINE_PREFIX = "minigame_"
        const val BREACH_PREFIX = "breach_"
        const val NANOS_PER_S = 1e9f

        fun fmt(value: Float): String = String.format(Locale.US, "%.2f", value)

        fun fmt(v: Vec3): String = String.format(Locale.US, "%.3f,%.3f,%.3f", v.x, v.y, v.z)
    }
}

object BreachInputs {
    fun parse(arg: String): BreachInput? {
        val (name, value) = arg.trim().split(':', limit = 2).let { it[0] to it.getOrNull(1)?.lowercase(Locale.US) }
        when (name.lowercase(Locale.US)) {
            "ram" -> return BreachInput.Ram
            "time" -> return value?.toFloatOrNull()?.let { BreachInput.Time(it) }
            "integrity" -> return value?.toFloatOrNull()?.let { BreachInput.Integrity(it) }
        }
        val target = BreachTarget.entries.firstOrNull { it.id.equals(name, ignoreCase = true) } ?: return null
        return when (value) {
            "press" -> BreachInput.Press(target, true)
            "release" -> BreachInput.Press(target, false)
            "hit" -> BreachInput.Hit(target)
            "fix" -> BreachInput.Fix(target)
            else -> null
        }
    }
}
