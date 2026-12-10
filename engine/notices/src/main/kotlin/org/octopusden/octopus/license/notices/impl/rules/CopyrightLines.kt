package org.octopusden.octopus.license.notices.impl.rules

/**
 * The copyright statements of a text: the lines that start, after comment marks, with `Copyright`,
 * `(c)` or `©`. Ported from the prototype rule for rule, so results compare, except for `(c)` then
 * a space (design, Decision 4).
 */
internal object CopyrightLines {
    // (?U): Unicode \s, \b and \d, as the prototype's Python regexes have on text.
    // `(c)` then a space starts a statement only before a year: license texts number clauses `(c) The licenses…`.
    private val LINE =
        Regex("""(?U)^[\s#*/;!-]*((?:copyright|\(c\))\b.*|\(c\)(?=\s*\d).*|©.*)$""", RegexOption.IGNORE_CASE)
    private val WHITESPACE = Regex("""(?U)\s+""")
    private val TEMPLATE =
        Regex(
            """(?U)\[yyyy\]|<year>|\{yyyy\}|\byyyy\b|<copyright holders?>|\[name of copyright owner\]|<owner>|""" +
                """<(name of )?author>|\{name of copyright owner\}|\[fullname\]""",
            RegexOption.IGNORE_CASE,
        )
    private val LICENSE_WORDING =
        Regex(
            """(?U)^(?:copyright|\(c\)|©)\s*(notice|holders?|owners?|license|licence|law|act|and|statement|""" +
                """protection|rights|the above|by the|is|in|to|of|for|this|that|<|\[|\{|-|$)""",
            RegexOption.IGNORE_CASE,
        )
    private val SIGNS_AND_YEARS = Regex("""(?U)^(copyright|\(c\)|©|[\s\d,.;:–-])*""", RegexOption.IGNORE_CASE)
    private const val LONGEST = 200
    private val GNU_TEXT = Regex("""GNU (LESSER |LIBRARY |AFFERO )?GENERAL PUBLIC LICENSE""", RegexOption.IGNORE_CASE)
    private val FOUNDATION = Regex("""free software foundation""", RegexOption.IGNORE_CASE)

    // Python's str.splitlines(), which the prototype read texts with.
    private val LINE_BREAK = Regex("\r\n|[\n\r\u000B\u000C\u001C\u001D\u001E\u0085\u2028\u2029]")

    /**
     * The distinct statements that name someone, in order of appearance. In a GNU license text the
     * Free Software Foundation's line is the license document's own copyright, so it is dropped.
     */
    fun of(text: String): List<String> {
        val gnu = GNU_TEXT.containsMatchIn(text)
        return lines(text)
            .mapNotNull { LINE.matchEntire(it)?.groupValues?.get(1) }
            .map { it.replace(WHITESPACE, " ").trim() }
            .filter { namesSomeone(it) && !(gnu && FOUNDATION.containsMatchIn(it)) }
            .distinct()
    }

    /** The lines of [text] as Python's `str.splitlines()` gives them: no empty line after a last line break. */
    fun lines(text: String): List<String> = text.split(LINE_BREAK).let { if (it.last().isEmpty()) it.dropLast(1) else it }

    /** Not a template, a sentence of the license's own wording, or a copyright sign with years alone. */
    fun namesSomeone(statement: String): Boolean =
        statement.length <= LONGEST &&
            !TEMPLATE.containsMatchIn(statement) &&
            !LICENSE_WORDING.containsMatchIn(statement) &&
            statement.replaceFirst(SIGNS_AND_YEARS, "").isNotEmpty()
}
