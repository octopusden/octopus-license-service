package org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.client

import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.PublicHttp
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.PublicHttp.Companion.encode
import java.net.http.HttpResponse

/**
 * GitHub: the license GitHub detects in a repository's default branch, not in any one version.
 * Without [token], GitHub allows 60 calls an hour per address.
 */
internal class GitHubClient(
    baseUrl: String,
    private val token: String?,
    private val http: PublicHttp,
) {
    private val api = baseUrl.trimEnd('/')

    fun repositoryLicense(
        owner: String,
        repository: String,
    ): Set<String>? {
        val headers =
            buildMap {
                put("Accept", "application/vnd.github+json")
                token?.takeIf { it.isNotBlank() }?.let { put("Authorization", "Bearer $it") }
            }
        return http
            .json(SOURCE, "$api/repos/${encode(owner)}/${encode(repository)}/license", headers, ::isRateLimited)
            ?.path("license")
            ?.path("spdx_id")
            ?.asText()
            ?.takeIf { it.isNotBlank() && it != NO_ASSERTION }
            ?.let(::setOf)
    }

    /** GitHub answers an exhausted limit with 403, and with 403 also a repository it hides. */
    private fun isRateLimited(response: HttpResponse<String>) =
        response.statusCode() == HTTP_FORBIDDEN &&
            response.headers().firstValue("x-ratelimit-remaining").orElse(null) == "0"

    companion object {
        const val SOURCE = "GitHub"
        private const val HTTP_FORBIDDEN = 403
        private const val NO_ASSERTION = "NOASSERTION"
    }
}
