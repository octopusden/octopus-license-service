package org.octopusden.octopus.license.notices.impl.port

import java.io.IOException
import java.io.InputStream

/** Artifactory's files, by path from its root URL, decoded: the adapter encodes it (design, Decision 8). */
internal interface PackageArchives {
    /**
     * The body at [path], for the caller to read and close; null when Artifactory answers 404.
     *
     * @throws IOException when the answer is anything else, after the adapter's retries.
     */
    fun open(path: String): InputStream?
}
