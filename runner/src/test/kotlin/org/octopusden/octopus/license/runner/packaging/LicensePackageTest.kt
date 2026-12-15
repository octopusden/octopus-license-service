package org.octopusden.octopus.license.runner.packaging

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.octopusden.octopus.license.core.dto.ReleasedFileSummary
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class LicensePackageTest {
    private val html = "<html>report</html>".toByteArray()

    // The design's worked example, as the service zips it.
    private val serviceZip =
        zip(
            "NOT-CHECKED.txt" to "acme-docs: not found",
            "acme-server-2.4.0.zip/THIRD-PARTY.txt" to "server libs",
            "acme-server-2.4.0.zip/licenses.xml" to "<licenseSummary/>",
            "acme-server-2.4.0-linux.tar.gz/THIRD-PARTY.txt" to "linux libs",
            "octopusden_acme-api_2.4.0/THIRD-PARTY.txt" to "api libs",
            "acme-tools-2.4.0.jar/THIRD-PARTY.txt" to "tools libs",
            "Builder-2.4.0.exe/THIRD-PARTY.txt" to "builder libs",
        )
    private val releasedFiles =
        listOf(
            released("com.example.acme:acme-server:zip", "MAVEN", "acme-server-2.4.0.zip"),
            released("com.example.acme:acme-server:tar.gz:linux", "MAVEN", "acme-server-2.4.0-linux.tar.gz"),
            released("octopusden/acme-api:2.4.0", "DOCKER", "octopusden_acme-api_2.4.0"),
            released("com.example.acme:acme-tools:jar", "MAVEN", "acme-tools-2.4.0.jar", declared = false),
            released("file:///share/acme/Builder-2.4.0.exe", "FILE_SHARE", "Builder-2.4.0.exe"),
        )

    @Test
    @DisplayName(
        "the HTML and NOT-CHECKED.txt lead the zip; a folder becomes a zip named after its DMS name, else other/<folder>.zip",
    )
    fun layout() {
        val packaged = LicensePackage.build(serviceZip, VERSION, releasedFiles, html)

        assertEquals(
            listOf(
                "license-report.html",
                "NOT-CHECKED.txt",
                "acme-server-2.4.0-licenses-zip.zip",
                "acme-server-2.4.0-licenses-tar_gz-linux.zip",
                "acme-api-2.4.0-licenses-docker.zip",
                "other/acme-tools-2.4.0.jar.zip",
                "other/Builder-2.4.0.exe.zip",
            ),
            entries(packaged.zip).map { it.first },
        )
        assertArrayEquals(html, entries(packaged.zip).first().second)
    }

    @Test
    @DisplayName("an inner zip holds its folder's files at its root, in the service's order, and no HTML")
    fun innerZip() {
        val server = LicensePackage.build(serviceZip, VERSION, releasedFiles, html).innerZips.first()

        assertEquals("com.example.acme:acme-server:zip", server.entry)
        assertEquals(DmsName("acme-server", "licenses-zip"), server.dmsName)
        assertEquals(
            listOf("THIRD-PARTY.txt" to "server libs", "licenses.xml" to "<licenseSummary/>"),
            entries(server.bytes).map { (name, bytes) -> name to String(bytes) },
        )
    }

    @Test
    @DisplayName("a file with no DMS name keeps its folder name and has no DMS name")
    fun fileShare() {
        val builder = LicensePackage.build(serviceZip, VERSION, releasedFiles, html).innerZips.last()

        assertEquals("other/Builder-2.4.0.exe.zip", builder.name)
        assertEquals(null, builder.dmsName)
    }

    @Test
    @DisplayName("D5: the same folder content gives the same inner zip bytes, whatever the time between the calls")
    fun reproducible() {
        val first = LicensePackage.build(serviceZip, VERSION, releasedFiles, html).innerZips.map { it.bytes }
        Thread.sleep(SECOND_AND_A_BIT)
        val second = LicensePackage.build(serviceZip, VERSION, releasedFiles, "<html>other</html>".toByteArray()).innerZips.map { it.bytes }

        assertEquals(first.size, second.size)
        first.zip(second).forEach { (a, b) -> assertArrayEquals(a, b) }
    }

    @Test
    @DisplayName("a service zip with no folder gives the HTML and NOT-CHECKED.txt only")
    fun noFolder() {
        val packaged = LicensePackage.build(zip("NOT-CHECKED.txt" to "all missing"), VERSION, emptyList(), html)

        assertEquals(listOf("license-report.html", "NOT-CHECKED.txt"), entries(packaged.zip).map { it.first })
        assertEquals(emptyList<InnerZip>(), packaged.innerZips)
    }

    @Test
    @DisplayName("two DMS names that give the same file name at this version: both get no DMS name, others keep theirs")
    fun fileNameClash() {
        val files =
            listOf(
                released("g:app:zip:1-licenses-zip", "MAVEN", "a"),
                released("g:app-1-licenses-zip:zip", "MAVEN", "b"),
                released("g:other:zip", "MAVEN", "c"),
            )
        val service = zip("a/licenses.xml" to "a", "b/licenses.xml" to "b", "c/licenses.xml" to "c")

        val packaged = LicensePackage.build(service, "1", files, html)

        assertEquals(listOf("other/a.zip", "other/b.zip", "other-1-licenses-zip.zip"), packaged.innerZips.map { it.name })
        assertEquals(listOf(null, null, DmsName("other", "licenses-zip")), packaged.innerZips.map { it.dmsName })
    }

    @Test
    @DisplayName("a zip with no DMS name whose folder name equals a DMS file name: both are kept, the other one under other/")
    fun fallbackEqualsDmsFileName() {
        val files =
            listOf(
                released("g:app:zip:linux_1", "MAVEN", "app-1-linux_1.zip"),
                released("app-1-licenses-zip-linux:1", "DOCKER", "app-1-licenses-zip-linux_1", declared = false),
                released("g:other:zip", "MAVEN", "other-1.zip"),
            )
        val service =
            zip(
                "app-1-linux_1.zip/licenses.xml" to "a",
                "app-1-licenses-zip-linux_1/licenses.xml" to "b",
                "other-1.zip/licenses.xml" to "c",
            )

        val packaged = LicensePackage.build(service, "1", files, html)

        assertEquals(
            listOf("app-1-licenses-zip-linux_1.zip", "other/app-1-licenses-zip-linux_1.zip", "other-1-licenses-zip.zip"),
            packaged.innerZips.map { it.name },
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["../evil.txt", "/etc/passwd", "folder/../../evil.txt", "folder\\..\\evil.txt"])
    @DisplayName("an entry that leaves the zip is refused")
    fun unsafeEntry(name: String) {
        assertThrows<IllegalArgumentException> { LicensePackage.build(zip(name to "x"), VERSION, emptyList(), html) }
    }

    private fun released(
        entry: String,
        kind: String,
        folder: String,
        declared: Boolean = true,
    ) = ReleasedFileSummary(entry, kind, declared, folder)

    private fun zip(vararg files: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            files.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun entries(zip: ByteArray): List<Pair<String, ByteArray>> =
        ZipInputStream(ByteArrayInputStream(zip)).use { input ->
            generateSequence { input.nextEntry }.map { it.name to input.readAllBytes() }.toList()
        }

    private companion object {
        const val VERSION = "2.4.0"
        const val SECOND_AND_A_BIT = 2_100L
    }
}
