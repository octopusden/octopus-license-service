package org.octopusden.octopus.license.runner.report

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.octopusden.octopus.license.core.dto.ExceptedLibrary
import org.octopusden.octopus.license.core.dto.FileTrust
import org.octopusden.octopus.license.core.dto.GenerationInputs
import org.octopusden.octopus.license.core.dto.LicenseDisagreement
import org.octopusden.octopus.license.core.dto.LicenseReport
import org.octopusden.octopus.license.core.dto.LicenseReportMode
import org.octopusden.octopus.license.core.dto.LicenseReportStatus
import org.octopusden.octopus.license.core.dto.LicenseReportSummary
import org.octopusden.octopus.license.core.dto.MissingLicenseText
import org.octopusden.octopus.license.core.dto.ReleasedFileSummary
import org.octopusden.octopus.license.core.dto.Trust
import org.octopusden.octopus.license.core.dto.TrustLevel
import org.octopusden.octopus.license.core.dto.TrustReason
import org.octopusden.octopus.license.core.dto.Verdict
import org.octopusden.octopus.license.core.dto.Violation
import java.time.Instant

class LicenseReportHtmlTest {
    private val summary =
        LicenseReportSummary(
            inputs = GenerationInputs("a1b2c3d", Instant.parse("2026-12-15T10:00:00Z"), "1.4.0"),
            trust =
                Trust(
                    TrustLevel.LOW,
                    listOf(
                        TrustReason("BUILD_LIST_ONLY", TrustLevel.LOW, "Only the build's list", "for: acme-tools.jar", "meaning", "fix"),
                    ),
                    listOf(FileTrust(SERVER, TrustLevel.HIGH, emptyList())),
                ),
            libraryCounts = mapOf(Verdict.ALLOWED to 12, Verdict.NOT_ALLOWED to 1, Verdict.UNKNOWN to 2, Verdict.UNIDENTIFIED to 0),
            violations = listOf(Violation("pkg:maven/org.example/gpl-lib@1.0", Verdict.NOT_ALLOWED, listOf("GPL-3.0"), listOf(SERVER))),
            missingLicenseTexts = listOf(MissingLicenseText("Vendor-EULA", "NO_REGISTRY_ENTRY")),
            licenseDisagreements =
                listOf(
                    LicenseDisagreement(
                        "pkg:npm/left-pad@1.3.0",
                        Verdict.ALLOWED,
                        mapOf("BINARY_SCAN" to listOf("GPL-3.0"), "SBOM" to listOf("MIT")),
                        listOf(SERVER),
                    ),
                ),
            exceptions = listOf(
                ExceptedLibrary("pkg:maven/org.example/excepted@2.0", listOf("CDDL-1.0"), "approved for acme", listOf(SERVER)),
            ),
            releasedFiles = listOf(ReleasedFileSummary(SERVER, "MAVEN", true, "acme-server-2.4.0.zip")),
        )
    private val done = LicenseReport("r1", "acme", "2.4.0", LicenseReportStatus.DONE, LicenseReportMode.FULL, summary)
    private val serverLibraries =
        FileLibraries(SERVER, listOf(ListedLibrary("ch.qos.logback", "logback-classic", "1.5.19", listOf("EPL-1.0", "LGPL-2.1"))))

    @Test
    @DisplayName("a DONE FULL report shows trust, counts, violations, disagreements, exceptions, missing texts and each file's libraries")
    fun full() {
        val page = LicenseReportHtml.render(done, listOf(serverLibraries))

        listOf(
            "acme 2.4.0",
            "LOW",
            "Only the build&#39;s list",
            "for: acme-tools.jar",
            "pkg:maven/org.example/gpl-lib@1.0",
            "GPL-3.0",
            "pkg:npm/left-pad@1.3.0",
            "pkg:maven/org.example/excepted@2.0",
            "approved for acme",
            "Vendor-EULA",
            SERVER,
            "ch.qos.logback:logback-classic:1.5.19",
            "EPL-1.0, LGPL-2.1",
            "a1b2c3d",
            "2026-12-15T10:00:00Z",
        ).forEach { assertTrue(it in page, "page should show $it") }
    }

