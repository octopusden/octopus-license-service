package org.octopusden.octopus.license.files.impl

import org.octopusden.octopus.license.evaluation.model.AssessedLibrary
import org.octopusden.octopus.license.notices.model.CopyrightNotice
import org.octopusden.octopus.license.notices.model.NoticeOutcome

/** The copyright holders of a license's libraries in one folder, as the license text carries them (design, Decision 16). */
internal object HoldersBlock {
    private const val INDENT = "  "

    /** No trailing line break: the block takes the place of a line, whose break stays. */
    fun render(libraries: List<Pair<AssessedLibrary, CopyrightNotice>>): String =
        libraries.joinToString("\n") { (library, notice) ->
            val lines = notice.holders.ifEmpty { listOf(label(notice.outcome)) }
            "${NoticeLine.nameAndId(library.library.id)}:\n" + lines.joinToString("\n") { "$INDENT$it" }
        }

    private fun label(outcome: NoticeOutcome) =
        when (outcome) {
            NoticeOutcome.NONE_IN_SOURCES -> "No copyright notice in its license files or source code."
            NoticeOutcome.NO_SOURCES -> "No copyright notice in its license files; its source code is not published."
            NoticeOutcome.UNKNOWN -> "Its package could not be read; no copyright notice was checked."
            NoticeOutcome.LICENSE_FILES, NoticeOutcome.SOURCE_HEADERS -> error("a $outcome notice names its holders")
        }
}
