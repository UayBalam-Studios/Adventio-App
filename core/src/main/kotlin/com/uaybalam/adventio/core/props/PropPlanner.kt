package com.uaybalam.adventio.core.props

import com.uaybalam.adventio.core.config.SlotKind
import com.uaybalam.adventio.core.config.TheaterConfigCore
import com.uaybalam.adventio.core.config.TheaterLayout
import com.uaybalam.adventio.core.config.TheaterSlot
import com.uaybalam.adventio.core.content.PropCatalog
import com.uaybalam.adventio.core.content.PropRef
import kotlin.math.abs
import kotlin.math.min

data class PropConstraints(val frontAllowed: Boolean, val behindAllowed: Boolean = true)

data class DepthFit(val shiftM: Float, val scale: Float)

data class PropPlacement(
    val assetId: String,
    val slot: TheaterSlot?,
    val index: Int,
    val label: String,
    val position: Vec3,
    val yawDeg: Float,
    val scale: Float,
    val fit: Float,
)

fun propLabel(
    props: List<PropRef>,
    index: Int,
): String = props[index].slot ?: "ROOM_${props.subList(0, index + 1).count { it.slot == null }}"

object PropPlanner {
    const val NOMINAL_HEIGHT_M = 1.0f
    const val EDGE_MARGIN_DP = 16f
    const val BEHIND_Z_M = -0.04f
    const val OUTER_FALLBACK_Z_M = 0.02f

    const val PLANE_CLEARANCE_M = 0.005f

    fun depthFit(
        pivotZ: Float,
        backZ: Float,
        frontZ: Float,
        boxDepthM: Float,
        constraints: PropConstraints,
    ): DepthFit {
        if (constraints.behindAllowed) return DepthFit(0f, 1f)
        val near = PLANE_CLEARANCE_M
        val far = boxDepthM - PLANE_CLEARANCE_M
        val extent = frontZ - backZ
        val scale = if (extent > far - near) (far - near) / extent else 1f
        val back = pivotZ + (backZ - pivotZ) * scale
        val front = pivotZ + (frontZ - pivotZ) * scale
        val shift =
            when {
                back < near -> near - back
                front > far -> far - front
                else -> 0f
            }
        return DepthFit(shift, scale)
    }

    fun plan(
        props: List<PropRef>,
        catalog: PropCatalog,
        constraints: PropConstraints,
        metersPerDp: Float,
        scale: Float,
        layout: TheaterLayout = TheaterLayout.DEFAULT,
    ): List<PropPlacement> {
        val k = metersPerDp * scale
        val halfWidthDp = TheaterConfigCore.WINDOW_WIDTH_DP / 2f
        return props.mapIndexedNotNull { index, ref ->
            val slot = ref.theaterSlot ?: return@mapIndexedNotNull null
            val asset = catalog.asset(ref.asset) ?: return@mapIndexedNotNull null
            val (dxDp, zM) = slotOffset(layout, slot, constraints)
            val fit = min(1f, (halfWidthDp - EDGE_MARGIN_DP - abs(dxDp)) / (asset.halfWidthFrac * asset.heightDp))
            PropPlacement(
                assetId = asset.id,
                slot = slot,
                index = index,
                label = slot.name,
                position = Vec3(dxDp * k, layout.groundLineYDp * k, zM),
                yawDeg = ref.yawDeg,
                scale = asset.heightDp * k / NOMINAL_HEIGHT_M * fit,
                fit = fit,
            )
        }
    }

    private fun slotOffset(
        layout: TheaterLayout,
        slot: TheaterSlot,
        constraints: PropConstraints,
    ): Pair<Float, Float> {
        val dxDp = layout.slotDxDp(slot)
        if (constraints.frontAllowed) {
            return dxDp to if (slot.kind == SlotKind.OUTER && !constraints.behindAllowed) OUTER_FALLBACK_Z_M else slot.zM
        }
        return when (slot.kind) {
            SlotKind.FLANK -> dxDp to BEHIND_Z_M
            SlotKind.FRONT -> layout.frontFallbackDxDp(slot) to BEHIND_Z_M
            SlotKind.OUTER -> dxDp to slot.zM
        }
    }
}
