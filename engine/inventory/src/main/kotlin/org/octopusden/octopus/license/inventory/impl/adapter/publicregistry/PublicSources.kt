package org.octopusden.octopus.license.inventory.impl.adapter.publicregistry

import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.client.CocoaPodsTrunkClient
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.client.DepsDevClient
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.client.GitHubClient
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.client.PubDevClient
import org.octopusden.octopus.license.inventory.impl.port.PublicRegistry
import org.octopusden.octopus.license.inventory.model.PublicSourcesAccess
import java.time.Instant

/** The registries' clients and their answers, built once and shared by every scan; [forScan] gives one scan its view. */
internal class PublicSources(
    access: PublicSourcesAccess,
    clock: () -> Instant = Instant::now,
) {
    private val http = PublicHttp(access.timeout)
    val depsDev = DepsDevClient(access.depsDevUrl, http)
    val pubDev = PubDevClient(access.pubDevUrl, http)
    val cocoaPods = CocoaPodsTrunkClient(access.cocoaPodsTrunkUrl, http)
    val gitHub = GitHubClient(access.gitHubApiUrl, access.gitHubToken, http)
    val cache = AnswerCache(access.cacheTtl, clock)

    fun forScan(): PublicRegistry = RoutingPublicRegistry(this)
}
