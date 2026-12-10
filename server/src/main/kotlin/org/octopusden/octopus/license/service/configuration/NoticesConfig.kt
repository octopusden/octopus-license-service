package org.octopusden.octopus.license.service.configuration

import io.micrometer.core.instrument.MeterRegistry
import org.octopusden.octopus.license.inventory.model.ArtifactoryAccess
import org.octopusden.octopus.license.notices.CopyrightNoticeFinder
import org.octopusden.octopus.license.notices.impl.CachingCopyrightNoticeFinder
import org.octopusden.octopus.license.notices.model.PackageRepositories
import org.octopusden.octopus.license.service.service.impl.NoticeLookupMetrics
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * The copyright notice lookup of a FULL report (notices design, Decisions 10 and 13). It reads the main
 * Artifactory with the scanner's URL and token.
 */
@Configuration
class NoticesConfig(
    private val properties: LicenseServiceProperties,
    private val artifactory: ArtifactoryProperties,
) {
    /** One pool for every report's reads, so the load on Artifactory doesn't grow with the generation threads. */
    @Bean(destroyMethod = "shutdownNow")
    fun noticeReadPool(): ExecutorService {
        val count = AtomicInteger()
        return Executors.newFixedThreadPool(properties.notices.readThreads) { task ->
            Thread(task, "notice-read-${count.incrementAndGet()}").apply { isDaemon = true }
        }
    }

    /** Closed before [noticeReadPool] is stopped, so no report waits for a read the pool discards. */
    @Bean(destroyMethod = "close")
    fun copyrightNoticeFinder(
        noticeReadPool: ExecutorService,
        meterRegistry: MeterRegistry,
    ): CopyrightNoticeFinder =
        CachingCopyrightNoticeFinder(
            ArtifactoryAccess(
                requireNotNull(artifactory.url?.takeIf { it.isNotBlank() }) { "artifactory.url is not set" },
                requireNotNull(artifactory.token?.takeIf { it.isNotBlank() }) { "artifactory.token is not set" },
            ),
            repositories(properties.notices.repositories),
            properties.notices.readTimeout,
            properties.notices.cacheSize,
            properties.notices.reportBudget,
            noticeReadPool,
            NoticeLookupMetrics(meterRegistry)::record,
        )

    private fun repositories(settings: NoticesRepositoriesProperties) =
        PackageRepositories(
            required(settings.maven, "maven"),
            required(settings.npm, "npm"),
            required(settings.golang, "golang"),
            required(settings.pypi, "pypi"),
            required(settings.pub, "pub"),
        )

    private fun required(
        value: String?,
        type: String,
    ) = requireNotNull(value?.trim()?.takeIf { it.isNotEmpty() }) { "license-service.notices.repositories.$type is not set" }
}
