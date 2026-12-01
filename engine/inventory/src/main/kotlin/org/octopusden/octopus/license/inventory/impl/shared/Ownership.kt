package org.octopusden.octopus.license.inventory.impl.shared

import org.octopusden.octopus.license.inventory.model.OwnershipRules
import org.octopusden.octopus.license.inventory.model.PackageId

/**
 * What is ours: one definition for every step that asks. The scan follows our own archives and
 * leaves our checksum-only files unnamed, and every library it finds carries the answer of
 * [isOurs], which evaluation reads instead of deciding it again (evaluation design, D2).
 */
internal class Ownership(
    private val rules: OwnershipRules,
) {
    fun isOurs(
        id: PackageId,
        facts: OwnershipFacts,
    ) = when (id) {
        is PackageId.Purl ->
            id.mavenCoordinates()?.let { isInternalGroup(it.groupId) || it.groupId in facts.defaultGroups }
                ?: (hasInternalName(id.type, id.name) || isLocalGoModule(id))
        is PackageId.ChecksumOnly -> isInternalFileName(id.fileName) || id.sha256 in facts.ownChecksums
        // The prototype reads the rendering, so a Maven id kept verbatim (an SBOM's, without a version) is ours by its group too.
        is PackageId.Unrecognized ->
            if (id.raw.startsWith(MAVEN_PREFIX)) {
                isInternalGroup(id.raw.removePrefix(MAVEN_PREFIX))
            } else {
                id.raw.contains(SCHEME_END) && hasInternalName(id.type, id.raw.substringAfter(SCHEME_END).substringBeforeLast(':'))
            }
    }

    /** [groupOrId] may be a whole dependency id: the group comes first. A group matches up to a boundary only (D11). */
    fun isInternalGroup(groupOrId: String) = rules.internalGroups.any { groupOrId.startsWithUpToBoundary(it) }

    private fun hasInternalName(
        type: String,
        name: String,
    ) = rules.internalNames[type].orEmpty().any { name.startsWithUpToBoundary(it) }

    /**
     * Go fetches a module only by a path whose first element is a host, so one without a host, or
     * a relative one from a `replace`, was built from source next to the build.
     */
    private fun isLocalGoModule(id: PackageId.Purl) =
        id.type == GOLANG &&
            id.name !in GO_STANDARD_LIBRARY &&
            (id.name.startsWith("./") || id.name.startsWith("../") || '.' !in id.name.substringBefore('/'))

    private fun String.startsWithUpToBoundary(prefix: String) = startsWith(prefix) && getOrNull(prefix.length).isBoundary()

    private fun Char?.isBoundary() = this == null || this in BOUNDARIES

    /** Gradle distributions name a bundled jar `group.artifact-version.jar`, which names ours even outside our repositories. */
    fun isInternalFileName(fileName: String) = rules.internalGroups.any { fileName.startsWith("$it.") }

    fun isOwnRepository(repo: String) = repo.endsWith(LOCAL) && rules.ownRepositoryPrefixes.any { repo.startsWith(it) }

    private companion object {
        const val LOCAL = "local"
        const val MAVEN_PREFIX = "pkg:maven/"
        const val SCHEME_END = "://"
        const val GOLANG = "golang"

        /** What some SBOM generators list for Go's own standard library. */
        val GO_STANDARD_LIBRARY = setOf("std", "stdlib")
        val BOUNDARIES = setOf('.', ':', '/')
    }
}
