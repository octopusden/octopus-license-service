package org.octopusden.octopus.license.notices.impl.rules

/**
 * The words of a copyright statement that name someone: what two statements of one holder share,
 * whatever their years and spelling of the company form (design, Decision 4).
 */
internal object HolderWords {
    private val WORD = Regex("[a-z][a-z0-9]+")
    private const val SHORTEST = 3
    private val NOISE =
        (
            "copyright inc ltd llc gmbh corp corporation the and all rights reserved authors contributors other " +
                "others original author present com org www http https software project its affiliates"
        ).split(' ').toSet()

    fun of(statement: String): Set<String> =
        WORD
            .findAll(statement.lowercase().replace("(c)", " "))
            .map { it.value }
            .filter { it.length >= SHORTEST && it !in NOISE }
            .toSet()

    /**
     * Whether two statements name the same holder. An unnamed one ("the original author or
     * authors") covers only another unnamed one.
     */
    fun covers(
        statement: String,
        other: String,
    ): Boolean {
        val a = of(statement)
        val b = of(other)
        return if (a.isNotEmpty() && b.isNotEmpty()) a.any { it in b } else a.isEmpty() && b.isEmpty()
    }
}
