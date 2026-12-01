package org.octopusden.octopus.license.inventory.impl.shared

import org.octopusden.octopus.license.inventory.impl.port.data.BuildRecord
import org.octopusden.octopus.license.inventory.model.Evidence
import org.octopusden.octopus.license.inventory.model.FoundLibrary
import org.octopusden.octopus.license.inventory.model.LicenseSource
import org.octopusden.octopus.license.inventory.model.PackageId

/**
 * The libraries of one scan, one row per id, filled by every source of every file and then renamed
 * and given licenses. Not thread-safe: one scan, one table.
 */
internal class LibraryTable(
    private val ownership: Ownership,
) {
    private class Row(
        val licenses: MutableSet<String> = linkedSetOf(),
        val licensesBySource: MutableMap<LicenseSource, MutableSet<String>> = linkedMapOf(),
        val evidence: MutableSet<Evidence> = linkedSetOf(),
        val foundIn: MutableSet<String> = linkedSetOf(),
    )

    private val rows = linkedMapOf<PackageId, Row>()

    private val ownChecksums = mutableSetOf<String>()
    private val recordedModules = mutableSetOf<String>()
    private val aarEntries = mutableSetOf<String>()

    val ids: Set<PackageId> get() = rows.keys

    /** The module ids of every build read so far. */
    val buildModules: Set<String> get() = recordedModules.toSet()

    fun add(
        id: PackageId,
        licenses: Set<String>,
        evidence: Evidence,
        foundIn: String,
    ) {
        rows.getOrPut(id, ::Row).apply {
            addLicenses(licenses, SOURCE_OF[evidence])
            this.evidence += evidence
            this.foundIn += foundIn
        }
    }

    /** The licenses Xray gave the unnamed file are dropped; the fill step asks by the new id (D10.6). */
    fun rename(
        from: PackageId,
        to: PackageId,
    ) {
        val row = rows.remove(from) ?: return
        rows.getOrPut(to, ::Row).apply {
            evidence += row.evidence + Evidence.CHECKSUM_MATCH
            foundIn += row.foundIn
        }
    }

    fun withoutLicenses(): List<PackageId> = rows.filterValues { it.licenses.isEmpty() }.keys.toList()

    fun addLicenses(
        id: PackageId,
        licenses: Set<String>,
        source: LicenseSource,
    ) {
        rows[id]?.addLicenses(licenses, source)
    }

    /** By what is known so far: final once every file is read and checksum naming has run. */
    fun isOurs(id: PackageId): Boolean = rows[id]?.let { ownership.isOurs(id, facts(), it.foundIn) } ?: false

    private fun Row.addLicenses(
        names: Set<String>,
        source: LicenseSource?,
    ) {
        if (names.isEmpty()) return
        licenses += names
        source?.let { licensesBySource.getOrPut(it, ::linkedSetOf) += names }
    }

    /** Recorded by checksum naming, the one step that asks where a checksum-only file is stored. */
    fun recordOwnChecksum(sha256: String) {
        ownChecksums += sha256
    }

    /** Every build read for the component version: what it produced is evidence of what is ours. */
    fun recordBuildModules(build: BuildRecord) {
        recordedModules += build.modules.map { it.id }
    }

    fun recordAarEntry(entry: String) {
        aarEntries += entry
    }

    fun libraries(): List<FoundLibrary> {
        val facts = facts()
        return rows
            .map { (id, row) ->
                FoundLibrary(
                    id,
                    row.licenses.toSet(),
                    row.evidence.toSet(),
                    row.foundIn.toSet(),
                    ownership.isOurs(id, facts, row.foundIn),
                    row.licensesBySource.mapValues { it.value.toSet() },
                )
            }.sortedBy { it.id.toString() }
    }

    private fun facts() = OwnershipFacts(ownChecksums.toSet(), buildModules, aarEntries.toSet())

    private companion object {
        val SOURCE_OF = mapOf(Evidence.BINARY_SCAN to LicenseSource.BINARY_SCAN, Evidence.SBOM to LicenseSource.SBOM)
    }
}
