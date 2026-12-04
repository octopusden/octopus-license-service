package org.octopusden.octopus.license.inventory.impl.adapter

import org.octopusden.octopus.infrastructure.artifactory.client.ArtifactoryClassicClient
import org.octopusden.octopus.infrastructure.client.commons.ClientParametersProvider
import org.octopusden.octopus.infrastructure.client.commons.StandardBearerTokenCredentialProvider
import org.octopusden.octopus.infrastructure.xray.client.XrayClassicClient
import org.octopusden.octopus.license.inventory.impl.adapter.artifactory.ArtifactoryArtifactStore
import org.octopusden.octopus.license.inventory.impl.adapter.artifactory.ArtifactoryBuildRecords
import org.octopusden.octopus.license.inventory.impl.adapter.xray.XrayBinaryScanner
import org.octopusden.octopus.license.inventory.impl.adapter.xray.XrayLicenseDatabase
import org.octopusden.octopus.license.inventory.impl.port.ScanPorts
import org.octopusden.octopus.license.inventory.model.ArtifactoryAccess
import java.time.Duration

/**
 * The four ports over one JFrog platform, and the cold Artifactory's store when there is one; the
 * clients are built once, the ports per scan with that scan's Xray wait.
 */
internal class JfrogPorts(
    url: String,
    token: String,
    private val xrayPoll: Duration,
    cold: ArtifactoryAccess? = null,
) {
    private val parameters = parameters(url, token)
    private val artifactory = ArtifactoryClassicClient(parameters)
    private val xray = XrayClassicClient(parameters)
    private val calls = JfrogCalls()
    private val coldArtifactory = cold?.let { ArtifactoryClassicClient(parameters(it.url, it.token)) }

    fun create(xrayWait: Duration) =
        ScanPorts(
            records = ArtifactoryBuildRecords(artifactory, calls),
            store = ArtifactoryArtifactStore(artifactory, calls),
            scanner = XrayBinaryScanner(xray, calls, xrayWait, xrayPoll),
            database = XrayLicenseDatabase(xray, calls),
            coldStore = coldArtifactory?.let { ArtifactoryArtifactStore(it, calls, JfrogCalls.COLD_ARTIFACTORY) },
        )

    private fun parameters(
        url: String,
        token: String,
    ) = object : ClientParametersProvider {
        override fun getApiUrl() = url.trimEnd('/')

        override fun getAuth() = StandardBearerTokenCredentialProvider(token)
    }
}
