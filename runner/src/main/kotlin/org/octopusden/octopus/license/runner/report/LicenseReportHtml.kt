package org.octopusden.octopus.license.runner.report

import org.octopusden.octopus.license.core.dto.LicenseReport
import org.octopusden.octopus.license.core.dto.LicenseReportMode
import org.octopusden.octopus.license.core.dto.LicenseReportStatus
import org.octopusden.octopus.license.core.dto.LicenseReportSummary

/**
 * One self-contained page for a person to read a license report: no script, nothing loaded from
 * elsewhere, every value escaped. Libraries per file carry no verdict: `licenses.xml` has none, and
 * the violations section names the files instead (publish design, D6).
 */
internal object LicenseReportHtml {
    private const val FILES_COLUMN = "In files"
    private const val STYLE =
        "body{font-family:sans-serif;margin:2em;color:#222}table{border-collapse:collapse;margin:.5em 0 1.5em}" +
            "th,td{border:1px solid #ccc;padding:4px 8px;text-align:left;vertical-align:top}th{background:#f3f3f3}" +
            ".HIGH{color:#1a7f37}.MEDIUM{color:#9a6700}.LOW,.NONE{color:#cf222e}"

    fun render(
        report: LicenseReport,
        files: List<FileLibraries>,
    ): String =
        buildString {
            val title = "Third-party licenses: ${report.component} ${report.version}"
            append("<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>${esc(title)}</title>")
            append("<style>$STYLE</style></head><body><h1>${esc(title)}</h1>")
            append("<p>Status: <b>${report.status}</b>, mode: ${report.mode}</p>")
            when (report.status) {
                LicenseReportStatus.EXCLUDED -> append("<p>Not checked: ${esc(report.exclusionReason.orEmpty())}</p>")
                LicenseReportStatus.FAILED -> append("<p>The report failed: ${esc(report.error.orEmpty())}</p>")
                else -> report.summary?.let { summary(it, report.mode, files) }
            }
            append("</body></html>")
        }

    private fun StringBuilder.summary(
        summary: LicenseReportSummary,
        mode: LicenseReportMode,
        files: List<FileLibraries>,
    ) {
        val trust = summary.trust
        append("<h2>Trust: <span class=\"${trust.level}\">${trust.level}</span></h2>")
        table(
            listOf("Reason", "Level", "About", "What it means", "How to fix"),
            trust.reasons.map {
                listOf(it.title, it.level.name, it.detail, it.meaning, it.fix)
            },
        )
        table(
            listOf("Released file", "Trust", "Reasons"),
            trust.files.map { listOf(it.file, it.level.name, it.reasons.joinToString(", ")) },
        )

        append("<h2>Third-party libraries</h2>")
        table(listOf("Verdict", "Libraries"), summary.libraryCounts.map { (verdict, count) -> listOf(verdict.name, count.toString()) })

        section("Not allowed, unknown and unidentified", summary.violations.isEmpty())
        table(
            listOf("Library", "Verdict", "Licenses", FILES_COLUMN, "Preliminary"),
            summary.violations.map {
                listOf(it.library, it.verdict.name, it.licenses.joinToString(", "), it.files.joinToString(", "), yes(it.preliminary))
            },
        )
        section("Sources that disagree", summary.licenseDisagreements.isEmpty())
        table(
            listOf("Library", "Verdict used", "By source", FILES_COLUMN),
            summary.licenseDisagreements.map { disagreement ->
                listOf(
                    disagreement.library,
                    disagreement.verdict.name,
                    disagreement.bySource.entries.joinToString("; ") { (source, names) -> "$source: ${names.joinToString(", ")}" },
                    disagreement.files.joinToString(", "),
                )
            },
        )
        section("Allowed by an exception", summary.exceptions.isEmpty())
        table(
            listOf("Library", "Licenses", "Why", FILES_COLUMN),
            summary.exceptions.map { listOf(it.library, it.licenses.joinToString(", "), it.reason, it.files.joinToString(", ")) },
        )
        section("License texts missing from the files", summary.missingLicenseTexts.isEmpty())
        table(listOf("License", "Why", "URL"), summary.missingLicenseTexts.map { listOf(it.license, it.reason, it.url.orEmpty()) })

        append("<h2>Released files</h2>")
        table(
            listOf("File", "Kind", "In the distribution", "License folder"),
            summary.releasedFiles.map { listOf(it.entry, it.kind, yes(it.declared), it.folder ?: "none") },
        )
        if (mode == LicenseReportMode.FULL) {
            files.forEach { file ->
                append("<h2>Libraries in ${esc(file.file)}</h2>")
                table(
                    listOf("Library", "Licenses"),
                    file.libraries.map { library ->
                        listOf(
                            listOfNotNull(library.groupId, library.artifactId, library.version).joinToString(":"),
                            library.licenses.joinToString(", ").ifEmpty { "none found" },
                        )
                    },
                )
            }
        }
        val inputs = summary.inputs
        append("<p>Generated ${esc(inputs.generatedAt.toString())} by license service ${esc(inputs.serviceVersion)}, ")
        append("license registry ${esc(inputs.licenseRegistryCommit ?: "unknown")}.</p>")
    }

    private fun StringBuilder.section(
        title: String,
        empty: Boolean,
    ) {
        append("<h2>${esc(title)}</h2>")
        if (empty) append("<p>None.</p>")
    }

    private fun StringBuilder.table(
        headers: List<String>,
        rows: List<List<String>>,
    ) {
        if (rows.isEmpty()) return
        append("<table><tr>")
        headers.forEach { append("<th>${esc(it)}</th>") }
        append("</tr>")
        rows.forEach { row ->
            append("<tr>")
            row.forEach { append("<td>${esc(it)}</td>") }
            append("</tr>")
        }
        append("</table>")
    }

    private fun yes(value: Boolean) = if (value) "yes" else "no"

    private fun esc(value: String) =
        buildString(value.length) {
            value.forEach { char ->
                when (char) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    '\'' -> append("&#39;")
                    else -> append(char)
                }
            }
        }
}
