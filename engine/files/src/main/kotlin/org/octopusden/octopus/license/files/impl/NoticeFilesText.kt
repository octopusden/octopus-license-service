package org.octopusden.octopus.license.files.impl

import org.octopusden.octopus.license.evaluation.model.AssessedLibrary
import org.octopusden.octopus.license.notices.model.CopyrightNotice
import org.octopusden.octopus.license.notices.model.NoticeOutcome

/**
 * `THIRD-PARTY-NOTICES.txt`: each library's own `NOTICE` files, verbatim, one section each, then the
 * libraries whose package could not be read, so none reads as having no `NOTICE` (design, Decision 12).
 */
internal object NoticeFilesText {
    const val FILE_NAME = "THIRD-PARTY-NOTICES.txt"
    private val RULE = "=".repeat(80)

    private fun String.ensureLineEnd() = if (endsWith("\n")) this else "$this\n"

    /** @param libraries those whose `NOTICE` files ship, in the folder's order. */
    fun render(libraries: List<Pair<AssessedLibrary, CopyrightNotice>>): String {
        val shipped = libraries.filter { (_, notice) -> notice.noticeFiles.isNotEmpty() }
        val unchecked = libraries.filter { (_, notice) -> notice.noticeFiles.isEmpty() && notice.outcome == NoticeOutcome.UNKNOWN }
        if (shipped.isEmpty() && unchecked.isEmpty()) return "No third-party dependency of this file has a NOTICE file to ship.\n"
        val heading =
            if (shipped.isEmpty()) {
                "No NOTICE file in the third-party dependencies of this file that could be read."
            } else {
                "NOTICE files of ${shipped.size} third-party dependencies."
            }
        return "\n$heading\n" +
            shipped.joinToString("") { (library, notice) ->
                "\n$RULE\n${NoticeLine.nameAndId(library.library.id)}\n" +
                    notice.noticeFiles.joinToString("") { "NOTICE (${it.path}):\n" + it.text.ensureLineEnd() }
            } +
            if (unchecked.isEmpty()) {
                ""
            } else {
                "\n$RULE\nNot checked for a NOTICE file, the package could not be read:\n" +
                    unchecked.joinToString("") { (library, _) -> NoticeLine.nameAndId(library.library.id) + "\n" }
            }
    }
}
