package org.octopusden.octopus.license.notices.impl.rules

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/** Expected values are the prototype's `copyright_lines` answers on the same input (design, Decision 4). */
class CopyrightLinesTest {
    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(
        strings = [
            "Copyright 2020 Acme Corp",
            "# Copyright 2020 Acme Corp",
            " * Copyright 2020 Acme Corp",
            "// Copyright 2020 Acme Corp",
            "; Copyright 2020 Acme Corp",
            "! Copyright 2020 Acme Corp",
            "-- Copyright 2020 Acme Corp",
        ],
    )
    @DisplayName("a copyright line after comment marks gives its statement without them")
    fun afterCommentMarks(line: String) {
        assertEquals(listOf("Copyright 2020 Acme Corp"), CopyrightLines.of(line))
    }

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = ["(C)2020 Acme Corp", "© 2020 Acme Corp", "©2020 Acme Corp", "Copyright © 2020 Acme Corp"])
    @DisplayName("(c) and © start a statement too")
    fun otherSigns(line: String) {
        assertEquals(listOf(line), CopyrightLines.of(line))
    }

    @Test
    @DisplayName("the word is matched in any case, and the statement keeps its own")
    fun anyCase() {
        assertEquals(listOf("COPYRIGHT 2020 Acme Corp"), CopyrightLines.of("\tCOPYRIGHT 2020 Acme Corp"))
    }

    @Test
    @DisplayName("\"(c)\" then a space and a year starts a statement, unlike in the prototype (D4)")
    fun parenthesisedSignThenYear() {
        assertEquals(listOf("(c) 2020 Acme Corp"), CopyrightLines.of(" * (c) 2020 Acme Corp"))
    }

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(
        strings = [
            "   (c) The licenses granted in Sections 2.2(a) and 2.2(b) are effective on",
            "(c) Representations.",
            "      (c) You must retain, in the Source form of any Derivative Works",
        ],
    )
    @DisplayName("a license clause numbered (c) is no statement (CDDL, MPL, Apache-2.0)")
    fun numberedClause(line: String) {
        assertEquals(emptyList<String>(), CopyrightLines.of(line))
    }

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = ["This software is copyrighted by Acme", "Acme Corp Copyright 2020", "Copyrighted 2020 Acme"])
    @DisplayName("a line that does not start with the word is no statement")
    fun notAtTheStart(line: String) {
        assertEquals(emptyList<String>(), CopyrightLines.of(line))
    }

    @Test
    @DisplayName("whitespace is collapsed and trimmed")
    fun whitespace() {
        assertEquals(listOf("Copyright 2020 Acme Corp"), CopyrightLines.of("Copyright   2020\t  Acme    Corp  "))
    }

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(
        strings = [
            "Copyright [yyyy] [name of copyright owner]",
            "Copyright <year> Acme",
            "Copyright {yyyy} Acme",
            "Copyright yyyy Acme",
            "Copyright 2020 <copyright holder>",
            "Copyright 2020 <copyright holders>",
            "Copyright 2020 <owner>",
            "Copyright 2020 <author>",
            "Copyright 2020 <name of author>",
            "Copyright 2020 {name of copyright owner}",
            "Copyright 2020 [fullname]",
        ],
    )
    @DisplayName("a license template names nobody")
    fun template(line: String) {
        assertEquals(emptyList<String>(), CopyrightLines.of(line))
    }

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(
        strings = [
            "Copyright notice",
            "copyright holders and contributors",
            "copyright rights in its Contribution, if any",
            "Copyright--then",
            "Copyright (C) <year>",
            "Copyright the above",
            "Copyright",
        ],
    )
    @DisplayName("a sentence of license wording names nobody")
    fun licenseWording(line: String) {
        assertEquals(emptyList<String>(), CopyrightLines.of(line))
    }

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = ["Copyright 2004", "(c) 2001, 2002 -", "Copyright © 1999–2001."])
    @DisplayName("years alone name nobody")
    fun yearsOnly(line: String) {
        assertEquals(emptyList<String>(), CopyrightLines.of(line))
    }

    @Test
    @DisplayName("a statement over 200 characters is prose, not a holder; 200 is kept")
    fun length() {
        val longest = "Copyright 2020 " + "x".repeat(185)
        assertEquals(listOf(longest), CopyrightLines.of(longest))
        assertEquals(emptyList<String>(), CopyrightLines.of(longest + "x"))
    }

    @Test
    @DisplayName("namesSomeone answers for a statement on its own, as the headers re-check a cut one")
    fun namesSomeone() {
        assertEquals(true, CopyrightLines.namesSomeone("Copyright 2020 Acme Corp"))
        assertEquals(false, CopyrightLines.namesSomeone("Copyright 2020,"))
    }

    @Test
    @DisplayName("inside a GNU license text, the Free Software Foundation's line is the license's own copyright")
    fun gnuText() {
        val text = "GNU LESSER GENERAL PUBLIC LICENSE\nCopyright (C) 1991, 1999 Free Software Foundation, Inc.\nCopyright 2020 Acme"
        assertEquals(listOf("Copyright 2020 Acme"), CopyrightLines.of(text))
    }

    @Test
    @DisplayName("outside a GNU license text, the Free Software Foundation is a holder like any other")
    fun foundationElsewhere() {
        val text = "MIT\nCopyright (C) 2005 Free Software Foundation, Inc."
        assertEquals(listOf("Copyright (C) 2005 Free Software Foundation, Inc."), CopyrightLines.of(text))
    }

    @Test
    @DisplayName("statements are distinct, in order of first appearance")
    fun distinct() {
        assertEquals(
            listOf("Copyright 2020 B", "Copyright 2019 A"),
            CopyrightLines.of("Copyright 2020 B\nCopyright 2019 A\nCopyright 2020 B"),
        )
    }

    @Test
    @DisplayName("lines break where the prototype breaks them: CR LF, CR, and form feed too")
    fun lineBreaks() {
        assertEquals(
            listOf("Copyright 2020 A", "Copyright 2021 B", "Copyright 2022 C", "Copyright 2023 D"),
            CopyrightLines.of("Copyright 2020 A\r\nCopyright 2021 B\rCopyright 2022 C\u000cCopyright 2023 D"),
        )
    }
}
