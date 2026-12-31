package com.uaybalam.adventio.ecs.minigame

import android.content.res.AssetManager
import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.OpacityControllerComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.config.GateConfig
import com.uaybalam.adventio.core.config.GateConfigCore
import com.uaybalam.adventio.core.config.SoundConfigCore
import com.uaybalam.adventio.core.minigame.Flight
import com.uaybalam.adventio.core.minigame.MinigameResult
import com.uaybalam.adventio.core.minigame.RangePlacement
import com.uaybalam.adventio.core.minigame.gate.GateCodec
import com.uaybalam.adventio.core.minigame.gate.GateEvent
import com.uaybalam.adventio.core.minigame.gate.GateGame
import com.uaybalam.adventio.core.minigame.gate.GateInfo
import com.uaybalam.adventio.core.minigame.gate.GatePart
import com.uaybalam.adventio.core.minigame.gate.GatePose
import com.uaybalam.adventio.core.minigame.gate.GatePoses
import com.uaybalam.adventio.core.minigame.gate.GateSetup
import com.uaybalam.adventio.core.minigame.gate.GateStaging
import com.uaybalam.adventio.core.minigame.gate.GateTarget
import com.uaybalam.adventio.core.minigame.gate.GateTuning
import com.uaybalam.adventio.core.minigame.gate.GateState
import com.uaybalam.adventio.core.minigame.gate.KeySymbol
import com.uaybalam.adventio.core.minigame.gate.Quat4
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.ecs.ObjectSounds
import com.uaybalam.adventio.ecs.SoundEmitter
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

sealed interface GateHit {
    data class Part(val part: GatePart) : GateHit

    data class Key(val key: KeySymbol) : GateHit
}

