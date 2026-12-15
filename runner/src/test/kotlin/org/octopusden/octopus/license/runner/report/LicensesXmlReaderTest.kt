package org.octopusden.octopus.license.runner.report

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class LicensesXmlReaderTest {
    @Test
    @DisplayName("reads each library's group, artifact, version and license names, from a service's licenses.xml")
    fun reads() {
        val xml = requireNotNull(javaClass.getResourceAsStream("/licenses.xml")).use { it.readAllBytes() }

        assertEquals(
            listOf(
                ListedLibrary("generic", "mavenEcjBootstrapAgent.jar", null, emptyList()),
                ListedLibrary("at.yawk.lz4", "lz4-java", "1.10.4", listOf("Apache-2.0")),
                ListedLibrary("at.yawk.lz4", "lz4-java", "1.11.4", listOf("Apache-2.0")),
                ListedLibrary("ch.qos.logback", "logback-classic", "1.5.19", listOf("EPL-1.0", "EPL-2.0", "LGPL-2.1")),
            ),
            LicensesXmlReader.read(xml),
        )
    }

    @Test
    @DisplayName("a document with a DTD is refused, so no external entity is ever read")
    fun refusesDtd() {
        val xml =
            """
            <?xml version="1.0"?>
            <!DOCTYPE licenseSummary [<!ENTITY secret SYSTEM "file:///etc/passwd">]>
            <licenseSummary><dependencies><dependency><groupId>&secret;</groupId><artifactId>a</artifactId>
            <licenses/></dependency></dependencies></licenseSummary>
            """.trimIndent().toByteArray()

        assertThrows<IllegalArgumentException> { LicensesXmlReader.read(xml) }
    }
}
