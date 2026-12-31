package com.uaybalam.adventio.config

enum class SourceMode { ASSET_URI, ASSET_FD, FILE_COPY }

enum class HoldMode { LAST_FRAME, PAUSE_BEFORE_END }

object VideoConfig {
    val SOURCE_MODE = SourceMode.ASSET_FD
    val HOLD_MODE = HoldMode.LAST_FRAME
    const val POSITION_POLL_MS = 50L
    const val HOLD_GUARD_MS = 100L

    const val END_EPSILON_MS = 150L
    const val END_STALL_MS = 500L

    const val LAST_FRAMES_KEPT = 2
    const val GRAY_STEP_MS = 16L

    const val LAST_FRAME_TIMEOUT_MS = 10_000L
    const val LAST_FRAME_DEQUEUE_US = 10_000L

    const val CLIP_AUDIO = false
    const val CLIP_VOLUME = 0f

    const val BACKEND_CYPRESS = "cypress"
    const val BACKEND_POSTER = "poster"

    const val PROBE_LOOP_CLIP = "video/fantasy-sunlit-grove/s1-c.mp4"
    const val PROBE_ONCE_CLIP = "video/fantasy-sunlit-grove/s1-b.mp4"
    val PROBE_FORMAT_CLIPS =
        listOf(
            "video/fantasy-sunlit-grove/intro.mp4",
            "video/fantasy-sunlit-grove/s1.mp4",
            "video/fantasy-sunlit-grove/s1-a.mov",
        )
    const val PROBE_STEP_TIMEOUT_MS = 6_000L

    const val PROBE_SEEK_BEFORE_END_MS = 1_500L
    const val PROBE_HOLD_CHECK_MS = 600L
}
