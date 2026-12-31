package com.uaybalam.adventio.ecs

import android.content.res.AssetManager
import com.pico.spatial.core.ecs.resource.AssetBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

internal class BundleShelf(private val assets: AssetManager) {
    private val bundles = mutableMapOf<String, AssetBundle>()
    private var rootFiles: Set<String>? = null
    private var loads = 0
    private var disposed = false

    suspend fun get(
        name: String,
        loaded: (file: String) -> Unit,
        failed: (Throwable) -> Unit,
    ): AssetBundle? {
        bundles[name]?.let { return it }
        val file = name + BUNDLE
        val available = rootFiles ?: withContext(Dispatchers.IO) { assets.list("").orEmpty().toSet() }.also { rootFiles = it }
        if (file !in available) return null
        return runCatching { withContext(Dispatchers.IO) { AssetBundle.load("asset://$file") } }
            .onFailure(failed)
            .getOrNull()
            ?.also {
                bundles[name] = it
                loaded(file)
            }
    }

    suspend fun <T> loading(block: suspend () -> T): T {
        loads++
        return try {
            withContext(NonCancellable) { block() }
        } finally {
            loads--
            if (disposed && loads == 0) close()
        }
    }

    fun dispose() {
        disposed = true
        if (loads == 0) close()
    }

    private fun close() {
        bundles.values.forEach { it.close() }
        bundles.clear()
    }

    private companion object {
        const val BUNDLE = ".bundle"
    }
}
