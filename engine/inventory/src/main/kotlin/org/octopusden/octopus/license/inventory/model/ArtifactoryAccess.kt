package org.octopusden.octopus.license.inventory.model

/** An Artifactory to read from: its URL and a token that can read the repositories asked about. */
data class ArtifactoryAccess(
    val url: String,
    val token: String,
)
