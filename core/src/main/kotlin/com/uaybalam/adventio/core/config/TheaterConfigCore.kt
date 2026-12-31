package com.uaybalam.adventio.core.config

object TheaterConfigCore {
    const val WINDOW_WIDTH_DP = 2700f
    const val WINDOW_HEIGHT_DP = 1800f

    const val CONSOLE_GAP_DP = 30f
    const val CONSOLE_WIDTH_DP = 1600f
    const val CONSOLE_HEIGHT_DP = 780f

    const val FLANK_FROM_EDGE_DP = 130f
    const val FRONT_FROM_EDGE_DP = -40f
    const val FRONT_FALLBACK_FROM_EDGE_DP = 70f
    const val OUTER_FROM_WINDOW_EDGE_DP = 190f
    const val OUTER_MIN_FROM_EDGE_DP = 200f

    const val VIDEO_CORNER_DP = 43f

    const val FANTASY_SCREEN_CORNER_DP = 31f
    const val SCIFI_SCREEN_CORNER_DP = 9f
    const val ACTION_SCREEN_CORNER_DP = 6f
    const val VIDEO_Z_M = -0.02f

    const val WINDOW_DEPTH_DP = 640f
}

enum class ScreenSize(val widthDp: Float, val heightDp: Float) {
    SMALL(1600f, 900f),
    MEDIUM(1840f, 1035f),
    LARGE(2080f, 1170f),
    ;

    companion object {
        val DEFAULT = MEDIUM

        fun fromName(name: String?): ScreenSize = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

enum class SlotKind { FLANK, OUTER, FRONT }

enum class TheaterSlot(val side: Int, val kind: SlotKind, val zM: Float) {
    LEFT_FLANK(-1, SlotKind.FLANK, 0.06f),
    RIGHT_FLANK(1, SlotKind.FLANK, 0.06f),
    LEFT_OUTER(-1, SlotKind.OUTER, -0.12f),
    RIGHT_OUTER(1, SlotKind.OUTER, -0.12f),
    LEFT_FRONT(-1, SlotKind.FRONT, 0.16f),
    RIGHT_FRONT(1, SlotKind.FRONT, 0.16f),
}
