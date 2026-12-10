package org.octopusden.octopus.license.notices.parity

/** RFC 4180 rows, as Python's `csv` module writes them: quoted fields may hold commas, quotes and line breaks. */
internal object PrototypeCsv {
    fun read(text: String): List<Map<String, String>> {
        val rows = Parser(text).rows()
        val header = rows.first()
        return rows.drop(1).filter { it.size == header.size }.map { header.zip(it).toMap() }
    }

    private class Parser(
        private val text: String,
    ) {
        private val rows = mutableListOf<List<String>>()
        private val row = mutableListOf<String>()
        private val field = StringBuilder()
        private var at = 0

        fun rows(): List<List<String>> {
            while (at < text.length) {
                val c = text[at]
                if (c == '"' && field.isEmpty()) quoted() else plain(c)
                at++
            }
            if (field.isNotEmpty() || row.isNotEmpty()) endRow()
            return rows
        }

        // Leaves [at] on the closing quote; a doubled quote inside is one quote.
        private fun quoted() {
            at++
            while (at < text.length && !(text[at] == '"' && text.getOrNull(at + 1) != '"')) {
                if (text[at] == '"') at++
                field.append(text[at])
                at++
            }
        }

        private fun plain(c: Char) {
            when (c) {
                ',' -> endField()
                '\n' -> endRow()
                '\r' -> Unit
                else -> field.append(c)
            }
        }

        private fun endField() {
            row += field.toString()
            field.clear()
        }

        private fun endRow() {
            endField()
            rows += row.toList()
            row.clear()
        }
    }
}
