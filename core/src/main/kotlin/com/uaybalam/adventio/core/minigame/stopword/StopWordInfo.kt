package com.uaybalam.adventio.core.minigame.stopword

import com.uaybalam.adventio.core.props.Vec3
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.max

@Serializable
data class StopWordInfo(
    val files: ConsoleFiles,
    val nodes: ConsoleNodes,
    val lights: List<String>,
    val shards: List<String>,
    val targets: ConsoleTargets,
    val screen: ConsoleScreen,
    val pads: ConsolePads,
    val lever: ConsoleLever,
    val cable: ConsoleCable,
)

@Serializable
data class ConsoleFiles(val console: String, val lever: String, val cable: String, val glyphs: String) {
    val models: List<String> get() = listOf(console, lever, cable)
}

@Serializable
data class ConsoleNodes(
    val screen: String,
    val padL: String,
    val padR: String,
    val lever: String,
    val lamp: String,
    val beacon: String,
    val pane: String,
    val link: String,
    val linkLit: String,
    val head: String,
) {
    val consoleNodes: List<String> get() = listOf(screen, padL, padR)
    val leverNodes: List<String> get() = listOf(lever, lamp, beacon, pane)
    val cableNodes: List<String> get() = listOf(link, linkLit, head)
}

@Serializable
data class ConsoleTargets(val padL: ModelBox, val padR: ModelBox, val pane: ModelBox, val lever: ModelBox)

@Serializable
data class ModelBox(val center: List<Float>, val size: List<Float>) {
    fun grown(
        grow: Float,
        minM: Float,
    ): Vec3 = Vec3(max(size[0] * grow, minM), max(size[1] * grow, minM), max(size[2] * grow, minM))
}

@Serializable
data class ConsoleScreen(val center: List<Float>, val size: List<Float>, val leanDeg: Float, val cut: Float)

@Serializable
data class ConsolePads(val size: List<Float>, val left: List<Float>, val right: List<Float>)

@Serializable
data class ConsoleLever(val axle: List<Float>, val restDeg: Float, val throwDeg: Float, val handle: List<Float>, val strike: List<Float>)

@Serializable
data class ConsoleCable(val pitch: Float, val headLength: Float)

@Serializable
data class NineTongue(val stroke: Float, val glyphs: List<NineGlyph>, val query: NineGlyph) {
    companion object {
        const val BOX_W = 100f
        const val BOX_H = 120f
    }
}

@Serializable
data class NineGlyph(val id: String, val name: String, val paths: List<String>, val dots: List<List<Float>> = emptyList())

object StopWordCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun info(text: String): StopWordInfo = json.decodeFromString(StopWordInfo.serializer(), text)

    fun tongue(text: String): NineTongue = json.decodeFromString(NineTongue.serializer(), text)

    fun vec(v: List<Float>): Vec3 = Vec3(v[0], v[1], v[2])
}
