package org.octopusden.octopus.license.runner.buildstep

import java.net.URLDecoder

/**
 * A library id as people write it: `com.example:lib:1.0` for `pkg:maven/com.example/lib@1.0`, and
 * the file name for a file known only by its checksum. An id of another form stays as it is.
 */
object LibraryName {
    private const val PACKAGE_URL = "pkg:"
    private const val CHECKSUM_ONLY = "generic://"

    fun of(library: String): String =
        when {
            library.startsWith(PACKAGE_URL) -> ofPackageUrl(library.removePrefix(PACKAGE_URL))
            library.startsWith(CHECKSUM_ONLY) -> library.removePrefix(CHECKSUM_ONLY).substringAfter('/')
            else -> library
        }

    private fun ofPackageUrl(typed: String): String {
        val type = typed.substringBefore('/')
        val path = typed.substringAfter('/').substringBefore('?').substringBefore('#')
        val versionAt = path.lastIndexOf('@').takeIf { it > 0 } ?: path.length
        val name = path.take(versionAt).let { if (type == "maven") it.replace('/', ':') else it }
        val version = path.drop(versionAt + 1)
        return decoded(if (version.isEmpty()) name else "$name:$version")
    }

    // URLDecoder reads "+" as a space, which a package URL does not.
    private fun decoded(text: String) = runCatching { URLDecoder.decode(text.replace("+", "%2B"), Charsets.UTF_8) }.getOrDefault(text)
}
