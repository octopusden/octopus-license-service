package org.octopusden.octopus.license.evaluation.impl

import org.octopusden.octopus.license.evaluation.model.AssessedLibrary
import org.octopusden.octopus.license.evaluation.model.LibraryVerdict
import org.octopusden.octopus.license.evaluation.model.SourceDisagreement
import org.octopusden.octopus.license.inventory.model.FoundLibrary
import org.octopusden.octopus.license.inventory.model.PackageId
import org.octopusden.octopus.license.policy.model.LicensePolicy
import org.octopusden.octopus.license.policy.model.LicenseVerdict
import org.octopusden.octopus.license.policy.model.PackageCoordinates

/**
 * The verdict on one counted library, first match wins: ours, then unnamed, then the license policy
 * (D4). How a license is judged is the policy's alone; this class never reads a license name (D6).
 *
 * @param component the component the libraries are shipped in, for the policy's exceptions.
 */
internal class LibraryJudge(
    private val policy: LicensePolicy,
    private val component: String,
) {
    fun judge(library: FoundLibrary): AssessedLibrary {
        val judgement = policy.judge(library.licenses, coordinates(library.id), component)
        val verdict =
            when {
                library.ours -> LibraryVerdict.INTERNAL
                // The prototype tests the rendering, so an unrecognized generic:// id is unnamed too.
                library.id.toString().startsWith(UNNAMED) -> LibraryVerdict.UNIDENTIFIED
                else ->
                    when (judgement.verdict) {
                        LicenseVerdict.ALLOWED -> LibraryVerdict.ALLOWED
                        LicenseVerdict.NOT_ALLOWED -> LibraryVerdict.NOT_ALLOWED
                        LicenseVerdict.UNKNOWN -> LibraryVerdict.UNKNOWN
                    }
            }
        val judgedByNames = verdict != LibraryVerdict.INTERNAL && verdict != LibraryVerdict.UNIDENTIFIED && !judgement.overridden
        return AssessedLibrary(
            library,
            verdict,
            judgement.licenses,
            judgement.overridden,
            if (judgedByNames) disagreement(library) else null,
            judgement.exception.takeIf { verdict == LibraryVerdict.ALLOWED },
        )
    }

    // Asked only when no override applied, so the coordinates bring in the exceptions alone: a source
    // naming only an excepted license is allowed, as the library is.
    private fun disagreement(library: FoundLibrary): SourceDisagreement? {
        if (library.licensesBySource.size < 2) return null
        val coordinates = coordinates(library.id)
        val bySource = library.licensesBySource.mapValues { (_, names) -> policy.judge(names, coordinates, component) }
        return bySource
            .takeIf { judgements ->
                judgements.values
                    .map { it.verdict }
                    .distinct()
                    .size > 1
            }?.let { judgements -> SourceDisagreement(judgements.mapValues { it.value.licenses }) }
    }

    /**
     * What an override is matched on. A purl's namespace is its name up to the last `/`, and its
     * version stops before qualifiers or a subpath. Xray writes C/C++ libraries as
     * `type://namespace:name:version`, and other types without the namespace: the namespace ends at
     * the first `:`, the version starts after the last. Any other id, a checksum-only one included, has none.
     */
    private fun coordinates(id: PackageId): PackageCoordinates? =
        when (id) {
            is PackageId.Purl -> {
                val version = id.version.substringBefore('?').substringBefore('#')
                id.mavenCoordinates()?.let { PackageCoordinates.maven(it.groupId, it.artifactId, version) }
                    ?: PackageCoordinates(id.type, id.name.substringBeforeLast('/', ""), id.name.substringAfterLast('/'), version)
            }
            is PackageId.Unrecognized ->
                id.raw
                    .takeIf { SCHEME_END in it && !it.startsWith(UNNAMED) }
                    ?.substringAfter(SCHEME_END)
                    ?.takeIf { ':' in it }
                    ?.let { rest ->
                        val namespaceAndName = rest.substringBeforeLast(':')
                        PackageCoordinates(
                            id.type,
                            namespaceAndName.substringBefore(':', ""),
                            namespaceAndName.substringAfter(':'),
                            rest.substringAfterLast(':'),
                        )
                    }
            is PackageId.ChecksumOnly -> null
        }

    private companion object {
        const val UNNAMED = "generic://"
        const val SCHEME_END = "://"
    }
}
