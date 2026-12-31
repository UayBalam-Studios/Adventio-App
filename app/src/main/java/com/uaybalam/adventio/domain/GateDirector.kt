package com.uaybalam.adventio.domain

import androidx.annotation.MainThread
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.config.GateConfig
import com.uaybalam.adventio.config.MinigameConfig
import com.uaybalam.adventio.core.config.GateConfigCore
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
import com.uaybalam.adventio.core.minigame.RangePlacement
import com.uaybalam.adventio.core.run.AbilityRules
import com.uaybalam.adventio.core.run.RunPhase
import com.uaybalam.adventio.core.run.GateOutcome
import com.uaybalam.adventio.core.minigame.MinigameView
import com.uaybalam.adventio.core.minigame.MinigameStatus
import com.uaybalam.adventio.core.minigame.gate.GateEvent
import com.uaybalam.adventio.core.minigame.gate.GateGame
import com.uaybalam.adventio.core.minigame.gate.GateInput
import com.uaybalam.adventio.core.minigame.gate.GatePart
import com.uaybalam.adventio.core.minigame.gate.GateRig
import com.uaybalam.adventio.core.minigame.gate.GateSetup
import com.uaybalam.adventio.core.minigame.gate.GateStaging
import com.uaybalam.adventio.core.minigame.gate.GateState
import com.uaybalam.adventio.core.minigame.gate.GateTuning
import com.uaybalam.adventio.core.minigame.gate.GateTunings
import com.uaybalam.adventio.core.minigame.gate.GateStep
import com.uaybalam.adventio.core.minigame.gate.KeySymbol
import com.uaybalam.adventio.core.props.RoomPlanner
import com.uaybalam.adventio.core.props.TheaterPose
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.ecs.awaitFrameNanos
import com.uaybalam.adventio.ecs.minigame.GateHit
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.platform.HeadPose
import com.uaybalam.adventio.platform.RoomStageDoor
import com.uaybalam.adventio.ui.stages.room.GateHudPanel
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

enum class GateNotice { WRONG_KEY, NOT_YET, DONE, HOLD, BONUS }

data class GateHudUi(
    val step: Int,
    val progress: Float,
    val boltsSet: Int,
    val leftS: Int,
    val hurry: Boolean,
    val trayOpen: Boolean,
    val notice: GateNotice?,
    val penaltyS: Int,
    val result: MinigameResult?,
    val paused: Boolean,
    val bonusS: Int = 0,
    val bonusBy: String = "",
)

data class GateBlock(val reason: String, val final: Boolean)

