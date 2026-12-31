package com.uaybalam.adventio.domain

import androidx.annotation.MainThread
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.config.MinigameConfig
import com.uaybalam.adventio.config.StopWordConfig
import com.uaybalam.adventio.core.config.StopWordConfigCore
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
import com.uaybalam.adventio.core.minigame.gate.GateStaging
import com.uaybalam.adventio.core.minigame.stopword.NineTongue
import com.uaybalam.adventio.core.minigame.stopword.StopWordEvent
import com.uaybalam.adventio.core.minigame.stopword.StopWordGame
import com.uaybalam.adventio.core.minigame.stopword.StopWordInput
import com.uaybalam.adventio.core.minigame.stopword.StopWordPhase
import com.uaybalam.adventio.core.minigame.stopword.StopWordPose
import com.uaybalam.adventio.core.minigame.stopword.StopWordPoses
import com.uaybalam.adventio.core.minigame.stopword.StopWordRules
import com.uaybalam.adventio.core.minigame.stopword.StopWordSetup
import com.uaybalam.adventio.core.minigame.stopword.StopWordStaging
import com.uaybalam.adventio.core.minigame.stopword.StopWordState
import com.uaybalam.adventio.core.minigame.stopword.StopWordTuning
import com.uaybalam.adventio.core.minigame.stopword.StopWordTunings
import com.uaybalam.adventio.core.minigame.stopword.StopWordView
import com.uaybalam.adventio.core.minigame.stopword.StrikeBy
import com.uaybalam.adventio.core.props.RoomPlanner
import com.uaybalam.adventio.core.props.TheaterPose
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.core.run.AbilityRules
import com.uaybalam.adventio.core.run.Difficulty
import com.uaybalam.adventio.core.run.GateOutcome
import com.uaybalam.adventio.core.run.RunPhase
import com.uaybalam.adventio.ecs.awaitFrameNanos
import com.uaybalam.adventio.ecs.minigame.StopWordHit
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.platform.HeadPose
import com.uaybalam.adventio.platform.RoomStageDoor
import com.uaybalam.adventio.ui.stages.room.RoomSession
import com.uaybalam.adventio.ui.stages.room.StopWordHudPanel
import com.uaybalam.adventio.ui.stages.room.StopWordScreenPanel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

enum class StopWordNoticeKind { START, WRONG, SCANNED, TRUTH, STOPPED, LEVER, LET_GO, LIVE, NOTHING_LEFT }

data class StopWordNotice(
    val kind: StopWordNoticeKind,
    val wrong: Int = 0,
    val inPlace: Int = 0,
    val length: Int = 0,
)

data class StopWordScreenUi(
    val view: StopWordView,
    val tongue: NineTongue,
    val eye: Float,
    val power: Float,
    val breakup: Int?,
    val paused: Boolean,
)

data class StopWordHudUi(
    val phase: StopWordPhase,
    val fluency: Float,
    val wrong: Int,
    val triesLeft: Int,
    val leftS: Int?,
    val hurry: Boolean,
    val notice: StopWordNotice?,
    val canScan: Boolean,
    val scanUsed: Boolean,
    val canTruth: Boolean,
    val truths: Boolean,
    val result: MinigameResult?,
    val paused: Boolean,
)

private enum class StopWordPart(val label: String) { WORDS("words"), LEVER("lever") }

