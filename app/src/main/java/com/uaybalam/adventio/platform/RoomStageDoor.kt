package com.uaybalam.adventio.platform

import android.content.Context
import com.pico.spatial.core.container.getSelfSpaceState
import com.pico.spatial.ui.platform.ability.UpperLimbRenderMode
import com.pico.spatial.ui.platform.containers.OpenStageResult
import com.pico.spatial.ui.platform.containers.SpatialNavigator
import com.pico.spatial.ui.platform.containers.StageStyle
import com.pico.spatial.ui.platform.containers.closeStage
import com.uaybalam.adventio.config.RoomConfig
import com.uaybalam.adventio.core.room.RoomOpenResult
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class RoomStageDoor(
    private val context: Context,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
) {
    private var navigator: SpatialNavigator? = null

    var hands: UpperLimbRenderMode = RoomConfig.UPPER_LIMB

    fun attach(navigator: SpatialNavigator) {
        this.navigator = navigator
    }

    fun detach(navigator: SpatialNavigator) {
        if (this.navigator === navigator) this.navigator = null
    }

    fun open(
        forced: RoomOpenResult?,
        onResult: (RoomOpenResult) -> Unit,
    ) {
        val navigator = navigator
        val hands = hands
        val start = clock()
        scope.launch {
            val result =
                when {
                    forced != null -> forced
                    navigator == null -> RoomOpenResult.Error(RoomConfig.ERROR_NO_WINDOW, NO_WINDOW)
                    else ->
                        runCatching { answer(navigator.openStage(RoomConfig.STAGE_ID, StageStyle.Mixed, upperLimbRenderMode = hands)) }
                            .getOrElse { RoomOpenResult.Error(RoomConfig.ERROR_EXCEPTION, it.javaClass.simpleName) }
                }
            CyLog.evt(
                "room_open_result",
                "result" to describe(result),
                "forced" to (forced != null),
                "ms" to clock() - start,
                "space" to spaceState(),
                "hands" to hands.name.lowercase(),
            )
            onResult(result)
        }
    }

    fun close(onClosed: () -> Unit) {
        val start = clock()
        scope.launch {
            val failure = runCatching { closeStage() }.exceptionOrNull()
            CyLog.evt("room_close_result", "ok" to (failure == null), "error" to failure?.javaClass?.simpleName, "ms" to clock() - start, "space" to spaceState())
            onClosed()
        }
    }

    fun minimizeWindow(): Boolean? = navigator?.let { n -> runCatching { n.minimizeWindowContainer() }.getOrElse { windowError("minimize", it) } }

    fun restoreWindow(): Boolean? = navigator?.let { n -> runCatching { n.restoreWindowContainer() }.getOrElse { windowError("restore", it) } }

    private fun windowError(
        action: String,
        error: Throwable,
    ): Boolean {
        CyLog.evt("window_container_error", "action" to action, "error" to error.javaClass.simpleName, "message" to error.message)
        return false
    }

    fun spaceState(): String = runCatching { context.getSelfSpaceState().name.lowercase() }.getOrElse { "unknown:${it.javaClass.simpleName}" }

    private fun answer(result: OpenStageResult): RoomOpenResult =
        when (result) {
            OpenStageResult.Allowed -> RoomOpenResult.Allowed
            OpenStageResult.NotAllowed -> RoomOpenResult.NotAllowed
            is OpenStageResult.Error -> RoomOpenResult.Error(result.code, result.reason)
        }

    private fun describe(result: RoomOpenResult): String =
        when (result) {
            RoomOpenResult.Allowed -> "allowed"
            RoomOpenResult.NotAllowed -> "not_allowed"
            is RoomOpenResult.Error -> "error:${result.code}:${result.reason}"
        }

    private companion object {
        const val NO_WINDOW = "no_window"
    }
}
