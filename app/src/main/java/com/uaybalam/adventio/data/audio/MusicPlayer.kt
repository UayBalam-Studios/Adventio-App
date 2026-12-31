package com.uaybalam.adventio.data.audio

import android.content.res.AssetManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.uaybalam.adventio.config.MusicConfig
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

interface MusicPlayer {
    fun play(
        owner: String,
        storyId: String,
        track: String,
        paused: Boolean,
    )

    fun stop(
        owner: String,
        reason: String,
    )

    fun pause(owner: String)

    fun resume(owner: String)

    val summary: String?
}

class MediaPlayerMusicPlayer(
    private val assets: AssetManager,
    private val library: MusicLibrary,
    private val scope: CoroutineScope,
    speaking: StateFlow<Boolean>,
    private val clock: () -> Long,
) : MusicPlayer {
    private enum class Phase { PREPARING, PLAYING, PAUSED, STOPPING }

    private inner class Slot {
        var player: MediaPlayer? = null
        var track: String? = null
        var phase: Phase? = null
        var held = false

        var running = false
        var volume = 0f
        var fadeJob: Job? = null
        var loadId = 0
        var requestedAtMs = 0L

        val on: Boolean get() = track != null

        fun fadeTo(
            to: Float,
            durationMs: Long,
            then: (() -> Unit)? = null,
        ) {
            fadeJob?.cancel()
            val from = volume
            val steps = (durationMs / MusicConfig.FADE_STEP_MS).toInt()
            if (steps <= 0 || from == to) {
                applyVolume(to)
                then?.invoke()
                return
            }
            fadeJob =
                scope.launch {
                    for (step in 1..steps) {
                        delay(MusicConfig.FADE_STEP_MS)
                        applyVolume(from + (to - from) * ease(step.toFloat() / steps))
                    }
                    then?.invoke()
                }
        }

        fun applyVolume(value: Float) {
            volume = value
            runCatching { player?.setVolume(value, value) }
        }

        fun positionMs(): Int? =
            when (phase) {
                Phase.PLAYING, Phase.PAUSED, Phase.STOPPING -> runCatching { player?.currentPosition }.getOrNull()
                else -> null
            }

        fun clear() {
            fadeJob?.cancel()
            fadeJob = null
            player?.reset()
            loadId++
            track = null
            phase = null
            held = false
            running = false
            volume = 0f
        }

        fun describe(): String = "$track,${phase?.name?.lowercase()},${positionMs()},${(volume * PERCENT).roundToInt()}"
    }

    private val slots = listOf(Slot(), Slot())
    private var current = slots[0]

    private val other: Slot get() = if (current === slots[0]) slots[1] else slots[0]

    private var owner: String? = null
    private var ducked = false
    private val missing = mutableSetOf<String>()

    init {
        scope.launch { speaking.collect(::duck) }
    }

    override val summary: String?
        get() {
            val going = other.takeIf { it.on }
            return when {
                current.on -> current.describe() + (going?.let { ",from=${it.track}" } ?: "")
                going != null -> going.describe()
                else -> null
            }
        }

    override fun play(
        owner: String,
        storyId: String,
        track: String,
        paused: Boolean,
    ) {
        if (track == current.track) {
            keep(owner, paused)
            return
        }
        this.owner = owner
        val from = current
        val to = other
        if (to.on) release(to, REASON_REPLACED)
        val path = library.resolve(track)
        if (path == null) {
            if (missing.add(track)) CyLog.evt("music_missing", "story" to storyId, "track" to track)
            fadeOut(from, REASON_REPLACED)
            return
        }
        current = to
        load(to, storyId, track, paused, path, from.track)
        when (from.phase) {
            Phase.PLAYING -> if (paused) release(from, REASON_REPLACED)
            Phase.PREPARING, Phase.PAUSED -> release(from, REASON_REPLACED)
            Phase.STOPPING, null -> Unit
        }
    }

    override fun stop(
        owner: String,
        reason: String,
    ) {
        if (owner != this.owner) return
        val slot = current
        if (slot.on && slot.phase != Phase.STOPPING) {
            CyLog.evt("music_stopped", "track" to slot.track, "reason" to reason, "pos_ms" to slot.positionMs(), "state" to slot.phase?.name?.lowercase())
            fadeOut(slot, reason)
        }
        other.takeIf { it.phase == Phase.PLAYING }?.let { fadeOut(it, reason) }
    }

    override fun pause(owner: String) {
        if (owner != this.owner) return
        other.takeIf { it.on }?.let { release(it, REASON_REPLACED) }
        val slot = current
        if (!slot.on) return
        slot.held = true
        if (slot.phase == Phase.PLAYING) {
            slot.phase = Phase.PAUSED
            CyLog.evt("music_paused", "track" to slot.track, "pos_ms" to slot.positionMs())
            slot.fadeTo(0f, MusicConfig.PAUSE_FADE_MS) {
                slot.player?.pause()
                slot.running = false
            }
        }
    }

    override fun resume(owner: String) {
        if (owner != this.owner) return
        val slot = current
        if (!slot.on) return
        slot.held = false
        if (slot.phase == Phase.PAUSED) {
            if (!slot.running) {
                slot.player?.start()
                slot.running = true
            }
            slot.phase = Phase.PLAYING
            CyLog.evt("music_resumed", "track" to slot.track, "pos_ms" to slot.positionMs())
            slot.fadeTo(target(), MusicConfig.RESUME_FADE_MS)
        }
    }

    private fun keep(
        owner: String,
        paused: Boolean,
    ) {
        val slot = current
        val was = slot.phase
        this.owner = owner
        CyLog.evt("music_kept", "run" to owner, "track" to slot.track, "state" to was?.name?.lowercase(), "pos_ms" to slot.positionMs())
        when (was) {
            Phase.PREPARING -> slot.held = paused
            Phase.STOPPING -> {
                slot.phase = Phase.PLAYING
                if (paused) pause(owner) else slot.fadeTo(target(), MusicConfig.RESUME_FADE_MS)
            }
            Phase.PLAYING -> if (paused) pause(owner)
            Phase.PAUSED -> if (!paused) resume(owner)
            null -> Unit
        }
    }

    private fun load(
        slot: Slot,
        storyId: String,
        track: String,
        paused: Boolean,
        path: String,
        from: String?,
    ) {
        val id = ++slot.loadId
        slot.track = track
        slot.phase = Phase.PREPARING
        slot.held = paused
        slot.running = false
        slot.requestedAtMs = clock()
        CyLog.evt("music_play", "run" to owner, "story" to storyId, "track" to track, "paused" to paused, "from" to from)
        val mp = slot.player ?: MediaPlayer().also { slot.player = it }
        runCatching {
            mp.reset()
            mp.setAudioAttributes(ATTRIBUTES)
            assets.openFd(path).use { fd -> mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
            mp.isLooping = true
            slot.applyVolume(0f)
            mp.setOnPreparedListener { if (id == slot.loadId) prepared(slot, it) }
            mp.setOnErrorListener { _, what, extra ->
                if (id == slot.loadId) failed(slot, "what=$what extra=$extra")
                true
            }
            mp.prepareAsync()
        }.onFailure { failed(slot, it.javaClass.simpleName) }
    }

    private fun prepared(
        slot: Slot,
        mp: MediaPlayer,
    ) {
        val going = other.takeIf { it.on && slot === current }
        if (slot.held) {
            slot.phase = Phase.PAUSED
            going?.let { release(it, REASON_REPLACED) }
        } else {
            mp.start()
            slot.running = true
            slot.phase = Phase.PLAYING
            if (going != null) {
                CyLog.evt("music_crossfade", "from" to going.track, "to" to slot.track, "ms" to MusicConfig.CROSSFADE_MS, "from_state" to going.phase?.name?.lowercase())
                when (going.phase) {
                    Phase.PLAYING -> {
                        going.phase = Phase.STOPPING
                        going.fadeTo(0f, MusicConfig.CROSSFADE_MS) { release(going, REASON_CROSSFADED) }
                    }
                    Phase.STOPPING -> Unit
                    else -> release(going, REASON_REPLACED)
                }
                slot.fadeTo(target(), MusicConfig.CROSSFADE_MS)
            } else {
                slot.fadeTo(target(), MusicConfig.FADE_IN_MS)
            }
        }
        CyLog.evt("music_started", "track" to slot.track, "ms" to clock() - slot.requestedAtMs, "duration_ms" to mp.duration, "paused" to slot.held, "volume" to target())
    }

    private fun duck(speaking: Boolean) {
        if (speaking == ducked) return
        ducked = speaking
        val slot = current
        if (slot.phase == Phase.PLAYING) {
            CyLog.evt("music_duck", "on" to speaking, "track" to slot.track, "volume" to target())
            slot.fadeTo(target(), MusicConfig.DUCK_FADE_MS)
        }
    }

    private fun target(): Float = if (ducked) MusicConfig.DUCKED_VOLUME else MusicConfig.VOLUME

    private fun fadeOut(
        slot: Slot,
        reason: String,
    ) {
        when (slot.phase) {
            Phase.PLAYING -> {
                slot.phase = Phase.STOPPING
                slot.fadeTo(0f, MusicConfig.FADE_OUT_MS) { release(slot, reason) }
            }
            Phase.PREPARING, Phase.PAUSED -> release(slot, reason)
            Phase.STOPPING, null -> Unit
        }
    }

    private fun failed(
        slot: Slot,
        detail: String,
    ) {
        CyLog.evt("music_error", "track" to slot.track, "detail" to detail)
        slot.clear()
        if (slot === current) other.takeIf { it.phase == Phase.PLAYING }?.let { fadeOut(it, REASON_REPLACED) }
    }

    private fun release(
        slot: Slot,
        reason: String,
    ) {
        CyLog.evt("music_released", "track" to slot.track, "reason" to reason)
        slot.clear()
    }

    private companion object {
        const val REASON_REPLACED = "replaced"
        const val REASON_CROSSFADED = "crossfaded"
        const val PERCENT = 100

        fun ease(t: Float): Float = ((1 - cos(PI * t)) / 2).toFloat()

        val ATTRIBUTES: AudioAttributes =
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    }
}
