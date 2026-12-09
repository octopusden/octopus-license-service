package org.octopusden.octopus.license.policy.model

/**
 * One `license-exceptions.yml` rule: [licenses] are allowed for [packages], in [components] only,
 * or in every component when null. The licenses are as written; the policy makes them canonical.
 *
 * @param packages `pkg:{type}/{namespace}/{name}` without a version; one ending in `*` is a prefix.
 */
internal data class ExceptionRule(
    val reason: String,
    val licenses: Set<String>,
    val packages: List<String>,
    val components: Set<String>?,
) {
    fun appliesTo(
        component: String?,
        coordinates: PackageCoordinates,
    ): Boolean {
        if (components != null && component !in components) return false
        val purl = coordinates.purlWithoutVersion()
        return packages.any { if (it.endsWith(WILDCARD)) purl.startsWith(it.dropLast(1)) else purl == it }
    }

    companion object {
        const val WILDCARD = "*"
    }
}

internal fun PackageCoordinates.purlWithoutVersion() = if (namespace.isEmpty()) "pkg:$type/$name" else "pkg:$type/$namespace/$name"
