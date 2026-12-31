package com.uaybalam.adventio.config

import com.pico.spatial.core.math.Color4
import com.uaybalam.adventio.core.room.RoomMeshLabels
import com.uaybalam.adventio.core.room.RoomMeshMode

object RoomMeshConfig {
    val MODE = RoomMeshMode.OFF
    val LABELS = RoomMeshLabels.FURNITURE

    const val OCCLUDER = "room_occluder"

    fun materialPath(): String = "$OCCLUDER/Root/$OCCLUDER/DefaultMaterial"

    val WIRE_KEPT = Color4(1f, 0.62f, 0.1f, 1f)
    val WIRE_REST = Color4(0.25f, 0.8f, 1f, 1f)

    const val PROBE_M = 0.3f
    val PROBE_COLOR = Color4(1f, 0.1f, 0.6f, 1f)

    const val MIN_HALF_EXTENT_M = 0.001f

    const val STATE_POLL_MS = 1000L

    const val UPDATE_LOG_MS = 10_000L

    const val HOLDER_NAME = "room_mesh"
}
