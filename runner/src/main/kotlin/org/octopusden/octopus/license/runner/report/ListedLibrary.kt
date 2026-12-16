package org.octopusden.octopus.license.runner.report

/** @param licenses empty when the service found none: `licenses.xml` then holds only a comment. */
internal data class ListedLibrary(
    val groupId: String,
    val artifactId: String,
    val version: String?,
    val licenses: List<String>,
)
