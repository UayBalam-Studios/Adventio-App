package com.uaybalam.adventio.core.config

object RoomMeshConfigCore {
    const val FLOOR_LABEL = "FLOOR"

    val FURNITURE_LABELS =
        setOf(
            "TABLE",
            "SOFA",
            "CHAIR",
            "BED",
            "CABINET",
            "PLANT",
            "LAMP",
            "SCREEN",
            "REFRIGERATOR",
            "WASHING_MACHINE",
            "COLUMN",
            "HUMAN",
        )

    const val KEEP_VOTES = 2

    const val MAX_TRIANGLES = 150_000

    const val UPDATE_MIN_MS = 500L

    const val LOG_LABELS = 4
}
