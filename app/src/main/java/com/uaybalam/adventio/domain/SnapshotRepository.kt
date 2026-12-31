package com.uaybalam.adventio.domain

import com.uaybalam.adventio.core.progress.RunSnapshot
import com.uaybalam.adventio.data.StoreQueue
import com.uaybalam.adventio.data.progress.Loaded
import com.uaybalam.adventio.data.progress.SnapshotStore
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface SnapshotState {
    data object Loading : SnapshotState

    data object None : SnapshotState

    data class Saved(val snapshot: RunSnapshot) : SnapshotState
}

class SnapshotRepository(
    private val store: SnapshotStore,
    scope: CoroutineScope,
    private val clock: () -> Long,
) {
    private val queue = StoreQueue("snapshot", scope)
    private val _state = MutableStateFlow<SnapshotState>(SnapshotState.Loading)
    val state: StateFlow<SnapshotState> = _state.asStateFlow()

    init {
        queue.post(::load)
    }

    fun save(snapshot: RunSnapshot) {
        queue.post {
            val startedAt = clock()
            store.save(snapshot)
            _state.value = SnapshotState.Saved(snapshot)
            CyLog.evt("snapshot_saved", "run" to snapshot.runId, "scene" to snapshot.scene, "ms" to clock() - startedAt)
        }
    }

    fun clear(reason: String) {
        queue.post {
            if (_state.value is SnapshotState.Saved) {
                store.clear()
                _state.value = SnapshotState.None
                CyLog.evt("snapshot_cleared", "reason" to reason)
            }
        }
    }

    private fun load() {
        val loaded =
            try {
                store.load()
            } catch (e: Exception) {
                store.clear()
                Loaded(null, corrupt = true, detail = "${e.javaClass.simpleName}: ${e.message}")
            }
        val snapshot = loaded.value
        _state.value = if (snapshot == null) SnapshotState.None else SnapshotState.Saved(snapshot)
        if (loaded.corrupt) CyLog.evt("snapshot_cleared", "reason" to REASON_CORRUPT, "detail" to loaded.detail.orEmpty())
        if (snapshot != null) CyLog.evt("snapshot_loaded", "run" to snapshot.runId, "story" to snapshot.storyId, "scene" to snapshot.scene)
    }

    private companion object {
        const val REASON_CORRUPT = "corrupt"
    }
}
