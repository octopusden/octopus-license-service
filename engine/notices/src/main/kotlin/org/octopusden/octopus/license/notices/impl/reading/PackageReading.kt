package org.octopusden.octopus.license.notices.impl.reading

/** A text file of an archive: [path] as the archive names it. */
internal data class TextFile(
    val path: String,
    val text: String,
)

/**
 * What one archive gave: its license files, and, when its code was read, the tally of its headers.
 *
 * @param headers null when the archive's code was not read (a Maven jar holds classes, not code).
 */
internal data class ArchiveContents(
    val licenseFiles: List<TextFile>,
    val headers: HeaderTally? = null,
)

/**
 * Everything read for one library version, for a decision that reads nothing (design, Decision 2).
 *
 * @param pkg null when the package was not found or not read.
 * @param sources the archive its code was read from: the `-sources.jar` of a Maven library, the
 * package itself for any other; null when there is none or it was not read.
 * @param problem why a read failed (not for a 404), naming its path; the notice is decided from what was
 * read, and never kept.
 */
internal data class PackageReading(
    val pkg: ArchiveContents?,
    val sources: ArchiveContents?,
    val problem: String? = null,
) {
    val failed get() = problem != null
}
