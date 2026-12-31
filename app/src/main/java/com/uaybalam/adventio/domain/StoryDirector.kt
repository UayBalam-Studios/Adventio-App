package com.uaybalam.adventio.domain

import com.uaybalam.adventio.core.config.RunConfig
import com.uaybalam.adventio.core.content.Companion
import com.uaybalam.adventio.core.content.Story
import com.uaybalam.adventio.core.creature.CreatureAct
import com.uaybalam.adventio.core.creature.CreatureMoments
import com.uaybalam.adventio.core.director.Beat
import com.uaybalam.adventio.core.director.ClipCue
import com.uaybalam.adventio.core.director.Director
import com.uaybalam.adventio.core.minigame.MinigameView
import com.uaybalam.adventio.core.music.MusicCommand
import com.uaybalam.adventio.core.music.MusicControl
import com.uaybalam.adventio.core.music.MusicState
import com.uaybalam.adventio.core.narration.NarrationBeats
import com.uaybalam.adventio.core.narration.NarrationCommand
import com.uaybalam.adventio.core.narration.NarrationControl
import com.uaybalam.adventio.core.narration.NarrationGate
import com.uaybalam.adventio.core.narration.NarrationHold
import com.uaybalam.adventio.core.narration.NarrationState
import com.uaybalam.adventio.core.progress.RunSnapshot
import com.uaybalam.adventio.core.props.DisplayMoments
import com.uaybalam.adventio.core.props.SwingMoments
import com.uaybalam.adventio.core.run.Autoplay
import com.uaybalam.adventio.core.run.AutoplayMode
import com.uaybalam.adventio.core.run.AutoplayMove
import com.uaybalam.adventio.core.run.ChoiceBy
import com.uaybalam.adventio.core.run.GateOutcome
import com.uaybalam.adventio.core.run.PauseReason
import com.uaybalam.adventio.core.run.RunAction
import com.uaybalam.adventio.core.run.RunEffect
import com.uaybalam.adventio.core.run.RunEngine
import com.uaybalam.adventio.core.run.RunPhase
import com.uaybalam.adventio.core.run.RunScript
import com.uaybalam.adventio.core.run.SceneStart
import com.uaybalam.adventio.core.run.RunSetup
import com.uaybalam.adventio.core.run.RunState
import com.uaybalam.adventio.core.run.RunStep
import com.uaybalam.adventio.core.run.RunUi
import com.uaybalam.adventio.core.run.RunUiProjection
import com.uaybalam.adventio.data.audio.MusicPlayer
import com.uaybalam.adventio.data.audio.NarrationPlayer
import com.uaybalam.adventio.data.video.ClipLibrary
import com.uaybalam.adventio.log.CyLog
import com.uaybalam.adventio.ui.windows.theater.TheaterSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class StoryDirector(
    val setup: RunSetup,
    val story: Story,
    val companion: Companion,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val epochClock: () -> Long,
    private val progress: ProgressRepository,
    private val snapshots: SnapshotRepository,
    private val clips: ClipLibrary,
    private val narration: NarrationPlayer,
    private var narrationOn: Boolean,
    private val music: MusicPlayer,
    private var musicOn: Boolean,
    private val logIgnored: Boolean,
) {
    private val script = RunScript.of(story, requireNotNull(companion.ability.abilityKind))
    private var state = RunState.initial(setup, script)

    private var minigame = MinigameView()

    private var gate = MinigameView()

    private var breach = MinigameView()

    private var console = MinigameView()

    private var narrated = NarrationState()
    private val _ui = MutableStateFlow(project())
    val ui: StateFlow<RunUi> = _ui.asStateFlow()

    private var session: TheaterSession? = null
    private var currentCue: ClipCue? = null
    private var tickJob: Job? = null
    private var refreshJob: Job? = null
    private var autoplayMode: AutoplayMode? = null
    private var autoplayJob: Job? = null
    private var swingDuring: List<String> = story.swingDuring
    private var swinging = false
    private var scored = MusicState()
    private var lastAction: RunAction? = null
    private var creatureAct = CreatureAct.NONE
    private var creatureOverride: CreatureAct? = null
    private var displayOn = true

    private var darkened = false
    private var displayOverride: Boolean? = null

    var onStep: (() -> Unit)? = null

    private var continueShown = false
    private var voiceHeld = false
    private var awaitingVoice = false
    private var stepping = false
    private var voiceJob: Job? = null

    init {
        voiceJob = scope.launch { narration.voice.collect { onVoice() } }
    }

    val phase: RunPhase get() = state.phase
    val currentClipId: String? get() = currentCue?.clipId
    val charges: Int get() = state.charges

    val guardedScene: Int? get() = state.guardedScene
    val caught: Map<Int, String> get() = state.caught
    val finished: Boolean get() = state.finished
    val paused: Boolean get() = state.paused

    fun attach(session: TheaterSession) {
        this.session = session
        currentCue?.let { session.cue(it, clips.resolve(it.clipId)) }
        val pause = state.pauses.firstOrNull()
        if (pause != null) session.pause(pause.name) else session.resume(RESUME_REASON)
        session.swing(swinging)
        session.display(displayOn)
        session.creature(creatureAct)
        session.holdClip(holdsWindow())
    }

    fun detach(session: TheaterSession) {
        if (this.session === session) this.session = null
    }

    fun recue() {
        currentCue?.let { cue -> session?.cue(cue, clips.resolve(cue.clipId)) }
    }

    fun start() = dispatch(RunAction.Start(clock()))

    fun restore(start: SceneStart) {
        lastAction = null
        applyStep(RunEngine.restore(setup, script, start, clock()))
    }

    fun continueRun() {
        if (RunEngine.minContinueMs(state.phase) != null && voiceHolds()) {
            CyLog.evt("continue_held", "run" to setup.runId, "phase" to state.phase.label, "track" to narrated.track)
            return
        }
        dispatch(RunAction.Continue(clock()))
    }

    val continueGate: String
        get() =
            when {
                RunEngine.minContinueMs(state.phase) == null -> "none"
                _ui.value.continueEnabled -> "open"
                voiceHolds() -> "voice"
                state.paused -> "paused"
                else -> "time"
            }

    fun choose(
        optionId: String,
        by: ChoiceBy = ChoiceBy.USER,
    ) = dispatch(RunAction.Choose(optionId, clock(), by))

    fun optionAt(position: Int): String? = state.phase.scene?.let { state.order.getOrNull(it)?.getOrNull(position - 1) }

    fun useAbility() {
        if (!project().abilityEnabled) {
            CyLog.evt("ability_refused", "run" to setup.runId, "phase" to state.phase.label)
            return
        }
        dispatch(RunAction.UseAbility(clock()))
    }

    fun gateEnded(outcome: GateOutcome) = dispatch(RunAction.GateEnded(outcome, clock()))

    fun breachEnded(outcome: GateOutcome) = dispatch(RunAction.BreachEnded(outcome, clock()))

    fun consoleEnded(outcome: GateOutcome) = dispatch(RunAction.ConsoleEnded(outcome, clock()))

    fun darken() {
        darkened = true
        updateDisplay()
    }

    fun pause(reason: PauseReason) = dispatch(RunAction.Pause(reason, clock()))

    fun resume(reason: PauseReason) = dispatch(RunAction.Resume(reason, clock()))

    fun exit(reason: String) = dispatch(RunAction.Exit(reason, clock()))

    fun autoplay(mode: AutoplayMode?) {
        autoplayMode = mode
        CyLog.evt("autoplay", "run" to setup.runId, "mode" to (mode?.name?.lowercase() ?: AUTOPLAY_OFF))
        planAutoplay()
    }

    fun swingDuring(moments: List<String>?) {
        swingDuring = moments ?: story.swingDuring
        CyLog.evt("swing_during", "run" to setup.runId, "moments" to swingDuring.joinToString(",").ifEmpty { NO_MOMENTS })
        updateSwing()
    }

    fun creature(act: CreatureAct?) {
        creatureOverride = act
        CyLog.evt("creature_override", "run" to setup.runId, "act" to (act?.name?.lowercase() ?: CREATURE_STORY))
        updateCreature()
    }

    fun display(on: Boolean?) {
        displayOverride = on
        CyLog.evt("display_override", "run" to setup.runId, "on" to (on?.let { if (it) DISPLAY_ON else DISPLAY_OFF } ?: DISPLAY_STORY))
        updateDisplay()
    }

    fun setMinigame(next: MinigameView) {
        if (next == minigame) return
        val before = minigame
        val heldBefore = narrationHeld()
        minigame = next
        if (next.holdsWindow != before.holdsWindow) session?.holdClip(holdsWindow())
        updateCreature()
        val held = narrationHeld()
        if (held != heldBefore) updateNarration(if (held) NarrationControl.REASON_MINIGAME else NarrationControl.REASON_NEXT)
        publish()
    }

    fun setGate(next: MinigameView) {
        if (next == gate) return
        val before = gate
        val heldBefore = narrationHeld()
        gate = next
        if (next.holdsWindow != before.holdsWindow) session?.holdClip(holdsWindow())
        val held = narrationHeld()
        if (held != heldBefore) updateNarration(if (held) NarrationControl.REASON_MINIGAME else NarrationControl.REASON_NEXT)
        publish()
    }

    fun setBreach(next: MinigameView) {
        if (next == breach) return
        val before = breach
        val heldBefore = narrationHeld()
        breach = next
        if (next.holdsWindow != before.holdsWindow) session?.holdClip(holdsWindow())
        val held = narrationHeld()
        if (held != heldBefore) updateNarration(if (held) NarrationControl.REASON_MINIGAME else NarrationControl.REASON_NEXT)
        publish()
    }

    fun setConsole(next: MinigameView) {
        if (next == console) return
        val before = console
        val heldBefore = narrationHeld()
        console = next
        if (next.holdsWindow != before.holdsWindow) session?.holdClip(holdsWindow())
        val held = narrationHeld()
        if (held != heldBefore) updateNarration(if (held) NarrationControl.REASON_MINIGAME else NarrationControl.REASON_NEXT)
        publish()
    }

    private fun holdsWindow(): Boolean = minigame.holdsWindow || gate.holdsWindow || breach.holdsWindow || console.holdsWindow

    private fun narrationHeld(): Boolean = NarrationHold.held(minigame, gate, state.phase, breach, console)

    fun setNarration(on: Boolean) {
        if (on == narrationOn) return
        narrationOn = on
        updateNarration(if (on) NarrationControl.REASON_NEXT else NarrationControl.REASON_OFF)
        publish()
    }

    fun setMusic(on: Boolean) {
        if (on == musicOn) return
        musicOn = on
        updateMusic(if (on) MusicControl.REASON_NEXT else MusicControl.REASON_OFF)
    }

    fun dispose() {
        tickJob?.cancel()
        refreshJob?.cancel()
        autoplayJob?.cancel()
        voiceJob?.cancel()
        narration.stop(setup.runId, NarrationControl.REASON_RUN_ENDED)
        music.stop(setup.runId, MusicControl.REASON_RUN_ENDED)
        onStep = null
    }

    private fun dispatch(action: RunAction) {
        lastAction = action
        applyStep(RunEngine.reduce(state, action))
    }

    private fun applyStep(step: RunStep) {
        awaitingVoice = false
        stepping = true
        try {
            state = step.state
            step.effects.forEach(::execute)
            updateSwing()
            updateDisplay()
            updateCreature()
            updateNarration(NarrationControl.reasonFor(lastAction))
            updateMusic(MusicControl.reasonFor(lastAction))
        } finally {
            stepping = false
        }
        publish()
        planAutoplay()
        onStep?.invoke()
    }

    private fun voiceHolds(): Boolean {
        val track = narrated.track ?: return false
        return NarrationGate.holdsContinue(setup.runId, narrated, narration.voice.value, narration.heard(story.id, track))
    }

    private fun onVoice() {
        if (stepping) return
        publish()
        if (awaitingVoice && !voiceHolds()) {
            awaitingVoice = false
            val phase = state.phase
            scope.launch(Dispatchers.Main) { if (state.phase == phase && autoplayMode != null) continueRun() }
        }
    }

    private fun updateMusic(reason: String) {
        val next = MusicState.of(state.phase, story, state.paused, musicOn)
        for (command in MusicControl.commands(scored, next, reason)) {
            when (command) {
                is MusicCommand.Play -> music.play(setup.runId, story.id, command.track, command.paused)
                is MusicCommand.Stop -> music.stop(setup.runId, command.reason)
                MusicCommand.Pause -> music.pause(setup.runId)
                MusicCommand.Resume -> music.resume(setup.runId)
            }
        }
        scored = next
    }

    private fun updateNarration(reason: String) {
        val next = NarrationState(if (narrationOn && !narrationHeld()) NarrationBeats.of(state.phase, story) else null, state.paused)
        for (command in NarrationControl.commands(narrated, next, reason)) {
            when (command) {
                is NarrationCommand.Play -> narration.play(setup.runId, story.id, command.track, command.paused)
                is NarrationCommand.Stop -> narration.stop(setup.runId, command.reason)
                NarrationCommand.Pause -> narration.pause(setup.runId)
                NarrationCommand.Resume -> narration.resume(setup.runId)
            }
        }
        narrated = next
    }

    private fun updateCreature() {
        val act = creatureOverride ?: CreatureMoments.act(state.phase, state.chosen.values, story.creature, minigame.creature)
        if (act == creatureAct) return
        CyLog.evt("creature_moment", "run" to setup.runId, "phase" to state.phase.label, "from" to creatureAct.name.lowercase(), "to" to act.name.lowercase())
        creatureAct = act
        session?.creature(act)
    }

    private fun updateDisplay() {
        val on = displayOverride ?: (!darkened && DisplayMoments.on(state.phase))
        if (on == displayOn) return
        displayOn = on
        CyLog.evt("prop_display_moment", "run" to setup.runId, "phase" to state.phase.label, "on" to on)
        session?.display(on)
    }

    private fun updateSwing() {
        val on = SwingMoments.on(state.phase, story, swingDuring)
        if (on == swinging) return
        swinging = on
        CyLog.evt("prop_swing_moment", "run" to setup.runId, "moment" to SwingMoments.of(state.phase, story), "on" to on)
        session?.swing(on)
    }

    private fun execute(effect: RunEffect) {
        when (effect) {
            is RunEffect.Cue -> cue(effect.beat)
            is RunEffect.ScheduleTick -> schedule(effect.atMs)
            RunEffect.CancelTick -> tickJob?.cancel()
            is RunEffect.Finished -> progress.recordFinished(setup, effect.won)
            is RunEffect.Log -> if (logIgnored || effect.evt.name != RUN_IGNORED) CyLog.evt(effect.evt)
            is RunEffect.PauseMedia -> session?.pause(effect.reason.name)
            RunEffect.ResumeMedia -> session?.resume(RESUME_REASON)
            is RunEffect.SaveSnapshot -> snapshots.save(RunSnapshot.of(setup, effect.start, epochClock()))
            is RunEffect.DeleteSnapshot -> snapshots.clear(effect.reason)
        }
    }

    private fun cue(beat: Beat) {
        val cue = Director.cue(beat, setup.storyId)
        CyLog.evt("clip_cued", "run" to setup.runId, "beat" to beat.kind.name, "clip" to cue.clipId, "loop" to cue.loop)
        currentCue = cue
        session?.cue(cue, clips.resolve(cue.clipId))
    }

    private fun schedule(atMs: Long) {
        tickJob?.cancel()
        runAt(atMs, { tickJob = it }) { dispatch(RunAction.Tick(clock())) }
    }

    private fun planAutoplay() {
        autoplayJob?.cancel()
        val move = autoplayMode?.let { Autoplay.next(state, it, RunConfig.AUTOPLAY_CHOOSE_DELAY_MS) } ?: return
        runAt(move.atMs, { autoplayJob = it }) {
            when (move) {
                is AutoplayMove.Choose -> choose(move.optionId, move.by)
                is AutoplayMove.Continue -> if (voiceHolds()) awaitingVoice = true else continueRun()
                is AutoplayMove.Gate -> gateEnded(move.outcome)
                is AutoplayMove.Breach -> breachEnded(move.outcome)
                is AutoplayMove.Console -> consoleEnded(move.outcome)
            }
        }
    }

    private fun runAt(atMs: Long, keep: (Job) -> Unit, action: () -> Unit) {
        val job =
            scope.launch(start = CoroutineStart.LAZY) {
                delay((atMs - clock()).coerceAtLeast(0L))
                action()
            }
        keep(job)
        job.start()
    }

    private fun publish() {
        val holds = voiceHolds()
        val ui = project(holds)
        _ui.value = ui
        if (ui.continueEnabled && !continueShown) {
            CyLog.evt("continue_ready", "run" to setup.runId, "phase" to state.phase.label, "by" to if (voiceHeld) "voice" else "time", "ms" to clock() - state.phaseAtMs)
        }
        continueShown = ui.continueEnabled
        voiceHeld = holds
        val counting = state.phase is RunPhase.Choose && state.deadlineAtMs != null && !state.paused
        if (counting && refreshJob?.isActive != true) {
            refreshJob =
                scope.launch {
                    while (isActive) {
                        delay(COUNTDOWN_REFRESH_MS)
                        _ui.value = project()
                    }
                }
        } else if (!counting) {
            refreshJob?.cancel()
        }
    }

    private fun project(holds: Boolean = voiceHolds()): RunUi =
        RunUiProjection.project(state, story, companion, clock(), minigame.status, gate.status, holds, breach = breach.status, console = console.status)
}

private const val RUN_IGNORED = "run_ignored"
private const val RESUME_REASON = "RUN"
private const val COUNTDOWN_REFRESH_MS = 250L
private const val AUTOPLAY_OFF = "off"
private const val NO_MOMENTS = "none"
private const val CREATURE_STORY = "story"
private const val DISPLAY_ON = "on"
private const val DISPLAY_OFF = "off"
private const val DISPLAY_STORY = "story"
