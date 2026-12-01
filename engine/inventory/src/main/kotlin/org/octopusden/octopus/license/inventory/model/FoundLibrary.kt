package org.octopusden.octopus.license.inventory.model

/**
 * A library found inside released files, by any source.
 *
 * @param licenses as the sources name them, before any policy; empty when none did.
 * @param licensesBySource the same names, kept apart per source that gave any, so a library whose
 * sources disagree can be told apart; [licenses] is their union.
 * @param foundIn the entries of the released files it was found in.
 * @param ours by an internal group or internal name, by a Go module built from local source, by
 * Gradle's default group of a build read, or, for a file known only by its checksum, by its name
 * or a copy stored in one of our repositories. A fact of where it comes from, not a judgement of
 * its license: the scan answers it because only the scan reads the builds and asks Artifactory.
 */
data class FoundLibrary(
    val id: PackageId,
    val licenses: Set<String>,
    val evidence: Set<Evidence>,
    val foundIn: Set<String>,
    val ours: Boolean,
    val licensesBySource: Map<LicenseSource, Set<String>> = emptyMap(),
)
