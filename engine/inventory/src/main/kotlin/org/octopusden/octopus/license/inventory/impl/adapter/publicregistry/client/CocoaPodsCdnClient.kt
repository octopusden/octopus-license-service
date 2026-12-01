package org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.client

import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.PublicHttp
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.PublicHttp.Companion.encode
import java.security.MessageDigest

/** The CocoaPods CDN: the license a pod's podspec declares for one version, as written there. */
internal class CocoaPodsCdnClient(
    baseUrl: String,
    private val http: PublicHttp,
) {
    private val specs = "${baseUrl.trimEnd('/')}/Specs"

    /** [pod] is a root pod, never a subspec. */
    fun license(
        pod: String,
        version: String,
    ): Set<String>? {
        val license =
            http.json(SOURCE, "$specs/${shard(pod)}/${encode(pod)}/${encode(version)}/${encode(pod)}.podspec.json")?.get("license")
                ?: return null
        val name = if (license.isObject) license.path("type").asText() else license.asText()
        return name.trim().takeIf { it.isNotEmpty() }?.let(::setOf)
    }

    companion object {
        const val SOURCE = "CocoaPods"
        private const val SHARD_DEPTH = 3

        /** The CDN's folder of a pod: the first three hex characters of the md5 of its name, one per level. */
        fun shard(pod: String): String =
            MessageDigest
                .getInstance("MD5")
                .digest(pod.toByteArray())
                .joinToString("") { "%02x".format(it) }
                .take(SHARD_DEPTH)
                .toList()
                .joinToString("/")
    }
}
