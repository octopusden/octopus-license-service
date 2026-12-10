package org.octopusden.octopus.license.notices.impl.rules

import org.octopusden.octopus.license.notices.impl.reading.HeaderTally

/**
 * The holders the headers of a library's own code name: each that heads at least a fifth of the
 * files with a header, or else the most common alone; at most five (design, Decision 4).
 *
 * Statements with no holder words ("the original author or authors") are one holder: the notice
 * those projects ask to keep. Ties are broken alphabetically, never by read order, so one package
 * always gives one answer.
 */
internal object HeaderHolders {
    private const val SHARE = 5
    private const val MOST = 5

    fun select(tally: HeaderTally): List<String> {
        val ranked =
            tally.lines.entries
                .groupBy { HolderWords.of(it.key) }
                .values
                .map { statements -> Holder(statements.sumOf { it.value }, shownBy(statements)) }
                .sortedWith(compareByDescending<Holder> { it.files }.thenBy { it.statement })
        val chosen = ranked.filter { it.files * SHARE >= tally.withHeader }.ifEmpty { ranked.take(1) }
        return chosen.take(MOST).map { it.statement }
    }

    private fun shownBy(statements: List<Map.Entry<String, Int>>) =
        statements.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).first().key

    private class Holder(
        val files: Int,
        val statement: String,
    )
}
