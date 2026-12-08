package org.octopusden.octopus.license.notices.impl.rules

import org.octopusden.octopus.license.notices.impl.reading.ArchiveContents
import org.octopusden.octopus.license.notices.impl.reading.HeaderTally
import org.octopusden.octopus.license.notices.impl.reading.PackageReading
import org.octopusden.octopus.license.notices.impl.reading.TextFile

const val APACHE_TEMPLATE = "Copyright [yyyy] [name of copyright owner]"

internal fun licenseFile(
    path: String = "META-INF/LICENSE",
    text: String = APACHE_TEMPLATE,
) = TextFile(path, text)

internal fun tally(
    codeFiles: Int,
    vararg lines: Pair<String, Int>,
    withHeader: Int = lines.sumOf { it.second }.coerceAtMost(codeFiles),
) = HeaderTally(codeFiles, withHeader, mapOf(*lines))

/** A Maven library: license files from its jar, code from its `-sources.jar`. */
internal fun reading(
    licenseFiles: List<TextFile> = emptyList(),
    headers: HeaderTally? = null,
    failed: Boolean = false,
) = PackageReading(
    pkg = ArchiveContents(licenseFiles),
    sources = headers?.let { ArchiveContents(emptyList(), it) },
    problem = if (failed) "META-INF/LICENSE: Artifactory answered 500" else null,
)
