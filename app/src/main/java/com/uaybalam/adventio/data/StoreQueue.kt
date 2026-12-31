package com.uaybalam.adventio.data

import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

class StoreQueue(private val store: String, scope: CoroutineScope) {
    private val blocks = Channel<() -> Unit>(Channel.UNLIMITED)

    init {
        scope.launch(Dispatchers.IO) {
            for (block in blocks) {
                try {
                    block()
                } catch (e: Exception) {
                    CyLog.evt("store_failed", "store" to store, "reason" to "${e.javaClass.simpleName}: ${e.message}")
                }
            }
        }
    }

    fun post(block: () -> Unit) {
        blocks.trySend(block)
    }
}
