package org.octopusden.octopus.license.service.configuration

import io.micrometer.core.instrument.MeterRegistry
import org.octopusden.octopus.license.inventory.model.ArtifactoryAccess
import org.octopusden.octopus.license.notices.CopyrightNoticeFinder
import org.octopusden.octopus.license.notices.impl.CachingCopyrightNoticeFinder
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

    @Bean
    fun copyrightNoticeFinder(
        noticeReadPool: ExecutorService,
        meterRegistry: MeterRegistry,
    ): CopyrightNoticeFinder =
        CachingCopyrightNoticeFinder(
            ArtifactoryAccess(
                requireNotNull(artifactory.url?.takeIf { it.isNotBlank() }) { "artifactory.url is not set" },
                requireNotNull(artifactory.token?.takeIf { it.isNotBlank() }) { "artifactory.token is not set" },
            ),
            properties.notices.readTimeout,
            properties.notices.cacheSize,
            noticeReadPool,
            NoticeLookupMetrics(meterRegistry)::record,
        )
}
