package org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.client

import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.PublicHttp
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.PublicHttp.Companion.encode

/**
 * pub.dev: the license of a Dart package, read from the `license:` tags of its score. pub.dev
 * analyses only the latest version, so every version gets that one's license.
 */
internal class PubDevClient(
    baseUrl: String,
    private val http: PublicHttp,
) {
    private val api = "${baseUrl.trimEnd('/')}/api"

    fun licenses(name: String): Set<String>? =
        http
            .json(SOURCE, "$api/packages/${encode(name)}/score")
            ?.path("tags")
            ?.map { it.asText() }
            ?.filter { it.startsWith(TAG) }
            ?.map { it.removePrefix(TAG) }
            ?.filter { it !in NOT_LICENSES }
            ?.map { SPDX[it] ?: it }
            ?.toSet()
            ?.ifEmpty { null }

    companion object {
        const val SOURCE = "pub.dev"
        private const val TAG = "license:"

        /** Categories pub.dev tags next to the license, and its tag for a license it could not detect. */
        private val NOT_LICENSES = setOf("fsf-libre", "osi-approved", "unknown")

        /** pub.dev writes SPDX ids in lower case; the registry's names are the SPDX spelling. */
        private val SPDX =
            listOf(
                "0BSD",
                "AGPL-3.0",
                "Apache-2.0",
                "Artistic-2.0",
                "BSD-2-Clause",
                "BSD-3-Clause",
                "BSL-1.0",
                "CC0-1.0",
                "EPL-1.0",
                "EPL-2.0",
                "GPL-2.0",
                "GPL-3.0",
                "ISC",
                "LGPL-2.1",
                "LGPL-3.0",
                "MIT",
                "MPL-2.0",
                "Unlicense",
                "Zlib",
            ).associateBy { it.lowercase() }
    }
}
