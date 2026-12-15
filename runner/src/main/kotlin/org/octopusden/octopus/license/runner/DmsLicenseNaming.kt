package org.octopusden.octopus.license.runner

import org.octopusden.octopus.license.core.dto.ReleasedFileSummary

/**
 * The `compliance-artifacts` name of a released file's license zip. DMS fixes the groupId, so the
 * artifactId and classifier are what the Delivery Portal matches on (publish design, D4).
 */
internal data class DmsName(
    val artifactId: String,
    val classifier: String,
) {
    /** What DMS calls the uploaded file. */
    fun fileName(version: String) = "$artifactId-$version-$classifier.zip"
}

/**
 * Names each Maven file and image after its distribution artifact: artifactId as is, classifier
 * `licenses-<ext>[-<classifier>]` or `licenses-docker`. Two files that would share a name each get
 * their group added, so the portal can still derive both from the distribution artifact alone.
 *
 * Names every Maven file and image, declared or not; which of them go to DMS is the caller's choice.
 */
internal object DmsLicenseNaming {
    private const val PREFIX = "licenses"
    private const val DOCKER_HUB_NAMESPACE = "library"
    private val OUTSIDE_DMS_ALPHABET = Regex("[^A-Za-z0-9_-]")

    fun names(files: List<ReleasedFileSummary>): Map<String, DmsName> {
        val candidates = files.mapNotNull { file -> parse(file.entry, file.kind)?.let { file.entry to it } }
        val clashing =
            candidates
                .groupBy { (_, parsed) -> parsed.plain }
                .filterValues { it.size > 1 }
                .keys
        return candidates.associate { (entry, parsed) ->
            entry to if (parsed.plain in clashing) parsed.withGroup else parsed.plain
        }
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
