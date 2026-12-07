package org.octopusden.octopus.license.policy.model

/**
 * What an override is matched on, for a library of any package type. A Maven library's [namespace]
 * is its group and its [name] its artifact; a package without a namespace has an empty one.
 */
data class PackageCoordinates(
    val type: String,
    val namespace: String,
    val name: String,
    val version: String,
) {
    companion object {
        const val MAVEN = "maven"

        fun maven(
            groupId: String,
            artifactId: String,
            version: String,
        ) = PackageCoordinates(MAVEN, groupId, artifactId, version)
    }
}
