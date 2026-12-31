package com.uaybalam.adventio.ecs

import android.content.res.AssetManager
import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.ObjectAudioComponent
import com.pico.spatial.core.ecs.audio.AudioInterpolatorType
import com.pico.spatial.core.ecs.audio.AudioPlayerController
import com.pico.spatial.core.ecs.audio.Directivity
import com.pico.spatial.core.ecs.audio.DistanceAttenuationMode
import com.pico.spatial.core.ecs.resource.AudioResource
import com.uaybalam.adventio.config.SoundConfig
import com.uaybalam.adventio.core.config.SoundConfigCore
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ObjectSounds(
    private val assets: AssetManager,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    speaking: Flow<Boolean>,
    soundEffects: Flow<Boolean>,
) {
    private var files: Set<String>? = null
    private val loads = HashMap<String, Deferred<AudioResource?>>()
    private val missing = HashSet<String>()
    private val emitters = LinkedHashSet<SoundEmitter>()
    internal var controllers = 0

    internal var enabled = true
        private set

    internal var ducked = false
        private set

    init {
        scope.launch { soundEffects.distinctUntilChanged().collect(::enable) }
        scope.launch { speaking.distinctUntilChanged().collect(::duck) }
    }

    val summary: String
        get() {
            val playing = emitters.flatMap { it.states() }.joinToString("|").ifEmpty { "-" }
            return "${if (enabled) "on" else "off"},${if (ducked) "ducked" else "-"},$controllers,$playing"
        }

    @MainThread
    fun emitter(
        entity: Entity,
        label: String,
    ): SoundEmitter {
        if (entity.components.get<ObjectAudioComponent>() == null) {
            entity.components.set(
                ObjectAudioComponent(
                    1f,
                    Directivity(SoundConfig.DIRECTIVITY_PATTERN, SoundConfig.DIRECTIVITY_SHARPNESS),
                    DistanceAttenuationMode.INVERSE_SQUARED,
                    SoundConfig.REVERB,
                ),
            )
        }
        return SoundEmitter(this, entity, label).also { emitters += it }
    }

    internal fun launch(block: suspend CoroutineScope.() -> Unit) = scope.launch(block = block)

    internal fun forget(emitter: SoundEmitter) {
        emitters -= emitter
    }

    internal suspend fun resource(name: String): AudioResource? {
        val load =
            loads.getOrPut(name) {
                scope.async {
                    val start = clock()
                    val listed = files ?: withContext(Dispatchers.IO) { assets.list(SoundConfigCore.FOLDER).orEmpty().toSet() }.also { files = it }
                    val file = SoundConfigCore.fileFor(name, listed)
                    if (file == null) {
                        if (missing.add(name)) CyLog.evt("object_sound_missing", "name" to name, "reason" to "no_file")
                        return@async null
                    }
                    runCatching { withContext(Dispatchers.IO) { AudioResource.load(name, "asset://${SoundConfigCore.FOLDER}/$file", LoadType.FROM_ASSETS) } }
                        .onSuccess { CyLog.evt("object_sound_loaded", "name" to name, "file" to file, "ms" to clock() - start) }
                        .onFailure { if (missing.add(name)) CyLog.evt("object_sound_missing", "name" to name, "reason" to it.javaClass.simpleName) }
                        .getOrNull()
                }
            }
        return load.await()
    }

    private fun enable(on: Boolean) {
        if (on == enabled) return
        enabled = on
        CyLog.evt("object_sound_enabled", "on" to on, "emitters" to emitters.size)
        emitters.toList().forEach { it.apply() }
    }

    private fun duck(on: Boolean) {
        if (on == ducked) return
        ducked = on
        CyLog.evt("object_sound_duck", "on" to on, "emitters" to emitters.size)
        emitters.toList().forEach { it.applyVolume() }
    }

    internal fun volumeOf(name: String): Float = (SoundConfig.VOLUMES[name] ?: SoundConfig.DEFAULT_VOLUME) * if (ducked) SoundConfig.DUCKED_SHARE else 1f

    internal fun log(
        emitter: SoundEmitter,
        name: String,
        state: String,
        ok: Boolean? = null,
    ) = CyLog.evt("object_sound", "name" to name, "emitter" to emitter.label, "state" to state, "ok" to ok)
}

