package com.uaybalam.adventio.data.video

import java.io.File

sealed interface ClipSource {
    data class AssetUri(val uri: String) : ClipSource

    data class AssetFd(val assetPath: String) : ClipSource

    data class CachedFile(val file: File) : ClipSource
}
