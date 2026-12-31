package com.uaybalam.adventio.core.run

class ConfirmArm(private val windowMs: Long) {
    private var armedAtMs: Long? = null

    fun tap(nowMs: Long): Boolean {
        val armedAt = armedAtMs
        return if (armedAt != null && nowMs - armedAt <= windowMs) {
            armedAtMs = null
            true
        } else {
            armedAtMs = nowMs
            false
        }
    }

    fun isArmed(nowMs: Long): Boolean = armedAtMs?.let { nowMs - it <= windowMs } ?: false

    fun reset() {
        armedAtMs = null
    }
}
