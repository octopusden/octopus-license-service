package org.octopusden.octopus.license.inventory.model

import java.time.Duration

/**
 * The public registries asked when Xray and Artifactory know nothing of an outside package: their
 * URLs, so a mirror or a stub can stand in, and how long an answer is reused across scans.
 *
 * @param gitHubToken a token without scopes; without one GitHub allows 60 calls an hour per address.
 * @param timeout of one request.
 */
data class PublicSourcesAccess(
    val depsDevUrl: String = "https://api.deps.dev",
    val pubDevUrl: String = "https://pub.dev",
    val cocoaPodsTrunkUrl: String = "https://trunk.cocoapods.org",
    val gitHubApiUrl: String = "https://api.github.com",
    val gitHubToken: String? = null,
    val timeout: Duration = Duration.ofSeconds(15),
    val cacheTtl: Duration = Duration.ofHours(24),
)
