package org.octopusden.octopus.license.runner.report

/** The libraries one released file ships, as its `licenses.xml` lists them. */
internal data class FileLibraries(
    val file: String,
    val libraries: List<ListedLibrary>,
)
