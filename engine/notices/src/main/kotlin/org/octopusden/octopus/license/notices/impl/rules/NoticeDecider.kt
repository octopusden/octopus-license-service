package org.octopusden.octopus.license.notices.impl.rules

import org.octopusden.octopus.license.notices.impl.reading.HeaderTally
import org.octopusden.octopus.license.notices.impl.reading.PackageReading
import org.octopusden.octopus.license.notices.model.CopyrightNotice
import org.octopusden.octopus.license.notices.model.NoticeFile
import org.octopusden.octopus.license.notices.model.NoticeOutcome

/**
 * One library version's notice from what was read for it, the strongest evidence first: its own
 * license files, checked against its code's headers; else the headers (design, Decision 3).
 */
internal object NoticeDecider {
    private val NOTICE_NAME = Regex("""(^|/)NOTICE([._-][^/]*)?$""", RegexOption.IGNORE_CASE)
    private const val SHARE = 5

    fun decide(reading: PackageReading): CopyrightNotice {
        val own = OwnLicenseFiles.of(reading.pkg?.licenseFiles.orEmpty())
        val noticeFiles = own.filter { NOTICE_NAME.containsMatchIn(it.path) }.map { NoticeFile(it.path, it.text) }
        val fromFiles = own.flatMap { CopyrightLines.of(it.text) }.distinct()
        val headers = reading.sources?.headers
        val packageRead = reading.pkg != null
        if (fromFiles.isNotEmpty()) {
            val added = headers?.let { missedBy(fromFiles, it) }.orEmpty()
            return CopyrightNotice(NoticeOutcome.LICENSE_FILES, fromFiles + added, added, noticeFiles, packageRead)
        }
        val fromHeaders = headers?.let { HeaderHolders.select(it) }.orEmpty()
        if (fromHeaders.isNotEmpty()) {
            return CopyrightNotice(NoticeOutcome.SOURCE_HEADERS, fromHeaders, noticeFiles = noticeFiles, packageRead = packageRead)
        }
        return CopyrightNotice(label(reading, headers), emptyList(), noticeFiles = noticeFiles, packageRead = packageRead)
    }

    // A failed read proves nothing missing: "none in the sources" and "no sources" need every read to have answered.
    private fun label(
        reading: PackageReading,
        headers: HeaderTally?,
    ) = when {
        reading.failed || reading.pkg == null -> NoticeOutcome.UNKNOWN
        headers != null && headers.codeFiles > 0 -> NoticeOutcome.NONE_IN_SOURCES
        else -> NoticeOutcome.NO_SOURCES
    }

    // The fifth is of all code files, not of those with a header: the holder of a few copied files is not the library's.
    private fun missedBy(
        holders: List<String>,
        headers: HeaderTally,
    ) = HeaderHolders.select(headers).filter { candidate ->
        val heads = headers.lines
            .filterKeys { HolderWords.covers(it, candidate) }
            .values
            .sum()
        holders.none { HolderWords.covers(it, candidate) } && SHARE * heads >= headers.codeFiles
    }
}
