package org.octopusden.octopus.license.notices.impl

import org.octopusden.octopus.license.inventory.model.PackageId
import org.octopusden.octopus.license.notices.impl.port.PackageArchives
import org.octopusden.octopus.license.notices.impl.reading.ArchiveContents
import org.octopusden.octopus.license.notices.impl.reading.ArchiveScanner
import org.octopusden.octopus.license.notices.impl.reading.PackageReading
import java.io.IOException

/**
 * Reads a library version's archives once each (design, Decisions 7 and 9). A failure is never thrown: the
 * reading carries its problem, with whatever else was read.
 */
internal class PackageReader(
    private val locator: ArchiveLocator,
    private val archives: PackageArchives,
) {
    fun read(purl: PackageId.Purl): PackageReading {
        val located =
            try {
                locator.locate(purl)
            } catch (e: IOException) {
                return PackageReading(null, null, problem = "locating $purl: ${e.message}")
            } ?: return PackageReading(null, null)
        val attempt = Attempt()
        val pkg = attempt.first(located.pkg, codeHeaders = located.sources == null)
        if (pkg == null && attempt.problems.isEmpty()) return PackageReading(null, null)
        val sources = if (located.sources == null) pkg else attempt.first(listOf(located.sources), codeHeaders = true)
        return PackageReading(pkg, sources, attempt.problems.takeIf { it.isNotEmpty() }?.joinToString("; "))
    }

    private inner class Attempt {
        val problems = mutableListOf<String>()

        /** The first of [paths] that exists, scanned; null when none does or a read failed. */
        fun first(
            paths: List<ArchivePath>,
            codeHeaders: Boolean,
        ): ArchiveContents? {
            for (path in paths) {
                try {
                    val body = archives.open(path.path) ?: continue
                    return body.use { ArchiveScanner.scan(it, path.format, codeHeaders) }
                } catch (e: IOException) {
                    // Another path may well exist, but this one's answer is unknown: an aar must not stand in for a jar.
                    problems += "${path.path}: ${e.message}"
                    return null
                }
            }
            return null
        }
    }
}
