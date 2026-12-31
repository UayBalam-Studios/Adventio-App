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
import com.pico.spatial.core.ecs.animation.RepeatMode
import com.pico.spatial.core.ecs.animation.SpatialAnimation
import com.pico.spatial.core.ecs.animation.TweenAnimation
import com.pico.spatial.core.ecs.resource.AnimationResource
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.core.content.PropAsset
import com.uaybalam.adventio.core.content.PropCatalog
import com.uaybalam.adventio.core.content.PropRef
import com.uaybalam.adventio.core.content.PropSwing
import com.uaybalam.adventio.core.props.DisplayState
import com.uaybalam.adventio.core.props.PropConstraints
import com.uaybalam.adventio.core.props.PropPlacement
import com.uaybalam.adventio.core.props.PropPlanner
import com.uaybalam.adventio.core.props.SwingCommand
import com.uaybalam.adventio.core.props.SwingControl
import com.uaybalam.adventio.core.props.SwingState
import com.uaybalam.adventio.core.audio.ObjectSoundPlan
import com.uaybalam.adventio.core.audio.PropSounds
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

class PropRenderer(
    private val host: PropHost,
    private val assets: AssetManager,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val sounds: ObjectSounds,
) {
    private val templates = LinkedHashMap<String, Entity>(TheaterConfig.PROP_CACHE_MAX, 0.75f, true)
    private val placed = mutableListOf<Entity>()

    private val plain = mutableListOf<Entity>()
    private var plainHidden = false
    private val rigs = mutableListOf<SwingRig>()
    private var swing = SwingState()
    private val effects = mutableListOf<PropEffect>()
    private val shelf = BundleShelf(assets)
    private val displays = PropDisplays(host, scope, clock, shelf)
    private var display = DisplayState()

    private class PropVoice(val emitter: SoundEmitter, val plan: PropSounds)

    private val voices = mutableListOf<PropVoice>()
    private var files: Set<String>? = null
    private var job: Job? = null
    private var placedKey: String? = null

    private class SwingRig(val hinge: Entity, val loop: AnimationResource) {
        var ready = false
        var settle: AnimationResource? = null
        var controller: AnimationPlaybackController? = null
        var stale: AnimationPlaybackController? = null
    }

    private class PropEffect(val scene: Entity, val particles: List<ParticleComponent>)

    val placedCount: Int get() = placed.size
    val swingCount: Int get() = rigs.size

    fun has(key: String): Boolean = placedKey == key

    val effectSummary: String get() = "${if (effectsOn(swing)) "on" else "off"},${effects.size}"

    val displaySummary: String get() = displays.summary

    var forceDisplayFallback: Boolean
        get() = displays.forceFallback
        set(value) {
            displays.forceFallback = value
        }

    val swingControllers: String
        get() = rigs.joinToString("|") { rig -> "%.1f:%s/%s".format(transformOf(rig.hinge).eulerAngles.pitch, describe(rig.controller), describe(rig.stale)) }

    private fun describe(controller: AnimationPlaybackController?): String =
        when {
            controller == null -> "-"
            !controller.valid -> "invalid"
            else -> {
                val state =
                    when {
                        controller.isPlaying() -> "playing"
                        controller.isPaused() -> "paused"
                        controller.isComplete() -> "complete"
                        controller.isStopped() -> "stopped"
                        else -> "idle"
                    }
                "$state@%.2f".format(controller.getTime())
            }
        }

    @MainThread
    fun place(
        key: String,
        set: String,
        props: List<PropRef>,
        catalog: PropCatalog,
        layout: PropLayout,
        runId: String?,
    ) {
        if (placedKey == key) return
        clear()
        placedKey = key
        job =
            scope.launch {
                val startedAt = clock()
                val available = files ?: withContext(Dispatchers.IO) { assets.list(FOLDER).orEmpty().toSet() }.also { files = it }
                val placements = layout.plan(props, catalog)
                val keep = placements.mapNotNullTo(mutableSetOf()) { p -> catalog.asset(p.assetId)?.let { fileFor(it, available) } }
                var firstMs: Long? = null
                var instancing = "clone"
                var moved = 0
                val entities = mutableListOf<Entity>()
                val swinging = mutableListOf<SwingRig>()
                for (placement in placements) {
                    if (placement.fit < 1f) CyLog.evt("prop_scaled_to_fit", "asset" to placement.assetId, "slot" to placement.label, "fit" to placement.fit)
                    val asset = catalog.asset(placement.assetId) ?: continue
                    val file = fileFor(asset, available)
                    if (file == null) {
                        CyLog.evt("prop_missing", "asset" to asset.id)
                        continue
                    }
                    val template = templates[file] ?: load(asset, file)?.also { cache(file, it, keep) } ?: continue
                    val model =
                        runCatching { template.clone(RECURSIVE) }.getOrNull()
                            ?: load(asset, file)?.also { instancing = "load" }
                            ?: continue
                    val entity = Entity()
                    if (!entity.addChild(model)) {
                        entity.destroy()
                        model.destroy()
                        continue
                    }
                    entity.components.set(OpacityControllerComponent(0f))
                    if (!host.add(entity, placement)) {
                        entity.destroy()
                        continue
                    }
                    layout.box?.let { box -> if (fitDepth(asset, placement, entity, box.constraints, box.depthM)) moved++ }
                    logBounds(asset, placement, entity)
                    entities += entity
                    placed += entity
                    if (asset.display == null) {
                        plain += entity
                        if (plainHidden) entity.enabled = false
                    }
                    val rig = asset.swing?.let { rig(asset, placement, model, it, swinging.size) }
                    rig?.let {
                        swinging += it
                        rigs += it
                    }
                    asset.effect?.let { attachEffect(asset, placement, entity, it) }?.let { effects += it }
                    asset.display?.let { displays.attach(asset, placement, model, it) }
                    ObjectSoundPlan.of(asset).takeIf { it.any }?.let { plan ->
                        voices += PropVoice(sounds.emitter(entity, "${asset.id}/${placement.label}"), plan).also(::sound)
                    }
                    if (layout.appearEach) {
                        rig?.let { join(listOf(it)) }
                        if (firstMs == null) firstMs = clock() - startedAt
                        launch { fadeIn(listOf(entity)) }
                    }
                }
                CyLog.evt(
                    "props_placed",
                    "set" to set,
                    *host.logFields,
                    "run" to runId,
                    "count" to entities.size,
                    "skipped" to props.size - placements.size,
                    "moved" to moved,
                    *layout.logFields,
                    "instancing" to instancing,
                    *if (layout.appearEach) arrayOf<Pair<String, Any?>>("appear" to "each", "first_ms" to firstMs) else arrayOf("appear" to "all"),
                    "ms" to clock() - startedAt,
                )
                if (!layout.appearEach) {
                    join(swinging)
                    fadeIn(entities)
                }
            }
    }

    private fun join(swinging: List<SwingRig>) {
        run(SwingControl.commands(SwingState(), swing), swinging)
        swinging.forEach { it.ready = true }
    }

    @MainThread
    fun setSwing(next: SwingState) {
        val commands = SwingControl.commands(swing, next)
        val emitting = effectsOn(swing)
        swing = next
        run(commands, rigs.filter { it.ready })
        if (effectsOn(next) != emitting) emit(effectsOn(next))
        voices.forEach(::sound)
    }

    private fun sound(voice: PropVoice) {
        voice.emitter.pause(swing.paused)
        voice.emitter.loop(voice.plan.swing, ObjectSoundPlan.bell(swing))
        voice.emitter.loop(voice.plan.effect, ObjectSoundPlan.effect(swing))
        voice.emitter.loop(voice.plan.display, ObjectSoundPlan.hum(display))
    }

    @MainThread
    fun hidePlain(on: Boolean) {
        if (on == plainHidden) return
        plainHidden = on
        plain.forEach { it.enabled = !on }
        CyLog.evt("props_hidden", "on" to on, "count" to plain.size)
    }

    @MainThread
    fun setDisplay(next: DisplayState) {
        val shutdown = ObjectSoundPlan.shutdown(display, next)
        display = next
        displays.set(next)
        voices.forEach { voice ->
            if (shutdown) voice.emitter.once(voice.plan.displayOff)
            sound(voice)
        }
    }

    private fun effectsOn(state: SwingState): Boolean = !state.paused && !state.reduceMotion

    private fun emit(on: Boolean) {
        if (effects.isEmpty()) return
        effects.forEach { effect -> effect.particles.forEach { it.isEmitting = on } }
        CyLog.evt("prop_effect", "state" to if (on) "on" else "off", "count" to effects.size, "reduce_motion" to swing.reduceMotion, "paused" to swing.paused, *host.logFields)
    }

    @MainThread
    fun clear() {
        job?.cancel()
        job = null
        placedKey = null
        voices.forEach { it.emitter.release() }
        voices.clear()
        placed.forEach { entity ->
            host.remove(entity)
            entity.destroy()
        }
        placed.clear()
        plain.clear()
        effects.clear()
        displays.clear()
        rigs.forEach { rig ->
            listOfNotNull(rig.controller, rig.stale).filter { it.valid }.forEach { it.close() }
            rig.loop.close()
            rig.settle?.close()
        }
        rigs.clear()
    }

    @MainThread
    fun dispose() {
        clear()
        displays.dispose()
        templates.values.forEach { it.destroy() }
        templates.clear()
        shelf.dispose()
    }

    private suspend fun attachEffect(
        asset: PropAsset,
        placement: PropPlacement,
        holder: Entity,
        name: String,
    ): PropEffect? {
        val bundle =
            shelf.get(
                name,
                loaded = { file -> CyLog.evt("prop_effect_bundle", "effect" to name, "file" to file) },
                failed = { CyLog.evt("prop_effect_bundle_failed", "effect" to name, "reason" to it.javaClass.simpleName) },
            )
        if (bundle == null) {
            CyLog.evt("prop_effect_missing", "asset" to asset.id, "slot" to placement.label, "effect" to name)
            return null
        }
        val loaded = shelf.loading { runCatching { Entity.loadSuspend(name, bundle) } }
        val scene =
            loaded
                .onFailure { CyLog.evt("prop_effect_missing", "asset" to asset.id, "effect" to name, "reason" to it.javaClass.simpleName) }
                .getOrNull() ?: return null
        if (!currentCoroutineContext().isActive || !holder.addChild(scene)) {
            scene.destroy()
            return null
        }
        val particles = descendants(scene).mapNotNull { it.components.get<ParticleComponent>() }
        val on = effectsOn(swing)
        particles.forEach { it.isEmitting = on }
        CyLog.evt("prop_effect", "asset" to asset.id, "slot" to placement.label, "effect" to name, "particles" to particles.size, "emitting" to on, *host.logFields)
        return PropEffect(scene, particles)
    }

    private fun descendants(entity: Entity): List<Entity> = listOf(entity) + entity.getChildren().flatMap { descendants(it) }

    private fun rig(
        asset: PropAsset,
        placement: PropPlacement,
        model: Entity,
        swing: PropSwing,
        index: Int,
    ): SwingRig? {
        val part = model.findEntity(swing.part)
        val parent = part?.getParent()
        if (part == null || parent == null) {
            CyLog.evt("prop_swing_missing", "asset" to asset.id, "slot" to placement.label, "part" to swing.part)
            return null
        }
        val before = part.getVisualBounds(model)
        val bounds = part.getVisualBounds(parent)
        val pivot = SwingControl.pivot(Vec3(bounds.min.x, bounds.min.y, bounds.min.z), Vec3(bounds.max.x, bounds.max.y, bounds.max.z))
        val hinge = Entity()
        hinge.setName(HINGE_NAME)
        transformOf(hinge).position = Vector3(pivot.x, pivot.y, pivot.z)
        if (!parent.addChild(hinge) || !part.setParent(hinge)) {
            CyLog.evt("prop_swing_missing", "asset" to asset.id, "slot" to placement.label, "part" to swing.part, "reason" to "reparent")
            hinge.destroy(recursively = false)
            return null
        }
        val partTransform = transformOf(part)
        val p = partTransform.position
        partTransform.position = Vector3(p.x - pivot.x, p.y - pivot.y, p.z - pivot.z)
        val after = part.getVisualBounds(model)
        val offsetS = SwingControl.offsetS(index, swing.periodS, TheaterConfig.SWING_PHASE_STEP)
        val tween =
            TweenAnimation.createTweenAnimation(
                name = SWING_ANIMATION,
                bindTarget = AnimationBindTarget.bindEulerAngles(),
                from = EulerAngles(-swing.degrees, 0f, 0f),
                to = EulerAngles(swing.degrees, 0f, 0f),
                duration = swing.periodS / 2f,
                repeatMode = RepeatMode.REVERSE,
                repeatCount = SpatialAnimation.INFINITE,
                easeType = EaseType.EASE_INOUT,
                offset = offsetS,
            )
        CyLog.evt(
            "prop_swing_rig",
            "asset" to asset.id,
            "slot" to placement.label,
            "part" to swing.part,
            "pivot" to "%.3f,%.3f,%.3f".format(pivot.x, pivot.y, pivot.z),
            "degrees" to swing.degrees,
            "period_s" to swing.periodS,
            "offset_s" to offsetS,
            "moved" to "%.4f".format(maxOf(distance(before.min, after.min), distance(before.max, after.max))),
        )
        return SwingRig(hinge, AnimationResource.generateWithTweenAnimation(tween))
    }

    private fun run(commands: List<SwingCommand>, targets: List<SwingRig>) {
        if (commands.isEmpty() || targets.isEmpty()) return
        for (command in commands) {
            for (rig in targets) {
                when (command) {
                    SwingCommand.START -> rig.play(rig.loop, AnimationPlayConfig(TheaterConfig.SWING_START_S, AnimationTransitionMode.CROSSFADE))
                    SwingCommand.SETTLE -> settle(rig)
                    SwingCommand.PAUSE -> rig.controller?.takeIf { it.valid }?.pause()
                    SwingCommand.RESUME -> rig.controller?.takeIf { it.valid }?.resume()
                }
            }
        }
        CyLog.evt(
            "prop_swing",
            "state" to commands.joinToString("+") { it.name.lowercase() },
            "count" to targets.size,
            "reduce_motion" to swing.reduceMotion,
            "paused" to swing.paused,
            *host.logFields,
        )
    }

    private fun SwingRig.play(resource: AnimationResource, config: AnimationPlayConfig) {
        stale?.takeIf { it.valid }?.close()
        stale = controller
        controller = hinge.playAnimation(resource, config)
    }

    private fun settle(rig: SwingRig) {
        val pitch = transformOf(rig.hinge).eulerAngles.pitch
        val settle =
            AnimationResource.generateWithTweenAnimation(
                TweenAnimation.createTweenAnimation(
                    name = SETTLE_ANIMATION,
                    bindTarget = AnimationBindTarget.bindEulerAngles(),
                    from = EulerAngles(pitch, 0f, 0f),
                    to = EulerAngles(0f, 0f, 0f),
                    duration = TheaterConfig.SWING_SETTLE_S,
                    easeType = EaseType.EASE_INOUT,
                ),
            )
        rig.play(settle, AnimationPlayConfig(0f, AnimationTransitionMode.STOP_AND_CROSSFADE))
        rig.settle?.close()
        rig.settle = settle
    }

    private fun transformOf(entity: Entity): TransformComponent =
        entity.components.get<TransformComponent>() ?: TransformComponent().also { entity.components.set(it) }

    private fun distance(a: Vector3, b: Vector3): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        val dz = a.z - b.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    private suspend fun load(asset: PropAsset, file: String): Entity? =
        runCatching { Entity.loadSuspend("asset://$FOLDER/$file") }
            .onFailure { CyLog.evt("prop_load_failed", "asset" to asset.id, "reason" to it.javaClass.simpleName) }
            .getOrNull()
            ?.also { logLoaded(asset, file, it) }

    private fun fitDepth(
        asset: PropAsset,
        placement: PropPlacement,
        entity: Entity,
        constraints: PropConstraints,
        boxDepthM: Float,
    ): Boolean {
        val bounds = entity.getVisualBounds(null)
        if (!(bounds.size.z > 0f)) return false
        val transform = entity.components.get<TransformComponent>() ?: return false
        val p = transform.position
        val fit = PropPlanner.depthFit(p.z, bounds.min.z, bounds.max.z, boxDepthM, constraints)
        if (fit.shiftM == 0f && fit.scale == 1f) return false
        transform.position = Vector3(p.x, p.y, p.z + fit.shiftM)
        if (fit.scale < 1f) {
            val scale = placement.scale * fit.scale
            transform.scaleVector = Vector3(scale, scale, scale)
        }
        CyLog.evt(
            "prop_depth_fit",
            "asset" to asset.id,
            "slot" to placement.label,
            "dz" to "%.3f".format(fit.shiftM),
            "scale" to "%.3f".format(fit.scale),
        )
        return true
    }

    private fun logBounds(asset: PropAsset, placement: PropPlacement, entity: Entity) {
        val (min, max) = host.bounds(entity)
        CyLog.evt(
            "prop_bounds",
            "asset" to asset.id,
            "slot" to placement.label,
            "min" to "%.3f,%.3f,%.3f".format(min.x, min.y, min.z),
            "max" to "%.3f,%.3f,%.3f".format(max.x, max.y, max.z),
            *host.logFields,
        )
    }

    private fun logLoaded(asset: PropAsset, file: String, root: Entity) {
        val bounds = root.getVisualBounds(root)
        CyLog.evt(
            "prop_loaded",
            "asset" to asset.id,
            "file" to file,
            "root" to root.getName(),
            "children" to root.getChildren().joinToString("|") { it.getName() },
            "size" to "%.3f,%.3f,%.3f".format(bounds.size.x, bounds.size.y, bounds.size.z),
            "min_y" to "%.3f".format(bounds.min.y),
        )
    }

    private fun fileFor(asset: PropAsset, available: Set<String>): String? {
        if (asset.file in available) return asset.file
        val ph = asset.ph ?: return null
        if (!TheaterConfig.LIT_PROPS) {
            val unlit = ph.removeSuffix(GLB) + "_unlit$GLB"
            if (unlit in available) return unlit
        }
        return ph.takeIf { it in available }
    }

    private fun cache(
        file: String,
        template: Entity,
        keep: Set<String>,
    ) {
        templates[file] = template
        val spare = templates.keys.filter { it !in keep }.iterator()
        while (templates.size > TheaterConfig.PROP_CACHE_MAX && spare.hasNext()) {
            templates.remove(spare.next())?.destroy()
        }
    }

    private suspend fun fadeIn(entities: List<Entity>) {
        val steps = (TheaterConfig.PROP_FADE_MS / FADE_FRAME_MS).toInt().coerceAtLeast(1)
        for (step in 1..steps) {
            delay(FADE_FRAME_MS)
            val opacity = step / steps.toFloat()
            entities.forEach { it.components.get<OpacityControllerComponent>()?.opacity = opacity }
        }
    }

    private companion object {
        const val FOLDER = "props"
        const val GLB = ".glb"
        const val FADE_FRAME_MS = 16L
        const val HINGE_NAME = "swing_hinge"
        const val SWING_ANIMATION = "swing"
        const val SETTLE_ANIMATION = "swing_settle"

        val RECURSIVE = Entity.CloneOptions(recursive = true)
    }
}