class StopWordDirector(
    private val run: StoryDirector,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val door: RoomStageDoor,
    private val blocked: () -> GateBlock?,
    private val minimizeMode: () -> MinimizeMode,
    private val windowPose: () -> TheaterPose?,
    private val holdLayout: (Boolean) -> Unit,
    private val room: () -> RoomSession?,
    private val hud: MutableStateFlow<StopWordHudUi?>,
    private val screen: MutableStateFlow<StopWordScreenUi?>,
    private val tuning: () -> StopWordTuning = { StopWordTuning.DEFAULT },
) {
    private var life = MinigameLife()
    private var holdsWindow = false
    private val inputs = ArrayDeque<MinigameInput>()
    private var reducing = false
    private var disposed = false
    private var part = StopWordPart.WORDS
    private var published = MinigameView()

    private var skippedPart: StopWordPart? = null
    private var waitJob: Job? = null
    private var propsJob: Job? = null
    private var leaving = false
    private var restoreJob: Job? = null
    private var placeJob: Job? = null
    private var frameJob: Job? = null
    private var placement: RangePlacement? = null

    private var played = StopWordTuning.DEFAULT
    private var game: StopWordState? = null
    private val pending = ArrayDeque<StopWordInput>()
    private var notice: StopWordNotice? = null
    private var noticeUntilS = 0f
    private val pressedAtMs = mutableMapOf<StopWordHit, Long>()
    private var frames = 0
    private var framesS = 0f
    private var firstFrameNanos = 0L
    private var lastFrameNanos = 0L

    val phase: MinigamePhase get() = life.phase

    val active: Boolean get() = life.phase == MinigamePhase.STARTING || life.phase == MinigamePhase.RUNNING || life.phase == MinigamePhase.ENDING

    val summary: String
        get() {
            val head = "${life.phase.name.lowercase()},${part.label},hidden=${life.windowHidden}${if (skippedPart != null) ",skipped" else ""}"
            val play =
                game?.let {
                    val spoken = it.spoken.joinToString("|") { w -> "${w.word}:${w.inPlace}" }.ifEmpty { "-" }
                    val struck = it.struck.joinToString("|") { w -> "${w.word}" }.ifEmpty { "-" }
                    ",${it.phase.label},words=${it.board.words.size},stop=${it.board.stop},chosen=${it.chosen ?: "-"},spoken=$spoken,struck=$struck," +
                        "tries=${it.triesLeft},left=${fmt(it.leftS)},cables=${it.cables},lever=${fmt(it.leverDeg)},${it.result?.name?.lowercase() ?: "-"},t=${fmt(it.timeS)}"
                }
            return head + play.orEmpty()
        }

    fun start() = feed(MinigameInput.Start)

    fun end(result: MinigameResult) = feed(MinigameInput.Ended(if (part == StopWordPart.LEVER) MinigameResult.WIN else result, REASON_DBG))

    fun stop(reason: String) = feed(MinigameInput.Stop(reason))

    fun refresh() {
        if (disposed) return
        val now = if (run.phase is RunPhase.ConsoleCut) StopWordPart.LEVER else if (run.phase is RunPhase.Console) StopWordPart.WORDS else part
        if (now != part) {
            part = now
            life = MinigameLife(attempt = life.attempt)
        }
        feed(MinigameInput.Context(context()))
        settleBlock()
    }

    fun onWindow(foreground: Boolean): Boolean = feedHandled(MinigameInput.Window(foreground))

    fun onRoom(foreground: Boolean): Boolean = feedHandled(MinigameInput.Room(foreground))

    fun input(input: StopWordInput): Boolean {
        if (!life.playing) {
            CyLog.evt("stopword_rejected", "action" to input.label, "reason" to "not_playing", "phase" to life.phase.name.lowercase())
            return false
        }
        pending.addLast(input)
        return true
    }

    fun solve() {
        val state = game ?: return
        if (part != StopWordPart.WORDS) return
        if (state.chosen != state.board.stop) input(StopWordInput.Word(state.board.stop))
        scope.launch {
            delay(SOLVE_MS)
            input(StopWordInput.Speak)
        }
    }

    fun onGesture(
        hit: StopWordHit,
        gesture: BallistaGesture,
    ) {
        if (!life.playing) return
        val words = part == StopWordPart.WORDS
        if (words && game?.phase != StopWordPhase.SPEAK) return
        val now = clock()
        val input =
            when (gesture) {
                is BallistaGesture.Press ->
                    when {
                        hit == StopWordHit.LEVER -> StopWordInput.Lever(gesture.down)
                        !gesture.down -> null
                        else -> {
                            pressedAtMs[hit] = now
                            pinch(hit)
                        }
                    }
                BallistaGesture.Tap ->
                    when {
                        hit == StopWordHit.LEVER -> null
                        now - (pressedAtMs[hit] ?: Long.MIN_VALUE / 2) < StopWordConfig.TAP_AFTER_PRESS_MS -> null
                        else -> pinch(hit)
                    }
                is BallistaGesture.Drag -> null
            } ?: return
        pending.addLast(input)
    }

    private fun pinch(hit: StopWordHit): StopWordInput? =
        when (hit) {
            StopWordHit.PAD_L -> StopWordInput.Scan
            StopWordHit.PAD_R -> StopWordInput.Truth
            StopWordHit.GLASS -> StopWordInput.Glass
            StopWordHit.LEVER -> null
        }

    fun dispose(reason: String) {
        if (disposed) return
        stop(reason)
        disposed = true
        waitJob?.cancel()
        frameJob?.cancel()
        placeJob?.cancel()
        restoreJob?.cancel()
        propsJob?.cancel()
        room()?.hidePlainProps(false)
        if (holdsWindow) holdLayout(false)
        clearPanels()
    }

    private fun clearPanels() {
        hud.value = null
        screen.value = null
    }

    private val waited: Boolean
        get() =
            when (val phase = run.phase) {
                is RunPhase.Console -> part == StopWordPart.WORDS
                is RunPhase.ConsoleCut -> part == StopWordPart.LEVER && !phase.skipped
                else -> false
            }

    private fun context(): MinigameContext = MinigameContext(if (waited) GameMoment.CHOOSE else GameMoment.NONE, run.paused, blocked()?.reason)

    private fun settleBlock() {
        if (disposed || skippedPart == part || !waited) {
            waitJob?.cancel()
            publishView()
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
                        delay(StopWordConfig.READY_WAIT_MS)
                        if (skippedPart != part && waited && life.phase == MinigamePhase.IDLE) skip(REASON_TIMEOUT)
                    }
        }
        publishView()
    }

    private fun skip(reason: String) {
        if (skippedPart == part) return
        skippedPart = part
        waitJob?.cancel()
        CyLog.evt("stopword_skipped", "run" to run.setup.runId, "part" to part.label, "reason" to reason)
        run.consoleEnded(GateOutcome.SKIPPED)
    }

    private fun publishView() {
        val view = life.view
        val waiting = skippedPart != part && waited && life.phase == MinigamePhase.IDLE && blocked()?.final == false
        val shown = if (view.status == null && waiting) view.copy(status = MinigameStatus.PREPARING, readying = true) else view
        if (shown == published) return
        published = shown
        run.setConsole(shown)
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
                publishView()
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
                leave()
            }
            is MinigameEffect.Pick -> {
                CyLog.evt("stopword_result", "part" to part.label, "result" to effect.result.name.lowercase(), "run" to run.setup.runId)
                run.consoleEnded(if (effect.result == MinigameResult.WIN) GateOutcome.WIN else GateOutcome.LOSE)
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

    private fun renamed(evt: Evt): Evt = if (evt.name.startsWith(MACHINE_PREFIX)) evt.copy(name = STOPWORD_PREFIX + evt.name.removePrefix(MACHINE_PREFIX)) else evt

    private fun minimize() {
        val answer =
            when (minimizeMode()) {
                MinimizeMode.ON -> door.minimizeWindow().let { MinigameInput.Minimized(it, hidden = it == true) }
                MinimizeMode.OFF -> MinigameInput.Minimized(ok = true, hidden = false)
                MinimizeMode.FAIL -> MinigameInput.Minimized(ok = false, hidden = false)
            }
        feed(answer)
    }

    private fun difficulty(): Difficulty = run.setup.difficulty

    private fun rules(): StopWordRules {
        val rules = played.rules(difficulty())
        return run.companion.ability.abilityKind?.let { AbilityRules.stopWordRules(rules, it) } ?: rules
    }

    private fun leave() {
        if (leaving) return
        leaving = true
        clearPanels()
        room()?.stopword?.hide()
        propsJob?.cancel()
        propsJob =
            scope.launch {
                delay(StopWordConfig.PROPS_BACK_MS)
                room()?.hidePlainProps(false)
            }
    }

    private fun place() {
        placeJob?.cancel()
        placeJob =
            scope.launch {
                val head = HeadPose.read()
                val window = windowPose() ?: RoomPlanner.fallbackPose(NO_POSE)
                val t = if (part == StopWordPart.WORDS || game == null) tuning() else played
                played = t
                leaving = false
                propsJob?.cancel()
                val at = StopWordStaging.place(window, head, t.aheadM)
                placement = at
                CyLog.evt(
                    "stopword_place",
                    "origin" to fmt(at.origin),
                    "facing_deg" to fmt(at.yawToStage(0f)),
                    "eye" to fmt(at.eye),
                    "head" to at.head,
                    "window" to window.source,
                    "lever" to fmt(at.toStage(t.lever)),
                    "hud" to fmt(at.toStage(t.hud)),
                    "tuned" to StopWordTunings.describe(t, onlyTuned = true),
                )
                room()?.let { r ->
                    r.hidePlainProps(true)
                    val start = if (part == StopWordPart.LEVER) StopWordGame.stopped(game ?: StopWordGame.start(run.setup.seed, rules())) else null
                    r.stopword?.show(at, t, rules(), start)
                    val anchor = r.stopword?.anchor
                    val words = StopWordStaging.wordsPanel
                    r.hangPanel(StopWordScreenPanel.PANEL_ID, Vector3(words.x, words.y, words.z), 0f, t.wordsScale, anchor, StopWordStaging.SCREEN_PITCH_DEG)
                    r.hangHud(StopWordHudPanel.PANEL_ID, Vector3(t.hudXM, t.hudYM, t.hudZM), GateStaging.hudYawDeg(at.eye, t.hud), t.hudScale, anchor)
                }
                feed(MinigameInput.Placed)
            }
    }

    private fun begin() {
        val at = placement ?: return
        val rules = rules()
        val seed = run.setup.seed
        val first = if (part == StopWordPart.WORDS) StopWordGame.start(seed, rules) else StopWordGame.stopped(game ?: StopWordGame.start(seed, rules))
        val setup = StopWordSetup(at.eye)
        game = first
        notice = null
        noticeUntilS = 0f
        notify(StopWordNotice(if (part == StopWordPart.WORDS) StopWordNoticeKind.START else StopWordNoticeKind.STOPPED), first)
        pending.clear()
        frames = 0
        framesS = 0f
        firstFrameNanos = 0L
        CyLog.evt(
            "stopword_start",
            "run" to run.setup.runId,
            "part" to part.label,
            "seed" to seed,
            "attempt" to life.attempt,
            "difficulty" to difficulty().name,
            "words" to rules.words,
            "length" to rules.length,
            "tries" to rules.tries,
            "time_s" to rules.timeS,
            "stop" to first.board.stop,
            "tuned" to StopWordTunings.describe(played, onlyTuned = true),
        )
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
                        room()?.stopword?.setPaused(life.context.paused)
                        publish(state, StopWordPoses.of(state, setup))
                        continue
                    }
                    room()?.stopword?.setPaused(false)
                    if (dt > 0f) {
                        frames++
                        framesS += dt
                        if (firstFrameNanos == 0L) firstFrameNanos = now
                        lastFrameNanos = now
                    }
                    val batch = buildList { while (pending.isNotEmpty()) add(pending.removeFirst()) }
                    val frame = StopWordGame.step(state, batch, dt)
                    game = frame.state
                    frame.events.forEach { report(it, frame.state) }
                    val pose = StopWordPoses.of(frame.state, setup)
                    room()?.stopword?.update(frame.state, pose, frame.events, at.eye)
                    publish(frame.state, pose)
                    val found = part == StopWordPart.WORDS && frame.state.phase == StopWordPhase.GLASS
                    val result = frame.state.result ?: if (found) MinigameResult.WIN else continue
                    val ended = if (found) frame.state.phaseAtS else frame.state.endedAtS ?: frame.state.timeS
                    val hold =
                        when {
                            found -> StopWordConfigCore.STOP_HOLD_S
                            result == MinigameResult.WIN -> StopWordConfigCore.WIN_HOLD_S
                            else -> StopWordConfigCore.LOSE_HOLD_S
                        }
                    val since = frame.state.timeS - ended
                    if (since >= hold - StopWordConfigCore.FADE_BEFORE_END_S) leave()
                    if (since < hold) continue
                    logFrames()
                    feed(MinigameInput.Ended(result, if (found) REASON_FOUND else if (result == MinigameResult.WIN) REASON_SLAMMED else REASON_FLUENT))
                    break
                }
            }
    }

    private fun publish(
        state: StopWordState,
        pose: StopWordPose,
    ) {
        if (leaving) return
        val tongue = room()?.stopword?.tongue
        if (tongue != null) {
            val next =
                StopWordScreenUi(
                    view = StopWordView.of(state),
                    tongue = tongue,
                    eye = (pose.eyeOpen / StopWordConfig.EYE_STEP).roundToInt() * StopWordConfig.EYE_STEP,
                    power = pose.power,
                    breakup = pose.breakup,
                    paused = life.context.paused,
                )
            if (screen.value != next) screen.value = next
        }
        if (state.timeS >= noticeUntilS && state.result == null) notice = standing(state)
        val rules = state.rules
        val speaking = state.phase == StopWordPhase.SPEAK
        val next =
            StopWordHudUi(
                phase = state.phase,
                fluency = state.fluency,
                wrong = state.wrong.size,
                triesLeft = state.triesLeft,
                leftS = if (rules.timed) ceil(state.leftS).toInt() else null,
                hurry = rules.timed && speaking && state.leftS <= StopWordConfigCore.HURRY_S,
                notice = notice,
                canScan = speaking && state.scansLeft > 0,
                scanUsed = state.scansLeft == 0,
                canTruth = speaking && state.truthsLeft > 0,
                truths = rules.truths > 0,
                result = state.result,
                paused = life.context.paused,
            )
        if (hud.value != next) hud.value = next
    }

    private fun standing(state: StopWordState): StopWordNotice =
        when (state.phase) {
            StopWordPhase.SPEAK -> StopWordNotice(StopWordNoticeKind.START)
            StopWordPhase.GLASS -> StopWordNotice(StopWordNoticeKind.STOPPED)
            else -> StopWordNotice(StopWordNoticeKind.LEVER)
        }

    private fun notify(
        next: StopWordNotice,
        state: StopWordState,
    ) {
        notice = next
        noticeUntilS = state.timeS + StopWordConfig.NOTICE_S
    }

    private fun halt() {
        if (frameJob?.isActive == true) logFrames()
        frameJob?.cancel()
        frameJob = null
    }

    private fun logFrames() {
        if (frames == 0) return
        val realS = (lastFrameNanos - firstFrameNanos) / NANOS_PER_S
        CyLog.evt("stopword_frames", "frames" to frames, "fps_real" to fmt(if (realS > 0f) frames / realS else 0f), "game_per_real" to fmt(if (realS > 0f) framesS / realS else 0f))
        frames = 0
        framesS = 0f
        firstFrameNanos = 0L
    }

    private fun report(
        event: StopWordEvent,
        state: StopWordState,
    ) {
        when (event) {
            is StopWordEvent.Chosen -> CyLog.evt("stopword_choose", "word" to event.word, "from" to (event.fromWord ?: "-"))
            is StopWordEvent.Wrong -> {
                notify(StopWordNotice(StopWordNoticeKind.WRONG, state.wrong.size, event.inPlace, state.rules.length), state)
                CyLog.evt("stopword_wrong", "word" to event.word, "in_place" to event.inPlace, "tries_left" to event.triesLeft, "cables" to event.cables, "at_s" to fmt(state.timeS))
            }
            is StopWordEvent.Stopped -> {
                notify(StopWordNotice(StopWordNoticeKind.STOPPED), state)
                CyLog.evt("stopword_stopped", "word" to event.word, "tries" to event.tries, "at_s" to fmt(state.timeS))
            }
            is StopWordEvent.Struck -> {
                notify(StopWordNotice(if (event.by == StrikeBy.SCAN) StopWordNoticeKind.SCANNED else StopWordNoticeKind.TRUTH), state)
                CyLog.evt("stopword_struck", "words" to event.words.joinToString("|"), "by" to event.by.label)
            }
            StopWordEvent.GlassBroke -> {
                notify(StopWordNotice(StopWordNoticeKind.LEVER), state)
                CyLog.evt("stopword_glass", "at_s" to fmt(state.timeS))
            }
            is StopWordEvent.LeverLetGo -> {
                notify(StopWordNotice(StopWordNoticeKind.LET_GO), state)
                CyLog.evt("stopword_lever", "state" to "let_go", "deg" to fmt(event.atDeg))
            }
            is StopWordEvent.Slam -> {
                run.darken()
                CyLog.evt("stopword_lever", "state" to "slam", "at_s" to fmt(event.atS))
            }
            is StopWordEvent.Tick -> Unit
            is StopWordEvent.Rejected -> {
                when (event.reason) {
                    "live" -> notify(StopWordNotice(StopWordNoticeKind.LIVE), state)
                    "nothing_left" -> notify(StopWordNotice(StopWordNoticeKind.NOTHING_LEFT), state)
                }
                CyLog.evt("stopword_rejected", "action" to event.input, "reason" to event.reason)
            }
            is StopWordEvent.Over ->
                CyLog.evt("stopword_over", "result" to event.result.name.lowercase(), "at_s" to fmt(event.atS), "tries" to event.tries, "left_s" to fmt(event.leftS), "struck" to state.struck.size)
        }
    }

    private companion object {
        const val NO_POSE = "no_pose"
        const val REASON_DBG = "dbg"
        const val REASON_FOUND = "found"
        const val REASON_SLAMMED = "slammed"
        const val REASON_TIMEOUT = "timeout"
        const val REASON_FLUENT = "fluent"
        const val MACHINE_PREFIX = "minigame_"
        const val STOPWORD_PREFIX = "stopword_"
        const val NANOS_PER_S = 1e9f

        const val SOLVE_MS = 800L

        fun fmt(value: Float): String = String.format(Locale.US, "%.2f", value)

        fun fmt(v: Vec3): String = String.format(Locale.US, "%.3f,%.3f,%.3f", v.x, v.y, v.z)
    }
}

object StopWordInputs {
    fun parse(arg: String): StopWordInput? {
        val (name, value) = arg.trim().lowercase(Locale.US).split(':', limit = 2).let { it[0] to it.getOrNull(1) }
        return when (name) {
            "word" -> value?.toIntOrNull()?.let { StopWordInput.Word(it) }
            "speak" -> StopWordInput.Speak
            "scan" -> StopWordInput.Scan
            "truth" -> StopWordInput.Truth
            "glass" -> StopWordInput.Glass
            "lever" ->
                when (value) {
                    "hold" -> StopWordInput.Lever(true)
                    "release" -> StopWordInput.Lever(false)
                    else -> value?.toFloatOrNull()?.let { StopWordInput.Pull(it) }
                }
            else -> null
        }
    }
}
