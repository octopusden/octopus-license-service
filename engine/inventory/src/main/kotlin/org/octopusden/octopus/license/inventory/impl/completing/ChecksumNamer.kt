package org.octopusden.octopus.license.inventory.impl.completing

import org.octopusden.octopus.license.inventory.exception.InventorySourceUnavailableException
import org.octopusden.octopus.license.inventory.impl.port.ArtifactStore
import org.octopusden.octopus.license.inventory.impl.port.PublicRegistry
import org.octopusden.octopus.license.inventory.impl.port.data.StoredFile
import org.octopusden.octopus.license.inventory.impl.shared.LibraryTable
import org.octopusden.octopus.license.inventory.impl.shared.Ownership
import org.octopusden.octopus.license.inventory.model.Finding
import org.octopusden.octopus.license.inventory.model.FindingCode
import org.octopusden.octopus.license.inventory.model.PackageId

/**
 * Names the files Xray knew only by checksum (D8). A renamed copy of a Maven Central jar still sits
 * in a remote cache under its coordinates; that copy names it. Our own files are left as they are,
 * and a copy in one of our repositories, or a stored artifact of ours of the same name and version,
 * is recorded, so the table marks the file ours. First match wins; a checksum is stronger evidence
 * than a name, so the name search comes after the stored copies. The public checksum index comes
 * last of all, once nothing proves the file ours, so no file of ours is sent out.
 *
 * @param coldStore where old releases are archived, out of [store]; asked by checksum only, and only
 * for a file [store] holds no copy of. An archive is a best effort: unreachable, it is not asked again
 * in the scan, and the files it would have named stay unidentified.
 */
internal class ChecksumNamer(
    private val store: ArtifactStore,
    private val ownership: Ownership,
    private val coldStore: ArtifactStore? = null,
    private val registry: PublicRegistry = PublicRegistry.None,
) {
    /** @return a finding when the cold store could not be asked. */
    fun name(table: LibraryTable): List<Finding> {
        var coldDown: InventorySourceUnavailableException? = null

        fun coldCopies(sha256: String): List<StoredFile> {
            if (coldStore == null || coldDown != null) return emptyList()
            return try {
                coldStore.bySha256(sha256)
            } catch (e: InventorySourceUnavailableException) {
                coldDown = e
                emptyList()
            }
        }

        table.ids.filterIsInstance<PackageId.ChecksumOnly>().forEach { unnamed ->
            if (unnamed.isImageLayer ||
                ownership.isInternalFileName(unnamed.fileName) ||
                ownership.isNamedAfterOwnModule(unnamed.fileName, table.buildModules)
            ) {
                return@forEach
            }
            val copies = store.bySha256(unnamed.sha256).ifEmpty { coldCopies(unnamed.sha256) }
            if (copies.any { ownership.isOwnRepository(it.repo) }) {
                table.recordOwnChecksum(unnamed.sha256)
                return@forEach
            }
            nameByCopyOrElsewhere(table, unnamed, copies)
        }
        return listOfNotNull(coldDown?.let { Finding(FindingCode.COLD_ARTIFACTORY_UNAVAILABLE, COLD_SUBJECT, it.message.orEmpty()) })
    }

    /** [copies] hold none in our repositories. */
    private fun nameByCopyOrElsewhere(
        table: LibraryTable,
        unnamed: PackageId.ChecksumOnly,
        copies: List<StoredFile>,
    ) {
        val named = copies.firstNotNullOfOrNull { it.mavenId() }
        when {
            named != null -> table.rename(unnamed, named)
            isStoredArtifactOfOurs(unnamed.fileName) -> table.recordOwnChecksum(unnamed.sha256)
            !table.isOurs(unnamed) ->
                registry.mavenIdBySha256(unnamed.sha256, unnamed.fileName)?.let { table.rename(unnamed, it) }
        }
    }

    private fun StoredFile.mavenId(): PackageId? {
        val parts = path.split('/')
        return if (parts.size >= MAVEN_PATH_PARTS && name.startsWith("${parts[parts.size - 2]}-${parts.last()}")) {
            PackageId.maven(parts.dropLast(2).joinToString("."), parts[parts.size - 2], parts.last())
        } else {
            null
        }
    }

    /** Our repositories also hold vendor jars uploaded by hand: only a copy under an internal group proves the name ours. */
    private fun isStoredArtifactOfOurs(fileName: String): Boolean {
        val candidates = ownership.artifactCandidates(fileName)
        if (candidates.isEmpty()) return false
        return store.byNames(candidates, ownership.ownRepositories).any { copy ->
            val parts = copy.path.split('/')
            val artifactVersion = parts.takeLast(2).joinToString("-")
            ownership.isOwnRepository(copy.repo) &&
                parts.size >= MAVEN_PATH_PARTS &&
                artifactVersion in candidates &&
                (copy.name.startsWith("$artifactVersion.") || copy.name.startsWith("$artifactVersion-")) &&
                ownership.isInternalGroup(parts.dropLast(2).joinToString("."))
        }
    }

    private companion object {
        const val MAVEN_PATH_PARTS = 3
        const val COLD_SUBJECT = "cold Artifactory"
    }
}
