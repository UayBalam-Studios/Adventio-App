package com.uaybalam.adventio.data.audio

import android.content.res.AssetManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.uaybalam.adventio.config.NarrationConfig
import com.uaybalam.adventio.core.narration.VoiceStatus
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface NarrationPlayer {
    val speaking: StateFlow<Boolean>

    val voice: StateFlow<VoiceStatus>

    fun heard(storyId: String, track: String): Boolean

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

class MediaPlayerNarrationPlayer(
    private val assets: AssetManager,
    private val library: VoiceLibrary,
    private val clock: () -> Long,
) : NarrationPlayer {
    private enum class Phase { PREPARING, PLAYING, PAUSED, FINISHED }

    private var player: MediaPlayer? = null
    private var owner: String? = null
    private var storyId: String? = null
    private var track: String? = null
    private val heardTracks = mutableSetOf<String>()
    private val _speaking = MutableStateFlow(false)
    override val speaking: StateFlow<Boolean> = _speaking.asStateFlow()
    private val _voice = MutableStateFlow(VoiceStatus())
    override val voice: StateFlow<VoiceStatus> = _voice.asStateFlow()

    private var phase: Phase? = null
        set(value) {
            field = value
            _speaking.value = value == Phase.PLAYING
            val pending = value == Phase.PREPARING || value == Phase.PLAYING || value == Phase.PAUSED
            _voice.value = VoiceStatus(owner, storyId, track, pending)
        }
    private var held = false
    private var loadId = 0
    private var requestedAtMs = 0L
    private val missing = mutableSetOf<String>()

    override val summary: String?
        get() = track?.let { "$it,${phase?.name?.lowercase()},${positionMs()}" }

    override fun heard(storyId: String, track: String): Boolean = "$storyId/$track" in heardTracks

    override fun play(
        owner: String,
        storyId: String,
        track: String,
        paused: Boolean,
    ) {
        if (this.track != null) stopNow(REASON_REPLACED)
        val path = library.resolve(storyId, track)
        if (path == null) {
            if (missing.add("$storyId/$track")) CyLog.evt("narration_missing", "story" to storyId, "track" to track)
            return
        }
        val id = ++loadId
        this.owner = owner
        this.storyId = storyId
        this.track = track
        phase = Phase.PREPARING
        held = paused
        requestedAtMs = clock()
        CyLog.evt("narration_play", "run" to owner, "story" to storyId, "track" to track, "paused" to paused)
        val mp = player ?: MediaPlayer().also { player = it }
        runCatching {
            mp.reset()
            mp.setAudioAttributes(ATTRIBUTES)
            assets.openFd(path).use { fd -> mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
            mp.isLooping = false
            mp.setVolume(NarrationConfig.VOLUME, NarrationConfig.VOLUME)
            mp.setOnPreparedListener { if (id == loadId) prepared(it) }
            mp.setOnCompletionListener { if (id == loadId) finished(it) }
            mp.setOnErrorListener { _, what, extra ->
                if (id == loadId) failed("what=$what extra=$extra")
                true
            }
            mp.prepareAsync()
        }.onFailure { failed(it.javaClass.simpleName) }
    }

    override fun stop(
        owner: String,
        reason: String,
    ) {
        if (owner == this.owner && track != null) stopNow(reason)
    }

    override fun pause(owner: String) {
        if (owner != this.owner || track == null) return
        held = true
        if (phase == Phase.PLAYING) {
            player?.pause()
            phase = Phase.PAUSED
            CyLog.evt("narration_paused", "track" to track, "pos_ms" to positionMs())
        }
    }

    override fun resume(owner: String) {
        if (owner != this.owner || track == null) return
        held = false
        if (phase == Phase.PAUSED) {
            player?.start()
            phase = Phase.PLAYING
            CyLog.evt("narration_resumed", "track" to track, "pos_ms" to positionMs())
        }
    }

    private fun prepared(mp: MediaPlayer) {
        if (held) {
            phase = Phase.PAUSED
        } else {
            mp.start()
            phase = Phase.PLAYING
        }
        CyLog.evt("narration_started", "track" to track, "ms" to clock() - requestedAtMs, "duration_ms" to mp.duration, "paused" to held)
    }

    private fun finished(mp: MediaPlayer) {
        val done = track
        CyLog.evt("narration_finished", "track" to done, "duration_ms" to mp.duration)
        done?.let { heardTracks += "$storyId/$it" }
        phase = Phase.FINISHED
    }

    private fun failed(detail: String) {
        CyLog.evt("narration_error", "track" to track, "detail" to detail)
        player?.reset()
        loadId++
        track = null
        phase = null
    }

    private fun stopNow(reason: String) {
        CyLog.evt("narration_stopped", "track" to track, "reason" to reason, "pos_ms" to positionMs(), "state" to phase?.name?.lowercase())
        player?.reset()
        loadId++
        track = null
        phase = null
        held = false
    }

    private fun positionMs(): Int? =
        when (phase) {
            Phase.PLAYING, Phase.PAUSED, Phase.FINISHED -> runCatching { player?.currentPosition }.getOrNull()
            else -> null
        }

    private companion object {
        const val REASON_REPLACED = "replaced"
        val ATTRIBUTES: AudioAttributes =
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    }
}
