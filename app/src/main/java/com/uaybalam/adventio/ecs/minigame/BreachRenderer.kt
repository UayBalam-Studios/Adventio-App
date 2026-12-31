package com.uaybalam.adventio.ecs.minigame

import android.content.res.AssetManager
import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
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
import com.uaybalam.adventio.config.BreachConfig
import com.uaybalam.adventio.config.GateConfig
import com.uaybalam.adventio.core.config.BreachConfigCore
import com.uaybalam.adventio.core.config.SoundConfigCore
import com.uaybalam.adventio.core.minigame.Flight
import com.uaybalam.adventio.core.minigame.MinigameResult
import com.uaybalam.adventio.core.minigame.RangePlacement
import com.uaybalam.adventio.core.minigame.breach.BreachBoardPose
import com.uaybalam.adventio.core.minigame.breach.BreachCodec
import com.uaybalam.adventio.core.minigame.breach.BreachEvent
import com.uaybalam.adventio.core.minigame.breach.BreachGame
import com.uaybalam.adventio.core.minigame.breach.BreachInfo
import com.uaybalam.adventio.core.minigame.breach.BreachKind
import com.uaybalam.adventio.core.minigame.breach.BreachPanelInfo
import com.uaybalam.adventio.core.minigame.breach.BreachPose
import com.uaybalam.adventio.core.minigame.breach.BreachPoses
import com.uaybalam.adventio.core.minigame.breach.BreachStaging
import com.uaybalam.adventio.core.minigame.breach.BreachState
import com.uaybalam.adventio.core.minigame.breach.BreachTarget
import com.uaybalam.adventio.core.minigame.breach.BreachTuning
import com.uaybalam.adventio.core.minigame.gate.GateCodec
import com.uaybalam.adventio.core.minigame.gate.GateGame
import com.uaybalam.adventio.core.minigame.gate.GateInfo
import com.uaybalam.adventio.core.minigame.gate.GatePose
import com.uaybalam.adventio.core.minigame.gate.GatePoses
import com.uaybalam.adventio.core.minigame.gate.GateSetup
import com.uaybalam.adventio.core.minigame.gate.GateStep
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
import kotlin.math.min
import kotlin.math.sqrt

