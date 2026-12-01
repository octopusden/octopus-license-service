package org.octopusden.octopus.license.inventory.impl.adapter

import org.octopusden.octopus.infrastructure.artifactory.client.ArtifactoryClassicClient
import org.octopusden.octopus.infrastructure.client.commons.ClientParametersProvider
import org.octopusden.octopus.infrastructure.client.commons.StandardBearerTokenCredentialProvider
import org.octopusden.octopus.infrastructure.xray.client.XrayClassicClient
import org.octopusden.octopus.license.inventory.impl.adapter.artifactory.ArtifactoryArtifactStore
import org.octopusden.octopus.license.inventory.impl.adapter.artifactory.ArtifactoryBuildRecords
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.PublicSources
import org.octopusden.octopus.license.inventory.impl.adapter.xray.XrayBinaryScanner
import org.octopusden.octopus.license.inventory.impl.adapter.xray.XrayLicenseDatabase
import org.octopusden.octopus.license.inventory.impl.port.PublicRegistry
import org.octopusden.octopus.license.inventory.impl.port.ScanPorts
import org.octopusden.octopus.license.inventory.model.ArtifactoryAccess
import org.octopusden.octopus.license.inventory.model.PublicSourcesAccess
import java.time.Duration

/**
 * The four ports over one JFrog platform, the cold Artifactory's store when there is one, and the
 * public registries when enabled; the clients are built once, the ports per scan with that scan's
 * Xray wait.
 */
internal class JfrogPorts(
    url: String,
    token: String,
    private val xrayPoll: Duration,
    cold: ArtifactoryAccess? = null,
    publicSources: PublicSourcesAccess? = null,
) {
    private val parameters = parameters(url, token)
    private val artifactory = ArtifactoryClassicClient(parameters)
    private val xray = XrayClassicClient(parameters)
    private val calls = JfrogCalls()
    private val coldArtifactory = cold?.let { ArtifactoryClassicClient(parameters(it.url, it.token)) }
    private val public = publicSources?.let(::PublicSources)

    fun create(xrayWait: Duration) =
        ScanPorts(
            records = ArtifactoryBuildRecords(artifactory, calls),
            store = ArtifactoryArtifactStore(artifactory, calls),
            scanner = XrayBinaryScanner(xray, calls, xrayWait, xrayPoll),
            database = XrayLicenseDatabase(xray, calls),
            coldStore = coldArtifactory?.let { ArtifactoryArtifactStore(it, calls) },
            publicRegistry = public?.forScan() ?: PublicRegistry.None,
        )

    private fun parameters(
        url: String,
        token: String,
    ) = object : ClientParametersProvider {
        override fun getApiUrl() = url.trimEnd('/')

        override fun getAuth() = StandardBearerTokenCredentialProvider(token)
    }
}
