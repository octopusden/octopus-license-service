package org.octopusden.octopus.license.inventory.impl.completing

import org.octopusden.octopus.license.inventory.impl.port.LicenseDatabase
import org.octopusden.octopus.license.inventory.impl.port.PublicRegistry
import org.octopusden.octopus.license.inventory.impl.shared.LibraryTable
import org.octopusden.octopus.license.inventory.model.LicenseSource
import org.octopusden.octopus.license.inventory.model.PackageId

/**
 * Gives packages no source named a license for one: the Maven and npm ones from the license
 * database (D9), then whatever is still without one from the public registries, never ours
 * (public sources design, D3).
 */
internal class LicenseFiller(
    private val database: LicenseDatabase,
    private val registry: PublicRegistry = PublicRegistry.None,
) {
    fun fill(table: LibraryTable) {
        val missing = missing(table).filter { it.type in ASKED_TYPES }
        if (missing.isNotEmpty()) {
            database.licensesOf(missing).forEach { (purl, licenses) -> table.addLicenses(purl, licenses, LicenseSource.LICENSE_DATABASE) }
        }
        missing(table).filterNot(table::isOurs).forEach { purl ->
            registry.licensesOf(purl)?.let {
                val source = if (it.exactVersion) LicenseSource.PUBLIC_REGISTRY else LicenseSource.PUBLIC_REGISTRY_LATEST
                table.addLicenses(purl, it.names, source)
            }
        }
    }

    private fun missing(table: LibraryTable) =
        table
            .withoutLicenses()
            .filterIsInstance<PackageId.Purl>()
            .sortedBy { it.toString() }

    private companion object {
        val ASKED_TYPES = setOf(PackageId.MAVEN, "npm")
    }
}
