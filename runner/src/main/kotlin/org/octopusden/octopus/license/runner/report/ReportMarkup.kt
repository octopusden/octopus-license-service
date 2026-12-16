package org.octopusden.octopus.license.runner.report

import org.octopusden.octopus.license.core.dto.TrustLevel
import org.octopusden.octopus.license.core.dto.Verdict

private const val SUCCESS = "status-success"
private const val WARNING = "status-warning"
private const val ERROR = "status-error"

/** A table cell; [value] is escaped when the table is written. */
internal class Cell(
    val value: String,
    val style: String? = null,
)

internal fun StringBuilder.section(
    title: String,
    body: StringBuilder.() -> Unit,
) {
    append("<div class=\"section\"><h2 class=\"section-title\">${esc(title)}</h2>")
    body()
    append("</div>")
}

internal fun StringBuilder.tableOrNone(
    headers: List<String>,
    rows: List<List<Cell>>,
) {
    if (rows.isEmpty()) append("<p class=\"note\">None.</p>") else table(headers, rows)
}

internal fun StringBuilder.table(
    headers: List<String>,
    rows: List<List<Cell>>,
) {
    if (rows.isEmpty()) return
    append("<table><thead><tr>")
    headers.forEach { append("<th>${esc(it)}</th>") }
    append("</tr></thead><tbody>")
    rows.forEach { row ->
        append("<tr>")
        row.forEach { cell ->
            val style = cell.style?.let { " class=\"$it\"" }.orEmpty()
            append("<td$style>${esc(cell.value)}</td>")
        }
        append("</tr>")
    }
    append("</tbody></table>")
}

internal fun text(value: String) = Cell(value)

internal fun texts(vararg values: String) = values.map { Cell(it) }

internal fun status(level: TrustLevel) = Cell(level.name, style(level))

internal fun status(verdict: Verdict) =
    Cell(
        verdict.name,
        when (verdict) {
            Verdict.ALLOWED -> SUCCESS
            Verdict.NOT_ALLOWED -> ERROR
            Verdict.UNKNOWN, Verdict.UNIDENTIFIED -> WARNING
        },
    )

internal fun style(level: TrustLevel) =
    when (level) {
        TrustLevel.HIGH -> SUCCESS
        TrustLevel.MEDIUM -> WARNING
        TrustLevel.LOW, TrustLevel.NONE -> ERROR
    }

internal fun esc(value: String) =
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
