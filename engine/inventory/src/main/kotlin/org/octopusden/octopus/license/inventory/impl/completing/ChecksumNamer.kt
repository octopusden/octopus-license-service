package org.octopusden.octopus.license.inventory.impl.completing

import org.octopusden.octopus.license.inventory.exception.InventorySourceUnavailableException
import org.octopusden.octopus.license.inventory.impl.port.ArtifactStore
import org.octopusden.octopus.license.inventory.impl.port.data.StoredFile
import org.octopusden.octopus.license.inventory.impl.shared.LibraryTable
import org.octopusden.octopus.license.inventory.impl.shared.Ownership
import org.octopusden.octopus.license.inventory.model.Finding
import org.octopusden.octopus.license.inventory.model.FindingCode
import org.octopusden.octopus.license.inventory.model.PackageId

/**
 * Names the files Xray knew only by checksum (D8). A renamed copy of a Maven Central jar still sits
 * in a remote cache under its coordinates; that copy names it, in whatever repository it is stored,
 * ours included, so its group decides whose it is. Only when no copy names it does a copy in one of
 * our repositories, or a stored artifact of ours of the same name and version, make it ours, recorded
 * so the table marks the file ours. First match wins; a checksum is stronger evidence than a name, so
 * the name search comes last. Like the cold store, the name search only adds evidence: when it cannot
 * answer, it is not asked again in the scan, and the files it would have proven ours stay unidentified.
 *
 * @param coldStore where old releases are archived, out of [store]; asked by checksum only, and only
 * for a file [store] holds no copy of. An archive is a best effort: unreachable, it is not asked again
 * in the scan, and the files it would have named stay unidentified.
 */
internal class ChecksumNamer(
    private val store: ArtifactStore,
    private val ownership: Ownership,
    private val coldStore: ArtifactStore? = null,
) {
    /** @return a finding for each of the cold store and the name search that could not be asked. */
    fun name(table: LibraryTable): List<Finding> {
        val lookups = BestEffortLookups()
        table.ids.filterIsInstance<PackageId.ChecksumOnly>().forEach { name(it, table, lookups) }
        return lookups.findings()
    }

    private fun name(
        unnamed: PackageId.ChecksumOnly,
        table: LibraryTable,
        lookups: BestEffortLookups,
    ) {
        if (unnamed.isImageLayer || ownership.isInternalFileName(unnamed.fileName)) return
        val copies = store.bySha256(unnamed.sha256).ifEmpty { lookups.coldCopies(unnamed.sha256) }
        // A Maven name first, even from our own repository: a vendor jar there must not pass as ours (TD-007).
        val named = mavenName(copies)
        when {
            named != null -> table.rename(unnamed, named)
            copies.any { ownership.isOwnRepository(it.repo) } -> table.recordOwnChecksum(unnamed.sha256)
            // A name is weaker evidence than a checksum: an outside jar can start with one of our module names and
            // versions, so a name decides only for a file every Artifactory was asked about and none stores.
            copies.isEmpty() &&
                lookups.coldAnswered &&
                (ownership.isNamedAfterOwnModule(unnamed.fileName, table.buildModules) || lookups.isProvenOursByName(unnamed.fileName)) ->
                table.recordOwnChecksum(unnamed.sha256)
        }
    }

    /** The scan's lookups that only add evidence: one that cannot answer is not asked again in the scan. */
    private inner class BestEffortLookups {
        private var coldDown: InventorySourceUnavailableException? = null
        private var nameSearchDown: InventorySourceUnavailableException? = null

        val coldAnswered get() = coldDown == null

        fun coldCopies(sha256: String): List<StoredFile> {
            if (coldStore == null || coldDown != null) return emptyList()
            return try {
                coldStore.bySha256(sha256)
            } catch (e: InventorySourceUnavailableException) {
                coldDown = e
                emptyList()
            }
        }

        fun isProvenOursByName(fileName: String): Boolean {
            if (nameSearchDown != null) return false
            return try {
                isStoredArtifactOfOurs(fileName)
            } catch (e: InventorySourceUnavailableException) {
                nameSearchDown = e
                false
            }
        }

        fun findings() =
            listOfNotNull(
                coldDown?.let { Finding(FindingCode.COLD_ARTIFACTORY_UNAVAILABLE, COLD_SUBJECT, it.message.orEmpty()) },
                nameSearchDown?.let { Finding(FindingCode.NAME_SEARCH_UNAVAILABLE, NAME_SEARCH_SUBJECT, it.message.orEmpty()) },
            )
    }

    /** A vendor jar re-published under one of our groups must not pass as ours: another group's name wins. */
    private fun mavenName(copies: List<StoredFile>): PackageId.Purl? {
        val names = copies.mapNotNull { it.mavenId() }
        return names.firstOrNull { !ownership.isInternalGroup(it.name) } ?: names.firstOrNull()
    }

    private fun StoredFile.mavenId(): PackageId.Purl? {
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
        const val NAME_SEARCH_SUBJECT = "Artifactory"
    }
}
