package org.octopusden.octopus.license.inventory.impl.shared

/**
 * What one scan has learned that ownership depends on, beyond the configured rules.
 *
 * @param ownChecksums sha256 of the checksum-only files proven ours by where a copy is stored.
 * @param buildModules module ids of every build read for the component version, as recorded.
 * @param aarEntries entries of the released files that are Android libraries.
 */
internal data class OwnershipFacts(
    val ownChecksums: Set<String> = emptySet(),
    val buildModules: Set<String> = emptySet(),
    val aarEntries: Set<String> = emptySet(),
) {
    /**
     * The groups Gradle may have given a sibling subproject of a module read: its group or, for
     * the root project's name, its artifact. Only dotless ones: a real Maven group has a dot, a
     * Gradle default group never does.
     */
    val defaultGroups: Set<String> by lazy {
        buildModules
            .map { it.split(':') }
            .filter { parts -> parts.size == GAV_PARTS && parts.none { it.isBlank() } }
            .flatMap { (group, artifact) -> listOf(group, artifact) }
            .filterNot { '.' in it }
            .toSet()
    }

    private companion object {
        const val GAV_PARTS = 3
    }
}
