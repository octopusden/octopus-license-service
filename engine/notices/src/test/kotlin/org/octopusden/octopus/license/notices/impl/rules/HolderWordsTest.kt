package org.octopusden.octopus.license.notices.impl.rules

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

/** Expected values are the prototype's `holder_words` and `covers` answers on the same input (design, Decision 4). */
class HolderWordsTest {
    @ParameterizedTest(name = "\"{0}\" -> {1}")
    @CsvSource(
        delimiter = '|',
        value = [
            "Copyright (c) 2014 Jon Schlinkert | jon schlinkert",
            "(C) 2020 IBM Corp. and its affiliates | ibm",
            "Copyright 2008 Google Inc. http://www.google.com | google",
            "Copyright 2020 X9 ab abc | abc",
        ],
    )
    @DisplayName("the words that name someone: lower case, (c) and short and noise words dropped")
    fun words(
        statement: String,
        expected: String,
    ) {
        assertEquals(expected.split(' ').toSet(), HolderWords.of(statement))
    }

    @Test
    @DisplayName("the original author or authors name nobody")
    fun originalAuthors() {
        assertEquals(emptySet<String>(), HolderWords.of("Copyright 2002-2024 the original author or authors."))
    }

    @Test
    @DisplayName("two statements of one holder cover each other: they share a word")
    fun sharedWord() {
        assertTrue(HolderWords.covers("Copyright 2020 Acme Corp", "Copyright 2021 Acme Corporation"))
    }

    @Test
    @DisplayName("two holders with no word in common do not")
    fun disjoint() {
        assertFalse(HolderWords.covers("Copyright Acme", "Copyright Google"))
    }

    @Test
    @DisplayName("two unnamed statements cover each other")
    fun bothUnnamed() {
        assertTrue(HolderWords.covers("Copyright the original author or authors", "Copyright 2002 the authors"))
    }

    @Test
    @DisplayName("a named and an unnamed statement do not")
    fun oneUnnamed() {
        assertFalse(HolderWords.covers("Copyright Acme", "Copyright the authors"))
        assertFalse(HolderWords.covers("Copyright the authors", "Copyright Acme"))
    }
}
