package org.octopusden.octopus.license.notices.impl

import org.octopusden.octopus.license.notices.impl.port.PackageArchives
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

/** Artifactory as a map of root-relative paths; [failing] paths answer as a 500 would, after its retries. */
internal class InMemoryPackageArchives(
    private val files: Map<String, ByteArray> = emptyMap(),
    private val failing: Set<String> = emptySet(),
) : PackageArchives {
    val opened = mutableListOf<String>()

    override fun open(path: String): InputStream? {
        opened += path
        if (path in failing) throw IOException("HTTP 500 for $path")
        return files[path]?.let(::ByteArrayInputStream)
    }
}
