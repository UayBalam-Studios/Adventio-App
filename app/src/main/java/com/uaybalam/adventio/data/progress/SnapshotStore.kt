package com.uaybalam.adventio.data.progress

import com.uaybalam.adventio.core.progress.Decoded
import com.uaybalam.adventio.core.progress.RunSnapshot
import com.uaybalam.adventio.core.progress.SnapshotCodec
import com.uaybalam.adventio.data.AtomicTextFile
import java.io.File

interface SnapshotStore {
    fun load(): Loaded<RunSnapshot?>

    fun save(snapshot: RunSnapshot)

    fun clear(): Boolean
}

class FileSnapshotStore(dir: () -> File) : SnapshotStore {
    private val file by lazy { AtomicTextFile(File(dir(), FILE_NAME)) }

    override fun load(): Loaded<RunSnapshot?> {
        val text = file.read() ?: return Loaded(null)
        return when (val decoded = SnapshotCodec.decode(text)) {
            is Decoded.Ok -> Loaded(decoded.value)
            is Decoded.Corrupt -> {
                file.delete()
                Loaded(null, corrupt = true, detail = decoded.reason)
            }
        }
    }

    override fun save(snapshot: RunSnapshot) {
        file.write(SnapshotCodec.encode(snapshot))
    }

    override fun clear(): Boolean = file.delete()

    companion object {
        const val FILE_NAME = "run.json"
    }
}
