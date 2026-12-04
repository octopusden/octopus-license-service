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
    val ownRepositories get() = rules.ownRepositories

    private val ownRepositoryPatterns =
        rules.ownRepositories.map { pattern -> Regex(pattern.split('*').joinToString(".*") { Regex.escape(it) }) }

    /** [foundIn] are the entries of the released files the library was found in. */
    fun isOurs(
        id: PackageId,
        facts: OwnershipFacts,
        foundIn: Set<String> = emptySet(),
    ) = when (id) {
        is PackageId.Purl ->
            id.mavenCoordinates()?.let { isInternalGroup(it.groupId) || (it.groupId to it.version) in facts.defaultGroups }
                ?: isOursByName(id.type, id.name)
        is PackageId.ChecksumOnly ->
            isInternalFileName(id.fileName) ||
                id.sha256 in facts.ownChecksums ||
                isOurAndroidCode(id.fileName, foundIn, facts)
        is PackageId.Unrecognized -> isOursUnrecognized(id.raw, id.type)
    }

    /** The prototype reads the rendering, so a Maven id kept verbatim (an SBOM's, without a version) is ours by its group too. */
    private fun isOursUnrecognized(
        raw: String,
        type: String,
    ) = when {
        raw.startsWith(MAVEN_PREFIX) -> isInternalGroup(raw.removePrefix(MAVEN_PREFIX))
        // A purl without a version is valid, but only one with a version parses.
        raw.startsWith(PURL_PREFIX) -> isOursByName(type, purlName(raw))
        else -> raw.contains(SCHEME_END) && isOursByName(type, raw.substringAfter(SCHEME_END).substringBeforeLast(':'))
    }

    /** [groupOrId] may be a whole dependency id: the group comes first. A group matches up to a boundary only (D11). */
    fun isInternalGroup(groupOrId: String) = rules.internalGroups.any { groupOrId.startsWithUpToBoundary(it) }

    /**
     * Under an internal name of its type, or a Go module without a host: Go fetches a module only by
     * a path whose first element is a host, so one without, or a relative one from a `replace`, was
     * built from source next to the build.
     */
    private fun isOursByName(
        type: String,
        name: String,
    ) = rules.internalNames[type].orEmpty().any { name.startsWithUpToBoundary(it) } ||
        (
            type == GOLANG &&
                name !in GO_STANDARD_LIBRARY &&
                (name.startsWith("./") || name.startsWith("../") || '.' !in name.substringBefore('/'))
        )

    /**
     * What `<artifactId>-<version>` may be in a jar's name: the name without `.jar`, and each start
     * of it that ends right before a `-` and holds a `-` itself. `portal-core-2.4.0-plain.jar` gives
     * `portal-core-2.4.0-plain`, `portal-core-2.4.0` and `portal-core`. Empty for any other file.
     */
    fun artifactCandidates(fileName: String): List<String> {
        if (!fileName.endsWith(JAR)) return emptyList()
        val stem = fileName.removeSuffix(JAR)
        return (
            listOf(stem) + stem.indices
                .filter { stem[it] == '-' }
                .map { stem.substring(0, it) }
                .reversed()
        ).filter { '-' in it }
    }

    /** The version is part of the evidence: an outside jar may share a name with one of our modules, never its version too. */
    fun isNamedAfterOwnModule(
        fileName: String,
        buildModules: Set<String>,
    ): Boolean {
        val candidates = artifactCandidates(fileName).toSet()
        return candidates.isNotEmpty() &&
            buildModules.any { module ->
                val parts = module.split(':')
                parts.size == GAV_PARTS && isInternalGroup(parts[0]) && "${parts[1]}-${parts[2]}" in candidates
            }
    }

    /**
     * Third-party apps are not shipped inside our distributions. `classes.jar` is the code an `.aar`
     * was compiled from: directly in our released `.aar`, it is that library's own; anywhere else,
     * the `.aar` around it may be a dependency. An `.aar` nested in ours cannot be told apart: TD-006.
     */
    private fun isOurAndroidCode(
        fileName: String,
        foundIn: Set<String>,
        facts: OwnershipFacts,
    ) = fileName.endsWith(APK) || (fileName == AAR_CLASSES && foundIn.isNotEmpty() && foundIn.all { it in facts.aarEntries })

    private fun String.startsWithUpToBoundary(prefix: String) = startsWith(prefix) && getOrNull(prefix.length).isBoundary()

    private fun Char?.isBoundary() = this == null || this in BOUNDARIES

    /** Gradle distributions name a bundled jar `group.artifact-version.jar`, which names ours even outside our repositories. */
    fun isInternalFileName(fileName: String) = rules.internalGroups.any { fileName.startsWith("$it.") }

    fun isOwnRepository(repo: String) = ownRepositoryPatterns.any { it.matches(repo) }

    private companion object {
        const val MAVEN_PREFIX = "pkg:maven/"
        const val SCHEME_END = "://"
        const val PURL_PREFIX = "pkg:"
        const val GOLANG = "golang"
        const val APK = ".apk"
        const val JAR = ".jar"
        const val GAV_PARTS = 3
        const val AAR_CLASSES = "classes.jar"

        /** What some SBOM generators list for Go's own standard library. */
        val GO_STANDARD_LIBRARY = setOf("std", "stdlib")
        val BOUNDARIES = setOf('.', ':', '/')

        /** An npm scope starts with `@` (`@ex/ui`): only a later `@` starts the version. */
        private fun purlName(raw: String) =
            raw.substringAfter('/').substringBefore('?').substringBefore('#').let { path ->
                path.take(1) + path.drop(1).substringBefore('@')
            }
    }
}
