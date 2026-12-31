package com.uaybalam.adventio.ecs

import android.content.res.AssetManager
import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.OpacityControllerComponent
import com.pico.spatial.core.ecs.ParticleComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.animation.AnimationBindTarget
import com.pico.spatial.core.ecs.animation.AnimationPlayConfig
import com.pico.spatial.core.ecs.animation.AnimationPlaybackController
import com.pico.spatial.core.ecs.animation.AnimationTransitionMode
import com.pico.spatial.core.ecs.animation.EaseType
import com.pico.spatial.core.ecs.animation.TweenAnimation
import com.pico.spatial.core.ecs.resource.AnimationResource
import com.pico.spatial.core.ecs.resource.AssetBundle
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.config.CreatureConfig
import com.uaybalam.adventio.config.SoundConfig
import com.uaybalam.adventio.core.audio.ObjectSoundPlan
import com.uaybalam.adventio.core.config.SoundConfigCore
import com.uaybalam.adventio.core.config.CreatureConfigCore
import com.uaybalam.adventio.core.creature.CreatureAct
import com.uaybalam.adventio.core.creature.CreatureBreath
import com.uaybalam.adventio.core.creature.CreatureCodec
import com.uaybalam.adventio.core.creature.CreatureCommand
import com.uaybalam.adventio.core.creature.CreatureControl
import com.uaybalam.adventio.core.creature.CreatureInfo
import com.uaybalam.adventio.core.creature.CreaturePlace
import com.uaybalam.adventio.core.creature.CreatureStaging
import com.uaybalam.adventio.core.creature.CreatureState
import com.uaybalam.adventio.core.creature.FireWindow
import com.uaybalam.adventio.core.props.TheaterPose
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CreatureRenderer(
    private val root: Entity,
    private val assets: AssetManager,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val sounds: ObjectSounds,
) {
    private class Loaded(val model: String, val entity: Entity, val meshes: List<Entity>, val clips: Map<String, List<AnimationResource>>, val info: CreatureInfo)

    private val holder =
        Entity().also {
            it.setName(HOLDER_NAME)
            it.components.set(OpacityControllerComponent(0f))
        }
    private var loaded: Loaded? = null
    private var wanted: String? = null
    private var loadJob: Job? = null
    private var sequence: Job? = null
    private var fade: Job? = null

    private var leaving: Job? = null
    private var pose: TheaterPose? = null
    private var state = CreatureState()
    private var begun = false
    private var shown = CreatureAct.NONE
    private var inRoom = false
    private var onPath = false
    private var roamLeftS = 0f
    private var clip: String? = null

    private var directFire: Job? = null
    private var clips = listOf<AnimationPlaybackController>()
    private var staleClips = listOf<AnimationPlaybackController>()

    private var onceCopies = listOf<AnimationResource>()
    private var staleOnceCopies = listOf<AnimationResource>()
    private var move: AnimationPlaybackController? = null
    private var moveResources = listOf<AnimationResource>()
    private var disposed = false

    private val voiceEntity = Entity().also { it.setName(VOICE_NAME) }
    private var voice: SoundEmitter? = null
    private var fireVoice: SoundEmitter? = null
    private var fireEntity: Entity? = null
    private var follow: Job? = null

    private class Fire(val bundle: AssetBundle, val scene: Entity, val particles: List<ParticleComponent>)

    private var fire: Fire? = null
    private var fireOn = false

    private var fireWindow = FireWindow.STREAM

    private class BakedFire(val hidden: List<Hidden>, val swapped: Int)

    private class Hidden(val pbr: PhysicallyBasedMaterial, val blending: BlendingMode, val base: Color4, val emissive: Color4, val metallic: Float, val opacity: Float)

    private var baked: BakedFire? = null
    private var bakedShown = false

    val summary: String?
        get() {
            val model = wanted ?: return null
            if (loaded?.model != model) return "$model,loading"
            val at = here()?.let { "%.2f,%.2f,%.2f".format(it.position.x, it.position.y, it.position.z) } ?: "-"
            val flame = "fire=${if (fire != null) "layer" else "none"},baked=${if (baked != null) "hidden" else "shown"}"
            return "${shown.name.lowercase()},${clip ?: "-"},${if (state.frozen) "frozen" else "moving"},${if (onPath) "path" else "here"},$at,$flame"
        }

    @MainThread
    fun show(model: String?) {
        if (model == wanted) return
        wanted = model
        begun = false
        sequence?.cancel()
        leaveRoom()
        if (model == null) return
        if (loaded?.model == model) begin() else load(model)
    }

    @MainThread
    fun setPose(next: TheaterPose) {
        pose = next
        if (!begun) {
            begin()
        } else if (onPath && inRoom) {
            place(CreatureStaging.roamHolder(next))
        }
    }

    @MainThread
    fun direct(
        place: CreaturePlace,
        clip: String,
        target: Vec3? = null,
    ) {
        val l = loaded ?: return
        if (shown != CreatureAct.DIRECTED || state.reduceMotion) return
        if (sequence?.isActive == true) {
            sequence?.cancel()
            stopMove()
        }
        onPath = false
        if (inRoom) place(place) else stand(place)
        if (clip == this.clip) return
        val breath = clip == BREATH
        play(l, clip, once = breath, fadeS = if (breath) CreatureConfig.BREATH_FADE_S else CreatureConfig.CLIP_FADE_S)
        directFire?.cancel()
        if (breath) aimFire(target?.let { CreatureStaging.aimToward(place, l.info.breath, it) } ?: l.info.breath.aim)
        directFire = if (breath) scope.launch { burn(l.info.breath, FireWindow.FLARE) } else null
        if (breath) voice?.once(sound(l, SoundConfigCore.ROAR))
    }

    @MainThread
    fun setState(next: CreatureState) {
        val commands = CreatureControl.commands(state, next)
        state = next
        if (!begun) {
            begin()
            return
        }
        for (command in commands) {
            when (command) {
                is CreatureCommand.Show -> showAct(command.act, command.still)
                CreatureCommand.Freeze -> freeze(true)
                CreatureCommand.Unfreeze -> freeze(false)
            }
        }
    }

    @MainThread
    fun dispose() {
        disposed = true
        loadJob?.cancel()
        sequence?.cancel()
        leaveRoom()
        loaded?.entity?.destroy()
        loaded = null
        dropFire()
        releaseVoices()
        holder.destroy()
        voiceEntity.destroy()
    }

    private fun begin() {
        if (begun || pose == null || loaded?.model != wanted || wanted == null) return
        begun = true
        shown = CreatureAct.NONE
        showAct(state.shown, state.reduceMotion)
        if (state.frozen) freeze(true)
    }

    private fun load(model: String) {
        loadJob?.cancel()
        loaded?.entity?.destroy()
        loaded = null
        dropFire()
        releaseVoices()
        loadJob =
            scope.launch {
                val started = clock()
                val info =
                    runCatching { withContext(Dispatchers.IO) { assets.open("${CreatureConfig.FOLDER}/$model.json").bufferedReader().use { CreatureCodec.info(it.readText()) } } }
                        .getOrElse {
                            if (it is CancellationException) throw it
                            CyLog.evt("creature_missing", "model" to model, "file" to "json", "reason" to it.javaClass.simpleName)
                            return@launch
                        }
                val entity =
                    runCatching { Entity.loadSuspend("asset://${CreatureConfig.FOLDER}/$model.glb") }
                        .getOrElse {
                            if (it is CancellationException) throw it
                            CyLog.evt("creature_missing", "model" to model, "file" to "glb", "reason" to it.javaClass.simpleName)
                            return@launch
                        }
                if (disposed || model != wanted) {
                    entity.destroy()
                    return@launch
                }
                val meshes = entity.findSkinnedMeshEntity().toList()
                val byName = meshes.map { mesh -> mesh.getAnimationResources().associateBy { it.getName() } }
                val missing = CreatureConfigCore.CLIPS.filter { name -> meshes.isEmpty() || byName.any { name !in it } }
                if (missing.isNotEmpty()) {
                    CyLog.evt("creature_missing", "model" to model, "file" to "glb", "reason" to "clips", "missing" to missing.joinToString(","), "meshes" to meshes.size)
                    entity.destroy()
                    return@launch
                }
                holder.addChild(entity)
                loaded = Loaded(model, entity, meshes, CreatureConfigCore.CLIPS.associateWith { name -> byName.map { it.getValue(name) } }, info)
                makeVoices(model, info)
                CyLog.evt(
                    "creature_loaded",
                    "model" to model,
                    "meshes" to meshes.size,
                    "clips" to byName.first().keys.joinToString(","),
                    "roam_s" to info.roam.seconds,
                    "ms" to clock() - started,
                )
                begin()
                loadFire(model, info)
            }
    }

    private suspend fun loadFire(
        model: String,
        info: CreatureInfo,
    ) {
        val name = model + CreatureConfig.FIRE_EFFECT
        val file = name + CreatureConfig.BUNDLE
        val listed = runCatching { withContext(Dispatchers.IO) { assets.list(CreatureConfig.FOLDER).orEmpty().toSet() } }.getOrDefault(emptySet())
        if (file !in listed) {
            CyLog.evt("creature_fire_missing", "model" to model, "reason" to "no_bundle")
            return
        }
        val bundle =
            runCatching { withContext(Dispatchers.IO) { AssetBundle.load("asset://${CreatureConfig.FOLDER}/$file") } }
                .getOrElse {
                    if (it is CancellationException) throw it
                    CyLog.evt("creature_fire_missing", "model" to model, "reason" to it.javaClass.simpleName)
                    return
                }
        val scene = withContext(NonCancellable) { runCatching { Entity.loadSuspend(name, bundle) } }.getOrNull()
        if (scene == null || disposed || model != wanted || loaded?.model != model) {
            scene?.destroy()
            bundle.close()
            if (scene == null) CyLog.evt("creature_fire_missing", "model" to model, "reason" to "no_scene")
            return
        }
        val transform = transformOf(scene)
        val mouth = info.breath.mouthAtFireM
        transform.position = Vector3(mouth[0], mouth[1], mouth[2])
        val (x, y, z, w) = CreatureStaging.fireTurn(info.breath.aim)
        transform.quaternion = Quat(x, y, z, w)
        holder.addChild(scene)
        val particles = MaterialSlots.descendants(scene).mapNotNull { it.components.get<ParticleComponent>() }
        particles.forEach { it.isEmitting = false }
        fire = Fire(bundle, scene, particles)
        fireOn = false
        CyLog.evt("creature_fire", "model" to model, "state" to "loaded", "particles" to particles.size)
        applyBaked()
    }

    private fun dropFire() {
        baked = null
        val f = fire ?: return
        fire = null
        fireOn = false
        f.scene.destroy()
        f.bundle.close()
    }

    @MainThread
    fun setBakedFire(shown: Boolean) {
        bakedShown = shown
        applyBaked()
    }

    private fun applyBaked() {
        val l = loaded ?: return
        val hide = fire != null && !bakedShown
        val current = baked
        if (hide && current == null) {
            baked = hideBaked(l)
        } else if (!hide && current != null) {
            restoreBaked(current)
            baked = null
            CyLog.evt("creature_fire", "baked" to "shown", "reason" to if (fire == null) "no_layer" else "dbg", "restored" to current.hidden.size, "left_clear" to current.swapped)
        }
    }

    private fun hideBaked(l: Loaded): BakedFire? {
        val slots = MaterialSlots.all(l.entity).filter { MaterialSlots.nameOf(it.material).startsWith(CreatureConfigCore.FIRE_MATERIAL_PREFIX) }
        if (slots.isEmpty()) {
            CyLog.evt("creature_fire", "baked" to "kept", "reason" to "no_materials", "materials" to MaterialSlots.names(l.entity))
            return null
        }
        val hidden =
            slots.mapNotNull { it.material as? PhysicallyBasedMaterial }.distinct().mapNotNull { pbr ->
                runCatching {
                    Hidden(pbr, pbr.getBlendingMode(), pbr.getBaseColor(), pbr.getEmissiveColor(), pbr.getMetallic(), pbr.getOpacity()).also {
                        pbr.setBlendingMode(BlendingMode.ADD)
                        pbr.setBaseColor(CreatureConfig.BAKED_FIRE_CLEAR)
                        pbr.setEmissiveColor(CreatureConfig.BAKED_FIRE_CLEAR)
                        pbr.setMetallic(1f)
                        pbr.setOpacity(0f)
                    }
                }.getOrNull()
            }
        val others = slots.filter { it.material !is PhysicallyBasedMaterial }
        val clear = if (others.isEmpty()) null else runCatching { clearMaterial() }.getOrNull()
        val swapped = if (clear == null) 0 else others.count { runCatching { it.put(clear) }.isSuccess }
        CyLog.evt("creature_fire", "baked" to if (hidden.isEmpty() && swapped == 0) "kept" else "hidden", "how" to "in_place", "materials" to hidden.size, "swapped" to swapped, "of" to slots.size)
        return if (hidden.isEmpty() && swapped == 0) null else BakedFire(hidden, swapped)
    }

    private fun restoreBaked(b: BakedFire) {
        b.hidden.forEach {
            runCatching {
                it.pbr.setBlendingMode(it.blending)
                it.pbr.setBaseColor(it.base)
                it.pbr.setEmissiveColor(it.emissive)
                it.pbr.setMetallic(it.metallic)
                it.pbr.setOpacity(it.opacity)
            }
        }
    }

    private fun clearMaterial(): UnlitMaterial =
        UnlitMaterial.create(BlendingMode.ADD).also {
            it.setBaseColor(CreatureConfig.BAKED_FIRE_CLEAR)
            it.setOpacity(0f)
            it.setDepthWrite(false)
            it.setApplyToneMapping(false)
        }

    private fun aimFire(aim: List<Float>) {
        val scene = fire?.scene ?: return
        val (x, y, z, w) = CreatureStaging.fireTurn(aim)
        transformOf(scene).quaternion = Quat(x, y, z, w)
    }

    private fun setFire(on: Boolean) {
        loaded?.let { fireVoice?.loop(sound(it, SoundConfigCore.FIRE), on) }
        val f = fire ?: return
        if (on == fireOn) return
        fireOn = on
        f.particles.forEach { it.isEmitting = on }
        CyLog.evt("creature_fire", "state" to if (on) "on" else "off", "window" to fireWindow.name.lowercase(), "particles" to f.particles.size)
    }

    private suspend fun burn(
        timing: CreatureBreath,
        window: FireWindow,
    ) {
        fireWindow = window
        var last: Float? = null
        while (true) {
            val t = clips.firstOrNull()?.takeIf { it.valid && clip == BREATH }?.getTime() ?: break
            setFire(!state.frozen && window.burning(timing, last ?: t, t))
            last = t
            delay(CreatureConfig.FIRE_POLL_MS)
        }
        setFire(false)
    }

    private fun sound(
        l: Loaded,
        kind: String,
    ): String = SoundConfigCore.creatureSound(l.model, kind)

    private fun makeVoices(
        model: String,
        info: CreatureInfo,
    ) {
        voice = sounds.emitter(voiceEntity, model)
        val mouth = info.breath.mouthAtFireM
        val atMouth = Entity().also { it.setName(VOICE_FIRE_NAME) }
        transformOf(atMouth).position = Vector3(mouth[0], mouth[1], mouth[2])
        holder.addChild(atMouth)
        fireEntity = atMouth
        fireVoice = sounds.emitter(atMouth, "$model/${SoundConfigCore.FIRE}")
        if (state.frozen) {
            voice?.pause(true)
            fireVoice?.pause(true)
        }
    }

    private fun releaseVoices() {
        voice?.release()
        voice = null
        fireVoice?.release()
        fireVoice = null
        fireEntity?.let {
            holder.removeChild(it)
            it.destroy()
        }
        fireEntity = null
    }

    private fun startFollow() {
        if (follow?.isActive == true) return
        follow =
            scope.launch {
                while (true) {
                    followNow()
                    delay(SoundConfig.FOLLOW_MS)
                }
            }
    }

    private fun followNow() {
        val l = loaded ?: return
        val pose = pose ?: return
        val at =
            if (onPath) {
                val t = clips.firstOrNull()?.takeIf { it.valid && clip == ROAM }?.getTime() ?: return
                rootPosition(CreatureStaging.onPath(pose, l.info.roam.at(t)).position)
            } else {
                transformOf(holder).position
            }
        transformOf(voiceEntity).position = at
    }

    private suspend fun thudAt(
        l: Loaded,
        impactS: Float,
    ) {
        while (true) {
            val t = clips.firstOrNull()?.takeIf { it.valid && clip == FALL }?.getTime() ?: return
            if (t >= impactS) {
                voice?.once(sound(l, SoundConfigCore.THUD))
                return
            }
            delay(SoundConfig.IMPACT_POLL_MS)
        }
    }

    private fun showAct(
        act: CreatureAct,
        still: Boolean,
    ) {
        val l = loaded ?: return
        val pose = pose ?: return
        val from = shown
        shown = act
        val running = sequence?.isActive == true
        CyLog.evt("creature_act", "model" to l.model, "from" to from.name.lowercase(), "to" to act.name.lowercase(), "still" to still, "running" to running)
        if (act == CreatureAct.NONE && inRoom) {
            leave()
            return
        }
        if (leaving?.isActive == true) {
            leaving?.cancel()
            leaving = null
            fadeIn()
        }
        if (running && ((from == CreatureAct.FALL && act == CreatureAct.DOWN) || (from == CreatureAct.BREATH && act == CreatureAct.HOVER))) return
        sequence?.cancel()
        stopMove()
        when (act) {
            CreatureAct.NONE -> leaveRoom()
            CreatureAct.ROAM ->
                if (inRoom && !onPath && (from == CreatureAct.BREATH || from == CreatureAct.HOVER || from == CreatureAct.DIRECTED)) {
                    returnToPath(l, pose)
                } else {
                    roam(l, pose, if (from == CreatureAct.NONE || from == CreatureAct.DOWN || from == CreatureAct.FALL) 0f else roamLeftS)
                }
            CreatureAct.BREATH -> breathe(l, pose)
            CreatureAct.HOVER, CreatureAct.DIRECTED ->
                if (still || !inRoom) {
                    leavePath(l, pose)
                    stand(CreatureStaging.perch(pose))
                    play(l, HOVER, once = false, fadeS = 0f)
                } else if (clip != HOVER) {
                    play(l, HOVER, once = false, fadeS = if (leavePath(l, pose)) 0f else CreatureConfig.HOVER_FADE_S)
                }
            CreatureAct.FALL ->
                if (inRoom) {
                    fall(l, pose)
                } else {
                    stand(CreatureStaging.down(pose, l.info.fall))
                    play(l, DOWN, once = false, fadeS = 0f)
                }
            CreatureAct.DOWN ->
                if (from != CreatureAct.FALL || still) {
                    stand(CreatureStaging.down(pose, l.info.fall))
                    play(l, DOWN, once = false, fadeS = 0f)
                } else {
                    here()?.let { place(CreatureStaging.landing(it, l.info.fall)) }
                    play(l, DOWN, once = false, fadeS = CreatureConfig.DOWN_FADE_S)
                }
        }
    }

    private fun roam(
        l: Loaded,
        pose: TheaterPose,
        atS: Float,
    ) {
        stand(CreatureStaging.roamHolder(pose))
        onPath = true
        play(l, ROAM, once = false, fadeS = 0f)
        clips.forEach { it.setTime(atS) }
        logPlace("roam")
    }

    private fun returnToPath(
        l: Loaded,
        pose: TheaterPose,
    ) = steps {
        play(l, GLIDE, once = false, fadeS = CreatureConfig.CLIP_FADE_S)
        await(moveTo(CreatureStaging.onPath(pose, l.info.roam.at(roamLeftS)), CreatureConfig.RETURN_S, EaseType.EASE_INOUT), CreatureConfig.RETURN_S, MOVE_ANIMATION)
        roam(l, pose, roamLeftS)
    }

    private fun breathe(
        l: Loaded,
        pose: TheaterPose,
    ) = steps {
        val spot = CreatureStaging.breath(pose, l.info.breath)
        voice?.once(sound(l, SoundConfigCore.ROAR))
        if (inRoom) {
            leavePath(l, pose)
            play(l, GLIDE, once = false, fadeS = 0f)
            await(moveTo(spot, CreatureConfig.APPROACH_S, EaseType.EASE_INOUT), CreatureConfig.APPROACH_S, MOVE_ANIMATION)
        } else {
            stand(spot)
        }
        logPlace("breath")
        play(l, BREATH, once = true, fadeS = CreatureConfig.BREATH_FADE_S)
        aimFire(l.info.breath.aim)
        val flame = scope.launch { burn(l.info.breath, FireWindow.STREAM) }
        try {
            awaitClip(l)
        } finally {
            flame.cancel()
            setFire(false)
        }
        play(l, HOVER, once = false, fadeS = CreatureConfig.HOVER_FADE_S)
    }

    private fun fall(
        l: Loaded,
        pose: TheaterPose,
    ) = steps {
        leavePath(l, pose)
        val from = here() ?: return@steps
        val timing = l.info.fall
        play(l, FALL, once = true, fadeS = 0f)
        moveTo(CreatureStaging.landing(from, timing), timing.impactS - timing.dropStartS, EaseType.EASE_IN, delayS = timing.dropStartS)
        val thud = scope.launch { thudAt(l, timing.impactS) }
        try {
            awaitClip(l)
        } finally {
            thud.cancel()
        }
        logPlace("fall")
        play(l, DOWN, once = false, fadeS = CreatureConfig.DOWN_FADE_S)
    }

    private fun leavePath(
        l: Loaded,
        pose: TheaterPose,
    ): Boolean {
        if (!onPath) return false
        val loop = l.info.roam.seconds
        roamLeftS = clips.firstOrNull()?.takeIf { it.valid }?.getTime()?.let { ((it % loop) + loop) % loop } ?: 0f
        stand(CreatureStaging.onPath(pose, l.info.roam.at(roamLeftS)))
        return true
    }

    private fun steps(body: suspend () -> Unit) {
        sequence = scope.launch { body() }
    }

    private fun play(
        l: Loaded,
        name: String,
        once: Boolean,
        fadeS: Float,
    ) {
        staleClips.filter { it.valid }.forEach { it.close() }
        staleOnceCopies.forEach { it.close() }
        staleClips = clips
        staleOnceCopies = onceCopies
        val config = AnimationPlayConfig(fadeS, AnimationTransitionMode.CROSSFADE)
        val copies = mutableListOf<AnimationResource>()
        clips =
            l.meshes.zip(l.clips.getValue(name)).map { (mesh, resource) ->
                mesh.playAnimation(if (once) resource.repeat(0).also { copies += it } else resource, config)
            }
        onceCopies = copies
        clip = name
        voice?.loop(sound(l, SoundConfigCore.WINGS), ObjectSoundPlan.wings(name))
        if (state.frozen) clips.forEach { it.pause() }
        CyLog.evt("creature_clip", "clip" to name, "once" to once, "fade_s" to fadeS, "frozen" to state.frozen)
    }

    private fun moveTo(
        to: CreaturePlace,
        seconds: Float,
        ease: EaseType,
        delayS: Float = 0f,
    ): AnimationPlaybackController? {
        val transform = transformOf(holder)
        val position =
            AnimationResource.generateWithTweenAnimation(
                TweenAnimation.createTweenAnimation(
                    name = MOVE_ANIMATION,
                    bindTarget = AnimationBindTarget.bindPosition(),
                    from = transform.position,
                    to = rootPosition(to.position),
                    duration = seconds,
                    delay = delayS,
                    easeType = ease,
                ),
            )
        val turn =
            AnimationResource.generateWithTweenAnimation(
                TweenAnimation.createTweenAnimation(
                    name = TURN_ANIMATION,
                    bindTarget = AnimationBindTarget.bindRotation(),
                    from = transform.quaternion,
                    to = root.convertRotationFrom(EulerAngles(0f, to.yawDeg, 0f).toQuat(), null),
                    duration = seconds,
                    delay = delayS,
                    easeType = ease,
                ),
            )
        val both = AnimationResource.group(listOf(position, turn))
        val controller = holder.playAnimation(both)
        if (state.frozen) controller.pause()
        move = controller
        moveResources = listOf(both, position, turn)
        return controller
    }

    private fun stopMove() {
        move?.takeIf { it.valid }?.let {
            it.stop()
            it.close()
        }
        move = null
        moveResources.forEach { it.close() }
        moveResources = emptyList()
    }

    private suspend fun await(
        controller: AnimationPlaybackController?,
        limitS: Float,
        name: String,
    ) {
        var waitedMs = 0L
        val limitMs = (limitS * 1000).toLong() + CreatureConfig.END_GRACE_MS
        while (controller != null && controller.valid && !controller.isComplete()) {
            if (waitedMs >= limitMs) {
                CyLog.evt("creature_wait_timeout", "what" to name, "limit_ms" to limitMs, "time_s" to controller.getTime())
                return
            }
            delay(CreatureConfig.POLL_MS)
            if (!state.frozen) waitedMs += CreatureConfig.POLL_MS
        }
    }

    private suspend fun awaitClip(l: Loaded) {
        val name = clip ?: return
        await(clips.firstOrNull(), l.info.clip(name)?.seconds ?: 0f, name)
    }

    private fun freeze(on: Boolean) {
        val all = clips + listOfNotNull(move)
        all.filter { it.valid }.forEach { if (on) it.pause() else it.resume() }
        voice?.pause(on)
        fireVoice?.pause(on)
        CyLog.evt("creature_frozen", "on" to on, "act" to shown.name.lowercase(), "clip" to clip)
    }

    private fun stand(place: CreaturePlace) {
        stopMove()
        onPath = false
        place(place)
        if (!inRoom) {
            setOpacity(0f)
            root.addChild(holder)
            root.addChild(voiceEntity)
            inRoom = true
            fadeIn()
            startFollow()
        }
    }

    private fun leave() {
        fade?.cancel()
        leaving?.cancel()
        val from = holder.components.get<OpacityControllerComponent>()?.opacity ?: 1f
        CyLog.evt("creature_leave", "fade_ms" to CreatureConfig.APPEAR_FADE_MS)
        leaving =
            scope.launch {
                val steps = (CreatureConfig.APPEAR_FADE_MS / CreatureConfig.APPEAR_STEP_MS).toInt().coerceAtLeast(1)
                for (step in 1..steps) {
                    delay(CreatureConfig.APPEAR_STEP_MS)
                    setOpacity(from * (1f - step / steps.toFloat()))
                }
                leaving = null
                leaveRoom()
            }
    }

    private fun fadeIn() {
        fade?.cancel()
        CyLog.evt("creature_appear", "act" to shown.name.lowercase(), "fade_ms" to CreatureConfig.APPEAR_FADE_MS)
        fade =
            scope.launch {
                val steps = (CreatureConfig.APPEAR_FADE_MS / CreatureConfig.APPEAR_STEP_MS).toInt().coerceAtLeast(1)
                for (step in 1..steps) {
                    delay(CreatureConfig.APPEAR_STEP_MS)
                    setOpacity(step / steps.toFloat())
                }
            }
    }

    private fun setOpacity(opacity: Float) {
        holder.components.get<OpacityControllerComponent>()?.opacity = opacity
    }

    private fun place(place: CreaturePlace) {
        val transform = transformOf(holder)
        transform.position = rootPosition(place.position)
        transform.quaternion = root.convertRotationFrom(EulerAngles(0f, place.yawDeg, 0f).toQuat(), null)
    }

    private fun leaveRoom() {
        fade?.cancel()
        fade = null
        leaving?.cancel()
        leaving = null
        setFire(false)
        stopMove()
        (clips + staleClips).filter { it.valid }.forEach { it.close() }
        (onceCopies + staleOnceCopies).forEach { it.close() }
        clips = emptyList()
        staleClips = emptyList()
        onceCopies = emptyList()
        staleOnceCopies = emptyList()
        clip = null
        loaded?.let { voice?.loop(sound(it, SoundConfigCore.WINGS), false) }
        follow?.cancel()
        follow = null
        if (inRoom) {
            root.removeChild(holder)
            root.removeChild(voiceEntity)
        }
        inRoom = false
        onPath = false
        shown = CreatureAct.NONE
    }

    private fun here(): CreaturePlace? {
        if (!inRoom) return null
        val transform = transformOf(holder)
        val p = root.convertPositionTo(transform.position, null)
        val yaw = root.convertRotationTo(transform.quaternion, null).toEulerAngles().yaw
        return CreaturePlace(Vec3(p.x, p.y, p.z), yaw)
    }

    private fun rootPosition(p: Vec3): Vector3 = root.convertPositionFrom(Vector3(p.x, p.y, p.z), null)

    private fun logPlace(at: String) {
        val p = here() ?: return
        CyLog.evt("creature_place", "at" to at, "position" to "%.3f,%.3f,%.3f".format(p.position.x, p.position.y, p.position.z), "yaw" to "%.1f".format(p.yawDeg))
    }

    private fun transformOf(entity: Entity): TransformComponent =
        entity.components.get<TransformComponent>() ?: TransformComponent().also { entity.components.set(it) }

    private companion object {
        const val HOLDER_NAME = "creature_holder"
        const val VOICE_NAME = "creature_voice"
        const val VOICE_FIRE_NAME = "creature_voice_fire"
        const val MOVE_ANIMATION = "creature_move"
        const val TURN_ANIMATION = "creature_turn"
        const val ROAM = "roam"
        const val HOVER = "hover"
        const val GLIDE = "glide"
        const val BREATH = "breath"
        const val FALL = "fall"
        const val DOWN = "down"
    }
}