class BreachRenderer(
    private val root: Entity,
    private val assets: AssetManager,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val sounds: ObjectSounds,
) {
    private class Node(val entity: Entity, val rest: Vector3, val restTurn: Quat4)

    private class Board(val pivot: Entity, val plank: Entity, val nails: List<Entity>, val scaleX: Float)

    private class Panel(
        val info: BreachPanelInfo,
        val cracks: List<Entity>,
        val hole: Entity,
        val holeScale: Vector3,
        val board: Board,
        val falling: Board,
        val axe: Entity,
    )

    private class Pin(val entity: Entity, val rest: Vector3)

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
    )

    private val holder = Entity().also { it.setName(HOLDER_NAME) }
    private var info: BreachInfo? = null
    private var gateInfo: GateInfo? = null
    private var gate: Entity? = null
    private var kit: Entity? = null
    private var nodes: Nodes? = null
    private var barred: GatePose? = null
    private val panels = mutableMapOf<BreachTarget, Panel>()
    private val pins = mutableMapOf<BreachTarget, Pin>()
    private val parents = mutableMapOf<BreachTarget, Entity>()
    private val aims = mutableMapOf<BreachTarget, Entity>()
    private val hits = mutableMapOf<String, BreachTarget>()
    private val beacons = mutableMapOf<BreachTarget, List<Entity>>()
    private val beaconMaterials = mutableListOf<UnlitMaterial>()
    private val hammerPivot = Entity().also { it.setName("breach_hammer") }
    private val hammerSwing = Entity().also { it.setName("breach_hammer_swing") }
    private var aimSizes: Pair<Float, Float>? = null
    private var loadJob: Job? = null
    private var fadeJob: Job? = null
    private var inRoom = false
    private var disposed = false

    private val gateVoiceEntity = Entity().also { it.setName("breach_voice") }
    private val hammerVoiceEntity = Entity().also { it.setName("breach_hammer_voice") }
    private val ramVoiceEntity = Entity().also { it.setName("breach_ram") }
    private var gateVoice: SoundEmitter? = null
    private var hammerVoice: SoundEmitter? = null
    private var ramVoice: SoundEmitter? = null
    private var soundsPaused = false

    val ready: Boolean get() = nodes != null

    var onReady: (() -> Unit)? = null

    var failed = false
        private set

    var onFailed: (() -> Unit)? = null

    val anchor: Entity get() = holder

    val facts: BreachInfo? get() = info

    val neighbours: Map<BreachTarget, List<BreachTarget>>
        get() = info?.let { facts -> BreachTarget.entries.associateWith { facts.neighboursOf(it) } }.orEmpty()

    val summary: String
        get() {
            val state = if (ready) "ready" else if (loadJob?.isActive == true) "loading" else if (failed) "failed" else "none"
            return "$state,${if (inRoom) "shown" else "hidden"},beacons=${beacons.values.count { list -> list.any { it.enabled } }}," +
                "boards=${panels.values.count { it.board.pivot.enabled }}"
        }

    @MainThread
    fun preload() {
        if (nodes != null || loadJob?.isActive == true || disposed || failed) return
        val started = clock()
        loadJob =
            scope.launch {
                val facts =
                    runCatching {
                        withContext(Dispatchers.IO) {
                            val breach = assets.open("${BreachConfig.FOLDER}/${BreachConfig.FACTS}").bufferedReader().use { BreachCodec.info(it.readText()) }
                            val gate = assets.open("${GateConfig.FOLDER}/${GateConfig.FACTS}").bufferedReader().use { GateCodec.info(it.readText()) }
                            breach to gate
                        }
                    }.getOrElse {
                        if (it is CancellationException) throw it
                        CyLog.evt("breach_missing", "file" to BreachConfig.FACTS, "reason" to it.javaClass.simpleName)
                        fail()
                        return@launch
                    }
                val (breachFacts, gateFacts) = facts
                val loaded = listOf(breachFacts.files.gate, breachFacts.files.kit).map { loadModel(it) }
                if (disposed || loaded.any { it == null }) {
                    loaded.forEach { it?.destroy() }
                    if (!disposed) fail()
                    return@launch
                }
                val (gateModel, kitModel) = loaded.map { it!! }
                val ring =
                    runCatching { withContext(Dispatchers.Default) { TextureResource.create(ReticleArt.ring()) } }
                        .getOrElse {
                            if (it is CancellationException) throw it
                            CyLog.evt("breach_beacon_missing", "reason" to it.javaClass.simpleName)
                            null
                        }
                val found = find(gateFacts, gateModel)
                val built =
                    found != null &&
                        runCatching { build(breachFacts, gateFacts, gateModel, kitModel, found, ring) }.getOrElse {
                            CyLog.evt("breach_missing", "file" to breachFacts.files.kit, "reason" to it.javaClass.simpleName, "message" to it.message)
                            false
                        }
                if (!built) {
                    gateModel.destroy()
                    kitModel.destroy()
                    fail()
                    return@launch
                }
                CyLog.evt("breach_loaded", "ms" to clock() - started, "targets" to aims.size, "panels" to panels.size, "pins" to pins.size, "ring" to (ring != null))
                onReady?.invoke()
            }
    }

    private fun fail() {
        failed = true
        onFailed?.invoke()
    }

    private suspend fun loadModel(file: String): Entity? =
        runCatching { Entity.loadSuspend("asset://${BreachConfig.FOLDER}/$file") }
            .getOrElse {
                if (it is CancellationException) throw it
                CyLog.evt("breach_missing", "file" to file, "reason" to it.javaClass.simpleName)
                null
            }

    private fun find(
        facts: GateInfo,
        model: Entity,
    ): Nodes? {
        val n = facts.nodes
        val missing = mutableListOf<String>()
        fun node(name: String): Node? {
            val e = model.findEntity(name)
            if (e == null) {
                missing += name
                return null
            }
            val t = transformOf(e)
            return Node(e, t.position, t.quaternion.let { Quat4(it.x, it.y, it.z, it.w) })
        }
        val found = listOf(n.leafL, n.leafR, n.topBolt, n.drawbar, n.crank, n.haspU, n.haspL, n.lockU, n.lockL, n.bodyU, n.bodyL, n.floorL, n.floorR).map { node(it) }
        if (missing.isNotEmpty()) {
            CyLog.evt("breach_missing", "file" to "nodes", "reason" to "gate_nodes", "names" to missing.joinToString("|"))
            return null
        }
        val f = found.map { it!! }
        return Nodes(f[0], f[1], f[2], f[3], f[4], f[5], f[6], f[7], f[8], f[9], f[10], f[11], f[12])
    }

    @MainThread
    fun show(
        placement: RangePlacement,
        tuned: BreachTuning = BreachTuning.DEFAULT,
    ) {
        if (!ready) return
        val t = transformOf(holder)
        t.position = root.convertPositionFrom(Vector3(placement.origin.x, placement.origin.y, placement.origin.z), null)
        t.quaternion = root.convertRotationFrom(EulerAngles(0f, placement.yawToStage(0f), 0f).toQuat(), null)
        aim(tuned)
        update(BreachGame.start(0L, tuned.rules), emptyList(), placement.eye)
        if (!inRoom) {
            holder.components.set(OpacityControllerComponent(0f))
            root.addChild(holder)
            inRoom = true
        }
        fade(to = 1f)
        CyLog.evt("breach_show", "origin" to fmt(placement.origin), "yaw" to "%.1f".format(placement.yawToStage(0f)), "eye" to fmt(placement.eye))
    }

    @MainThread
    fun hide() {
        if (!inRoom) return
        fade(to = 0f) {
            root.removeChild(holder)
            inRoom = false
        }
        CyLog.evt("breach_hide")
    }

    @MainThread
    fun update(
        state: BreachState,
        events: List<BreachEvent>,
        eye: Vec3,
    ) {
        val facts = info ?: return
        if (!ready) return
        apply(BreachPoses.of(state, facts.knock), eye)
        events.forEach(::sound)
    }

    @MainThread
    fun setPaused(on: Boolean) {
        if (on == soundsPaused) return
        soundsPaused = on
        listOfNotNull(gateVoice, hammerVoice, ramVoice).forEach { it.pause(on) }
    }

    @MainThread
    fun hitOf(entity: Entity?): BreachTarget? {
        if (entity == null || !inRoom) return null
        val name = runCatching { entity.getName() }.getOrNull() ?: return null
        return hits[name]
    }

    @MainThread
    fun dispose() {
        disposed = true
        listOfNotNull(gateVoice, hammerVoice, ramVoice).forEach { it.release() }
        loadJob?.cancel()
        fadeJob?.cancel()
        if (inRoom) root.removeChild(holder)
        inRoom = false
        if (nodes == null) listOf(hammerPivot, hammerSwing, gateVoiceEntity, hammerVoiceEntity, ramVoiceEntity).forEach { it.destroy() }
        holder.destroy()
        kit?.destroy()
        kit = null
        nodes = null
    }

    private fun build(
        facts: BreachInfo,
        gateFacts: GateInfo,
        gateModel: Entity,
        kitModel: Entity,
        found: Nodes,
        ring: TextureResource?,
    ): Boolean {
        val missing = mutableListOf<String>()
        fun piece(name: String): Entity? = kitModel.findEntity(name) ?: null.also { missing += name }
        fun gateNode(name: String): Entity? = (if (runCatching { gateModel.getName() }.getOrNull() == name) gateModel else gateModel.findEntity(name)) ?: null.also { missing += name }
        val board = piece(facts.pieces.board)
        val nail = piece(facts.pieces.nail)
        val hammer = piece(facts.pieces.hammer)
        val axe = piece(facts.pieces.axe)
        val panelParts =
            BreachTarget.PANELS.associateWith { target ->
                val p = facts.panel(target).also { if (it == null) missing += target.id }
                p?.let { Triple(it, gateNode(it.node), it.cracks.map(::piece) + piece(it.hole)) }
            }
        val pinParts =
            BreachTarget.entries.filter { it.kind == BreachKind.HINGE }.associateWith { target ->
                val p = facts.hinge(target).also { if (it == null) missing += target.id }
                p?.let { Pair(gateNode(it.node), piece(it.pin)) }
            }
        val lockParents =
            BreachTarget.entries.filter { it.kind == BreachKind.LOCK }.associateWith { target ->
                val p = facts.lock(target).also { if (it == null) missing += target.id }
                p?.let { gateNode(it.node) }
            }
        if (missing.isNotEmpty() || board == null || nail == null || hammer == null || axe == null) {
            CyLog.evt("breach_missing", "file" to facts.files.kit, "reason" to "nodes", "names" to missing.joinToString("|"))
            return false
        }
        info = facts
        gateInfo = gateFacts
        gate = gateModel
        kit = kitModel
        holder.addChild(gateModel)
        barred = GatePoses.of(BARRED, GateSetup(DEFAULT_EYE, gateFacts.rig))

        for ((target, parts) in panelParts) {
            val (p, leaf, pieces) = parts ?: continue
            leaf ?: continue
            val cracks = pieces.dropLast(1).map { requireNotNull(it) }
            val hole = requireNotNull(pieces.last())
            (cracks + hole).forEach { e ->
                leaf.addChild(e)
                e.enabled = false
            }
            val width = p.rect[1] - p.rect[0]
            val scaleX = min(1f, (width + BOARD_OVERHANG_M) / facts.board.size[0])
            val axeCopy = copy(axe).also { it.enabled = false; leaf.addChild(it) }
            panels[target] =
                Panel(
                    info = p,
                    cracks = cracks,
                    hole = hole,
                    holeScale = transformOf(hole).scaleVector,
                    board = makeBoard(target, "board", leaf, board, nail, facts, scaleX),
                    falling = makeBoard(target, "falling", leaf, board, nail, facts, scaleX).also { it.pivot.components.set(OpacityControllerComponent(1f)) },
                    axe = axeCopy,
                )
            parents[target] = leaf
        }
        for ((target, parts) in pinParts) {
            val (parent, pin) = parts ?: continue
            if (parent == null || pin == null) continue
            parent.addChild(pin)
            pins[target] = Pin(pin, transformOf(pin).position)
            parents[target] = parent
        }
        for ((target, parent) in lockParents) parents[target] = parent ?: continue

        for (target in BreachTarget.entries) {
            val parent = parents[target] ?: continue
            val entity = Entity().also { it.setName(TARGET_PREFIX + target.id) }
            parent.addChild(entity)
            entity.components.set(InteractableComponent())
            aims[target] = entity
            hits[TARGET_PREFIX + target.id] = target
        }
        aim(BreachTuning.DEFAULT)

        if (ring != null) {
            BreachConfig.BEACON_TINTS.forEach { tint ->
                beaconMaterials +=
                    UnlitMaterial.create(BlendingMode.ADD).also {
                        it.setBaseColor(tint)
                        it.setBaseColorTexture(ring)
                        it.setApplyToneMapping(false)
                        it.setCullingMode(MaterialCullingMode.NONE)
                        it.setDepthWrite(false)
                        it.setDepthTest(false)
                    }
            }
            val plane = MeshResource.createPlane(1f, 1f)
            for (target in BreachTarget.entries) {
                beacons[target] =
                    beaconMaterials.mapIndexed { i, material ->
                        ModelEntity(plane, material).also {
                            it.setName("breach_beacon_${target.id}_${i + 1}")
                            it.enabled = false
                            holder.addChild(it)
                        }
                    }
            }
        }

        holder.addChild(hammerPivot)
        hammerPivot.addChild(hammerSwing)
        hammerSwing.addChild(copy(hammer))
        hammerPivot.enabled = false
        transformOf(hammerPivot).quaternion = q(BreachStaging.hammerTurn)

        holder.addChild(gateVoiceEntity)
        transformOf(gateVoiceEntity).position = Vector3(BreachConfig.GATE_VOICE_X_M, BreachConfig.GATE_VOICE_Y_M, BreachConfig.GATE_VOICE_Z_M)
        hammerSwing.addChild(hammerVoiceEntity)
        transformOf(hammerVoiceEntity).position = v(BreachInfo.vec(facts.hammer.headM))
        holder.addChild(ramVoiceEntity)
        transformOf(ramVoiceEntity).position = v(BreachStaging.ram)
        gateVoice = sounds.emitter(gateVoiceEntity, "breach")
        hammerVoice = sounds.emitter(hammerVoiceEntity, "breach_hammer")
        ramVoice = sounds.emitter(ramVoiceEntity, "breach_ram")
        nodes = found
        return true
    }

    private fun copy(template: Entity): Entity = requireNotNull(template.clone(RECURSIVE)) { "${template.getName()} won't copy" }

    private fun makeBoard(
        target: BreachTarget,
        kind: String,
        leaf: Entity,
        board: Entity,
        nail: Entity,
        facts: BreachInfo,
        scaleX: Float,
    ): Board {
        val pivot = Entity().also { it.setName("breach_${kind}_${target.id}") }
        leaf.addChild(pivot)
        val plank = copy(board).also { pivot.addChild(it) }
        transformOf(plank).scaleVector = Vector3(scaleX, 1f, 1f)
        val nails =
            facts.board.nails.map { at ->
                copy(nail).also {
                    pivot.addChild(it)
                    transformOf(it).position = Vector3(at[0] * scaleX, at[1], at[2])
                    it.enabled = false
                }
            }
        pivot.enabled = false
        return Board(pivot, plank, nails, scaleX)
    }

    private fun aim(tuned: BreachTuning) {
        val facts = info ?: return
        val sizes = tuned.targetGrow to tuned.targetMinM
        if (sizes == aimSizes) return
        val first = aimSizes == null
        aimSizes = sizes
        for ((target, entity) in aims) {
            val box = facts.box(target) ?: continue
            val size = box.grown(tuned.targetGrow, tuned.targetMinM)
            val ok =
                runCatching {
                    entity.components.set(CollisionComponent(listOf(ShapeResource.createBox(v(size)).offsetByTranslation(Vector3(box.center[0], box.center[1], box.center[2]))), PhysicsMaterialResource()))
                }
            if (ok.isFailure) CyLog.evt("breach_target_failed", "target" to target.id, "error" to ok.exceptionOrNull()?.javaClass?.simpleName)
        }
        if (!first) CyLog.evt("breach_aim", "grow" to tuned.targetGrow, "min_m" to tuned.targetMinM, "targets" to aims.size)
    }

    private fun apply(
        pose: BreachPose,
        eye: Vec3,
    ) {
        val n = nodes ?: return
        val b = barred ?: return
        val facts = info ?: return
        turn(n.leafL, Quat4.yaw(b.leafLDeg + pose.leafLDeg))
        turn(n.leafR, Quat4.yaw(b.leafRDeg + pose.leafRDeg))
        move(n.topBolt, Vec3(b.topBoltM - pose.topBoltM, 0f, 0f))
        move(n.drawbar, Vec3(b.drawbarM - pose.drawbarM, 0f, 0f))
        turn(n.crank, Quat4.roll(b.crankDeg + pose.crankDeg))
        move(n.floorL, Vec3(0f, b.floorLM + pose.floorLM, 0f))
        turn(n.floorL, Quat4.yaw(b.floorLDeg + pose.floorLDeg))
        move(n.floorR, Vec3(0f, b.floorRM + pose.floorRM, 0f))
        turn(n.floorR, Quat4.yaw(b.floorRDeg + pose.floorRDeg))
        turn(n.haspU, Quat4.yaw(b.haspUDeg))
        turn(n.haspL, Quat4.yaw(b.haspLDeg))
        move(n.lockU, b.lockU)
        move(n.lockL, b.lockL)
        move(n.bodyU, Vec3(0f, b.bodyUM, 0f))
        move(n.bodyL, Vec3(0f, b.bodyLM, 0f))
        for ((target, rise) in pose.pins) {
            val pin = pins[target] ?: continue
            transformOf(pin.entity).position = Vector3(pin.rest.x, pin.rest.y + rise, pin.rest.z)
        }
        for ((target, look) in pose.panels) {
            val panel = panels[target] ?: continue
            panel.cracks.forEachIndexed { i, crack -> crack.enabled = i + 1 == look.crack }
            panel.hole.enabled = look.hole > 0f
            if (look.hole > 0f) transformOf(panel.hole).scaleVector = Vector3(panel.holeScale.x * look.hole, panel.holeScale.y * look.hole, panel.holeScale.z * look.hole)
            board(panel, panel.board, look.board, facts)
            board(panel, panel.falling, look.falling, facts)
            val axe = look.axe
            panel.axe.enabled = axe != null
            if (axe != null) {
                val t = transformOf(panel.axe)
                t.position = Vector3(panel.info.center[0], panel.info.center[1], facts.axe.backZ + facts.axe.thrustM * axe.thrust)
                t.quaternion = q(Quat4.yaw(axe.yawDeg))
            }
        }
        beacons(pose, eye)
        hammer(pose, facts)
    }

    private fun board(
        panel: Panel,
        board: Board,
        look: BreachBoardPose?,
        facts: BreachInfo,
    ) {
        board.pivot.enabled = look != null
        look ?: return
        val r = panel.info.rect
        val height = r[3] - r[2]
        val k = look.fallen
        val t = transformOf(board.pivot)
        t.position =
            Vector3(
                (r[0] + r[1]) / 2f + look.spin * BOARD_FALL_SIDE_M * k,
                (r[2] + r[3]) / 2f + look.shift * height - BOARD_FALL_DROP_M * k * k,
                panel.info.frontZ + facts.board.size[2] / 2f + look.dropM + BOARD_FALL_OUT_M * k,
            )
        t.quaternion = q(Quat4.roll(look.tiltDeg + look.spin * BOARD_FALL_SPIN_DEG * k))
        board.nails.forEachIndexed { i, nail -> nail.enabled = i < look.nails }
        board.pivot.components.get<OpacityControllerComponent>()?.opacity = 1f - k
    }

    private fun beacons(
        pose: BreachPose,
        eye: Vec3,
    ) {
        val facts = info ?: return
        for (severity in 1..beaconMaterials.size) {
            val opacity = pose.beacons.values.firstOrNull { it.severity == severity }?.opacity ?: continue
            beaconMaterials[severity - 1].setOpacity(opacity.coerceIn(0f, 1f))
        }
        for ((target, list) in beacons) {
            val look = pose.beacons[target]
            list.forEachIndexed { i, beacon -> beacon.enabled = look != null && look.severity == i + 1 }
            look ?: continue
            val parent = parents[target] ?: continue
            val strike = facts.strike(target) ?: continue
            val c = holder.convertPositionFrom(v(strike), parent).let { Vec3(it.x, it.y, it.z) }
            val toEye = Vec3(eye.x - c.x, eye.y - c.y, eye.z - c.z)
            val length = sqrt(toEye.x * toEye.x + toEye.y * toEye.y + toEye.z * toEye.z).coerceAtLeast(MIN_LENGTH)
            val k = BreachConfig.BEACON_TOWARD_EYE_M / length
            val beacon = list[look.severity - 1]
            val t = transformOf(beacon)
            t.position = Vector3(c.x + toEye.x * k, c.y + toEye.y * k, c.z + toEye.z * k)
            val (x, y, z, w) = Flight.upright(toEye)
            t.quaternion = Quat(x, y, z, w)
            t.scaleVector = Vector3(look.scaleM, look.scaleM, look.scaleM)
        }
    }

    private fun hammer(
        pose: BreachPose,
        facts: BreachInfo,
    ) {
        val h = pose.hammer
        val parent = h?.let { parents[it.target] }
        val strike = h?.let { facts.strike(it.target) }
        if (h == null || parent == null || strike == null) {
            hammerPivot.enabled = false
            return
        }
        val at = holder.convertPositionFrom(v(strike), parent).let { Vec3(it.x, it.y, it.z) }
        transformOf(hammerPivot).position = v(BreachStaging.hammerAt(at, BreachInfo.vec(facts.hammer.headM)))
        transformOf(hammerSwing).quaternion = q(Quat4.roll(h.swingDeg))
        hammerPivot.enabled = true
    }

    private fun sound(event: BreachEvent) {
        when (event) {
            is BreachEvent.Blow -> ramVoice?.once(SoundConfigCore.BREACH_RAM)
            is BreachEvent.Damaged ->
                gateVoice?.once(
                    when (event.target.kind) {
                        BreachKind.PANEL -> SoundConfigCore.BREACH_CRACK
                        BreachKind.HINGE -> SoundConfigCore.BREACH_CREAK
                        BreachKind.LOCK -> SoundConfigCore.GATE_CLUNK
                    },
                )
            is BreachEvent.BoardBroke, is BreachEvent.OverHit -> gateVoice?.once(SoundConfigCore.BREACH_CRACK)
            is BreachEvent.Axe -> gateVoice?.once(SoundConfigCore.BREACH_CHOP)
            is BreachEvent.Strike -> hammerVoice?.once(SoundConfigCore.BREACH_CLINK)
            is BreachEvent.Repaired -> if (event.level == 0 && event.target.kind != BreachKind.PANEL) gateVoice?.once(SoundConfigCore.GATE_CLUNK)
            is BreachEvent.BoardDown -> gateVoice?.once(SoundConfigCore.BREACH_KNOCK)
            is BreachEvent.Nail -> gateVoice?.once(SoundConfigCore.BREACH_CLINK)
            is BreachEvent.Tick -> gateVoice?.once(SoundConfigCore.GATE_TICK)
            is BreachEvent.Over -> gateVoice?.once(if (event.result == MinigameResult.WIN) SoundConfigCore.GATE_CHIME else SoundConfigCore.BREACH_BURST)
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
                val steps = (BreachConfig.FADE_MS / BreachConfig.FADE_STEP_MS).toInt().coerceAtLeast(1)
                for (step in 1..steps) {
                    delay(BreachConfig.FADE_STEP_MS)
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
        const val HOLDER_NAME = "breach_holder"
        const val TARGET_PREFIX = "breach_"
        const val MIN_LENGTH = 1e-4f

        const val BOARD_OVERHANG_M = 0.06f

        const val BOARD_FALL_SIDE_M = 0.09f
        const val BOARD_FALL_DROP_M = 0.36f
        const val BOARD_FALL_OUT_M = 0.18f
        const val BOARD_FALL_SPIN_DEG = 46f

        val RECURSIVE = Entity.CloneOptions(recursive = true)

        val DEFAULT_EYE = Vec3(0f, 1.6f, 2.8f)

        val BARRED = GateGame.start(0L).copy(stepIndex = GateStep.entries.size, floorSet = GateStep.FLOOR.parts.toSet())
    }
}
