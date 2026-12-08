package org.octopusden.octopus.license.files.impl

/**
 * The registry's mark for where a license's copyright notice goes: a line holding only `${COPYRIGHT}`
 * (design, Decision 16). Pure text work; which block goes into which text is the caller's.
 */
internal object CopyrightPlaceholder {
    // The line's own break stays with the text, so a replacement keeps the text's line endings.
    private val LINE = Regex("""(?m)^[^\S\r\n]*\$\{COPYRIGHT}[^\S\r\n]*$""")
    private val LINE_AND_BLANK =
        Regex("""(?m)^[^\S\r\n]*\$\{COPYRIGHT}[^\S\r\n]*(?:\r?\n|$)(?:[^\S\r\n]*\r?\n|[^\S\r\n]+\z)?""")
    private val BODY = Regex("""<body\b[^>]*>""", RegexOption.IGNORE_CASE)

    // A text the registry's client could not decode is written as it was read, never edited further.
    private const val REPLACEMENT = '�'

    /**
     * [text] with [block] in its first placeholder's place, any other placeholder stripped. Without one, a
     * plain text gets it on top, and an HTML text right after its `<body>` tag. Null when it can't go in: an
     * HTML text with neither, or a text that wasn't valid UTF-8.
     */
    fun fill(
        text: String,
        block: String,
        html: Boolean,
    ): String? {
        if (REPLACEMENT in text) return null
        val shown = if (html) "<pre>${escape(block)}</pre>" else block
        LINE.find(text)?.let { line ->
            return strip(text.substring(0, line.range.first)) + shown + strip(text.substring(line.range.last + 1))
        }
        return when {
            !html -> "$block\n\n$text"
            else -> BODY.find(text)?.let { body -> text.replaceRange(body.range.last + 1, body.range.last + 1, "\n$shown\n") }
        }
    }

    /** [text] without its placeholder lines and the one blank line after each; every other byte kept. */
    fun strip(text: String): String = if (REPLACEMENT in text) text else text.replace(LINE_AND_BLANK, "")

    private fun escape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
