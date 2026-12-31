package com.uaybalam.adventio.ecs

import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.animation.AnimationBindTarget
import com.pico.spatial.core.ecs.animation.AnimationPlaybackController
import com.pico.spatial.core.ecs.animation.EaseType
import com.pico.spatial.core.ecs.animation.RepeatMode
import com.pico.spatial.core.ecs.animation.SpatialAnimation
import com.pico.spatial.core.ecs.animation.TweenAnimation
import com.pico.spatial.core.ecs.resource.AnimationResource
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.math.Color3
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector4
import com.uaybalam.adventio.config.DisplayConfig
import com.uaybalam.adventio.core.config.DisplayConfigCore
import com.uaybalam.adventio.core.content.PropAsset
import com.uaybalam.adventio.core.props.DisplayCommand
import com.uaybalam.adventio.core.props.DisplayControl
import com.uaybalam.adventio.core.props.DisplayState
import com.uaybalam.adventio.core.props.PowerCurve
import com.uaybalam.adventio.core.props.PropPlacement
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class PropDisplays(
    private val host: PropHost,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val shelf: BundleShelf,
) {
    private class Copy(
        val entity: Entity,
        val index: Int,
        val shader: ShaderGraphMaterial?,
        val pbr: PhysicallyBasedMaterial?,
        val emissive: Color4?,
        val zoom: AnimationResource?,
    ) {
        var controller: AnimationPlaybackController? = null
        var glow: Glow? = null
    }

    private class Glow(
        val shader: ShaderGraphMaterial?,
        val pbr: PhysicallyBasedMaterial?,
    ) {
        val surface: String get() = if (shader != null) "shader" else "pbr"
    }

    private enum class Graph(
        val reasonPrefix: String,
    ) {
        SCREENS(""),
        HALO("glow_"),
        ;

        fun path(display: String): String = if (this == SCREENS) DisplayConfig.materialPath(display) else DisplayConfig.glowMaterialPath(display)

        val params: List<String> get() = if (this == SCREENS) DisplayConfig.PARAMS else DisplayConfig.GLOW_PARAMS
    }

    private val copies = mutableListOf<Copy>()
    private var state = DisplayState()
    private var level = 1f
    private var powerJob: Job? = null
    private var zoomJob: Job? = null
    private var zoomS = 0f
    private var ticker = !DisplayConfig.ZOOM_TWEEN

    var forceFallback = false

    val summary: String
        get() {
            val head = listOfNotNull(if (state.on) "on" else "off", "paused".takeIf { state.paused }, "still".takeIf { state.reduceMotion }, "%.2f".format(level), "${copies.size}")
            val each = copies.map { copy ->
                val shader = copy.shader
                val surface = if (shader == null) "pbr" else "shader@${describe(copy.controller)}:${"%.3f".format(runCatching { shader.getParameter(DisplayConfig.PARAM_UV_SCALE, Float::class.javaObjectType) }.getOrNull() ?: Float.NaN)}"
                copy.glow?.let { "$surface+glow:${it.surface}" } ?: surface
            }
            return (head + each).joinToString(",")
        }

    suspend fun attach(
        asset: PropAsset,
        placement: PropPlacement,
        model: Entity,
        name: String,
    ) {
        val startedAt = clock()
        val slot = MaterialSlots.named(model, name)
        if (slot == null) {
            CyLog.evt("prop_display_missing", "asset" to asset.id, "slot" to placement.label, "display" to name, "reason" to "no_material", "materials" to MaterialSlots.names(model), *host.logFields)
            return
        }
        val (entity, index, original) = slot
        val shader = if (forceFallback) null.also { missing(asset, placement, name, "forced") } else loadShader(asset, placement, name, Graph.SCREENS)
        if (!currentCoroutineContext().isActive) {
            shader?.close()
            return
        }
        val copy =
            if (shader != null && swapIn(entity, index, shader)) {
                Copy(entity, index, shader, null, null, if (ticker) null else zoomTween(index))
            } else {
                shader?.close()
                val pbr = original as? PhysicallyBasedMaterial
                if (pbr == null) {
                    missing(asset, placement, name, "not_pbr")
                    return
                }
                Copy(entity, index, null, pbr, runCatching { pbr.getEmissiveColor() }.getOrNull(), null)
            }
        copy.glow = glowOf(asset, placement, model, name)
        if (!currentCoroutineContext().isActive) return
        CyLog.evt(
            "prop_display",
            "asset" to asset.id,
            "slot" to placement.label,
            "display" to name,
            "surface" to if (copy.shader != null) "shader" else "pbr",
            "entity" to entity.getName(),
            "index" to index,
            "params" to copy.shader?.let { runCatching { it.getParameterNames().joinToString("|") }.getOrNull() },
            "driver" to if (ticker) "ticker" else "tween",
            "glow" to (copy.glow?.surface ?: "none"),
            "load_ms" to clock() - startedAt,
            *host.logFields,
        )
        join(copy)
    }

    @MainThread
    fun set(next: DisplayState) {
        val commands = DisplayControl.commands(state, next)
        state = next
        if (commands.isEmpty()) return
        for (command in commands) {
            when (command) {
                is DisplayCommand.Power -> power(command.curve)
                DisplayCommand.ZoomPause -> zoom(run = false)
                DisplayCommand.ZoomResume -> zoom(run = true)
            }
        }
        if (copies.isNotEmpty()) {
            CyLog.evt(
                "prop_display",
                "state" to commands.joinToString("+") { it.label },
                "count" to copies.size,
                "paused" to state.paused,
                "reduce_motion" to state.reduceMotion,
                *host.logFields,
            )
        }
    }

    @MainThread
    fun clear() {
        stopTicker()
        copies.forEach { copy ->
            copy.controller?.takeIf { it.valid }?.close()
            copy.zoom?.close()
        }
        copies.clear()
    }

    @MainThread
    fun dispose() {
        clear()
        powerJob?.cancel()
        powerJob = null
    }

    private suspend fun loadShader(
        asset: PropAsset,
        placement: PropPlacement,
        name: String,
        graph: Graph,
    ): ShaderGraphMaterial? {
        val bundle =
            shelf.get(
                name,
                loaded = { file -> CyLog.evt("prop_display_bundle", "display" to name, "file" to file) },
                failed = { CyLog.evt("prop_display_bundle_failed", "display" to name, "reason" to it.javaClass.simpleName) },
            )
        if (bundle == null) {
            missing(asset, placement, name, graph.reasonPrefix + "no_bundle")
            return null
        }
        val shader =
            shelf.loading { withContext(Dispatchers.IO) { runCatching { ShaderGraphMaterial.loadFromAssetBundle(bundle, graph.path(name)) } } }
                .onFailure { missing(asset, placement, name, graph.reasonPrefix + "load_failed", it.javaClass.simpleName) }
                .getOrNull() ?: return null
        val params = runCatching { shader.getParameterNames().toSet() }.getOrDefault(emptySet())
        if (!params.containsAll(graph.params)) {
            missing(asset, placement, name, graph.reasonPrefix + "params", params.joinToString("|"))
            shader.close()
            return null
        }
        return shader
    }

    private fun swapIn(
        entity: Entity,
        index: Int,
        shader: ShaderGraphMaterial,
    ): Boolean =
        runCatching {
            shader.setParameter(DisplayConfig.PARAM_GLOW, DisplayConfig.GLOW)
            shader.setParameter(DisplayConfig.PARAM_LIFT, DisplayConfig.LIFT)
            shader.setParameter(DisplayConfig.PARAM_UV_SCALE, DisplayControl.uvScale(DisplayConfigCore.ZOOM_MIN))
            shader.setParameter(DisplayConfig.PARAM_POWER, level)
            val materials = requireNotNull(entity.components.get<ModelComponent>()).materials
            materials[index] = shader
        }.onFailure { CyLog.evt("prop_display_missing", "display" to shader.getName(), "reason" to "swap_failed", "error" to it.javaClass.simpleName) }.isSuccess

    private fun zoomTween(index: Int): AnimationResource =
        AnimationResource.generateWithTweenAnimation(
            TweenAnimation.createTweenAnimation(
                name = ZOOM_ANIMATION,
                bindTarget = AnimationBindTarget.bindMaterial(index, DisplayConfig.PARAM_UV_SCALE),
                from = DisplayControl.uvScale(DisplayConfigCore.ZOOM_MIN),
                to = DisplayControl.uvScale(DisplayConfigCore.ZOOM_MAX),
                duration = DisplayConfigCore.ZOOM_SWEEP_S,
                repeatMode = RepeatMode.REVERSE,
                repeatCount = SpatialAnimation.INFINITE,
                easeType = EaseType.EASE_INOUT,
            ),
        )

    private fun join(copy: Copy) {
        apply(copy, level)
        val zoom = copy.zoom
        if (zoom != null && !ticker) {
            val controller = runCatching { copy.entity.playAnimation(zoom) }.getOrNull()
            if (controller == null || !controller.valid) {
                switchToTicker("play_failed")
            } else {
                copy.controller = controller
                if (!state.zooming) controller.pause()
            }
        }
        copies += copy
        if (ticker && state.zooming) startTicker()
    }

    private fun zoom(run: Boolean) {
        if (ticker) {
            if (run) startTicker() else stopTicker()
            return
        }
        copies.forEach { copy -> copy.controller?.takeIf { it.valid }?.let { if (run) it.resume() else it.pause() } }
    }

    private fun power(curve: PowerCurve) {
        powerJob?.cancel()
        val from = level
        if (copies.isEmpty()) {
            level = curve.target
            return
        }
        val startedAt = clock()
        val duration = DisplayControl.durationMs(curve)
        powerJob =
            scope.launch {
                while (true) {
                    val elapsed = clock() - startedAt
                    level = DisplayControl.power(curve, from, elapsed)
                    copies.forEach { apply(it, level) }
                    if (elapsed >= duration) break
                    delay(DisplayConfig.FRAME_MS)
                }
                CyLog.evt("prop_display_power", "curve" to curve.name.lowercase(), "power" to "%.2f".format(level), "ms" to clock() - startedAt, "count" to copies.size, *host.logFields)
            }
    }

    private fun apply(
        copy: Copy,
        power: Float,
    ) {
        runCatching {
            val shader = copy.shader
            if (shader != null) {
                shader.setParameter(DisplayConfig.PARAM_POWER, power)
            } else {
                copy.emissive?.let { e -> copy.pbr?.setEmissiveColor(e.scaled(power)) }
            }
        }
        runCatching {
            val glow = copy.glow ?: return@runCatching
            val shader = glow.shader
            if (shader != null) {
                shader.setParameter(DisplayConfig.PARAM_POWER, power)
            } else {
                glow.pbr?.setBaseColor(Color4(0f, 0f, 0f, power))
            }
        }
    }

    private suspend fun glowOf(
        asset: PropAsset,
        placement: PropPlacement,
        model: Entity,
        name: String,
    ): Glow? {
        val (entity, index, original) = MaterialSlots.named(model, name + DisplayConfig.GLOW_SUFFIX) ?: return null
        val pbr = original as? PhysicallyBasedMaterial
        val light = pbr?.let { runCatching { it.getEmissiveColor().scaled(DisplayConfig.HALO) }.getOrNull() }
        val shader = if (forceFallback) null else loadShader(asset, placement, name, Graph.HALO)
        if (!currentCoroutineContext().isActive) {
            shader?.close()
            return null
        }
        if (shader != null && swapInGlow(entity, index, shader, light)) return Glow(shader, null)
        shader?.close()
        return pbr?.let { glowPbr(name, it) }?.let { Glow(null, it) }
    }

    private fun swapInGlow(
        entity: Entity,
        index: Int,
        shader: ShaderGraphMaterial,
        light: Color4?,
    ): Boolean =
        runCatching {
            light?.let {
                val gamma = Color4.fromLinearColor(Vector4(it.red, it.green, it.blue, 1f))
                shader.setParameter(DisplayConfig.GLOW_PARAM_COLOR, Color3(gamma.red, gamma.green, gamma.blue))
            }
            shader.setParameter(DisplayConfig.GLOW_PARAM_BIAS, DisplayConfig.HALO_BIAS)
            shader.setParameter(DisplayConfig.PARAM_POWER, level)
            shader.setBlendingMode(BlendingMode.ADD)
            shader.setCullingMode(MaterialCullingMode.BACK)
            shader.setDepthWrite(false)
            shader.setDepthTest(true)
            val materials = requireNotNull(entity.components.get<ModelComponent>()).materials
            materials[index] = shader
        }.onFailure { CyLog.evt("prop_display_missing", "display" to shader.getName(), "reason" to "glow_swap_failed", "error" to it.javaClass.simpleName) }.isSuccess

    private fun glowPbr(
        name: String,
        material: PhysicallyBasedMaterial,
    ): PhysicallyBasedMaterial? =
        runCatching {
            material.setBlendingMode(BlendingMode.ADD)
            material.setCullingMode(MaterialCullingMode.BACK)
            material.setDepthWrite(false)
            material.setDepthTest(host !is PropHost.Room)
            material.setMetallic(1f)
            material.setEmissiveColor(material.getEmissiveColor().scaled(DisplayConfig.HALO))
            material
        }.onFailure { CyLog.evt("prop_display_missing", "display" to name, "reason" to "glow_failed", "error" to it.javaClass.simpleName) }.getOrNull()

    private fun Color4.scaled(f: Float): Color4 = Color4(red * f, green * f, blue * f, alpha)

    private fun switchToTicker(reason: String) {
        if (ticker) return
        ticker = true
        copies.forEach { copy -> copy.controller?.takeIf { it.valid }?.close() }
        CyLog.evt("prop_display_zoom", "driver" to "ticker", "reason" to reason, *host.logFields)
    }

    private fun startTicker() {
        if (zoomJob != null || copies.none { it.shader != null }) return
        zoomJob =
            scope.launch {
                var last = clock()
                while (true) {
                    delay(DisplayConfig.FRAME_MS)
                    val now = clock()
                    zoomS += (now - last) / 1000f
                    last = now
                    val scale = DisplayControl.uvScale(DisplayControl.zoom(zoomS))
                    copies.forEach { copy -> copy.shader?.let { runCatching { it.setParameter(DisplayConfig.PARAM_UV_SCALE, scale) } } }
                }
            }
    }

    private fun stopTicker() {
        zoomJob?.cancel()
        zoomJob = null
    }

    private fun missing(
        asset: PropAsset,
        placement: PropPlacement,
        name: String,
        reason: String,
        detail: String? = null,
    ) = CyLog.evt("prop_display_missing", "asset" to asset.id, "slot" to placement.label, "display" to name, "reason" to reason, "detail" to detail, *host.logFields)

    private fun describe(controller: AnimationPlaybackController?): String =
        when {
            controller == null -> "-"
            !controller.valid -> "invalid"
            controller.isPlaying() -> "playing@%.2f".format(controller.getTime())
            controller.isPaused() -> "paused@%.2f".format(controller.getTime())
            else -> "idle"
        }

    private val DisplayCommand.label: String
        get() =
            when (this) {
                is DisplayCommand.Power -> if (curve.target > 0f) "on" else "off:${curve.name.lowercase()}"
                DisplayCommand.ZoomPause -> "zoom_pause"
                DisplayCommand.ZoomResume -> "zoom_resume"
            }

    private companion object {
        const val ZOOM_ANIMATION = "display_zoom"
    }
}
