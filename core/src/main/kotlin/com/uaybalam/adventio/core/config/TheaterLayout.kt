package com.uaybalam.adventio.core.config

import com.uaybalam.adventio.core.config.TheaterConfigCore.CONSOLE_GAP_DP
import com.uaybalam.adventio.core.config.TheaterConfigCore.CONSOLE_HEIGHT_DP
import com.uaybalam.adventio.core.config.TheaterConfigCore.CONSOLE_WIDTH_DP
import com.uaybalam.adventio.core.config.TheaterConfigCore.WINDOW_HEIGHT_DP
import com.uaybalam.adventio.core.config.TheaterConfigCore.WINDOW_WIDTH_DP
import kotlin.math.max
import kotlin.math.min

data class TheaterLayout(val size: ScreenSize) {
    val screenWidthDp: Float get() = size.widthDp
    val screenHeightDp: Float get() = size.heightDp
    val consoleHeightDp: Float get() = min(CONSOLE_HEIGHT_DP, WINDOW_HEIGHT_DP - screenHeightDp - CONSOLE_GAP_DP)
    val screenLeftDp: Float get() = (WINDOW_WIDTH_DP - screenWidthDp) / 2
    val screenTopDp: Float get() = (WINDOW_HEIGHT_DP - (screenHeightDp + CONSOLE_GAP_DP + consoleHeightDp)) / 2
    val consoleLeftDp: Float get() = (WINDOW_WIDTH_DP - CONSOLE_WIDTH_DP) / 2
    val consoleTopDp: Float get() = screenTopDp + screenHeightDp + CONSOLE_GAP_DP

    val screenCenterYDp: Float get() = WINDOW_HEIGHT_DP / 2 - screenTopDp - screenHeightDp / 2

    val groundLineYDp: Float get() = WINDOW_HEIGHT_DP / 2 - screenTopDp - screenHeightDp

    private val screenEdgeDp: Float get() = screenWidthDp / 2

    fun slotDxDp(slot: TheaterSlot): Float =
        slot.side *
            when (slot.kind) {
                SlotKind.FLANK -> screenEdgeDp + TheaterConfigCore.FLANK_FROM_EDGE_DP
                SlotKind.FRONT -> screenEdgeDp + TheaterConfigCore.FRONT_FROM_EDGE_DP
                SlotKind.OUTER ->
                    max(WINDOW_WIDTH_DP / 2 - TheaterConfigCore.OUTER_FROM_WINDOW_EDGE_DP, screenEdgeDp + TheaterConfigCore.OUTER_MIN_FROM_EDGE_DP)
            }

    fun frontFallbackDxDp(slot: TheaterSlot): Float = slot.side * (screenEdgeDp + TheaterConfigCore.FRONT_FALLBACK_FROM_EDGE_DP)

    companion object {
        val DEFAULT = TheaterLayout(ScreenSize.DEFAULT)

        fun of(size: ScreenSize): TheaterLayout = if (size == ScreenSize.DEFAULT) DEFAULT else TheaterLayout(size)
    }
}
