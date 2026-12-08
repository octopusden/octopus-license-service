package org.octopusden.octopus.license.notices.impl.reading

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Archives built in memory, as the scanner and the reader read them. */
internal object TestArchives {
    /** A zip entry written STORED, so its size is known before it is read; DEFLATED entries' sizes are not. */
    class Stored(
        val text: String,
    )

    /** An entry that is a directory. */
    val DIRECTORY = Any()

    private fun bytes(content: Any): ByteArray =
        when (content) {
            is ByteArray -> content
            is Stored -> content.text.toByteArray()
            else -> content.toString().toByteArray()
        }

    fun zip(vararg entries: Pair<String, Any>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, content) ->
                val entry = ZipEntry(name)
                val data = if (content === DIRECTORY) ByteArray(0) else bytes(content)
                if (content is Stored) {
                    entry.method = ZipEntry.STORED
                    entry.size = data.size.toLong()
                    entry.crc = CRC32().apply { update(data) }.value
                }
                zip.putNextEntry(entry)
                zip.write(data)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    fun tarGz(vararg entries: Pair<String, Any>): ByteArray {
        val out = ByteArrayOutputStream()
        TarArchiveOutputStream(GZIPOutputStream(out)).use { tar ->
            tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
            entries.forEach { (name, content) ->
                val entry = TarArchiveEntry(name)
                val data = if (content === DIRECTORY) ByteArray(0) else bytes(content)
                entry.size = data.size.toLong()
                tar.putArchiveEntry(entry)
                tar.write(data)
                tar.closeArchiveEntry()
            }
        }
        return out.toByteArray()
    }
}
