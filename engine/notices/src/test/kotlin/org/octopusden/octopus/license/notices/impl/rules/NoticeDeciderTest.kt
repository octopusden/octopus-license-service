package org.octopusden.octopus.license.notices.impl.rules

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.octopusden.octopus.license.notices.impl.reading.ArchiveContents
import org.octopusden.octopus.license.notices.impl.reading.PackageReading
import org.octopusden.octopus.license.notices.model.CopyrightNotice
import org.octopusden.octopus.license.notices.model.NoticeFile
import org.octopusden.octopus.license.notices.model.NoticeOutcome

class NoticeDeciderTest {
    @Test
    @DisplayName("worked example: spring-core's NOTICE names Pivotal, and its headers add the original authors (design)")
    fun workedExample() {
        val notice = licenseFile("META-INF/NOTICE.txt", "Spring Framework 6.1.3\nCopyright (c) 2002-2024 Pivotal, Inc.")
        val reading =
            reading(
                listOf(licenseFile("META-INF/LICENSE.txt"), notice),
                tally(
                    1013,
                    "Copyright 2002-2024 the original author or authors." to 640,
                    "Copyright 2002-2023 the original author or authors." to 210,
                    "Copyright 2002-2022 the original author or authors." to 152,
                ),
            )
        assertEquals(
            CopyrightNotice(
                NoticeOutcome.LICENSE_FILES,
                holders = listOf("Copyright (c) 2002-2024 Pivotal, Inc.", "Copyright 2002-2024 the original author or authors."),
                addedFromHeaders = listOf("Copyright 2002-2024 the original author or authors."),
                noticeFiles = listOf(NoticeFile(notice.path, notice.text)),
            ),
            NoticeDecider.decide(reading),
        )
    }

    @Test
    @DisplayName("license-file holders come in file order, each once")
    fun licenseFileHolders() {
        val reading =
            reading(
                listOf(
                    licenseFile("LICENSE", "Copyright 2020 Acme\nCopyright 2019 Globex"),
                    licenseFile("COPYRIGHT", "Copyright 2020 Acme\nCopyright 2021 Initech"),
                ),
            )
        assertEquals(
            listOf("Copyright 2020 Acme", "Copyright 2019 Globex", "Copyright 2021 Initech"),
            NoticeDecider.decide(reading).holders,
        )
    }

    @Test
    @DisplayName("a license file of copied code names no holder of the library")
    fun copiedLicenseFile() {
        val reading =
            reading(listOf(licenseFile("META-INF/LICENSE", "Copyright 2020 Acme"), licenseFile("META-INF/x/y/LICENSE", "Copyright Google")))
        assertEquals(listOf("Copyright 2020 Acme"), NoticeDecider.decide(reading).holders)
    }

    @Test
    @DisplayName("a holder of a few copied files is not added: a fifth of all code files is needed, not of those with a header (D3)")
    fun fewCopiedFiles() {
        val reading =
            reading(
                listOf(licenseFile("LICENSE", "Copyright 2015 FasterXML")),
                tally(420, "Copyright 2015 FasterXML" to 18, "Copyright 2008 Google Inc." to 12),
            )
        assertEquals(listOf("Copyright 2015 FasterXML"), NoticeDecider.decide(reading).holders)
    }

    @Test
    @DisplayName("a header holder the license files already name is not added again")
    fun covered() {
        val reading =
            reading(listOf(licenseFile("LICENSE", "Copyright (c) 2020 Acme Corp")), tally(10, "Copyright 2021 Acme Corporation" to 10))
        assertEquals(CopyrightNotice(NoticeOutcome.LICENSE_FILES, listOf("Copyright (c) 2020 Acme Corp")), NoticeDecider.decide(reading))
    }

    @Test
    @DisplayName("the fifth counts every statement of the holder, so two in one file count twice, as the prototype did (D3)")
    fun statementsCounted() {
        val reading =
            reading(
                listOf(licenseFile("LICENSE", "Copyright Globex")),
                tally(100, "Copyright 2020 Acme" to 10, "Copyright 2021 Acme Inc" to 10, withHeader = 10),
            )
        assertEquals(listOf("Copyright 2020 Acme"), NoticeDecider.decide(reading).addedFromHeaders)
    }

