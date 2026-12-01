package org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.client

import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.PublicHttp
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.PublicHttp.Companion.encode
import org.octopusden.octopus.license.inventory.model.PackageId
import java.util.Base64

/** deps.dev: licenses of Go module versions, and the packages a file's sha256 was published in. */
internal class DepsDevClient(
    baseUrl: String,
    private val http: PublicHttp,
) {
    private val api = "${baseUrl.trimEnd('/')}/v3"

    /** [version] as Go writes it, with its `v`. */
    fun goLicenses(
        module: String,
        version: String,
    ): Set<String>? =
        http
            .json(SOURCE, "$api/systems/go/packages/${encode(module)}/versions/${encode(version)}")
            ?.get("licenses")
            ?.map { it.asText() }
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?.ifEmpty { null }

    /** Every Maven package version whose published files include one with this sha256, in deps.dev's order. */
    fun mavenBySha256(sha256: String): List<PackageId.Purl> {
        val hash = Base64.getEncoder().encodeToString(sha256.chunked(2).map { it.toInt(HEX).toByte() }.toByteArray())
        val answer = http.json(SOURCE, "$api/query?hash.type=SHA256&hash.value=${encode(hash)}") ?: return emptyList()
        return answer
            .path("results")
            .map { it.path("version").path("versionKey") }
            .filter { it.path("system").asText() == MAVEN }
            .mapNotNull { key ->
                val (group, artifact) = key
                    .path("name")
                    .asText()
                    .split(':')
                    .takeIf { it.size == 2 } ?: return@mapNotNull null
                PackageId.maven(group, artifact, key.path("version").asText())
            }
    }

    companion object {
        const val SOURCE = "deps.dev"
        private const val MAVEN = "MAVEN"
        private const val HEX = 16
    }
}
