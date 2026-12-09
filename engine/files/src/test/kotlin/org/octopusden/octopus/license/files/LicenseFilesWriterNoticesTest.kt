package org.octopusden.octopus.license.files

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.octopusden.octopus.license.evaluation.model.AssessedLibrary
import org.octopusden.octopus.license.files.model.FileFolder
import org.octopusden.octopus.license.files.model.LicenseFiles
import org.octopusden.octopus.license.inventory.model.PackageId
import org.octopusden.octopus.license.notices.model.CopyrightNotice
import org.octopusden.octopus.license.notices.model.NoticeFile
import org.octopusden.octopus.license.notices.model.NoticeOutcome
import org.octopusden.octopus.license.policy.model.LicensePolicy
import javax.xml.parsers.DocumentBuilderFactory

/** Design, Decisions 12, 16 and 17: what the notices found change in a folder. */
class LicenseFilesWriterNoticesTest {
    private val writer = LicenseFilesWriter()
    private val isNumber = "pkg:npm/is-number@7.0.0"
    private val commonsIoNotice = "Apache Commons IO\nCopyright 2002-2021 The Apache Software Foundation\n"
    private val bsdText = "BSD 2-Clause License\n\n\${COPYRIGHT}\n\nRedistribution and use…\n"

    private fun registry(
        copyright: String? = "MIT",
        noticeFile: String? = "Apache-2.0",
    ) = policy(
        texts = "Apache-2.0=licenses/APACHE-2.0.txt\nMIT=licenses/MIT.txt\nBSD-2-Clause=licenses/BSD.txt\nGWT=$GWT_URL",
        copyright = copyright,
        noticeFile = noticeFile,
        files = mapOf("licenses/MIT.txt" to MIT_WITH_PLACEHOLDER, "licenses/BSD.txt" to bsdText),
    )

    private fun write(
        vararg libraries: AssessedLibrary,
        notices: Map<PackageId.Purl, CopyrightNotice>,
        policy: LicensePolicy = registry(),
        downloaded: Map<String, ByteArray> = emptyMap(),
    ): LicenseFiles = writer.write(assessment(libraries = libraries.toList()), policy, downloaded, notices)

    private fun FileFolder.text(name: String) = String(files.single { it.name == name }.content)

    private fun LicenseFiles.only() = folders.single()

    @Test
    @DisplayName("two MIT libraries: one MIT text, both named with their holders in its placeholder's place, the text once")
    fun oneTextForAll() {
        val files =
            write(
                lib(REACT, listOf("MIT")),
                lib(isNumber, listOf("MIT")),
                notices =
                    notices(
                        REACT to notice("Copyright (c) Meta Platforms, Inc."),
                        isNumber to notice("Copyright (c) 2014-present, Jon Schlinkert."),
                    ),
            )
        assertEquals(
            "MIT License\n\n" +
                "is-number (pkg:npm/is-number@7.0.0):\n" +
                "  Copyright (c) 2014-present, Jon Schlinkert.\n" +
                "react (pkg:npm/react@18.2.0):\n" +
                "  Copyright (c) Meta Platforms, Inc.\n" +
                "\nPermission is hereby granted, free of charge…\n",
            files.only().text("mit - mit.txt"),
        )
    }

    @Test
    @DisplayName("only the folder's libraries with that license and a notice are named, in the folder's order")
    fun whoIsNamed() {
        val files =
            write(
                lib(REACT, listOf("MIT")),
                lib(isNumber, listOf("MIT")),
                lib(COMMONS_IO, listOf("Apache-2.0")),
                notices = notices(REACT to notice("Copyright Meta"), COMMONS_IO to notice("Copyright ASF")),
            )
        assertEquals(
            "MIT License\n\nreact (pkg:npm/react@18.2.0):\n  Copyright Meta\n\nPermission is hereby granted, free of charge…\n",
            files.only().text("mit - mit.txt"),
        )
    }

