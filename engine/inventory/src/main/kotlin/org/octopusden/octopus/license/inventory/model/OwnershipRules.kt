package org.octopusden.octopus.license.inventory.model

/**
 * What is ours, from configuration: company names stay out of this public repository.
 *
 * @param internalGroups Maven group prefixes, `com.example` matching `com.example.app`.
 * @param ownRepositories repository name patterns, `*` matching any run of characters; a repository
 * is ours when its whole name matches one.
 * @param internalNames name prefixes per package type other than Maven, `golang` to `git.example.com`
 * matching `git.example.com/system/core`. [internalGroups] stays the one Maven list.
 */
data class OwnershipRules(
    val internalGroups: List<String>,
    val ownRepositories: List<String>,
    val internalNames: Map<String, List<String>> = emptyMap(),
) {
    companion object {
        private const val LOCAL = "local"

        /**
         * The older setting: a repository was ours when its name started with [prefix] and ended
         * with `local`, the two allowed to overlap. Each overlap names one repository: `rnd-maven-loc` names `rnd-maven-local`.
         */
        fun patternsOfPrefix(prefix: String) =
            listOf("$prefix*$LOCAL") +
                (1..LOCAL.length).filter { prefix.endsWith(LOCAL.take(it)) }.map { prefix + LOCAL.drop(it) }
    }
}
