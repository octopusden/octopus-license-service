package org.octopusden.octopus.license.inventory.impl.port

import org.octopusden.octopus.license.inventory.impl.port.data.PublicLicenses
import org.octopusden.octopus.license.inventory.model.PackageId

/**
 * Public package registries, for one scan. Asked only about packages and files that are not ours,
 * and only after Xray and Artifactory gave nothing (public sources design, D3). A registry that
 * cannot answer never fails the scan: the answer is `null`, and [unavailable] counts it.
 */
internal interface PublicRegistry {
    /** `null` when no registry for the package's type names a license for it. */
    fun licensesOf(id: PackageId.Purl): PublicLicenses?

    /** The Maven package published with this sha256; [fileName] picks among several. */
    fun mavenIdBySha256(
        sha256: String,
        fileName: String,
    ): PackageId.Purl?

    /** Each source that could not answer in this scan, with the number of lookups it left unanswered. */
    fun unavailable(): Map<String, Int>

    /** Public sources disabled: nothing is asked. */
    object None : PublicRegistry {
        override fun licensesOf(id: PackageId.Purl): PublicLicenses? = null

        override fun mavenIdBySha256(
            sha256: String,
            fileName: String,
        ): PackageId.Purl? = null

        override fun unavailable() = emptyMap<String, Int>()
    }
}
