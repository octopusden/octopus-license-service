package org.octopusden.octopus.license.service

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.octopusden.octopus.license.client.LicenseServiceClient
import org.octopusden.octopus.license.client.impl.ClassicLicenseServiceClient
import org.octopusden.octopus.license.client.impl.LicenseServiceClientParametersProvider
import org.octopusden.octopus.license.core.dto.LicenseReportMode
import org.octopusden.octopus.license.core.dto.LicenseReportRequest
import org.octopusden.octopus.license.core.exception.ServiceBusyException
import org.octopusden.octopus.license.inventory.LicenseInventoryScanner
import org.octopusden.octopus.license.policy.LicensePolicySource
import org.octopusden.octopus.license.policy.model.LicensePolicy
import org.octopusden.octopus.license.service.service.GeneratedReport
import org.octopusden.octopus.license.service.service.LicenseReportGenerator
import org.octopusden.octopus.license.service.service.impl.EvaluatingLicenseReportGenerator
import org.octopusden.octopus.license.service.state.policy.LicensePolicyHolder
import org.octopusden.octopus.license.service.state.policy.LicensePolicyRefresherTest.FakeLicensePolicySource
import org.octopusden.octopus.license.service.state.report.LicenseReportStore
import org.octopusden.octopus.license.target.LicenseTargetResolver
import org.octopusden.octopus.license.target.model.ComponentVersion
import org.octopusden.octopus.license.target.model.DistributionSpec
import org.octopusden.octopus.license.target.model.LicenseTarget
import org.octopusden.octopus.license.target.model.TargetResolution
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * One generation thread and no queue: a report for another version while the first runs finds the
 * service busy. The same version would join the running report instead.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = [
        "license-service.generation-threads=1",
        "license-service.max-queued-reports=0",
        "components-registry-service.url=http://localhost:1",
        "bitbucket.host=http://localhost:1",
        "bitbucket.token=token",
        "artifactory.url=http://localhost:1",
        "artifactory.token=token",
        "license-service.license-registry.project=SAMPLE",
        "license-service.license-registry.repository=sample-license-registry",
        "license-service.ownership.internal-groups=org.example",
        "license-service.notices.repositories.maven=maven-sample",
        "license-service.notices.repositories.npm=npm-sample",
        "license-service.notices.repositories.golang=golang-sample",
        "license-service.notices.repositories.pypi=pypi-sample",
        "license-service.notices.repositories.pub=pub-sample",
        "license-service.ownership.own-repository-prefixes=rnd-",
    ],
)
class BusyServiceApiTest {
    @LocalServerPort
    private var port: Int = 0

    @Autowired
    private lateinit var generator: BlockingGenerator

    @Autowired
    private lateinit var licenseReportStore: LicenseReportStore

    private val client: LicenseServiceClient by lazy {
        ClassicLicenseServiceClient(
            object : LicenseServiceClientParametersProvider {
                override fun getApiUrl() = "http://localhost:$port"
            },
        )
    }

    @Autowired
    private lateinit var licenseReportExecutor: ThreadPoolTaskExecutor

    @Autowired
    private lateinit var policyHolder: LicensePolicyHolder

    @BeforeEach
    fun awaitPolicyLoaded() {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(GATE_TIMEOUT_SECONDS)
        while (policyHolder.current() == null && System.nanoTime() < deadline) {
            TimeUnit.MILLISECONDS.sleep(POLL_INTERVAL_MS)
        }
        requireNotNull(policyHolder.current()) { "the license policy did not load within $GATE_TIMEOUT_SECONDS s" }
    }

    @AfterEach
    fun releaseGeneration() {
        generator.gate.countDown()
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(GATE_TIMEOUT_SECONDS)
        while (licenseReportExecutor.activeCount > 0 && System.nanoTime() < deadline) {
            TimeUnit.MILLISECONDS.sleep(POLL_INTERVAL_MS)
        }
    }

    @Test
    @DisplayName("a report refused as busy is a ServiceBusyException and leaves nothing in the store")
    fun busyServiceRefusesReport() {
        client.startReport(LicenseReportRequest(COMPONENT, VERSION))
        val stored = licenseReportStore.ids()

        assertThrows<ServiceBusyException> { client.startReport(LicenseReportRequest(COMPONENT, OTHER_VERSION)) }
        assertEquals(stored, licenseReportStore.ids())
    }

    @Test
    @DisplayName("busy answers 503 with Retry-After in the error envelope")
    fun busyAnswersServiceUnavailable() {
        client.startReport(LicenseReportRequest(COMPONENT, VERSION))

        val response = HttpClient.newHttpClient().send(
            HttpRequest
                .newBuilder(URI("http://localhost:$port/rest/api/1/license-reports"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""{"component":"$COMPONENT","version":"$OTHER_VERSION"}"""))
                .build(),
            HttpResponse.BodyHandlers.ofString(),
        )

        assertEquals(HTTP_SERVICE_UNAVAILABLE, response.statusCode())
        assertTrue(response.body().startsWith("""{"error":{"code":503,"""), response.body())
        assertTrue(response.headers().firstValue("Retry-After").isPresent)
    }

    class BlockingGenerator(
        private val delegate: LicenseReportGenerator,
    ) : LicenseReportGenerator {
        @Volatile
        var gate = CountDownLatch(1)

        override fun generate(
            target: LicenseTarget,
            mode: LicenseReportMode,
            policy: LicensePolicy,
        ): GeneratedReport {
            gate.await(GATE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            gate = CountDownLatch(1)
            return delegate.generate(target, mode, policy)
        }
    }

    @TestConfiguration
    class BlockingGeneratorConfig {
        @Bean
        @Primary
        fun loadedLicensePolicySource(): LicensePolicySource = FakeLicensePolicySource()

        @Bean
        @Primary
        fun blockingGenerator(delegate: EvaluatingLicenseReportGenerator) = BlockingGenerator(delegate)

        @Bean
        @Primary
        fun emptyInventoryScanner(): LicenseInventoryScanner = FakeInventoryScanner()

        @Bean
        @Primary
        fun resolvingTargetResolver() =
            object : LicenseTargetResolver {
                override fun resolve(
                    component: String,
                    version: String,
                ) = TargetResolution.Resolved(
                    LicenseTarget(
                        ComponentVersion(component, version),
                        listOf(version),
                        "GRADLE",
                        emptySet(),
                        true,
                        DistributionSpec(emptyList(), emptyList()),
                    ),
                )
            }
    }

    private companion object {
        const val COMPONENT = "some-component"
        const val VERSION = "1.2.3"
        const val OTHER_VERSION = "2.0.0"
        const val HTTP_SERVICE_UNAVAILABLE = 503
        const val GATE_TIMEOUT_SECONDS = 10L
        const val POLL_INTERVAL_MS = 20L
    }
}
