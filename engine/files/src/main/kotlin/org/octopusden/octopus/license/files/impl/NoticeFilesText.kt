package org.octopusden.octopus.license.files.impl

import org.octopusden.octopus.license.evaluation.model.AssessedLibrary
import org.octopusden.octopus.license.notices.model.CopyrightNotice

/** `THIRD-PARTY-NOTICES.txt`: each library's own `NOTICE` files, verbatim, one section each (design, Decision 12). */
internal object NoticeFilesText {
    const val FILE_NAME = "THIRD-PARTY-NOTICES.txt"
    private val RULE = "=".repeat(80)

    private fun String.ensureLineEnd() = if (endsWith("\n")) this else "$this\n"

    /** @param libraries those whose `NOTICE` files ship, in the folder's order. */
    fun render(libraries: List<Pair<AssessedLibrary, CopyrightNotice>>): String {
        val shipped = libraries.filter { (_, notice) -> notice.noticeFiles.isNotEmpty() }
        if (shipped.isEmpty()) return "No third-party dependency of this file has a NOTICE file to ship.\n"
        return "\nNOTICE files of ${shipped.size} third-party dependencies.\n" +
            shipped.joinToString("") { (library, notice) ->
                "\n$RULE\n${NoticeLine.nameAndId(library.library.id)}\n" +
                    notice.noticeFiles.joinToString("") { "NOTICE (${it.path}):\n" + it.text.ensureLineEnd() }
            }
    }
}
