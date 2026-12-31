package com.uaybalam.adventio.ui.stages.room

import android.content.res.AssetManager
import androidx.annotation.MainThread
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.ui.foundation.content.SpatialViewAttachments
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.uaybalam.adventio.config.BallistaConfig
import com.uaybalam.adventio.config.RoomConfig
import com.uaybalam.adventio.config.TheaterConfig
import com.uaybalam.adventio.core.config.TheaterLayout
import com.uaybalam.adventio.core.content.PropCatalog
import com.uaybalam.adventio.core.content.PropRef
import com.uaybalam.adventio.core.creature.CreaturePlace
import com.uaybalam.adventio.core.creature.CreatureState
import com.uaybalam.adventio.core.props.DisplayState
import com.uaybalam.adventio.core.props.RoomPlanner
import com.uaybalam.adventio.core.props.SwingState
import com.uaybalam.adventio.core.props.TheaterPose
import com.uaybalam.adventio.core.props.Vec3
import com.uaybalam.adventio.ecs.CreatureRenderer
import com.uaybalam.adventio.ecs.ObjectSounds
import com.uaybalam.adventio.ecs.PropHost
import com.uaybalam.adventio.ecs.PropLayout
import com.uaybalam.adventio.ecs.PropRenderer
import com.uaybalam.adventio.ecs.RoomMeshSettings
import com.uaybalam.adventio.ecs.RoomOccluder
import com.uaybalam.adventio.ecs.minigame.BallistaRenderer
import com.uaybalam.adventio.ecs.minigame.BreachRenderer
import com.uaybalam.adventio.ecs.minigame.GateRenderer
import com.uaybalam.adventio.ecs.minigame.StopWordRenderer
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

data class RoomPropsSettings(val scale: Float)

