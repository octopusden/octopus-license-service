package org.octopusden.octopus.license.files.impl

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/** Design, Decision 16: where the holders block goes in a registry text, and what is left when none does. */
class CopyrightPlaceholderTest {
    private val block = "a (pkg:npm/a@1.0.0):\n  Copyright (c) 2020 A & <B>"

    @Test
    @DisplayName("the placeholder line is replaced by the block; the rest is unchanged")
    fun fill() {
        assertEquals(
            "MIT License\n\n$block\n\nPermission…\n",
            CopyrightPlaceholder.fill("MIT License\n\n\${COPYRIGHT}\n\nPermission…\n", block, html = false),
        )
    }

    @Test
    @DisplayName("a text without the line gets the block above it, then a blank line")
    fun fillAbove() {
        assertEquals("$block\n\nEclipse Public License\n", CopyrightPlaceholder.fill("Eclipse Public License\n", block, html = false))
    }

    @ParameterizedTest
    @ValueSource(strings = ["  \${COPYRIGHT}", "\${COPYRIGHT}\t", "\t \${COPYRIGHT} "])
    @DisplayName("the line matches with whitespace around the placeholder")
    fun whitespace(line: String) {
        assertEquals("x\r\n$block\r\ny", CopyrightPlaceholder.fill("x\r\n$line\r\ny", block, html = false))
    }

    @Test
    @DisplayName("the placeholder inside other text is not the line")
    fun notALine() {
        val text = "Copyright \${COPYRIGHT} holders\n"
        assertEquals("$block\n\n$text", CopyrightPlaceholder.fill(text, block, html = false))
        assertEquals(text, CopyrightPlaceholder.strip(text))
    }

    @Test
    @DisplayName("strip removes the line and one blank line after it, and keeps every other byte")
    fun strip() {
        assertEquals(
            "MIT License\n\nPermission…\n\n\nEnd",
            CopyrightPlaceholder.strip("MIT License\n\n  \${COPYRIGHT}\n\nPermission…\n\n\nEnd"),
        )
        assertEquals("a\r\nb", CopyrightPlaceholder.strip("a\r\n\${COPYRIGHT}\r\n\r\nb"))
        assertEquals("a\n", CopyrightPlaceholder.strip("a\n\${COPYRIGHT}"))
    }

    @Test
    @DisplayName("every placeholder line goes: fill replaces the first, strips the others")
    fun several() {
        val text = "a\n\${COPYRIGHT}\n\nb\n\${COPYRIGHT}\n\nc\n"
        assertEquals("a\nb\nc\n", CopyrightPlaceholder.strip(text))
        assertEquals("a\n$block\n\nb\nc\n", CopyrightPlaceholder.fill(text, block, html = false))
    }

    @Test
    @DisplayName("strip of a text without the line returns it unchanged")
    fun stripNothing() {
        val apache = "Apache License\n\n   Copyright [yyyy] [name of copyright owner]\n"
        assertEquals(apache, CopyrightPlaceholder.strip(apache))
    }

    @Test
    @DisplayName("a text that was not valid UTF-8 (a replacement character in it) is never touched: fill answers null")
    fun notUtf8() {
        val text = "MIT �\n\${COPYRIGHT}\n"
        assertNull(CopyrightPlaceholder.fill(text, block, html = false))
        assertEquals(text, CopyrightPlaceholder.strip(text))
    }

    @Test
    @DisplayName("HTML: the block, escaped, in a pre element in place of the line")
    fun html() {
        assertEquals(
            "<body>\n<p>ICU</p>\n<pre>a (pkg:npm/a@1.0.0):\n  Copyright (c) 2020 A &amp; &lt;B&gt;</pre>\n<p>Permission</p>\n</body>",
            CopyrightPlaceholder.fill("<body>\n<p>ICU</p>\n\${COPYRIGHT}\n<p>Permission</p>\n</body>", block, html = true),
        )
    }

    @Test
    @DisplayName("HTML without the line: right after the body tag, its attributes kept")
    fun htmlBody() {
        assertEquals(
            "<html><BODY class=\"x\">\n<pre>a (pkg:npm/a@1.0.0):\n  Copyright (c) 2020 A &amp; &lt;B&gt;</pre>\n<p>EDL</p></BODY></html>",
            CopyrightPlaceholder.fill("<html><BODY class=\"x\"><p>EDL</p></BODY></html>", block, html = true),
        )
    }

    @Test
    @DisplayName("HTML with neither the line nor a body tag: fill answers null, for the companion file")
    fun htmlNeither() {
        assertNull(CopyrightPlaceholder.fill("<p>CC0</p>", block, html = true))
    }
}
