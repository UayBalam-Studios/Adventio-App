package com.uaybalam.adventio.platform

import android.app.Application
import android.content.Context

data class DebugCommand(val cmd: String, val arg: String?)

interface DebugHooks {
    val enabled: Boolean

    fun install(app: Application)

    fun videoBackend(context: Context): String?

    fun setVideoBackend(context: Context, value: String)

    fun recordProbeResult(context: Context, answers: String)

    fun hiddenClip(context: Context): String?

    fun setHiddenClip(context: Context, clipId: String?)
}
