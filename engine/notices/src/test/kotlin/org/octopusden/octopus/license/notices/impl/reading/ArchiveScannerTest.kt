package org.octopusden.octopus.license.notices.impl.reading

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random

/** Expected statements are the prototype's `code_heads` answers on the same files (design, Decision 6). */
internal class ArchiveScannerTest {
    private fun archive(
        format: ArchiveFormat,
        vararg entries: Pair<String, Any>,
    ): ByteArray =
        when (format) {
            ArchiveFormat.ZIP -> zip(*entries)
            ArchiveFormat.TAR_GZ -> tarGz(*entries)
        }

    private fun scan(
        format: ArchiveFormat,
        vararg entries: Pair<String, Any>,
        codeHeaders: Boolean = true,
    ) = ArchiveScanner.scan(ByteArrayInputStream(archive(format, *entries)), format, codeHeaders)

    @ParameterizedTest
    @EnumSource(ArchiveFormat::class)
    @DisplayName("license files are found by name, in any case and with any suffix, a License.java too, as in the prototype")
    fun licenseFiles(format: ArchiveFormat) {
        val contents =
            scan(
                format,
                "LICENSE.txt" to "MIT",
                "pkg/licence" to "BSD",
                "COPYING.LESSER" to "LGPL",
                "META-INF/NOTICE.md" to "Acme",
                "copyright" to "Debian",
                "LICENSES.md.bak/README" to "no",
                "src/License.java" to "Acme",
                "src/Licenses.java" to "no",
                "README.md" to "no",
            )
        assertEquals(
            listOf(
                TextFile("LICENSE.txt", "MIT"),
                TextFile("pkg/licence", "BSD"),
                TextFile("COPYING.LESSER", "LGPL"),
                TextFile("META-INF/NOTICE.md", "Acme"),
                TextFile("copyright", "Debian"),
                TextFile("src/License.java", "Acme"),
            ),
            contents.licenseFiles,
        )
    }

    @ParameterizedTest
    @EnumSource(ArchiveFormat::class)
    @DisplayName("a directory named LICENSE is not a license file")
    fun directory(format: ArchiveFormat) {
        assertEquals(emptyList<TextFile>(), scan(format, "LICENSE/" to DIRECTORY, "LICENSE/README" to "x").licenseFiles)
    }

    @Test
    @DisplayName("an entry over 256 KB is skipped, whether the zip entry's size is known or not; 256 KB itself is kept")
    fun cap() {
        val limit = 256 * 1024
        val contents =
            scan(
                ArchiveFormat.ZIP,
                "LICENSE" to Stored("a".repeat(limit + 1)),
                "NOTICE" to "b".repeat(limit + 1),
                "COPYING" to "c".repeat(limit),
                "Big.java" to "// Copyright 2020 Acme\n" + "x".repeat(limit),
            )
        assertEquals(listOf("COPYING"), contents.licenseFiles.map { it.path })
        assertEquals(HeaderTally(0, 0, emptyMap()), contents.headers)
    }

    @Test
    @DisplayName("a tar entry over 256 KB is skipped")
    fun tarCap() {
        val contents = scan(ArchiveFormat.TAR_GZ, "package/LICENSE" to "a".repeat(256 * 1024 + 1))
        assertEquals(emptyList<TextFile>(), contents.licenseFiles)
    }

    @ParameterizedTest
    @EnumSource(ArchiveFormat::class)
    @DisplayName("code headers: only code files, only their first 40 lines, statements cut at their ending, distinct per file")
    fun headers(format: ArchiveFormat) {
        val filler = "x\n".repeat(39)
        val contents =
            scan(
                format,
                "a/A.java" to "/*\n * Copyright 2002-2024 the original author or authors.\n *\n * Licensed under the Apache License\n */",
                "a/B.kt" to "// Copyright (c) 2020 Acme, Inc. All rights reserved.\n// Copyright (c) 2020 Acme, Inc.",
                "a/c.go" to "// Copyright 2019 The Go Authors. Use of this source code is governed by a BSD-style",
                "a/d.py" to "# Copyright 2020 Globex ,  \n",
                "a/e.ts" to filler + "// Copyright 2020 Line Forty",
                "a/f.js" to filler + "x\n// Copyright 2020 Line Forty-One",
                "a/G.JAVA" to "// Copyright 2020 Upper Case",
                "a/h.txt" to "Copyright 2020 Text",
                "a/i.rb" to "# Copyright 2020 Ruby",
            )
        assertEquals(
            HeaderTally(
                codeFiles = 6,
                withHeader = 5,
                lines =
                    mapOf(
                        "Copyright 2002-2024 the original author or authors." to 1,
                        "Copyright (c) 2020 Acme, Inc." to 1,
                        "Copyright 2019 The Go Authors." to 1,
                        "Copyright 2020 Globex" to 1,
                        "Copyright 2020 Line Forty" to 1,
                    ),
            ),
            contents.headers,
        )
    }