class GateRenderer(
    private val root: Entity,
    private val assets: AssetManager,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val sounds: ObjectSounds,
) {
    private class Node(val entity: Entity, val rest: Vector3, val restTurn: Quat4)

    private class Aim(val entity: Entity, val box: GateTarget, val key: Boolean)

    private class Nodes(
        val leafL: Node,
        val leafR: Node,
        val topBolt: Node,
        val drawbar: Node,
        val crank: Node,
        val haspU: Node,
        val haspL: Node,
        val lockU: Node,
        val lockL: Node,
        val bodyU: Node,
        val bodyL: Node,
        val floorL: Node,
        val floorR: Node,
        val drum: Node,
        val keys: Map<KeySymbol, Node>,
        val beaconNodes: Map<GatePart, Entity>,
    )

    private val holder = Entity().also { it.setName(HOLDER_NAME) }
    private val windlassHolder = Entity().also { it.setName("gate_windlass_holder") }
    private var info: GateInfo? = null
    private var nodes: Nodes? = null
    private val hits = mutableMapOf<String, GateHit>()
    private val aims = mutableListOf<Aim>()

    private var aimSizes: Triple<Float, Float, Float>? = null

    private var tuning = GateTuning.DEFAULT
    private val beacons = mutableMapOf<GatePart, Entity>()
    private var beaconMaterial: UnlitMaterial? = null
    private var loadJob: Job? = null
    private var fadeJob: Job? = null
    private var inRoom = false
    private var disposed = false

    private val gateVoiceEntity = Entity().also { it.setName("gate_voice") }
    private val crankVoiceEntity = Entity().also { it.setName("gate_crank_voice") }
    private val windlassVoiceEntity = Entity().also { it.setName("gate_windlass_voice") }
    private val trayVoiceEntity = Entity().also { it.setName("gate_tray_voice") }
    private val drumsEntity = Entity().also { it.setName("gate_drums") }
    private var gateVoice: SoundEmitter? = null
    private var crankVoice: SoundEmitter? = null
    private var windlassVoice: SoundEmitter? = null
    private var trayVoice: SoundEmitter? = null
    private var drums: SoundEmitter? = null
    private var soundsPaused = false

    val ready: Boolean get() = nodes != null

    var onReady: (() -> Unit)? = null

    var failed = false
        private set

    var onFailed: (() -> Unit)? = null

    val anchor: Entity get() = holder

    val facts: GateInfo? get() = info

    val summary: String
        get() = "${if (ready) "ready" else if (loadJob?.isActive == true) "loading" else if (failed) "failed" else "none"},${if (inRoom) "shown" else "hidden"},beacons=${beacons.values.count { it.enabled }}"

    @MainThread
    fun preload() {
        if (nodes != null || loadJob?.isActive == true || disposed || failed) return
        val started = clock()
        loadJob =
            scope.launch {
                val facts =
                    runCatching { withContext(Dispatchers.IO) { assets.open("${GateConfig.FOLDER}/${GateConfig.FACTS}").bufferedReader().use { GateCodec.info(it.readText()) } } }
                        .getOrElse {
                            if (it is CancellationException) throw it
                            CyLog.evt("gate_missing", "file" to GateConfig.FACTS, "reason" to it.javaClass.simpleName)
                            fail()
                            return@launch
                        }
                val loaded = listOf(facts.files.gate, facts.files.windlass, facts.files.keys).map { loadModel(it) }
                if (disposed || loaded.any { it == null }) {
                    loaded.forEach { it?.destroy() }
                    if (!disposed) fail()
                    return@launch
                }
                val (gate, windlass, keys) = loaded.map { it!! }
                val ring =
                    runCatching { withContext(Dispatchers.Default) { TextureResource.create(ReticleArt.ring()) } }
                        .getOrElse {
                            if (it is CancellationException) throw it
                            CyLog.evt("gate_beacon_missing", "reason" to it.javaClass.simpleName)
                            null
                        }
                val found = find(facts, gate, windlass, keys)
                if (found == null) {
                    listOf(gate, windlass, keys).forEach { it.destroy() }
                    fail()
                    return@launch
                }
                info = facts
                nodes = found
                build(facts, gate, windlass, keys, ring)
                CyLog.evt("gate_loaded", "ms" to clock() - started, "targets" to hits.size, "beacons" to beacons.size, "ring" to (ring != null))
                onReady?.invoke()
            }
    }

    private fun fail() {
        failed = true
        onFailed?.invoke()
    }

    private suspend fun loadModel(file: String): Entity? =
        runCatching { Entity.loadSuspend("asset://${GateConfig.FOLDER}/$file") }
            .getOrElse {
                if (it is CancellationException) throw it
                CyLog.evt("gate_missing", "file" to file, "reason" to it.javaClass.simpleName)
                null
            }

    private fun find(
        facts: GateInfo,
        gate: Entity,
        windlass: Entity,
        keys: Entity,
    ): Nodes? {
        val n = facts.nodes
        val missing = mutableListOf<String>()
        fun node(model: Entity, name: String): Node? {
            val e = model.findEntity(name)
            if (e == null) {
                missing += name
                return null
            }
            val t = transformOf(e)
            return Node(e, t.position, t.quaternion.let { Quat4(it.x, it.y, it.z, it.w) })
        }
        val keyNodes = KeySymbol.entries.associateWith { key -> facts.keyNode(key)?.let { node(keys, it) } }
        val beaconNodes = GatePart.entries.associateWith { part -> facts.beacon(part)?.node?.let { gate.findEntity(it) ?: windlass.findEntity(it) } }
        val found =
            listOf(n.leafL, n.leafR, n.topBolt, n.drawbar, n.crank, n.haspU, n.haspL, n.lockU, n.lockL, n.bodyU, n.bodyL, n.floorL, n.floorR).map { node(gate, it) }
        val drum = node(windlass, n.drum)
        missing += beaconNodes.filterValues { it == null }.keys.map { "beacon_${it.key}" }
        if (missing.isNotEmpty() || found.any { it == null } || drum == null || keyNodes.values.any { it == null }) {
            CyLog.evt("gate_missing", "file" to "nodes", "reason" to "nodes", "names" to missing.joinToString("|"))
            return null
        }
        val f = found.map { it!! }
        return Nodes(
            leafL = f[0],
            leafR = f[1],
            topBolt = f[2],
            drawbar = f[3],
            crank = f[4],
            haspU = f[5],
            haspL = f[6],
            lockU = f[7],
            lockL = f[8],
            bodyU = f[9],
            bodyL = f[10],
            floorL = f[11],
            floorR = f[12],
            drum = drum,
            keys = keyNodes.mapValues { it.value!! },
            beaconNodes = beaconNodes.mapValues { it.value!! },
        )
    }

    @MainThread
    fun show(
        placement: RangePlacement,
        tuned: GateTuning = GateTuning.DEFAULT,
    ) {
        if (!ready) return
        tuning = tuned
        val t = transformOf(holder)
        t.position = root.convertPositionFrom(Vector3(placement.origin.x, placement.origin.y, placement.origin.z), null)
        t.quaternion = root.convertRotationFrom(EulerAngles(0f, placement.yawToStage(0f), 0f).toQuat(), null)
        transformOf(windlassHolder).position = v(tuned.windlass)
        aim(tuned)
        transformOf(drumsEntity).position = v(GateStaging.drums(0f, tuned.drumsFarM, tuned.drumsNearM))
        val start = GateGame.start(0L, tuned.rules)
        apply(GatePoses.of(start, GateSetup(placement.eye, info?.rig ?: return, tuned.trayOutM)), placement.eye)
        if (!inRoom) {
            holder.components.set(OpacityControllerComponent(0f))
            root.addChild(holder)
            inRoom = true
        }
        fade(to = 1f)
        CyLog.evt("gate_show", "origin" to fmt(placement.origin), "yaw" to "%.1f".format(placement.yawToStage(0f)), "eye" to fmt(placement.eye))
    }

    @MainThread
    fun hide() {
        if (!inRoom) return
        drums?.loop(SoundConfigCore.GATE_DRUMS, false)
        fade(to = 0f) {
            root.removeChild(holder)
            inRoom = false
        }
        CyLog.evt("gate_hide")
    }

    @MainThread
    fun update(
        state: GateState,
        setup: GateSetup,
        events: List<GateEvent>,
    ) {
        if (!ready) return
        apply(GatePoses.of(state, setup), setup.eye)
        events.forEach(::sound)
        val playing = state.result == null
        drums?.loop(SoundConfigCore.GATE_DRUMS, playing)
        if (playing) transformOf(drumsEntity).position = v(GateStaging.drums(1f - state.leftS / state.rules.timeS, tuning.drumsFarM, tuning.drumsNearM))
        state.tray?.let { tray -> transformOf(trayVoiceEntity).position = v(GateStaging.trayCenter(setup.eye, setup.rig.keyhole(tray.lock), setup.rig.keyHeightM, setup.trayOutM)) }
    }

    @MainThread
    fun setPaused(on: Boolean) {
        if (on == soundsPaused) return
        soundsPaused = on
        listOfNotNull(gateVoice, crankVoice, windlassVoice, trayVoice, drums).forEach { it.pause(on) }
    }

    @MainThread
    fun hitOf(entity: Entity?): GateHit? {
        if (entity == null || !inRoom) return null
        val name = runCatching { entity.getName() }.getOrNull() ?: return null
        return hits[name]
    }

    @MainThread
    fun dispose() {
        disposed = true
        listOfNotNull(gateVoice, crankVoice, windlassVoice, trayVoice, drums).forEach { it.release() }
        loadJob?.cancel()
        fadeJob?.cancel()
        if (inRoom) root.removeChild(holder)
        inRoom = false
        if (nodes == null) listOf(windlassHolder, gateVoiceEntity, crankVoiceEntity, windlassVoiceEntity, trayVoiceEntity, drumsEntity).forEach { it.destroy() }
        holder.destroy()
        nodes = null
    }

    private fun build(
        facts: GateInfo,
        gate: Entity,
        windlass: Entity,
        keys: Entity,
        ring: TextureResource?,
    ) {
        val n = requireNotNull(nodes)
        holder.addChild(gate)
        holder.addChild(windlassHolder)
        windlassHolder.addChild(windlass)
        transformOf(windlassHolder).position = v(GateStaging.windlass())
        transformOf(windlassHolder).quaternion = EulerAngles(0f, GateStaging.WINDLASS_YAW_DEG, 0f).toQuat()
        holder.addChild(keys)
        n.keys.values.forEach { key ->
            key.entity.components.set(OpacityControllerComponent(1f))
            key.entity.enabled = false
        }

        for (part in GatePart.entries) {
            val box = facts.target(part) ?: continue
            val entity = gate.findEntity(box.node) ?: windlass.findEntity(box.node) ?: continue
            aims += Aim(entity, box, key = false)
            hits[box.node] = GateHit.Part(part)
        }
        for (key in KeySymbol.entries) {
            val box = facts.keyTarget(key) ?: continue
            val entity = n.keys[key]?.entity ?: continue
            aims += Aim(entity, box, key = true)
            hits[box.node] = GateHit.Key(key)
        }
        aim(GateTuning.DEFAULT)

        if (ring != null) {
            val material =
                UnlitMaterial.create(BlendingMode.ADD).also {
                    it.setBaseColor(GateConfig.BEACON_TINT)
                    it.setBaseColorTexture(ring)
                    it.setApplyToneMapping(false)
                    it.setCullingMode(MaterialCullingMode.NONE)
                    it.setDepthWrite(false)
                    it.setDepthTest(false)
                }
            beaconMaterial = material
            val plane = MeshResource.createPlane(1f, 1f)
            for (part in GatePart.entries) {
                beacons[part] = ModelEntity(plane, material).also { it.setName("gate_beacon_${part.label}"); it.enabled = false; holder.addChild(it) }
            }
        }

        holder.addChild(gateVoiceEntity)
        transformOf(gateVoiceEntity).position = Vector3(GateConfig.GATE_VOICE_X_M, GateConfig.GATE_VOICE_Y_M, GateConfig.GATE_VOICE_Z_M)
        n.crank.entity.addChild(crankVoiceEntity)
        windlassHolder.addChild(windlassVoiceEntity)
        transformOf(windlassVoiceEntity).position = v(GateInfo.vec(facts.floor.drum))
        holder.addChild(trayVoiceEntity)
        holder.addChild(drumsEntity)
        transformOf(drumsEntity).position = v(GateStaging.drums(0f))
        gateVoice = sounds.emitter(gateVoiceEntity, "gate")
        crankVoice = sounds.emitter(crankVoiceEntity, "gate_crank")
        windlassVoice = sounds.emitter(windlassVoiceEntity, "gate_windlass")
        trayVoice = sounds.emitter(trayVoiceEntity, "gate_tray")
        drums = sounds.emitter(drumsEntity, "gate_drums")
    }

    private fun aim(tuned: GateTuning) {
        val sizes = Triple(tuned.targetGrow, tuned.targetMinM, tuned.keyTargetMinM)
        if (sizes == aimSizes) return
        val first = aimSizes == null
        aimSizes = sizes
        for (a in aims) target(a.entity, a.box.grown(tuned.targetGrow, if (a.key) tuned.keyTargetMinM else tuned.targetMinM), a.box.center, first)
        if (!first) CyLog.evt("gate_aim", "grow" to tuned.targetGrow, "min_m" to tuned.targetMinM, "key_min_m" to tuned.keyTargetMinM, "targets" to aims.size)
    }

    private fun target(
        entity: Entity,
        size: Vec3,
        center: List<Float>,
        first: Boolean,
    ) {
        val ok =
            runCatching {
                if (first) entity.components.set(InteractableComponent())
                entity.components.set(CollisionComponent(listOf(ShapeResource.createBox(v(size)).offsetByTranslation(Vector3(center[0], center[1], center[2]))), PhysicsMaterialResource()))
                if (first) entity.components.set(HoverEffectComponent())
            }
        if (ok.isFailure) CyLog.evt("gate_target_failed", "name" to entity.getName(), "error" to ok.exceptionOrNull()?.javaClass?.simpleName)
    }

    private fun apply(
        pose: GatePose,
        eye: Vec3,
    ) {
        val n = nodes ?: return
        turn(n.leafL, Quat4.yaw(pose.leafLDeg))
        turn(n.leafR, Quat4.yaw(pose.leafRDeg))
        turn(n.drum, Quat4.roll(pose.drumDeg))
        turn(n.crank, Quat4.roll(pose.crankDeg))
        move(n.topBolt, Vec3(pose.topBoltM, 0f, 0f))
        move(n.drawbar, Vec3(pose.drawbarM, 0f, 0f))
        turn(n.haspU, Quat4.yaw(pose.haspUDeg))
        turn(n.haspL, Quat4.yaw(pose.haspLDeg))
        move(n.lockU, pose.lockU)
        move(n.lockL, pose.lockL)
        move(n.bodyU, Vec3(0f, pose.bodyUM, 0f))
        move(n.bodyL, Vec3(0f, pose.bodyLM, 0f))
        move(n.floorL, Vec3(0f, pose.floorLM, 0f))
        turn(n.floorL, Quat4.yaw(pose.floorLDeg))
        move(n.floorR, Vec3(0f, pose.floorRM, 0f))
        turn(n.floorR, Quat4.yaw(pose.floorRDeg))
        for ((key, node) in n.keys) {
            val k = pose.keys[key]
            node.entity.enabled = k != null
            if (k == null) continue
            val t = transformOf(node.entity)
            t.position = v(k.at)
            t.quaternion = q(k.turn)
            t.scaleVector = Vector3(k.scale, k.scale, k.scale)
            node.entity.components.get<OpacityControllerComponent>()?.opacity = k.opacity
        }
        val facts = info ?: return
        beaconMaterial?.setOpacity(pose.beaconOpacity.coerceIn(0f, 1f))
        for ((part, beacon) in beacons) {
            val on = part in pose.beacons
            beacon.enabled = on
            if (!on) continue
            val spot = facts.beacon(part) ?: continue
            val node = n.beaconNodes[part] ?: continue
            val c = holder.convertPositionFrom(Vector3(spot.at[0], spot.at[1], spot.at[2]), node).let { Vec3(it.x, it.y, it.z) }
            val toEye = Vec3(eye.x - c.x, eye.y - c.y, eye.z - c.z)
            val length = sqrt(toEye.x * toEye.x + toEye.y * toEye.y + toEye.z * toEye.z).coerceAtLeast(MIN_LENGTH)
            val k = GateConfigCore.BEACON_TOWARD_EYE_M / length
            val t = transformOf(beacon)
            t.position = Vector3(c.x + toEye.x * k, c.y + toEye.y * k, c.z + toEye.z * k)
            val (x, y, z, w) = Flight.upright(toEye)
            t.quaternion = Quat(x, y, z, w)
            val size = spot.sizeM * pose.beaconScale
            t.scaleVector = Vector3(size, size, size)
        }
    }

    private fun sound(event: GateEvent) {
        when (event) {
            is GateEvent.Tick -> (if (event.part == GatePart.CRANK) crankVoice else windlassVoice)?.once(SoundConfigCore.GATE_TICK)
            GateEvent.Shut -> gateVoice?.once(SoundConfigCore.GATE_THUD)
            is GateEvent.Clunk -> (if (event.part == GatePart.CRANK) crankVoice else gateVoice)?.once(SoundConfigCore.GATE_CLUNK)
            is GateEvent.Click -> gateVoice?.once(SoundConfigCore.GATE_CLICK)
            is GateEvent.Latch -> gateVoice?.once(SoundConfigCore.GATE_LATCH)
            is GateEvent.WrongKey -> trayVoice?.once(SoundConfigCore.GATE_BUZZ)
            is GateEvent.Over -> gateVoice?.once(if (event.result == MinigameResult.WIN) SoundConfigCore.GATE_CHIME else SoundConfigCore.GATE_THUD)
            else -> Unit
        }
    }

    private fun turn(
        node: Node,
        by: Quat4,
    ) {
        transformOf(node.entity).quaternion = q(node.restTurn * by)
    }

    private fun move(
        node: Node,
        by: Vec3,
    ) {
        transformOf(node.entity).position = Vector3(node.rest.x + by.x, node.rest.y + by.y, node.rest.z + by.z)
    }

    private fun fade(
        to: Float,
        then: (() -> Unit)? = null,
    ) {
        fadeJob?.cancel()
        val from = holder.components.get<OpacityControllerComponent>()?.opacity ?: 0f
        fadeJob =
            scope.launch {
                val steps = (GateConfig.FADE_MS / GateConfig.FADE_STEP_MS).toInt().coerceAtLeast(1)
                for (step in 1..steps) {
                    delay(GateConfig.FADE_STEP_MS)
                    holder.components.get<OpacityControllerComponent>()?.opacity = from + (to - from) * step / steps
                }
                then?.invoke()
            }
    }

    private fun transformOf(entity: Entity): TransformComponent = entity.components.get<TransformComponent>() ?: TransformComponent().also { entity.components.set(it) }

    private fun v(p: Vec3) = Vector3(p.x, p.y, p.z)

    private fun q(t: Quat4) = Quat(t.x, t.y, t.z, t.w)

    private fun fmt(p: Vec3) = "%.3f,%.3f,%.3f".format(p.x, p.y, p.z)

    private companion object {
        const val HOLDER_NAME = "gate_holder"
        const val MIN_LENGTH = 1e-4f
    }
}
