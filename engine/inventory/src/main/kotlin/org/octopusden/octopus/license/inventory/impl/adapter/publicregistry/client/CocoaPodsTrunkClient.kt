package org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.client

import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.PublicHttp
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.PublicHttp.Companion.encode

/**
 * CocoaPods trunk: the license a pod's podspec declares for one version, as written there. Trunk
 * answers with a redirect to the podspec in the public Specs repository on GitHub.
 */
internal class CocoaPodsTrunkClient(
    baseUrl: String,
    private val http: PublicHttp,
) {
    private val pods = "${baseUrl.trimEnd('/')}/api/v1/pods"

    /** [pod] is a root pod, never a subspec. */
    fun license(
        pod: String,
        version: String,
    ): Set<String>? {
        val license = http.json(SOURCE, "$pods/${encode(pod)}/specs/${encode(version)}")?.get("license") ?: return null
        val name = if (license.isObject) license.path("type").asText() else license.asText()
        return name.trim().takeIf { it.isNotEmpty() }?.let(::setOf)
    }

    companion object {
        const val SOURCE = "CocoaPods"
    }
}
