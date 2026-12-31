package com.uaybalam.adventio.data.audio

import android.content.res.AssetManager
import com.uaybalam.adventio.config.MusicConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MusicLibrary(
    private val assets: AssetManager,
    scope: CoroutineScope,
) {
    private val index = MutableStateFlow<Set<String>?>(null)

    init {
        scope.launch(Dispatchers.IO) { index.value = assets.list(MusicConfig.MUSIC_DIR).orEmpty().toSet() }
    }

    fun resolve(name: String): String? {
        val file = name + MusicConfig.EXTENSION
        return if (file in index.value.orEmpty()) "${MusicConfig.MUSIC_DIR}/$file" else null
    }
}