    @Test
    @DisplayName("a dual-licensed library is named in each listed license's text")
    fun dual() {
        val files =
            write(
                lib(REACT, listOf("BSD-2-Clause", "MIT")),
                notices = notices(REACT to notice("Copyright Meta")),
                policy = registry("MIT\nBSD-2-Clause"),
            )
        listOf("bsd-2-clause - bsd.txt", "mit - mit.txt").forEach { name ->
            assertEquals(true, "react (pkg:npm/react@18.2.0):\n  Copyright Meta\n" in files.only().text(name), name)
        }
    }

    @Test
    @DisplayName("a license not on the copyright list keeps no placeholder and names nobody")
    fun notListed() {
        val files = write(lib(REACT, listOf("BSD-2-Clause")), notices = notices(REACT to notice("Copyright Meta")))
        assertEquals("BSD 2-Clause License\n\nRedistribution and use…\n", files.only().text("bsd-2-clause - bsd.txt"))
    }

    @Test
    @DisplayName("a listed license none of whose libraries was looked up keeps no placeholder and names nobody")
    fun nobodyLookedUp() {
        val files = write(lib(REACT, listOf("MIT")), notices = emptyMap())
        assertEquals("MIT License\n\nPermission is hereby granted, free of charge…\n", files.only().text("mit - mit.txt"))
    }

    @Test
    @DisplayName("licenses.xml names the text file in the folder, never the copyright file beside a downloaded text")
    fun xmlUrl() {
        val files =
            write(
                lib(REACT, listOf("MIT", "GWT")),
                notices = notices(REACT to notice("Copyright Meta")),
                policy = registry("MIT\nGWT"),
                downloaded = mapOf(GWT_URL to "terms".toByteArray()),
            )
        val content = files
            .only()
            .files
            .single { it.name == "licenses.xml" }
            .content
        val xml = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(content.inputStream())
        val urls = xml.getElementsByTagName("url").let { nodes -> (0 until nodes.length).map { nodes.item(it).textContent } }
        assertEquals(listOf("mit - mit.txt", "gwt - terms.html"), urls)
        assertEquals(
            listOf(
                "THIRD-PARTY.txt",
                "licenses.xml",
                "THIRD-PARTY-NOTICES.txt",
                "gwt - copyright.txt",
                "gwt - terms.html",
                "mit - mit.txt",
            ),
            files.only().files.map { it.name },
        )
    }

    @Test
    @DisplayName("THIRD-PARTY-NOTICES.txt: each library on the NOTICE list with its own NOTICE files, nobody else, byte for byte")
    fun noticeFiles() {
        val files =
            write(
                lib(COMMONS_IO),
                lib(SLF4J),
                lib(FOO_CORE),
                lib(REACT, listOf("MIT")),
                notices =
                    notices(
                        COMMONS_IO to notice("Copyright ASF", noticeFiles = listOf(NoticeFile("META-INF/NOTICE.txt", commonsIoNotice))),
                        SLF4J to notice("Copyright QOS.ch", noticeFiles = listOf(NoticeFile("META-INF/NOTICE", "SLF4J notice"))),
                        FOO_CORE to notice("Copyright Foo"),
                        REACT to notice("Copyright Meta", noticeFiles = listOf(NoticeFile("NOTICE", "React notice\n"))),
                    ),
            )
        val rule = "=".repeat(80)
        assertEquals(
            "\nNOTICE files of 2 third-party dependencies.\n" +
                "\n$rule\n" +
                "commons-io (commons-io:commons-io:2.11.0)\n" +
                "NOTICE (META-INF/NOTICE.txt):\n" +
                "Apache Commons IO\n" +
                "Copyright 2002-2021 The Apache Software Foundation\n" +
                "\n$rule\n" +
                "slf4j-api (org.slf4j:slf4j-api:1.7.36)\n" +
                "NOTICE (META-INF/NOTICE):\n" +
                "SLF4J notice\n",
            files.only().text("THIRD-PARTY-NOTICES.txt"),
        )
    }

    @Test
    @DisplayName("a folder with no NOTICE to ship says so in one line")
    fun noNoticeFiles() {
        val files = write(lib(COMMONS_IO), notices = notices(COMMONS_IO to notice("Copyright ASF")))
        assertEquals("No third-party dependency of this file has a NOTICE file to ship.\n", files.only().text("THIRD-PARTY-NOTICES.txt"))
    }