class GateDirector(
    private val run: StoryDirector,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val door: RoomStageDoor,
    private val blocked: () -> GateBlock?,
    private val minimizeMode: () -> MinimizeMode,
    private val windowPose: () -> TheaterPose?,
    private val holdLayout: (Boolean) -> Unit,
    private val room: () -> RoomSession?,
    private val hud: MutableStateFlow<GateHudUi?>,
    private val tuning: () -> GateTuning = { GateTuning.DEFAULT },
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
    private var setup: GateSetup? = null
    private var placement: RangePlacement? = null

    private var played = GateTuning.DEFAULT
    private var game: GateState? = null
    private val pending = ArrayDeque<GateInput>()
    private var notice: GateNotice? = null
    private var noticeUntilS = 0f

    private var bonusS = 0f
    private val pressedAtMs = mutableMapOf<GateHit, Long>()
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
                    ",${it.step?.label ?: "barred"},${fmt(it.progress)},left=${fmt(it.leftS)},bolts=${it.floorSet.size},wrong=${it.wrongKeys}," +
                        "tray=${it.tray?.order?.joinToString("|") { k -> k.label } ?: "-"},${it.result?.name?.lowercase() ?: "-"},t=${fmt(it.timeS)}"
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

    fun input(input: GateInput): Boolean {
        if (!life.playing) {
            CyLog.evt("gate_rejected", "action" to input.label, "reason" to "not_playing", "phase" to life.phase.name.lowercase())
            return false
        }
        pending.addLast(input)
        return true
    }

    fun onGesture(
        hit: GateHit,
        gesture: BallistaGesture,
    ) {
        if (!life.playing) return
        val now = clock()
        val spinning = hit is GateHit.Part && GateStep.of(hit.part).spin
        val input =
            when (gesture) {
                is BallistaGesture.Press ->
                    when {
                        hit is GateHit.Part && spinning -> GateInput.Hold(hit.part, gesture.down)
                        !gesture.down -> null
                        else -> {
                            pressedAtMs[hit] = now
                            pinch(hit)
                        }
                    }
                BallistaGesture.Tap ->
                    when {
                        spinning -> null
                        now - (pressedAtMs[hit] ?: Long.MIN_VALUE / 2) < GateConfig.TAP_AFTER_PRESS_MS -> null
                        else -> pinch(hit)
                    }
                is BallistaGesture.Drag -> null
            } ?: return
        pending.addLast(input)
    }

    private fun pinch(hit: GateHit): GateInput =
        when (hit) {
            is GateHit.Part -> GateInput.Pinch(hit.part)
            is GateHit.Key -> GateInput.PickKey(hit.key)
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

    private fun context(): MinigameContext = MinigameContext(if (run.phase == RunPhase.Gate) GameMoment.CHOOSE else GameMoment.NONE, run.paused, blocked()?.reason)

    private fun settleBlock() {
        if (disposed || skipped || run.phase != RunPhase.Gate) {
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
                        delay(GateConfig.READY_WAIT_MS)
                        if (!skipped && run.phase == RunPhase.Gate && life.phase == MinigamePhase.IDLE) skip(REASON_TIMEOUT)
                    }
        }
        publish()
    }

    private fun skip(reason: String) {
        if (skipped) return
        skipped = true
        waitJob?.cancel()
        CyLog.evt("gate_skipped", "run" to run.setup.runId, "reason" to reason)
        run.gateEnded(GateOutcome.SKIPPED)
    }

    private fun publish() {
        val view = life.view
        val waiting = !skipped && run.phase == RunPhase.Gate && life.phase == MinigamePhase.IDLE && blocked()?.final == false
        val shown = if (view.status == null && waiting) view.copy(status = MinigameStatus.PREPARING, readying = true) else view
        if (shown == published) return
        published = shown
        run.setGate(shown)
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
                room()?.gate?.hide()
                hud.value = null
            }
            is MinigameEffect.Pick -> {
                CyLog.evt("gate_result", "result" to effect.result.name.lowercase(), "run" to run.setup.runId)
                run.gateEnded(if (effect.result == MinigameResult.WIN) GateOutcome.WIN else GateOutcome.LOSE)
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

    private fun renamed(evt: Evt): Evt = if (evt.name.startsWith(MACHINE_PREFIX)) evt.copy(name = GATE_PREFIX + evt.name.removePrefix(MACHINE_PREFIX)) else evt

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
                val r = room()
                val rig = r?.gate?.facts?.rig ?: GateRig.DEFAULT
                placement = at
                setup = GateSetup(at.eye, rig, t.trayOutM)
                CyLog.evt(
                    "gate_place",
                    "origin" to fmt(at.origin),
                    "facing_deg" to fmt(at.yawToStage(0f)),
                    "eye" to fmt(at.eye),
                    "head" to at.head,
                    "window" to window.source,
                    "windlass" to fmt(at.toStage(t.windlass)),
                    "tray" to fmt(at.toStage(GateStaging.trayCenter(at.eye, rig.upperKeyhole, rig.keyHeightM, t.trayOutM))),
                    "hud" to fmt(at.toStage(t.hud)),
                    "tuned" to GateTunings.describe(t, onlyTuned = true),
                )
                r?.let {
                    it.gate?.show(at, t)
                    it.hangHud(GateHudPanel.PANEL_ID, Vector3(t.hudXM, t.hudYM, t.hudZM), GateStaging.hudYawDeg(at.eye, t.hud), t.hudScale, it.gate?.anchor)
                }
                feed(MinigameInput.Placed)
            }
    }

    private fun begin() {
        val setup = setup ?: return
        val seed = run.setup.seed
        val rules = run.companion.ability.abilityKind?.let { AbilityRules.gateRules(played.rules, it) } ?: played.rules
        bonusS = rules.timeS - played.rules.timeS
        game = GateGame.start(seed, rules)
        notice = null
        noticeUntilS = 0f
        if (bonusS > 0f) {
            notice = GateNotice.BONUS
            noticeUntilS = GateConfig.BONUS_NOTICE_S
        }
        pending.clear()
        frames = 0
        framesS = 0f
        firstFrameNanos = 0L
        CyLog.evt("gate_start", "run" to run.setup.runId, "seed" to seed, "attempt" to life.attempt, "time_s" to rules.timeS, "bonus_s" to bonusS.roundToInt(), "tuned" to GateTunings.describe(played, onlyTuned = true))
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
                        room()?.gate?.setPaused(life.context.paused)
                        publishHud(state)
                        continue
                    }
                    room()?.gate?.setPaused(false)
                    if (dt > 0f) {
                        frames++
                        framesS += dt
                        if (firstFrameNanos == 0L) firstFrameNanos = now
                        lastFrameNanos = now
                    }
                    val batch = buildList { while (pending.isNotEmpty()) add(pending.removeFirst()) }
                    val frame = GateGame.step(state, batch, dt)
                    game = frame.state
                    frame.events.forEach { report(it, frame.state) }
                    room()?.gate?.update(frame.state, setup, frame.events)
                    publishHud(frame.state)
                    val result = frame.state.result ?: continue
                    val ended = frame.state.endedAtS ?: frame.state.timeS
                    if (frame.state.timeS - ended < GateConfigCore.END_HOLD_S) continue
                    logFrames()
                    feed(MinigameInput.Ended(result, if (result == MinigameResult.WIN) REASON_BARRED else REASON_TIME))
                    break
                }
            }
    }

    private fun publishHud(state: GateState) {
        if (state.timeS >= noticeUntilS) notice = null
        val next =
            GateHudUi(
                step = state.stepIndex,
                progress = floor(state.progress / GateConfig.HUD_METER_STEP) * GateConfig.HUD_METER_STEP,
                boltsSet = state.floorSet.size,
                leftS = ceil(state.leftS).toInt(),
                hurry = state.leftS <= played.hurryS,
                trayOpen = state.tray != null,
                notice = notice,
                penaltyS = state.rules.wrongKeyPenaltyS.roundToInt(),
                result = state.result,
                paused = life.context.paused,
                bonusS = bonusS.roundToInt(),
                bonusBy = run.companion.ability.name,
            )
        if (hud.value != next) hud.value = next
    }

    private fun notify(
        next: GateNotice,
        state: GateState,
    ) {
        notice = next
        noticeUntilS = state.timeS + GateConfig.NOTICE_S
    }

    private fun halt() {
        if (frameJob?.isActive == true) logFrames()
        frameJob?.cancel()
        frameJob = null
    }

    private fun logFrames() {
        if (frames == 0) return
        val realS = (lastFrameNanos - firstFrameNanos) / NANOS_PER_S
        CyLog.evt("gate_frames", "frames" to frames, "fps_real" to fmt(if (realS > 0f) frames / realS else 0f), "game_per_real" to fmt(if (realS > 0f) framesS / realS else 0f))
        frames = 0
        framesS = 0f
        firstFrameNanos = 0L
    }

    private fun report(
        event: GateEvent,
        state: GateState,
    ) {
        when (event) {
            is GateEvent.Tick -> if (event.ticks % GateConfig.TICK_LOG_EVERY == 0) CyLog.evt("gate_turn", "part" to event.part.label, "ticks" to event.ticks, "progress" to fmt(state.progress))
            GateEvent.Shut -> CyLog.evt("gate_motion", "motion" to "shut")
            is GateEvent.Clunk -> CyLog.evt("gate_motion", "motion" to "clunk", "part" to event.part.label)
            is GateEvent.Click -> Unit
            is GateEvent.Latch -> CyLog.evt("gate_motion", "motion" to "latch", "part" to event.lock.label)
            is GateEvent.TrayOpened -> CyLog.evt("gate_tray", "lock" to event.lock.label, "order" to event.order.joinToString("|") { it.label })
            is GateEvent.WrongKey -> {
                notify(GateNotice.WRONG_KEY, state)
                CyLog.evt("gate_key", "key" to event.key.label, "lock" to event.lock.label, "right" to false, "left_s" to fmt(event.leftS))
            }
            is GateEvent.KeyLocked -> CyLog.evt("gate_key", "key" to event.key.label, "lock" to event.lock.label, "right" to true, "left_s" to fmt(state.leftS))
            is GateEvent.BoltDropped -> CyLog.evt("gate_motion", "motion" to "bolt", "part" to event.part.label, "set" to event.set)
            is GateEvent.StepDone -> CyLog.evt("gate_step", "step" to event.step.label, "at_s" to fmt(event.atS), "left_s" to fmt(event.leftS))
            is GateEvent.Rejected -> {
                when (event.reason) {
                    "not_yet" -> notify(GateNotice.NOT_YET, state)
                    "done" -> notify(GateNotice.DONE, state)
                    "hold" -> notify(GateNotice.HOLD, state)
                }
                CyLog.evt("gate_rejected", "action" to event.input, "reason" to event.reason)
            }
            is GateEvent.Over ->
                CyLog.evt("gate_over", "result" to event.result.name.lowercase(), "at_s" to fmt(event.atS), "left_s" to fmt(event.leftS), "wrong" to state.wrongKeys, "step" to (state.step?.label ?: "barred"))
        }
    }

    private companion object {
        const val NO_POSE = "no_pose"
        const val REASON_DBG = "dbg"
        const val REASON_BARRED = "barred"
        const val REASON_TIME = "time"
        const val REASON_TIMEOUT = "timeout"
        const val MACHINE_PREFIX = "minigame_"
        const val NANOS_PER_S = 1e9f
        const val GATE_PREFIX = "gate_"

        fun fmt(value: Float): String = String.format(Locale.US, "%.2f", value)

        fun fmt(v: Vec3): String = String.format(Locale.US, "%.3f,%.3f,%.3f", v.x, v.y, v.z)
    }
}

object GateInputs {
    fun parse(arg: String): GateInput? {
        val (name, value) = arg.trim().lowercase(Locale.US).split(':', limit = 2).let { it[0] to it.getOrNull(1) }
        return when (name) {
            "wind" -> spin(GatePart.WINDLASS, value)
            "crank" -> spin(GatePart.CRANK, value)
            "top" -> GateInput.Pinch(GatePart.TOP_BOLT)
            "pad_u" -> GateInput.Pinch(GatePart.PAD_UPPER)
            "pad_l" -> GateInput.Pinch(GatePart.PAD_LOWER)
            "floor_l" -> GateInput.Pinch(GatePart.FLOOR_LEFT)
            "floor_r" -> GateInput.Pinch(GatePart.FLOOR_RIGHT)
            "key" -> value?.let(KeySymbol::parse)?.let { GateInput.PickKey(it) }
            else -> null
        }
    }

    private fun spin(
        part: GatePart,
        value: String?,
    ): GateInput? =
        when (value) {
            "hold" -> GateInput.Hold(part, true)
            "release" -> GateInput.Hold(part, false)
            else -> value?.toFloatOrNull()?.let { GateInput.Turn(part, it) }
        }
}
