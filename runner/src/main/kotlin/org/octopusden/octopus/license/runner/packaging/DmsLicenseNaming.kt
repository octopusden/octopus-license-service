package org.octopusden.octopus.license.runner.packaging

import org.octopusden.octopus.license.core.dto.ReleasedFileSummary

/**
 * Names each Maven file and image after its distribution artifact: artifactId as is, classifier
 * `licenses-<ext>[-<classifier>]` or `licenses-docker`. Two files that would share a name each get
 * their group added, so the portal can still derive both from the distribution artifact alone.
 * Files whose names, or the file names DMS gives them at [version], still clash after that get no
 * name, and so does a file whose name is another file's plain name: a counter would be unique, but
 * the portal could not derive it.
 *
 * Names declared files only: the portal works the names out from the declared distribution, so a
 * file that is read but not declared, such as another tag of a declared image, must not change them.
 */
internal object DmsLicenseNaming {
    private const val PREFIX = "licenses"
    private const val DOCKER_HUB_NAMESPACE = "library"
    private val OUTSIDE_DMS_ALPHABET = Regex("[^A-Za-z0-9_-]")

    fun names(
        files: List<ReleasedFileSummary>,
        version: String,
    ): Map<String, DmsName> {
        val candidates = files.filter { it.declared }.mapNotNull { file -> parse(file.entry, file.kind)?.let { file.entry to it } }
        val clashing =
            candidates
                .groupBy { (_, parsed) -> parsed.plain }
                .filterValues { it.size > 1 }
                .keys
        val named =
            candidates.associate { (entry, parsed) ->
                entry to if (parsed.plain in clashing) parsed.withGroup else parsed.plain
            }
        val stillClashing =
            named.values
                .groupingBy { it.fileName(version) }
                .eachCount()
                .filterValues { it > 1 }
                .keys
        val plainOf = candidates.associate { (entry, parsed) -> entry to parsed.plain }
        // The portal tries the plain name first, so a name that is another file's plain name would be found for that file.
        val takenAsPlain = named.filter { (entry, name) -> plainOf.any { (other, plain) -> other != entry && plain == name } }.keys
        return named.filter { (entry, name) -> name.fileName(version) !in stillClashing && entry !in takenAsPlain }
    }

    private class Parsed(
        val plain: DmsName,
        group: String,
    ) {
        val withGroup = DmsName(plain.artifactId, "${plain.classifier}-${sanitise(group)}")
    }

    private fun parse(
        entry: String,
        kind: String,
    ): Parsed? =
        when (kind) {
            "MAVEN" -> maven(entry)
            "DOCKER" -> image(entry)
            else -> null
        }

    private fun maven(entry: String): Parsed? {
        val parts = entry.split(':')
        if (parts.size !in 3..4) return null
        val (group, artifact, extension) = parts
        val classifier = listOfNotNull(PREFIX, extension, parts.getOrNull(3)).joinToString("-")
        return Parsed(DmsName(sanitise(artifact), sanitise(classifier)), group)
    }

    private fun image(entry: String): Parsed {
        val lastSlash = entry.lastIndexOf('/')
        val name = entry.substring(lastSlash + 1).substringBefore(':')
        val path = if (lastSlash < 0) DOCKER_HUB_NAMESPACE else entry.substring(0, lastSlash)
        return Parsed(DmsName(sanitise(name), "$PREFIX-docker"), path)
    }

    private fun sanitise(value: String) = value.replace(OUTSIDE_DMS_ALPHABET, "_")
}
