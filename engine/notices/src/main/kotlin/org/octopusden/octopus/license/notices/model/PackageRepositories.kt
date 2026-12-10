package org.octopusden.octopus.license.notices.model

/**
 * The Artifactory repositories each package type is read from, by name: the server's settings, since the
 * names are the company's Artifactory layout (design, Decision 7).
 */
data class PackageRepositories(
    val maven: String,
    val npm: String,
    val golang: String,
    val pypi: String,
    val pub: String,
)