    @Test
    @DisplayName("a DONE CHECK report shows the summary and no per-file library tables")
    fun check() {
        val page = LicenseReportHtml.render(done.copy(mode = LicenseReportMode.CHECK), emptyList())

        assertTrue("pkg:maven/org.example/gpl-lib@1.0" in page)
        assertFalse("Libraries in" in page)
    }

    @Test
    @DisplayName("an EXCLUDED report shows the reason, a FAILED one the error")
    fun notDone() {
        val excluded = LicenseReport("r1", "acme", "2.4.0", LicenseReportStatus.EXCLUDED, exclusionReason = "Built with WHISKEY")
        val failed = LicenseReport("r1", "acme", "2.4.0", LicenseReportStatus.FAILED, error = "Xray did not answer")

        assertTrue("Built with WHISKEY" in LicenseReportHtml.render(excluded, emptyList()))
        assertTrue("Xray did not answer" in LicenseReportHtml.render(failed, emptyList()))
    }

    @Test
    @DisplayName("every value is escaped: markup in a library or license name stays text")
    fun escaped() {
        val hostile =
            FileLibraries(
                "<b>file</b>",
                listOf(ListedLibrary("g", "<script>alert(1)</script>", null, listOf("<img src=x onerror=alert(1)>"))),
            )

        val page = LicenseReportHtml.render(done, listOf(hostile))

        assertTrue("&lt;script&gt;alert(1)&lt;/script&gt;" in page)
        assertFalse("<script" in page)
        assertFalse("<img" in page)
        assertFalse("<b>file" in page)
    }

    @Test
    @DisplayName("the page loads nothing: no script and no link to another file")
    fun selfContained() {
        val page = LicenseReportHtml.render(done, listOf(serverLibraries))

        assertFalse("<script" in page)
        assertFalse(" src=" in page)
        assertFalse(" href=" in page)
    }

    @Test
    @DisplayName("trust levels and verdicts are coloured by severity")
    fun severity() {
        val libraryCounts = Verdict.entries.associateWith { 1 }
        val files = TrustLevel.entries.map { FileTrust("file-$it", it, emptyList()) }
        val page =
            LicenseReportHtml.render(
                done.copy(summary = summary.copy(libraryCounts = libraryCounts, trust = Trust(TrustLevel.MEDIUM, emptyList(), files))),
                emptyList(),
            )

        assertTrue("<span class=\"badge status-warning\">MEDIUM</span>" in page)
        mapOf(
            "HIGH" to "success",
            "MEDIUM" to "warning",
            "LOW" to "error",
            "NONE" to "error",
            "ALLOWED" to "success",
            "NOT_ALLOWED" to "error",
            "UNKNOWN" to "warning",
            "UNIDENTIFIED" to "warning",
        ).forEach { (value, severity) ->
            assertTrue("<td class=\"status-$severity\">$value</td>" in page, "$value should be $severity")
        }
    }

    @Test
    @DisplayName("a file's library list shows its count, and starts open only when it is the only one")
    fun expansion() {
        val client = FileLibraries("acme-client.jar", serverLibraries.libraries + serverLibraries.libraries)

        val single = LicenseReportHtml.render(done, listOf(serverLibraries))
        val several = LicenseReportHtml.render(done, listOf(serverLibraries, client))

        assertTrue("<details open><summary>$SERVER (1)</summary>" in single)
        assertTrue("<details><summary>$SERVER (1)</summary>" in several)
        assertTrue("<details><summary>acme-client.jar (2)</summary>" in several)
    }

    private companion object {
        const val SERVER = "com.example.acme:acme-server:zip"
    }
}
