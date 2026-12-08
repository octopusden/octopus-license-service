package org.octopusden.octopus.license.notices.impl

import org.octopusden.octopus.license.inventory.model.PackageId
import org.octopusden.octopus.license.notices.impl.port.PackageArchives
import org.octopusden.octopus.license.notices.impl.reading.ArchiveContents
import org.octopusden.octopus.license.notices.impl.reading.ArchiveScanner
import org.octopusden.octopus.license.notices.impl.reading.PackageReading
import java.io.IOException

/**
 * Reads a library version's archives once each (design, Decisions 7 and 9). A failure is never thrown: the
 * reading is `failed`, with whatever else was read.
 */
internal class PackageReader(
    private val locator: ArchiveLocator,
    private val archives: PackageArchives,
) {
    fun read(purl: PackageId.Purl): PackageReading {
        val located =
            try {
                locator.locate(purl)
            } catch (_: IOException) {
                return PackageReading(null, null, failed = true)
            } ?: return PackageReading(null, null)
        val attempt = Attempt()
        val pkg = attempt.first(located.pkg, codeHeaders = located.sources == null)
        if (pkg == null && !attempt.failed) return PackageReading(null, null)
        val sources = if (located.sources == null) pkg else attempt.first(listOf(located.sources), codeHeaders = true)
        return PackageReading(pkg, sources, attempt.failed)
    }

    private inner class Attempt {
        var failed = false

        /** The first of [paths] that exists, scanned; null when none does or a read failed. */
        fun first(
            paths: List<ArchivePath>,
            codeHeaders: Boolean,
        ): ArchiveContents? {
            for (path in paths) {
                try {
                    val body = archives.open(path.path) ?: continue
                    return body.use { ArchiveScanner.scan(it, path.format, codeHeaders) }
                } catch (_: IOException) {
                    // Another path may well exist, but this one's answer is unknown: an aar must not stand in for a jar.
                    failed = true
                    return null
                }
            }
            return null
        }
    }
}
