package org.octopusden.octopus.license.notices.impl.reading

import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.octopusden.octopus.license.notices.impl.rules.CopyrightLines
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

/** How an archive is packed: jar, aar, Go module zip and wheel are zips; npm, pub and sdist are gzipped tars. */
internal enum class ArchiveFormat { ZIP, TAR_GZ }

/** The body could not be read as its archive: not one, or cut before its end. */
internal class ArchiveUnreadable(
    cause: Exception,
) : IOException(cause.message, cause)

/**
 * Walks an archive once, as a stream, keeping its license files and, with `codeHeaders`, the tally of its
 * code files' headers (design, Decision 6). Keeps only what it returns, never the archive's bytes. The
 * stream is the caller's to close.
 */
internal object ArchiveScanner {
    private val LICENSE_NAME = Regex("""(^|/)(LICEN[CS]E|COPYING|COPYRIGHT|NOTICE)([._-][^/]*)?$""", RegexOption.IGNORE_CASE)
    private val CODE = Regex("""\.(java|kt|scala|groovy|go|js|mjs|cjs|ts|py|dart|c|h|cc|cpp)$""")
    private val NOT_OWN_CODE =
        Regex("""(^|/)(tests?|testdata|vendor|third[_-]party|node_modules|examples?)/""", RegexOption.IGNORE_CASE)
    private val STATEMENT_END =
        Regex(
            """(?U)\s+(all rights reserved|use of this source|licensed under|this (file|program|library) is|""" +
                """see the|spdx-license-identifier)\b.*$""",
            RegexOption.IGNORE_CASE,
        )
    private const val LARGEST = 256 * 1024
    private const val HEADER_LINES = 40
    private const val KEPT_STATEMENTS = 30

    fun scan(
        stream: InputStream,
        format: ArchiveFormat,
        codeHeaders: Boolean,
    ): ArchiveContents {
        val licenseFiles = mutableListOf<TextFile>()
        val heads = mutableListOf<List<String>>()
        try {
            entries(stream, format) { path, open ->
                val license = LICENSE_NAME.containsMatchIn(path)
                val code = codeHeaders && CODE.containsMatchIn(path) && !NOT_OWN_CODE.containsMatchIn(path)
                if (license || code) {
                    text(open())?.let { text ->
                        if (license) licenseFiles += TextFile(path, text)
                        if (code) heads += statements(text)
                    }
                }
            }
        } catch (e: IOException) {
            throw ArchiveUnreadable(e)
        }
        return ArchiveContents(licenseFiles, if (codeHeaders) tally(heads) else null)
    }

    /** Calls [visit] for each file entry, with a way to read it; directories and links are not files. */
    private fun entries(
        stream: InputStream,
        format: ArchiveFormat,
        visit: (path: String, open: () -> InputStream) -> Unit,
    ) {
        when (format) {
            ArchiveFormat.ZIP -> {
                val tail = ZipTail(stream)
                val zip = ZipInputStream(tail)
                var seen = 0
                generateSequence { zip.nextEntry }.forEach { entry ->
                    seen++
                    // A size of -1 is unknown until read; text() catches those.
                    if (!entry.isDirectory && entry.size <= LARGEST) visit(entry.name) { zip }
                }
                // ZipInputStream answers "no entries" for a body that isn't a zip at all.
                if (seen == 0) throw IOException("no zip entries")
                tail.requireEnd()
            }
            ArchiveFormat.TAR_GZ -> {
                val tar = TarArchiveInputStream(GZIPInputStream(stream))
                generateSequence { tar.nextEntry }.forEach { entry ->
                    if (entry.isFile && entry.size <= LARGEST) visit(entry.name) { tar }
                }
            }
        }
    }

    /** The entry as text, or null when it is larger than [LARGEST]: a zip entry's size is often unknown before reading. */
    private fun text(entry: InputStream): String? {
        val bytes = entry.readNBytes(LARGEST + 1)
        return if (bytes.size > LARGEST) null else String(bytes, Charsets.UTF_8)
    }

    private fun statements(code: String): List<String> {
        val head = CopyrightLines.lines(code).take(HEADER_LINES).joinToString("\n")
        return CopyrightLines.of(head).map { it.replace(STATEMENT_END, "").trimEnd(' ', ',') }.distinct()
    }

    private fun tally(heads: List<List<String>>): HeaderTally {
        val counts = heads.flatten().groupingBy { it }.eachCount()
        val kept =
            counts.entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .take(KEPT_STATEMENTS)
                .associate { it.key to it.value }
        return HeaderTally(heads.size, heads.count { it.isNotEmpty() }, kept)
    }
}
