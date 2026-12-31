package com.uaybalam.adventio.data

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class AtomicTextFile(private val file: File) {
    val name: String get() = file.name

    fun read(): String? = if (file.isFile) file.readText(Charsets.UTF_8) else null

    fun write(text: String) {
        val dir = requireNotNull(file.parentFile) { "no folder for ${file.name}" }
        dir.mkdirs()
        val tmp = File(dir, "${file.name}$TMP_SUFFIX")
        FileOutputStream(tmp).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
    }

    fun quarantine(epochMs: Long): String? {
        val target = File(file.parentFile, "${file.name}$CORRUPT_SUFFIX$epochMs")
        return if (file.renameTo(target)) target.name else null
    }

    fun delete(): Boolean = file.delete()

    companion object {
        const val TMP_SUFFIX = ".tmp"
        const val CORRUPT_SUFFIX = ".corrupt-"
    }
}
