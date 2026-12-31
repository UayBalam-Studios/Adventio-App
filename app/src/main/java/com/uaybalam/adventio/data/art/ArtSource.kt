package com.uaybalam.adventio.data.art

import android.content.res.AssetManager
import com.uaybalam.adventio.config.ArtConfig
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

interface ArtSource {
    val ready: StateFlow<Boolean>

    fun companion(id: String): String?

    fun genre(id: String): String?
}

class ArtIndex(private val companions: Set<String>, private val genres: Set<String>) {
    fun companion(id: String): String? = path(ArtConfig.COMPANIONS, companions, id)

    fun genre(id: String): String? = path(ArtConfig.GENRES, genres, id)

    private fun path(folder: String, names: Set<String>, id: String): String? {
        val name = id + ArtConfig.EXTENSION
        return if (name in names) "${ArtConfig.ROOT}/$folder/$name" else null
    }

    companion object {
        fun build(list: (String) -> Array<String>?): ArtIndex =
            ArtIndex(
                companions = list("${ArtConfig.ROOT}/${ArtConfig.COMPANIONS}").orEmpty().toSet(),
                genres = list("${ArtConfig.ROOT}/${ArtConfig.GENRES}").orEmpty().toSet(),
            )
    }
}

class BundledArtSource(
    private val assets: AssetManager,
    scope: CoroutineScope,
    private val logMissing: Boolean,
) : ArtSource {
    @Volatile
    private var index: ArtIndex? = null
    private val _ready = MutableStateFlow(false)
    override val ready: StateFlow<Boolean> = _ready.asStateFlow()
    private val reported = mutableSetOf<String>()

    init {
        scope.launch(Dispatchers.IO) {
            index = ArtIndex.build { dir -> assets.list(dir) }
            _ready.value = true
        }
    }

    override fun companion(id: String): String? = lookup(KIND_COMPANION, id) { companion(id) }

    override fun genre(id: String): String? = lookup(KIND_GENRE, id) { genre(id) }

    private fun lookup(kind: String, id: String, find: ArtIndex.() -> String?): String? {
        val current = index ?: return null
        val path = current.find()
        if (path == null && logMissing && synchronized(reported) { reported.add("$kind/$id") }) {
            CyLog.evt("art_missing", "kind" to kind, "id" to id)
        }
        return path
    }

    private companion object {
        const val KIND_COMPANION = "companion"
        const val KIND_GENRE = "genre"
    }
}