    @Test
    @DisplayName("a library whose package could not be read is named as not checked, never counted as having no NOTICE")
    fun uncheckedWithNoneShipped() {
        val files =
            write(
                lib(COMMONS_IO),
                lib(SLF4J),
                notices = notices(COMMONS_IO to notice(outcome = NoticeOutcome.UNKNOWN), SLF4J to notice("Copyright QOS.ch")),
            )
        val rule = "=".repeat(80)
        assertEquals(
            "\nNo NOTICE file in the third-party dependencies of this file that could be read.\n" +
                "\n$rule\n" +
                "Not checked for a NOTICE file, the package could not be read:\n" +
                "commons-io (commons-io:commons-io:2.11.0)\n",
            files.only().text("THIRD-PARTY-NOTICES.txt"),
        )
    }

    @Test
    @DisplayName("a library whose package was not read is not checked, though its sources named a holder")
    fun uncheckedWithHolders() {
        val files =
            write(
                lib(COMMONS_IO),
                notices = notices(COMMONS_IO to notice("Copyright ASF", outcome = NoticeOutcome.SOURCE_HEADERS, packageRead = false)),
            )
        assertTrue(files.only().text("THIRD-PARTY-NOTICES.txt").endsWith("could not be read:\ncommons-io (commons-io:commons-io:2.11.0)\n"))
    }

    @Test
    @DisplayName("a library whose package was read but sources failed is checked: no NOTICE means none")
    fun checkedThoughUnknown() {
        val files = write(lib(COMMONS_IO), notices = notices(COMMONS_IO to notice(outcome = NoticeOutcome.UNKNOWN, packageRead = true)))
        assertEquals("No third-party dependency of this file has a NOTICE file to ship.\n", files.only().text("THIRD-PARTY-NOTICES.txt"))
    }

    @Test
    @DisplayName("the libraries not checked follow the NOTICE sections")
    fun uncheckedAfterShipped() {
        val files =
            write(
                lib(COMMONS_IO),
                lib(SLF4J),
                notices =
                    notices(
                        COMMONS_IO to notice(outcome = NoticeOutcome.UNKNOWN),
                        SLF4J to notice("Copyright QOS.ch", noticeFiles = listOf(NoticeFile("META-INF/NOTICE", "SLF4J notice"))),
                    ),
            )
        val rule = "=".repeat(80)
        assertEquals(
            "\nNOTICE files of 1 third-party dependencies.\n" +
                "\n$rule\n" +
                "slf4j-api (org.slf4j:slf4j-api:1.7.36)\n" +
                "NOTICE (META-INF/NOTICE):\n" +
                "SLF4J notice\n" +
                "\n$rule\n" +
                "Not checked for a NOTICE file, the package could not be read:\n" +
                "commons-io (commons-io:commons-io:2.11.0)\n",
            files.only().text("THIRD-PARTY-NOTICES.txt"),
        )
    }

    @Test
    @DisplayName("no NOTICE list in the registry: no THIRD-PARTY-NOTICES.txt at all")
    fun noNoticeList() {
        val files = write(lib(COMMONS_IO), notices = notices(COMMONS_IO to notice("Copyright ASF")), policy = registry(noticeFile = null))
        assertFalse(files.only().files.any { it.name == "THIRD-PARTY-NOTICES.txt" })
    }

    @Test
    @DisplayName("THIRD-PARTY.txt is the same, byte for byte, with notices and without")
    fun thirdPartyUnchanged() {
        val libraries = arrayOf(lib(COMMONS_IO), lib(REACT, listOf("MIT")))
        val with = write(*libraries, notices = notices(REACT to notice("Copyright Meta"), COMMONS_IO to notice("Copyright ASF")))
        val without = write(*libraries, notices = emptyMap())
        assertArrayEquals(
            without
                .only()
                .files
                .single { it.name == "THIRD-PARTY.txt" }
                .content,
            with
                .only()
                .files
                .single { it.name == "THIRD-PARTY.txt" }
                .content,
        )
    }
}
