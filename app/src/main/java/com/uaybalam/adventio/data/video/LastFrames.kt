package com.uaybalam.adventio.data.video

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.uaybalam.adventio.config.VideoConfig
import com.uaybalam.adventio.core.video.Luma
import com.uaybalam.adventio.log.CyLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

class LastFrames(
    private val assets: AssetManager,
    private val clock: () -> Long,
) {
    private val kept = LinkedHashMap<String, ImageBitmap>()

    fun clear() = synchronized(kept) { kept.clear() }

    fun kept(videoPath: String): ImageBitmap? = synchronized(kept) { kept[videoPath]?.also { keep(videoPath, it) } }

    suspend fun load(videoPath: String): ImageBitmap? {
        kept(videoPath)?.let { return it }
        val startedAt = clock()
        val result = withContext(Dispatchers.IO) { runCatching { decode(videoPath) { isActive } } }
        val frame = result.getOrNull()
        if (frame == null) {
            val reason = result.exceptionOrNull()?.let { "${it.javaClass.simpleName}: ${it.message}" } ?: "no_frame"
            CyLog.evt("clip_last_frame_failed", "path" to videoPath, "reason" to reason)
            return null
        }
        CyLog.evt(
            "clip_last_frame",
            "path" to videoPath,
            "ms" to clock() - startedAt,
            "size" to "${frame.bitmap.width}x${frame.bitmap.height}",
            "decoder" to frame.decoder,
            "frames" to frame.frames,
            "range" to if (frame.limited) "limited" else "full",
            "luma" to frame.meanGray,
        )
        val image = frame.bitmap.asImageBitmap()
        synchronized(kept) { keep(videoPath, image) }
        return image
    }

    private fun keep(videoPath: String, image: ImageBitmap) {
        kept.remove(videoPath)
        kept[videoPath] = image
        while (kept.size > VideoConfig.LAST_FRAMES_KEPT) kept.remove(kept.keys.first())
    }

    private class Decoded(val bitmap: Bitmap, val decoder: String, val frames: Int, val limited: Boolean, val meanGray: Int)

    private class Plane(val width: Int, val height: Int, val bytes: ByteArray)

    private fun decode(videoPath: String, active: () -> Boolean): Decoded? =
        assets.openFd(videoPath).use { fd ->
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                val track = (0 until extractor.trackCount).firstOrNull { mimeOf(extractor.getTrackFormat(it))?.startsWith(VIDEO) == true } ?: return@use null
                val format = extractor.getTrackFormat(track)
                extractor.selectTrack(track)
                val end = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else Long.MAX_VALUE
                extractor.seekTo(end, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                val name = decoderFor(format) ?: return@use null
                val codec = MediaCodec.createByCodecName(name)
                try {
                    format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                    codec.configure(format, null, null, 0)
                    codec.start()
                    val (plane, frames) = lastLuma(codec, extractor, active) ?: return@use null
                    gray(plane, name, frames, limited = !fullRange(codec.outputFormat, format))
                } finally {
                    runCatching { codec.stop() }
                    codec.release()
                }
            } finally {
                extractor.release()
            }
        }

    private fun decoderFor(format: MediaFormat): String? {
        val mime = mimeOf(format) ?: return null
        val width = format.getInteger(MediaFormat.KEY_WIDTH)
        val height = format.getInteger(MediaFormat.KEY_HEIGHT)
        val decoders =
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { info ->
                !info.isEncoder &&
                    info.supportedTypes.any { it.equals(mime, ignoreCase = true) } &&
                    runCatching { info.getCapabilitiesForType(mime).videoCapabilities.isSizeSupported(width, height) }.getOrDefault(false)
            }
        return (decoders.firstOrNull { it.isSoftwareOnly } ?: decoders.firstOrNull())?.name
    }

    private fun lastLuma(codec: MediaCodec, extractor: MediaExtractor, active: () -> Boolean): Pair<Plane, Int>? {
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var plane: Plane? = null
        var frames = 0
        val deadline = clock() + VideoConfig.LAST_FRAME_TIMEOUT_MS
        while (active() && clock() < deadline) {
            if (!inputDone) {
                val index = codec.dequeueInputBuffer(VideoConfig.LAST_FRAME_DEQUEUE_US)
                if (index >= 0) {
                    val buffer = codec.getInputBuffer(index) ?: return null
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(index, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val out = codec.dequeueOutputBuffer(info, VideoConfig.LAST_FRAME_DEQUEUE_US)
            if (out >= 0) {
                if (info.size > 0) {
                    codec.getOutputImage(out)?.use { image ->
                        plane = copyLuma(image, plane)
                        frames++
                    }
                }
                codec.releaseOutputBuffer(out, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
        }
        return plane?.let { it to frames }
    }

    private fun copyLuma(image: Image, reuse: Plane?): Plane {
        val crop = image.cropRect
        val width = crop.width()
        val height = crop.height()
        val y = image.planes[0]
        val buffer = y.buffer
        val plane = reuse?.takeIf { it.width == width && it.height == height } ?: Plane(width, height, ByteArray(width * height))
        for (row in 0 until height) {
            val start = (crop.top + row) * y.rowStride + crop.left * y.pixelStride
            if (y.pixelStride == 1) {
                buffer.position(start)
                buffer.get(plane.bytes, row * width, width)
            } else {
                for (x in 0 until width) plane.bytes[row * width + x] = buffer.get(start + x * y.pixelStride)
            }
        }
        return plane
    }

    private fun gray(plane: Plane, decoder: String, frames: Int, limited: Boolean): Decoded {
        val table = Luma.table(limited)
        val pixels = IntArray(plane.width * plane.height)
        var sum = 0L
        for (i in pixels.indices) {
            val g = table[plane.bytes[i].toInt() and BYTE]
            sum += g
            pixels[i] = OPAQUE or (g shl RED) or (g shl GREEN) or g
        }
        val bitmap = Bitmap.createBitmap(pixels, plane.width, plane.height, Bitmap.Config.ARGB_8888)
        return Decoded(bitmap, decoder, frames, limited, (sum / pixels.size.coerceAtLeast(1)).toInt())
    }

    private fun fullRange(output: MediaFormat, input: MediaFormat): Boolean {
        val format = if (output.containsKey(MediaFormat.KEY_COLOR_RANGE)) output else input
        return format.containsKey(MediaFormat.KEY_COLOR_RANGE) && format.getInteger(MediaFormat.KEY_COLOR_RANGE) == MediaFormat.COLOR_RANGE_FULL
    }

    private fun mimeOf(format: MediaFormat): String? = format.getString(MediaFormat.KEY_MIME)

    private companion object {
        const val VIDEO = "video/"
        const val BYTE = 0xFF
        const val OPAQUE = -0x1000000
        const val RED = 16
        const val GREEN = 8
    }
}