class SoundEmitter internal constructor(
    private val bank: ObjectSounds,
    val entity: Entity,
    val label: String,
) {
    private class Voice(val controller: AudioPlayerController, val loop: Boolean) {
        var played = false

        var running = false
    }

    private val voices = HashMap<String, Voice>()
    private val wanted = HashMap<String, Boolean>()
    private val preparing = HashSet<String>()
    private var paused = false
    private var released = false

    @MainThread
    fun loop(
        name: String?,
        on: Boolean,
    ) {
        if (name == null || released || wanted[name] == on) return
        wanted[name] = on
        val voice = voices[name]
        if (voice != null) update(name, voice) else if (on) prepare(name, loop = true)
    }

    @MainThread
    fun once(name: String?) {
        if (name == null || released || paused || !bank.enabled) return
        val voice = voices[name]
        if (voice != null) {
            playOnce(name, voice)
        } else {
            prepare(name, loop = false)
        }
    }

    @MainThread
    fun pause(on: Boolean) {
        if (on == paused || released) return
        paused = on
        apply()
    }

    @MainThread
    fun release() {
        if (released) return
        released = true
        voices.values.forEach {
            runCatching { it.controller.stop() }
            runCatching { it.controller.close() }
        }
        bank.controllers -= voices.size
        voices.clear()
        wanted.clear()
        bank.forget(this)
    }

    internal fun apply() {
        voices.forEach { (name, voice) -> update(name, voice) }
    }

    internal fun applyVolume() {
        voices.forEach { (name, voice) -> runCatching { voice.controller.setVolume(bank.volumeOf(name)) } }
    }

    internal fun states(): List<String> =
        voices.mapNotNull { (name, voice) ->
            val state =
                when {
                    voice.controller.isPlaying() -> "playing"
                    voice.loop && wanted[name] == true -> if (paused) "paused" else "held"
                    else -> null
                }
            state?.let { "$name@$label:$it" }
        }

    private fun prepare(
        name: String,
        loop: Boolean,
    ) {
        if (!preparing.add(name)) return
        bank.launch {
            val resource = bank.resource(name)
            preparing -= name
            if (resource == null || released || voices.containsKey(name)) return@launch
            if (bank.controllers >= SoundConfig.MAX_CONTROLLERS) {
                CyLog.evt("object_sound_limit", "name" to name, "emitter" to label, "controllers" to bank.controllers)
                return@launch
            }
            val controller = runCatching { entity.prepareAudio(resource) }.getOrNull()
            if (controller == null) {
                CyLog.evt("object_sound_missing", "name" to name, "emitter" to label, "reason" to "prepare_failed")
                return@launch
            }
            bank.controllers++
            runCatching {
                controller.setLoop(loop)
                controller.setVolume(bank.volumeOf(name))
            }
            val voice = Voice(controller, loop)
            voices[name] = voice
            if (loop) update(name, voice) else playOnce(name, voice)
        }
    }

    private fun update(
        name: String,
        voice: Voice,
    ) {
        if (!voice.loop) {
            if (!bank.enabled || paused) {
                if (voice.controller.isPlaying()) runCatching { voice.controller.stop() }
            }
            return
        }
        val want = wanted[name] == true
        val c = voice.controller
        when {
            !want -> {
                if (voice.running) {
                    voice.running = false
                    runCatching { c.fade(0f, SoundConfig.STOP_FADE_MS, AudioInterpolatorType.LINEAR) }
                    bank.launch {
                        delay(SoundConfig.STOP_FADE_MS)
                        if (wanted[name] != true && !released) {
                            runCatching {
                                c.pause()
                                c.seekTo(0L)
                                c.setVolume(bank.volumeOf(name))
                            }
                        }
                    }
                    bank.log(this, name, "stop")
                }
            }
            paused || !bank.enabled -> {
                if (c.isPlaying()) {
                    runCatching { c.pause() }
                    bank.log(this, name, "pause")
                }
            }
            !voice.played -> {
                voice.played = true
                voice.running = true
                val ok =
                    runCatching {
                        c.setVolume(bank.volumeOf(name))
                        c.play()
                    }.getOrDefault(false)
                bank.log(this, name, "play", ok)
            }
            !c.isPlaying() -> {
                val restart = !voice.running
                voice.running = true
                val ok =
                    runCatching {
                        c.setVolume(bank.volumeOf(name))
                        c.resume()
                    }.getOrDefault(false)
                bank.log(this, name, if (restart) "play" else "resume", ok)
            }
            else -> voice.running = true
        }
    }

    private fun playOnce(
        name: String,
        voice: Voice,
    ) {
        if (paused || !bank.enabled) return
        val ok =
            runCatching {
                voice.controller.stop()
                voice.controller.setLoop(false)
                voice.controller.setVolume(bank.volumeOf(name))
                voice.controller.play()
            }.getOrDefault(false)
        bank.log(this, name, "once", ok)
    }
}
