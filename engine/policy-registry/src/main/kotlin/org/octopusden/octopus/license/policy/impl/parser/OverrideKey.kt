package org.octopusden.octopus.license.policy.impl.parser

import org.octopusden.octopus.license.policy.model.PackageCoordinates

/**
 * A `thirdparty-licenses.properties` key: `group--artifact--version` for Maven, as the license
 * plugins read it, or `type--namespace--name--version` for any other package type. `:` is avoided
 * because `.properties` reads it as the end of the key.
 */
internal object OverrideKey {
    private const val SEPARATOR = "--"
    private const val MAVEN_PARTS = 3
    private const val ANY_TYPE_PARTS = 4

    /** A namespace may be empty, for a package without one; a type, name or version may not. */
    fun parse(key: String): PackageCoordinates? {
        val parts = key.split(SEPARATOR)
        val coordinates =
            when (parts.size) {
                MAVEN_PARTS -> PackageCoordinates.maven(parts[0], parts[1], parts[2])
                ANY_TYPE_PARTS -> PackageCoordinates(parts[0], parts[1], parts[2], parts[3])
                else -> return null
            }
        return coordinates.takeIf { it.type.isNotEmpty() && it.name.isNotEmpty() && it.version.isNotEmpty() }
    }

    fun isAnyType(key: String) = key.split(SEPARATOR).size == ANY_TYPE_PARTS
}