    @ParameterizedTest
    @EnumSource(ArchiveFormat::class)
    @DisplayName("code under test, testdata, vendor, third-party, node_modules and example folders is not the library's own")
    fun notOwnCode(format: ArchiveFormat) {
        val skipped =
            listOf("test", "tests", "testdata", "vendor", "third_party", "third-party", "node_modules", "example", "Examples")
                .map { "src/$it/A.java" to "// Copyright 2020 Copied" }
        val contents = scan(format, *skipped.toTypedArray(), "src/testing/A.java" to "// Copyright 2020 Own")
        assertEquals(HeaderTally(1, 1, mapOf("Copyright 2020 Own" to 1)), contents.headers)
    }

    @Test
    @DisplayName("a statement counts the files it heads; files without one count as code files only")
    fun counts() {
        val contents =
            scan(
                ArchiveFormat.ZIP,
                "A.java" to "// Copyright 2020 Acme",
                "B.java" to "// Copyright 2020 Acme",
                "C.java" to "// Copyright 2021 Globex",
                "D.java" to "class D {}",
            )
        assertEquals(HeaderTally(4, 3, mapOf("Copyright 2020 Acme" to 2, "Copyright 2021 Globex" to 1)), contents.headers)
    }

    @Test
    @DisplayName("the tally keeps the 30 most common statements, ties in alphabetical order")
    fun mostCommon() {
        val files =
            (1..32).flatMap { n ->
                val copies = if (n <= 2) 2 else 1
                (1..copies).map { "f$n-$it.go" to "// Copyright 2020 Holder %02d".format(n) }
            }
        val lines = scan(ArchiveFormat.ZIP, *files.toTypedArray()).headers!!.lines
        assertEquals(30, lines.size)
        assertEquals(2, lines["Copyright 2020 Holder 01"])
        val dropped = (1..32).map { "Copyright 2020 Holder %02d".format(it) }.toSet() - lines.keys
        assertEquals(setOf("Copyright 2020 Holder 31", "Copyright 2020 Holder 32"), dropped)
    }

    @ParameterizedTest
    @EnumSource(ArchiveFormat::class)
    @DisplayName("without code headers no code is read, and the contents carry no tally")
    fun noCodeHeaders(format: ArchiveFormat) {
        val contents = scan(format, "LICENSE" to "MIT", "A.java" to "// Copyright 2020 Acme", codeHeaders = false)
        assertEquals(listOf(TextFile("LICENSE", "MIT")), contents.licenseFiles)
        assertNull(contents.headers)
    }

    @Test
    @DisplayName("invalid UTF-8 is replaced, not an error")
    fun invalidUtf8() {
        val bytes = "Copyright 2020 Acme ".toByteArray() + byteArrayOf(0xC3.toByte(), 0x28)
        val contents = scan(ArchiveFormat.ZIP, "LICENSE" to bytes)
        assertEquals("Copyright 2020 Acme �(", contents.licenseFiles.single().text)
    }

    @ParameterizedTest
    @EnumSource(ArchiveFormat::class)
    @DisplayName("a body that is not the archive, or one cut mid-entry, is one typed failure")
    fun broken(format: ArchiveFormat) {
        val noise = Random(6).let { random -> String(CharArray(20_000) { 'a' + random.nextInt(26) }) }
        val whole = archive(format, "LICENSE" to noise, "A.java" to "// Copyright 2020 Acme")
        assertThrows<ArchiveUnreadable> {
            ArchiveScanner.scan(ByteArrayInputStream("<html>404</html>".toByteArray()), format, true)
        }
        assertThrows<ArchiveUnreadable> {
            ArchiveScanner.scan(ByteArrayInputStream(whole.copyOf(whole.size / 2)), format, true)
        }
    }

    private class Stored(
        val text: String,
    )

    private companion object {
        val DIRECTORY = Any()

        fun bytes(content: Any): ByteArray =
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
}
