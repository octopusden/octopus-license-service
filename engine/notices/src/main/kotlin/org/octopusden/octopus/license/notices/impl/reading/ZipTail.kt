package org.octopusden.octopus.license.notices.impl.reading

import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * The zip body as it passes, keeping its last bytes, so [requireEnd] can tell a zip that ended from one cut
 * off: `ZipInputStream` answers "no more entries" for both when the cut falls between two entries.
 */
internal class ZipTail(
    stream: InputStream,
) : FilterInputStream(stream) {
    private val last = ByteArray(KEPT)
    private var total = 0L

    override fun read(): Int = super.read().also { if (it >= 0) keep(byteArrayOf(it.toByte()), 0, 1) }

    override fun read(
        b: ByteArray,
        off: Int,
        len: Int,
    ): Int = super.read(b, off, len).also { if (it > 0) keep(b, off, it) }

    /** Reads the rest of the body, the central directory, and fails unless its end record closes the body. */
    fun requireEnd() {
        transferTo(OutputStream.nullOutputStream())
        val tail = tail()
        val closed =
            (tail.size - END_RECORD downTo 0).any { at ->
                tail.startsWith(at, END_SIGNATURE) && at + END_RECORD + commentLength(tail, at) == tail.size
            }
        if (!closed) throw IOException("the zip ends before its central directory")
    }

    private fun keep(
        b: ByteArray,
        off: Int,
        len: Int,
    ) {
        val skipped = maxOf(0, len - KEPT)
        total += skipped
        var from = off + skipped
        while (from < off + len) {
            val at = (total % KEPT).toInt()
            val chunk = minOf(off + len - from, KEPT - at)
            System.arraycopy(b, from, last, at, chunk)
            from += chunk
            total += chunk
        }
    }

    private fun tail(): ByteArray {
        val size = minOf(total, KEPT.toLong()).toInt()
        return ByteArray(size) { last[((total - size + it) % KEPT).toInt()] }
    }

    private fun commentLength(
        tail: ByteArray,
        at: Int,
    ) = (tail[at + COMMENT_LENGTH].toInt() and BYTE) or ((tail[at + COMMENT_LENGTH + 1].toInt() and BYTE) shl Byte.SIZE_BITS)

    private fun ByteArray.startsWith(
        at: Int,
        prefix: ByteArray,
    ) = prefix.indices.all { this[at + it] == prefix[it] }

    private companion object {
        const val END_RECORD = 22
        const val COMMENT_LENGTH = 20
        const val MAX_COMMENT = 0xFFFF
        const val KEPT = END_RECORD + MAX_COMMENT
        const val BYTE = 0xFF
        val END_SIGNATURE = byteArrayOf(0x50, 0x4b, 0x05, 0x06)
    }
}
