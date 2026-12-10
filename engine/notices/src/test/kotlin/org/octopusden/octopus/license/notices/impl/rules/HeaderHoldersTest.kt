package org.octopusden.octopus.license.notices.impl.rules

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.octopusden.octopus.license.notices.impl.reading.HeaderTally

/** Expected values are the prototype's `header_holders` answers on the same tally, but for ties (design, Decision 4). */
class HeaderHoldersTest {
    private fun select(
        withHeader: Int,
        vararg lines: Pair<String, Int>,
    ) = HeaderHolders.select(HeaderTally(codeFiles = withHeader, withHeader = withHeader, lines = mapOf(*lines)))

    @Test
    @DisplayName("statements naming nobody form one group, shown by its most frequent: the original authors are kept")
    fun unnamed() {
        assertEquals(
            listOf("Copyright 2002-2024 the original author or authors."),
            select(
                100,
                "Copyright 2002-2024 the original author or authors." to 60,
                "Copyright 2002-2023 the original author or authors." to 40,
            ),
        )
    }

    @Test
    @DisplayName("a holder heading exactly a fifth of the files with a header is kept; just under is not")
    fun fifth() {
        assertEquals(listOf("Copyright 2020 Acme"), select(100, "Copyright 2020 Acme" to 20, "Copyright 2020 Globex" to 19))
        assertEquals(
            listOf("Copyright 2020 Acme", "Copyright 2020 Globex"),
            select(100, "Copyright 2020 Acme" to 20, "Copyright 2020 Globex" to 20),
        )
    }

    @Test
    @DisplayName("when no holder reaches a fifth, the most common one alone")
    fun noneReachesAFifth() {
        assertEquals(listOf("Copyright 2020 Acme"), select(100, "Copyright 2020 Acme" to 10, "Copyright 2020 Globex" to 8))
    }

    @Test
    @DisplayName("at most five holders, most common first")
    fun atMostFive() {
        val names = listOf("Acme", "Globex", "Initech", "Umbrella", "Hooli", "Stark", "Wayne")
        assertEquals(
            names.take(5).map { "Copyright 2020 $it" },
            select(10, *names.mapIndexed { i, name -> "Copyright 2020 $name" to 8 - i }.toTypedArray()),
        )
    }

    @Test
    @DisplayName("statements of one holder count together, and the most frequent shows them")
    fun oneHolderTwoStatements() {
        assertEquals(listOf("Copyright 2021 Acme Inc"), select(12, "Copyright 2020 Acme" to 5, "Copyright 2021 Acme Inc" to 7))
    }

    @Test
    @DisplayName("of two equally frequent statements, the alphabetically first shows the holder, whatever the order read (D4)")
    fun tiedStatements() {
        assertEquals(listOf("Copyright 2020 Acme"), select(10, "Copyright 2021 Acme" to 5, "Copyright 2020 Acme" to 5))
        assertEquals(listOf("Copyright 2020 Acme"), select(10, "Copyright 2020 Acme" to 5, "Copyright 2021 Acme" to 5))
    }

    @Test
    @DisplayName("of two equally common holders, the alphabetically first comes first, whatever the order read (D4)")
    fun tiedHolders() {
        val expected = listOf("Copyright 2020 Acme", "Copyright 2020 Globex")
        assertEquals(expected, select(10, "Copyright 2020 Globex" to 5, "Copyright 2020 Acme" to 5))
        assertEquals(expected, select(10, "Copyright 2020 Acme" to 5, "Copyright 2020 Globex" to 5))
    }

    @Test
    @DisplayName("no header names anyone: no holder")
    fun empty() {
        assertEquals(emptyList<String>(), select(0))
    }
}
