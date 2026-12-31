package com.uaybalam.adventio.core.config

import com.uaybalam.adventio.core.props.Vec3

data class PanelGeometry(val widthM: Float, val heightM: Float, val cornerRadiusM: Float, val center: Vec3)

object TheaterGeometry {
    fun slotPosition(
        layout: TheaterLayout,
        slot: TheaterSlot,
        metersPerDp: Float,
        scale: Float,
    ): Vec3 {
        val k = metersPerDp * scale
        return Vec3(layout.slotDxDp(slot) * k, layout.groundLineYDp * k, slot.zM)
    }

    fun videoPanel(
        layout: TheaterLayout,
        metersPerDp: Float,
        scale: Float,
        zM: Float = TheaterConfigCore.VIDEO_Z_M,
        cornerDp: Float = TheaterConfigCore.VIDEO_CORNER_DP,
    ): PanelGeometry {
        val k = metersPerDp * scale
        return PanelGeometry(
            widthM = layout.screenWidthDp * k,
            heightM = layout.screenHeightDp * k,
            cornerRadiusM = cornerDp * k,
            center = Vec3(0f, layout.screenCenterYDp * k, zM),
        )
    }
}
