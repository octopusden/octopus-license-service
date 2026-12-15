package org.octopusden.octopus.license.inventory.impl.listing.candidate

import org.octopusden.octopus.license.inventory.impl.listing.data.Candidate
import org.octopusden.octopus.license.inventory.impl.listing.data.ImageCandidate
import org.octopusden.octopus.license.inventory.impl.listing.data.MavenCandidate
import org.octopusden.octopus.license.inventory.impl.listing.data.Selection
import org.octopusden.octopus.license.inventory.model.FileStatus
import org.octopusden.octopus.license.inventory.model.SelectionReason
import org.octopusden.octopus.license.target.model.DeclaredArtifact.DockerImage
import org.octopusden.octopus.license.target.model.DeclaredArtifact.MavenArtifact
import org.octopusden.octopus.license.target.model.LicenseTarget

internal class CandidateSelector(
    target: LicenseTarget,
) {
    private val declaredMaven = target.distribution.declared.filterIsInstance<MavenArtifact>()
    private val declaredImages = target.distribution.declared.filterIsInstance<DockerImage>()
    private val patterns = ArtifactPatternMatcher(target.distribution.patterns)

    fun select(candidate: Candidate): Selection =
        when (candidate) {
            is MavenCandidate -> select(candidate)
            is ImageCandidate -> select(candidate)
        }

    private fun select(candidate: MavenCandidate): Selection {
        val matched = declaredMaven.firstOrNull { it.entry() == candidate.entry }
        val selectedBy =
            buildSet {
                if (matched != null) add(SelectionReason.DECLARED)
                if (patterns.matches(candidate.group, candidate.artifactId)) add(SelectionReason.PATTERN)
            }
        val skip =
            when {
                selectedBy.isEmpty() -> FileStatus.NOT_SELECTED
                matched == null && candidate.isMetadata() -> FileStatus.METADATA
                else -> null
            }
        return Selection(selectedBy, skip = skip, matched = matched)
    }

    // By the last extension: `lib-1.0.jar.asc` signs a jar and is a signature (D11).
    private fun MavenCandidate.isMetadata() = extension.substringAfterLast('.') in METADATA_EXTENSIONS || classifier in METADATA_CLASSIFIERS

    // An image is read whether declared or not; a declared image matches by name, and by tag when it has one, so
    // another tag's licenses never stand for the declared image (D10.1, D10.9).
    private fun select(candidate: ImageCandidate): Selection {
        val matched = declaredImages.firstOrNull { it.image == candidate.image && (it.tag == null || it.tag == candidate.tag) }
        val selectedBy = setOfNotNull(SelectionReason.DOCKER_BUILD, SelectionReason.DECLARED.takeIf { matched != null })
        return Selection(selectedBy, skip = null, matched = matched)
    }

    private companion object {
        val METADATA_EXTENSIONS = setOf("pom", "module", "md5", "sha1", "sha256", "asc")
        val METADATA_CLASSIFIERS = setOf("sources", "javadoc", "test-sources", "tests", "test-fixtures")
    }
}

/** The declared artifact as the registry writes it, `group:artifact:extension[:classifier]`. */
internal fun MavenArtifact.entry() = "$groupId:$artifactId:$extension" + classifier?.let { ":$it" }.orEmpty()
