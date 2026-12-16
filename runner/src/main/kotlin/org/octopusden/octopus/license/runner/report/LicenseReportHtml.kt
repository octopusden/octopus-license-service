package org.octopusden.octopus.license.runner.report

import org.octopusden.octopus.license.core.dto.LicenseReport
import org.octopusden.octopus.license.core.dto.LicenseReportMode
import org.octopusden.octopus.license.core.dto.LicenseReportStatus
import org.octopusden.octopus.license.core.dto.LicenseReportSummary
import org.octopusden.octopus.license.core.dto.Trust

/**
 * One self-contained page for a person to read a license report: no script, nothing loaded from
 * elsewhere, every value escaped. Libraries per file carry no verdict: `licenses.xml` has none, and
 * the violations section names the files instead (publish design, D6).
 */
internal object LicenseReportHtml {
    private const val FILES_COLUMN = "In files"

    fun render(
        report: LicenseReport,
        files: List<FileLibraries>,
    ): String =
        buildString {
            val title = "Third-party licenses: ${report.component} ${report.version}"
            append("<!DOCTYPE html><html><head><meta charset=\"utf-8\">")
            append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\"><title>${esc(title)}</title>")
            append("<style>$LICENSE_REPORT_STYLE</style></head><body><div class=\"container\">")
            append("<div class=\"header\"><h1>${esc(title)}</h1></div><div class=\"content\">")
            val banner = if (report.status == LicenseReportStatus.FAILED) "error" else "info"
            append("<div class=\"$banner\">Status: <strong>${report.status}</strong>, mode: ${report.mode}")
            when (report.status) {
                LicenseReportStatus.EXCLUDED -> append("<br>Not checked: ${esc(report.exclusionReason.orEmpty())}")
                LicenseReportStatus.FAILED -> append("<br>The report failed: ${esc(report.error.orEmpty())}")
                else -> Unit
            }
            append("</div>")
            if (report.status == LicenseReportStatus.DONE) report.summary?.let { summary(it, report.mode, files) }
            append("</div></div></body></html>")
        }

    private fun StringBuilder.summary(
        summary: LicenseReportSummary,
        mode: LicenseReportMode,
        files: List<FileLibraries>,
    ) {
        trust(summary.trust)
        section("Third-party libraries") {
            table(
                listOf("Verdict", "Libraries"),
                summary.libraryCounts.map { (verdict, count) -> listOf(status(verdict), text(count.toString())) },
            )
        }
        findings(summary)
        section("Released files") {
            table(
                listOf("File", "Kind", "In the distribution", "License folder"),
                summary.releasedFiles.map { texts(it.entry, it.kind, yes(it.declared), it.folder ?: "none") },
            )
        }
        if (mode == LicenseReportMode.FULL && files.isNotEmpty()) libraries(files)
        val inputs = summary.inputs
        append("<p class=\"note\">Generated ${esc(inputs.generatedAt.toString())} by license service ${esc(inputs.serviceVersion)}, ")
        append("license registry ${esc(inputs.licenseRegistryCommit ?: "unknown")}.</p>")
    }

    private fun StringBuilder.trust(trust: Trust) {
        append("<div class=\"section\"><h2 class=\"section-title\">Trust: ")
        append("<span class=\"badge ${style(trust.level)}\">${trust.level}</span></h2>")
        table(
            listOf("Reason", "Level", "About", "What it means", "How to fix"),
            trust.reasons.map { listOf(text(it.title), status(it.level)) + texts(it.detail, it.meaning, it.fix) },
        )
        table(
            listOf("Released file", "Trust", "Reasons"),
            trust.files.map { listOf(text(it.file), status(it.level), text(it.reasons.joinToString(", "))) },
        )
        append("</div>")
    }

    private fun StringBuilder.findings(summary: LicenseReportSummary) {
        section("Not allowed, unknown and unidentified") {
            tableOrNone(
                listOf("Library", "Verdict", "Licenses", FILES_COLUMN, "Preliminary"),
                summary.violations.map {
                    listOf(text(it.library), status(it.verdict)) +
                        texts(it.licenses.joinToString(", "), it.files.joinToString(", "), yes(it.preliminary))
                },
            )
        }
        section("Sources that disagree") {
            tableOrNone(
                listOf("Library", "Verdict used", "By source", FILES_COLUMN),
                summary.licenseDisagreements.map {
                    val bySource = it.bySource.entries.joinToString("; ") { (source, names) -> "$source: ${names.joinToString(", ")}" }
                    listOf(text(it.library), status(it.verdict)) + texts(bySource, it.files.joinToString(", "))
                },
            )
        }
        section("Allowed by an exception") {
            tableOrNone(
                listOf("Library", "Licenses", "Why", FILES_COLUMN),
                summary.exceptions.map { texts(it.library, it.licenses.joinToString(", "), it.reason, it.files.joinToString(", ")) },
            )
        }
        section("License texts missing from the files") {
            tableOrNone(
                listOf("License", "Why", "URL"),
                summary.missingLicenseTexts.map { texts(it.license, it.reason, it.url.orEmpty()) },
            )
        }
    }

    private fun StringBuilder.libraries(files: List<FileLibraries>) {
        val open = if (files.size == 1) " open" else ""
        section("Libraries in each released file") {
            files.forEach { file ->
                append("<details$open><summary>${esc(file.file)} (${file.libraries.size})</summary>")
                tableOrNone(
                    listOf("Library", "Licenses"),
                    file.libraries.map { library ->
                        texts(
                            listOfNotNull(library.groupId, library.artifactId, library.version).joinToString(":"),
                            library.licenses.joinToString(", ").ifEmpty { "none found" },
                        )
                    },
                )
                append("</details>")
            }
        }
    }

    private fun yes(value: Boolean) = if (value) "yes" else "no"
}
