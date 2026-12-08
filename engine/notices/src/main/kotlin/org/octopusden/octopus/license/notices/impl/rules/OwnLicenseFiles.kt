package org.octopusden.octopus.license.notices.impl.rules

import org.octopusden.octopus.license.notices.impl.reading.TextFile

/**
 * The license files that are the library's own: at most one folder deeper than the shallowest.
 * Deeper ones belong to code copied into it, whose holders are not the library's (design, Decision 3).
 */
internal object OwnLicenseFiles {
    fun of(files: List<TextFile>): List<TextFile> {
        val shallowest = files.minOfOrNull { depth(it) } ?: return emptyList()
        return files.filter { depth(it) <= shallowest + 1 }
    }

    private fun depth(file: TextFile) = file.path.count { it == '/' }
}
