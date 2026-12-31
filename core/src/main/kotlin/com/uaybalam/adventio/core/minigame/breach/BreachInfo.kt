package com.uaybalam.adventio.core.minigame.breach

import com.uaybalam.adventio.core.props.Vec3
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class BreachInfo(
    val files: BreachFiles,
    val gateSha256: String,
    val panels: Map<String, BreachPanelInfo>,
    val hinges: Map<String, BreachPinInfo>,
    val locks: Map<String, BreachLockInfo>,
    val pieces: BreachPieces,
    val board: BreachBoardInfo,
    val hammer: BreachHammerInfo,
    val axe: BreachAxeInfo,
    val knock: BreachKnock,
    val neighbours: Map<String, List<String>>,
) {
    fun panel(target: BreachTarget): BreachPanelInfo? = panels[target.id]

    fun hinge(target: BreachTarget): BreachPinInfo? = hinges[target.id]

    fun lock(target: BreachTarget): BreachLockInfo? = locks[target.id]

    fun box(target: BreachTarget): BreachBox? = panel(target)?.box ?: hinge(target)?.box ?: lock(target)?.box

    fun node(target: BreachTarget): String? = panel(target)?.node ?: hinge(target)?.node ?: lock(target)?.node

    fun strike(target: BreachTarget): Vec3? = (panel(target)?.strike ?: hinge(target)?.strike ?: lock(target)?.strike)?.let(::vec)

    fun neighboursOf(target: BreachTarget): List<BreachTarget> = neighbours[target.id].orEmpty().mapNotNull(BreachTarget::of)

    companion object {
        fun vec(v: List<Float>): Vec3 = Vec3(v[0], v[1], v[2])
    }
}

@Serializable
data class BreachFiles(val gate: String, val kit: String)

@Serializable
data class BreachBox(val center: List<Float>, val size: List<Float>) {
    fun grown(
        grow: Float,
        minM: Float,
    ): Vec3 = Vec3(maxOf(size[0] * grow, minM), maxOf(size[1] * grow, minM), maxOf(size[2] * grow, minM))
}

@Serializable
data class BreachPanelInfo(
    val node: String,
    val row: Int,
    val weight: Float,
    val rect: List<Float>,
    val faceZ: Float,
    val frontZ: Float,
    val center: List<Float>,
    val strike: List<Float>,
    val box: BreachBox,
    val cracks: List<String>,
    val hole: String,
)

@Serializable
data class BreachPinInfo(val node: String, val pin: String, val rest: List<Float>, val box: BreachBox, val strike: List<Float>)

@Serializable
data class BreachLockInfo(val node: String, val part: String, val box: BreachBox, val strike: List<Float>)

@Serializable
data class BreachPieces(val board: String, val nail: String, val hammer: String, val axe: String)

@Serializable
data class BreachBoardInfo(val size: List<Float>, val nails: List<List<Float>>)

@Serializable
data class BreachHammerInfo(val headM: List<Float>)

@Serializable
data class BreachAxeInfo(val backZ: Float, val thrustM: Float)

@Serializable
data class BreachKnock(
    val topBoltM: Float,
    val drawbarM: Float,
    val crankDeg: Float,
    val floorM: Float,
    val floorDeg: Float,
    val pinRiseM: List<Float>,
)

object BreachCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun info(text: String): BreachInfo = json.decodeFromString(BreachInfo.serializer(), text)
}