class RoomSession(
    private val assets: AssetManager,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val sounds: ObjectSounds,
) {
    private var root: Entity? = null
    private var props: PropRenderer? = null
    private var swing = SwingState()
    private var display = DisplayState()
    private var displayFallback = false
    private var bakedFire = false
    private var creature: CreatureRenderer? = null
    private var creatureModel: String? = null
    private var creatureState = CreatureState()
    private var placeJob: Job? = null
    private var readyAtMs = 0L
    private var occluder: RoomOccluder? = null

    private var mesh: RoomMeshSettings? = null

    var onBallistaReady: (() -> Unit)? = null

    var ballista: BallistaRenderer? = null
        private set

    var onGateReady: (() -> Unit)? = null

    var gate: GateRenderer? = null
        private set

    var onBreachReady: (() -> Unit)? = null

    var breach: BreachRenderer? = null
        private set

    var onStopWordReady: (() -> Unit)? = null

    var stopword: StopWordRenderer? = null
        private set

    var attachments: SpatialViewAttachments? = null
    private var hudJob: Job? = null
    private var panelJob: Job? = null

    private var settlingKey: String? = null

    private var layoutHeld = false

    var lastPose: TheaterPose? = null
        private set

    val placedCount: Int get() = props?.placedCount ?: 0
    val swingCount: Int get() = props?.swingCount ?: 0
    val effectSummary: String? get() = props?.effectSummary
    val displaySummary: String? get() = props?.displaySummary
    val swingControllers: String? get() = props?.swingControllers
    val creatureSummary: String? get() = creature?.summary
    val meshSummary: String? get() = occluder?.summary

    val poseSummary: String?
        get() =
            lastPose?.let { p ->
                val distance = sqrt(p.center.x * p.center.x + p.center.z * p.center.z)
                val yaw = Math.toDegrees(atan2(p.facing.x.toDouble(), p.facing.z.toDouble()))
                "${p.source}${p.reason?.let { "($it)" }.orEmpty()},%.2f,%.1f".format(distance, yaw)
            }

    @MainThread
    fun onSpatialViewReady(content: SpatialViewContent) {
        readyAtMs = clock()
        val root = Entity().also { it.setName(ROOT_NAME) }
        content.addEntity(root)
        this.root = root
        props =
            PropRenderer(PropHost.Room(root), assets, scope, clock, sounds).also {
                it.setSwing(swing)
                it.setDisplay(display)
                it.forceDisplayFallback = displayFallback
            }
        creature =
            CreatureRenderer(root, assets, scope, clock, sounds).also {
                it.setBakedFire(bakedFire)
                it.show(creatureModel)
                it.setState(creatureState)
            }
        occluder = RoomOccluder(root, assets, scope, clock).also { o -> mesh?.let(o::set) }
        ballista = BallistaRenderer(root, assets, scope, clock, sounds).also { it.onReady = { onBallistaReady?.invoke() } }
        gate =
            GateRenderer(root, assets, scope, clock, sounds).also {
                it.onReady = { onGateReady?.invoke() }
                it.onFailed = { onGateReady?.invoke() }
            }
        breach =
            BreachRenderer(root, assets, scope, clock, sounds).also {
                it.onReady = { onBreachReady?.invoke() }
                it.onFailed = { onBreachReady?.invoke() }
            }
        stopword =
            StopWordRenderer(root, assets, scope, clock, sounds).also {
                it.onReady = { onStopWordReady?.invoke() }
                it.onFailed = { onStopWordReady?.invoke() }
            }
        val origin = root.convertPositionTo(Vector3(0f, 0f, 0f), null)
        val turn = root.convertRotationTo(Quat.identity(), null).toEulerAngles()
        CyLog.evt("room_root", "origin" to format(origin), "pitch_yaw_roll" to "%.1f,%.1f,%.1f".format(turn.pitch, turn.yaw, turn.roll))
    }

    fun has(key: String): Boolean = props?.has(key) == true

    @MainThread
    fun place(
        key: String,
        set: String,
        refs: List<PropRef>,
        catalog: PropCatalog,
        runId: String?,
        anchor: Entity?,
        metersPerDp: Float,
        settings: RoomPropsSettings,
        replace: Boolean = false,
        layout: TheaterLayout = TheaterLayout.DEFAULT,
    ) {
        val renderer = props ?: return
        if ((renderer.has(key) || settlingKey == key) && !replace) return
        placeJob?.cancel()
        renderer.clear()
        settlingKey = key
        val stand = { pose: TheaterPose -> stand(renderer, key, set, refs, catalog, runId, pose, metersPerDp, settings, layout) }
        placeJob =
            scope.launch {
                stand(settledPose(anchor))
                settlingKey = null
                watch(anchor, stand)
            }
    }

    private fun stand(
        renderer: PropRenderer,
        key: String,
        set: String,
        refs: List<PropRef>,
        catalog: PropCatalog,
        runId: String?,
        pose: TheaterPose,
        metersPerDp: Float,
        settings: RoomPropsSettings,
        layout: TheaterLayout,
    ) {
        lastPose = pose
        creature?.setPose(pose)
        occluder?.reanchor()
        val mpd = if (metersPerDp > 0f) metersPerDp else RoomConfig.FALLBACK_METERS_PER_DP
        val placements = RoomPlanner.plan(refs, catalog, pose, mpd * TheaterConfig.SCALE * settings.scale)
        val panelHalfWidthM = layout.screenWidthDp / 2 * mpd * TheaterConfig.SCALE
        val blocked = placements.count { p -> catalog.asset(p.assetId)?.let { RoomPlanner.blocksPanels(p, it, pose, panelHalfWidthM) } == true }
        val spots = refs.count { it.room != null }
        val fields = arrayOf<Pair<String, Any?>>("spots" to "$spots/${refs.size}", "scale" to settings.scale, "pose" to pose.source, "blocked" to blocked)
        renderer.clear()
        renderer.place(key, set, refs, catalog, PropLayout.Room(placements, fields), runId)
    }

    private suspend fun watch(
        anchor: Entity?,
        stand: (TheaterPose) -> Unit,
    ) {
        if (anchor == null) return
        while (true) {
            delay(RoomConfig.POSE_WATCH_MS)
            if (layoutHeld) continue
            val now = measure(anchor)
            val placed = lastPose ?: continue
            if (now.source != RoomPlanner.SOURCE_WINDOW || agree(placed, now, RoomConfig.POSE_MOVED_M)) continue
            logTheater(now, "moved", settled = true, ms = 0L)
            stand(now)
        }
    }

    @MainThread
    fun holdLayout(on: Boolean) {
        if (on == layoutHeld) return
        layoutHeld = on
        CyLog.evt("room_layout_hold", "on" to on)
    }

    @MainThread
    fun setSwing(next: SwingState) {
        swing = next
        props?.setSwing(next)
    }

    @MainThread
    fun setDisplay(next: DisplayState) {
        display = next
        props?.setDisplay(next)
    }

    @MainThread
    fun hidePlainProps(on: Boolean) {
        props?.hidePlain(on)
    }

    @MainThread
    fun setDisplayFallback(on: Boolean) {
        displayFallback = on
        props?.forceDisplayFallback = on
    }

    @MainThread
    fun setCreatureBakedFire(on: Boolean) {
        bakedFire = on
        creature?.setBakedFire(on)
    }

    @MainThread
    fun setMesh(next: RoomMeshSettings) {
        mesh = next
        occluder?.set(next)
    }

    @MainThread
    fun setMeshProbe(at: Vector3?) {
        occluder?.setProbe(at)
    }

    @MainThread
    fun setCreature(
        model: String?,
        state: CreatureState,
    ) {
        creatureModel = model
        creatureState = state
        creature?.show(model)
        creature?.setState(state)
    }

    @MainThread
    fun clearProps() {
        placeJob?.cancel()
        settlingKey = null
        props?.clear()
    }

    @MainThread
    fun preloadBallista() {
        ballista?.preload()
    }

    @MainThread
    fun preloadGate() {
        gate?.preload()
    }

    @MainThread
    fun preloadBreach() {
        breach?.preload()
    }

    @MainThread
    fun preloadStopWord() {
        stopword?.preload()
    }

    @MainThread
    fun directCreature(
        place: CreaturePlace,
        clip: String,
        target: Vec3?,
    ) {
        creature?.direct(place, clip, target)
    }

    @MainThread
    fun hangHud(
        id: String,
        at: Vector3,
        yawDeg: Float,
        scale: Float,
        anchor: Entity? = ballista?.anchor,
    ) {
        hudJob?.cancel()
        anchor ?: return
        hudJob = scope.launch { hang(id, at, yawDeg, scale, anchor, pitchDeg = 0f) }
    }

    @MainThread
    fun hangPanel(
        id: String,
        at: Vector3,
        yawDeg: Float,
        scale: Float,
        anchor: Entity?,
        pitchDeg: Float,
    ) {
        panelJob?.cancel()
        anchor ?: return
        panelJob = scope.launch { hang(id, at, yawDeg, scale, anchor, pitchDeg) }
    }

    private suspend fun hang(
        id: String,
        at: Vector3,
        yawDeg: Float,
        scale: Float,
        anchor: Entity,
        pitchDeg: Float,
    ) {
        repeat(BallistaConfig.HUD_POLLS) { i ->
            val panel = runCatching { attachments?.entity(id) }.getOrNull()
            if (panel != null) {
                runCatching { anchor.addChild(panel) }
                val t = panel.components.get<TransformComponent>() ?: TransformComponent().also { panel.components.set(it) }
                t.position = at
                t.quaternion = EulerAngles(pitchDeg, yawDeg, 0f).toQuat()
                t.scaleVector = Vector3(scale, scale, scale)
                CyLog.evt("minigame_hud", "state" to "hung", "id" to id, "polls" to i, "scale" to scale)
                return
            }
            delay(BallistaConfig.HUD_POLL_MS)
        }
        CyLog.evt("minigame_hud", "state" to "missing", "id" to id)
    }

    @MainThread
    fun dispose() {
        hudJob?.cancel()
        panelJob?.cancel()
        stopword?.dispose()
        stopword = null
        ballista?.dispose()
        ballista = null
        breach?.dispose()
        breach = null
        gate?.dispose()
        gate = null
        clearProps()
        props?.dispose()
        props = null
        creature?.dispose()
        creature = null
        occluder?.dispose()
        occluder = null
        root = null
    }

    private suspend fun settledPose(anchor: Entity?): TheaterPose {
        val start = clock()
        val wait = readyAtMs + RoomConfig.POSE_SETTLE_MIN_MS - start
        if (wait > 0) delay(wait)
        val sampling = clock()
        var pose = measure(anchor)
        var settled = anchor == null
        while (!settled && clock() - sampling < RoomConfig.POSE_SETTLE_MAX_MS) {
            delay(RoomConfig.POSE_SAMPLE_MS)
            val previous = pose
            pose = measure(anchor)
            settled = pose.source == RoomPlanner.SOURCE_WINDOW && agree(previous, pose, RoomConfig.POSE_AGREE_M)
        }
        logTheater(pose, pose.reason, settled, clock() - start)
        return pose
    }

    private fun logTheater(
        pose: TheaterPose,
        reason: String?,
        settled: Boolean,
        ms: Long,
    ) {
        CyLog.evt(
            "room_theater",
            "source" to pose.source,
            "reason" to reason,
            "settled" to settled,
            "ms" to ms,
            "center" to format(pose.center),
            "facing" to "%.3f,%.3f".format(pose.facing.x, pose.facing.z),
        )
    }

    private fun measure(anchor: Entity?): TheaterPose {
        val root = root
        if (anchor == null || root == null) return RoomPlanner.fallbackPose("no_window")
        fun stage(x: Float, z: Float): Vec3 = root.convertPositionTo(anchor.convertPositionTo(Vector3(x, 0f, z), root), null).let { Vec3(it.x, it.y, it.z) }
        return runCatching { RoomPlanner.theaterPose(stage(0f, 0f), stage(1f, 0f), stage(0f, 1f)) }
            .getOrElse { RoomPlanner.fallbackPose(it.javaClass.simpleName) }
    }

    private fun agree(
        a: TheaterPose,
        b: TheaterPose,
        d: Float,
    ): Boolean {
        return a.source == b.source &&
            abs(a.center.x - b.center.x) <= d && abs(a.center.y - b.center.y) <= d && abs(a.center.z - b.center.z) <= d &&
            abs(a.facing.x - b.facing.x) <= d && abs(a.facing.z - b.facing.z) <= d
    }

    private fun format(v: Vec3): String = "%.3f,%.3f,%.3f".format(v.x, v.y, v.z)

    private fun format(v: Vector3): String = "%.3f,%.3f,%.3f".format(v.x, v.y, v.z)

    private companion object {
        const val ROOT_NAME = "room_root"

    }
}
