package com.uaybalam.adventio.core.config

import com.uaybalam.adventio.core.content.RoomSpot

object RoomConfigCore {
    const val FLANK_SPOT_X_M = 1.45f
    const val FLANK_SPOT_Z_M = 0.1f

    const val OUTER_SPOT_X_M = 2.0f
    const val OUTER_SPOT_Z_M = -1.0f

    const val FRONT_SPOT_X_M = 1.3f
    const val FRONT_SPOT_Z_M = 1.35f

    const val SPOT_MAX_SIDE_M = 4f
    const val SPOT_MAX_BEHIND_M = 4f

    const val FALLBACK_DISTANCE_M = 1.75f
    const val AHEAD_MARGIN_M = 0.3f

    const val FALLBACK_HEIGHT_M = 1.4f

    const val POSE_MIN_DISTANCE_M = 0.5f
    const val POSE_MAX_DISTANCE_M = 6f
    const val POSE_MIN_HEIGHT_M = 0.2f
    const val POSE_MAX_HEIGHT_M = 3f

    const val POSE_MIN_FACING_COS = 0.5f

    const val POSE_AXIS_MIN_M = 0.5f
    const val POSE_AXIS_MAX_M = 2f

    const val POSE_MIN_LEVEL = 0.7f

    const val PANEL_MARGIN_M = 0.1f

    const val USER_CLEARANCE_M = 0.5f

    const val SPOT_MAX_FORWARD_M = FALLBACK_DISTANCE_M - AHEAD_MARGIN_M

    fun defaultSpot(
        slot: TheaterSlot,
        yawDeg: Float,
    ): RoomSpot =
        when (slot) {
            TheaterSlot.RIGHT_FLANK -> RoomSpot(FLANK_SPOT_X_M, FLANK_SPOT_Z_M, yawDeg)
            TheaterSlot.LEFT_FLANK -> RoomSpot(-FLANK_SPOT_X_M, FLANK_SPOT_Z_M, yawDeg)
            TheaterSlot.RIGHT_OUTER -> RoomSpot(OUTER_SPOT_X_M, OUTER_SPOT_Z_M, yawDeg)
            TheaterSlot.LEFT_OUTER -> RoomSpot(-OUTER_SPOT_X_M, OUTER_SPOT_Z_M, yawDeg)
            TheaterSlot.RIGHT_FRONT -> RoomSpot(FRONT_SPOT_X_M, FRONT_SPOT_Z_M, yawDeg)
            TheaterSlot.LEFT_FRONT -> RoomSpot(-FRONT_SPOT_X_M, FRONT_SPOT_Z_M, yawDeg)
        }
}
