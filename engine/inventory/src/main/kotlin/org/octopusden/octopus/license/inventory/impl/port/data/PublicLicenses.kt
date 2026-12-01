package org.octopusden.octopus.license.inventory.impl.port.data

/**
 * @param exactVersion whether the registry answered for the version asked about; otherwise the names
 * are those of the package's latest version or of its repository's default branch.
 */
internal data class PublicLicenses(
    val names: Set<String>,
    val exactVersion: Boolean,
)