    @Test
    @DisplayName("license files naming nobody leave the headers to name the holders")
    fun sourceHeaders() {
        val reading = reading(listOf(licenseFile()), tally(95, "Copyright 2019 The Foo Authors" to 80))
        assertEquals(CopyrightNotice(NoticeOutcome.SOURCE_HEADERS, listOf("Copyright 2019 The Foo Authors")), NoticeDecider.decide(reading))
    }

    @Test
    @DisplayName("code read and naming nobody, nor the license files: NONE_IN_SOURCES (D5)")
    fun noneInSources() {
        assertEquals(NoticeOutcome.NONE_IN_SOURCES, NoticeDecider.decide(reading(listOf(licenseFile()), tally(40))).outcome)
    }

    @Test
    @DisplayName("package read without code to read, no sources jar: NO_SOURCES (D5)")
    fun noSourcesJar() {
        assertEquals(NoticeOutcome.NO_SOURCES, NoticeDecider.decide(reading(listOf(licenseFile()))).outcome)
    }

    @Test
    @DisplayName("sources with no code file: NO_SOURCES, not NONE_IN_SOURCES (D5)")
    fun sourcesWithoutCode() {
        assertEquals(NoticeOutcome.NO_SOURCES, NoticeDecider.decide(reading(emptyList(), tally(0))).outcome)
    }

    @Test
    @DisplayName("package not found: UNKNOWN (D5)")
    fun notFound() {
        assertEquals(
            CopyrightNotice(NoticeOutcome.UNKNOWN, emptyList(), packageRead = false),
            NoticeDecider.decide(PackageReading(null, null)),
        )
    }

    @Test
    @DisplayName("a package whose read failed is not read, though its sources name a holder: its NOTICE files are unknown")
    fun packageFailedSourcesRead() {
        val reading = PackageReading(null, ArchiveContents(emptyList(), tally(10, "Copyright 2020 Acme" to 10)), problem = "jar: 500")
        val notice = NoticeDecider.decide(reading)
        assertEquals(NoticeOutcome.SOURCE_HEADERS, notice.outcome)
        assertFalse(notice.packageRead)
    }

    @Test
    @DisplayName("a package read whose sources failed is read: its NOTICE files are known")
    fun packageReadSourcesFailed() {
        assertTrue(NoticeDecider.decide(reading(listOf(licenseFile()), failed = true)).packageRead)
    }

    @Test
    @DisplayName("a failed read keeps the holders already read, without the cross-check (D5)")
    fun failedWithHolders() {
        val reading = reading(listOf(licenseFile("LICENSE", "Copyright 2020 Acme")), failed = true)
        assertEquals(CopyrightNotice(NoticeOutcome.LICENSE_FILES, listOf("Copyright 2020 Acme")), NoticeDecider.decide(reading))
    }

    @Test
    @DisplayName("a failed read naming nobody is UNKNOWN, though the package was read: not proven to have no sources (D5)")
    fun failedWithoutHolders() {
        assertEquals(NoticeOutcome.UNKNOWN, NoticeDecider.decide(reading(listOf(licenseFile()), failed = true)).outcome)
    }

    @Test
    @DisplayName("a failed read is UNKNOWN even beside code that names nobody: NONE_IN_SOURCES needs every read")
    fun failedBesideCode() {
        assertEquals(NoticeOutcome.UNKNOWN, NoticeDecider.decide(reading(listOf(licenseFile()), tally(40), failed = true)).outcome)
    }

    @Test
    @DisplayName("the library's own NOTICE files are kept with a label too; one of copied code is not (D3)")
    fun noticeFiles() {
        val own = licenseFile("NOTICE", "Foo\nThis product includes software developed at Acme.")
        val reading = PackageReading(ArchiveContents(listOf(own, licenseFile("lib/x/NOTICE.md", "Bar"))), null)
        assertEquals(listOf(NoticeFile("NOTICE", own.text)), NoticeDecider.decide(reading).noticeFiles)
    }
}
