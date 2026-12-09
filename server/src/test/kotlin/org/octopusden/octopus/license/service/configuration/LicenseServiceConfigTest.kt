package org.octopusden.octopus.license.service.configuration

import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.octopusden.octopus.license.evaluation.LicenseEvaluator
import org.octopusden.octopus.license.inventory.LicenseInventoryScanner
import org.octopusden.octopus.license.inventory.model.OwnershipRules
import org.octopusden.octopus.license.inventory.model.PackageId
import org.octopusden.octopus.license.notices.CopyrightNoticeFinder
import org.octopusden.octopus.license.notices.model.NoticeOutcome
import org.octopusden.octopus.license.policy.LicensePolicySource
import org.octopusden.octopus.license.target.LicenseTargetResolver
import org.octopusden.octopus.license.target.model.ConfiguredExclusion
import org.octopusden.octopus.license.trust.TrustGrader
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import java.time.Duration

class LicenseServiceConfigTest {
    private val contextRunner = ApplicationContextRunner()
        .withUserConfiguration(
            PropertiesConfig::class.java,
            LicenseServiceConfig::class.java,
            OwnershipConfig::class.java,
            AssessmentConfig::class.java,
            NoticesConfig::class.java,
        ).withBean(MeterRegistry::class.java, { SimpleMeterRegistry() })

    private fun withAllSettings() = contextRunner.withPropertyValues(*REQUIRED)

    @ParameterizedTest
    @ValueSource(
        strings = [
            "components-registry-service.url",
            "bitbucket.host",
            "bitbucket.token",
            "artifactory.url",
            "artifactory.token",
            "license-service.license-registry.project",
            "license-service.license-registry.repository",
            "license-service.ownership.internal-groups",
            "license-service.notices.repositories.maven",
            "license-service.notices.repositories.npm",
            "license-service.notices.repositories.golang",
            "license-service.notices.repositories.pypi",
            "license-service.notices.repositories.pub",
        ],
    )
    @DisplayName("without a required setting the service does not start, and says which property is missing")
    fun settingIsRequired(setting: String) {
        // Blank, not left out: an environment variable such as ARTIFACTORY_URL on a build agent would fill a missing one.
        contextRunner
            .withPropertyValues(*REQUIRED.map { if (it.startsWith("$setting=")) "$setting=" else it }.toTypedArray())
            .run { context ->
                val failure = requireNotNull(context.startupFailure) { "the context should fail to start" }
                val messages = generateSequence(failure as Throwable) { it.cause }.mapNotNull { it.message }.toList()
                assertTrue(messages.any { setting in it }, messages.toString())
            }
    }

    @Test
    @DisplayName("the systems are read from the keys every service shares, not from under license-service")
    fun sharedKeys() {
        withAllSettings().run { context ->
            assertEquals(
                ComponentsRegistryServiceProperties("http://localhost:1"),
                context.getBean(ComponentsRegistryServiceProperties::class.java),
            )
            assertEquals(BitbucketProperties("http://localhost:2", "bitbucket-token"), context.getBean(BitbucketProperties::class.java))
            assertEquals(
                ArtifactoryProperties("http://localhost:3", "artifactory-token"),
                context.getBean(ArtifactoryProperties::class.java),
            )
        }
    }

    @Test
    @DisplayName("with every setting the resolver, the policy source, the scanner, the evaluator and the grader are wired")
    fun everythingIsWired() {
        withAllSettings().run { context ->
            assertEquals(1, context.getBeansOfType(LicenseTargetResolver::class.java).size)
            assertEquals(1, context.getBeansOfType(LicensePolicySource::class.java).size)
            assertEquals(1, context.getBeansOfType(LicenseInventoryScanner::class.java).size)
            assertEquals(1, context.getBeansOfType(LicenseEvaluator::class.java).size)
            assertEquals(1, context.getBeansOfType(TrustGrader::class.java).size)
        }
    }

    @Test
    @DisplayName("a configured exclusion binds a comma-separated component list and one reason")
    fun configuredExclusionsBind() {
        withAllSettings()
            .withPropertyValues(
                "license-service.exclusions[0].components=test_user_guides, test_admin_guides",
                "license-service.exclusions[0].reason=Documentation component",
            ).run { context ->
                assertEquals(
                    listOf(ConfiguredExclusion(listOf("test_user_guides", "test_admin_guides"), "Documentation component")),
                    context.getBean(LicenseServiceProperties::class.java).exclusions,
                )
            }
    }

    @Test
    @DisplayName("D9: the license registry is checked every 15 minutes, and retried every minute until it loads")
    fun licenseRegistryIntervalDefaults() {
        withAllSettings().run { context ->
            val registry = context.getBean(LicenseServiceProperties::class.java).licenseRegistry
            assertEquals(Duration.ofMinutes(15), registry.refreshInterval)
            assertEquals(Duration.ofMinutes(1), registry.retryInterval)
        }
    }

    @Test
    @DisplayName("D10: Xray is waited for 5 minutes per scan, polled every 10 seconds")
    fun xrayDefaults() {
        withAllSettings().run { context ->
            val xray = context.getBean(LicenseServiceProperties::class.java).xray
            assertEquals(Duration.ofMinutes(5), xray.scanTimeout)
            assertEquals(Duration.ofSeconds(10), xray.scanPollInterval)
        }
    }

    private fun startupMessages(context: org.springframework.boot.test.context.assertj.AssertableApplicationContext): List<String> {
        val failure = requireNotNull(context.startupFailure) { "the context should fail to start" }
        return generateSequence(failure as Throwable) { it.cause }.mapNotNull { it.message }.toList()
    }

    @Test
    @DisplayName("an old repository prefix p still reads as the pattern p*local, so the current configuration keeps working")
    fun prefixesAsPatterns() {
        withAllSettings().run { context ->
            assertEquals(listOf("rnd-*local"), context.getBean(OwnershipRules::class.java).ownRepositories)
        }
    }

    @Test
    @DisplayName("an old prefix that already ends in local still names that repository itself, as its prefix and local ending overlapped")
    fun prefixEndingInLocal() {
        withAllSettings()
            .withPropertyValues("license-service.ownership.own-repository-prefixes=rnd-maven-local")
            .run { context ->
                assertEquals(
                    listOf("rnd-maven-local*local", "rnd-maven-localocal", "rnd-maven-local"),
                    context.getBean(OwnershipRules::class.java).ownRepositories,
                )
            }
    }

    @Test
    @DisplayName("an old prefix that ends in the start of local still names the repository it completes, as the two overlapped in part")
    fun prefixEndingInPartOfLocal() {
        withAllSettings()
            .withPropertyValues("license-service.ownership.own-repository-prefixes=rnd-maven-loc")
            .run { context ->
                assertEquals(
                    listOf("rnd-maven-loc*local", "rnd-maven-local"),
                    context.getBean(OwnershipRules::class.java).ownRepositories,
                )
            }
    }

    @Test
    @DisplayName("repository patterns and old prefixes are joined")
    fun patternsAndPrefixesJoined() {
        withAllSettings()
            .withPropertyValues("license-service.ownership.own-repositories=rnd-*-local, rnd-*-cold-cache")
            .run { context ->
                assertEquals(
                    listOf("rnd-*-local", "rnd-*-cold-cache", "rnd-*local"),
                    context.getBean(OwnershipRules::class.java).ownRepositories,
                )
            }
    }

    @Test
    @DisplayName("only repository patterns, no old prefixes: the service starts")
    fun patternsOnly() {
        withAllSettings()
            .withPropertyValues(
                "license-service.ownership.own-repository-prefixes=",
                "license-service.ownership.own-repositories=rnd-*-local",
            ).run { context ->
                assertEquals(listOf("rnd-*-local"), context.getBean(OwnershipRules::class.java).ownRepositories)
            }
    }

    @Test
    @DisplayName("without any own repository the service does not start, and names own-repositories")
    fun noOwnRepository() {
        withAllSettings()
            .withPropertyValues("license-service.ownership.own-repository-prefixes=")
            .run { context ->
                val messages = startupMessages(context)
                assertTrue(messages.any { "license-service.ownership.own-repositories" in it }, messages.toString())
            }
    }

    @Test
    @DisplayName("without a cold Artifactory URL the service starts, and asks the main Artifactory only")
    fun coldArtifactoryUnset() {
        withAllSettings().run { context ->
            assertEquals(null, context.startupFailure)
            assertEquals(null, context.getBean(LicenseServiceProperties::class.java).coldArtifactory.url)
        }
    }

    @Test
    @DisplayName("a cold Artifactory URL and token bind")
    fun coldArtifactoryBinds() {
        withAllSettings()
            .withPropertyValues(
                "license-service.cold-artifactory.url=http://localhost:4",
                "license-service.cold-artifactory.token=cold-token",
            ).run { context ->
                assertEquals(
                    ColdArtifactoryProperties("http://localhost:4", "cold-token"),
                    context.getBean(LicenseServiceProperties::class.java).coldArtifactory,
                )
                assertEquals(1, context.getBeansOfType(LicenseInventoryScanner::class.java).size)
            }
    }

    @Test
    @DisplayName("a cold Artifactory URL without a token stops the service, naming the token")
    fun coldArtifactoryWithoutToken() {
        withAllSettings()
            .withPropertyValues("license-service.cold-artifactory.url=http://localhost:4")
            .run { context ->
                val messages = startupMessages(context)
                assertTrue(messages.any { "license-service.cold-artifactory.token" in it }, messages.toString())
            }
    }

    @Test
    @DisplayName("internal names per package type bind and reach the ownership rules")
    fun internalNamesBind() {
        withAllSettings()
            .withPropertyValues(
                "license-service.ownership.internal-names.golang=git.example.com, github.com/ex/logview",
                "license-service.ownership.internal-names.helm=observability-suite",
            ).run { context ->
                assertEquals(
                    mapOf("golang" to listOf("git.example.com", "github.com/ex/logview"), "helm" to listOf("observability-suite")),
                    context.getBean(OwnershipRules::class.java).internalNames,
                )
            }
    }

    @Test
    @DisplayName("without internal names the service starts with none")
    fun internalNamesUnset() {
        withAllSettings().run { context ->
            assertEquals(emptyMap<String, List<String>>(), context.getBean(OwnershipRules::class.java).internalNames)
        }
    }

    @Test
    @DisplayName("the copyright notice finder is wired, with the notices settings' defaults (D10)")
    fun noticesDefaults() {
        withAllSettings().run { context ->
            assertEquals(1, context.getBeansOfType(CopyrightNoticeFinder::class.java).size)
            assertEquals(
                NoticesProperties(
                    readThreads = 16,
                    cacheSize = 20_000,
                    readTimeout = Duration.ofMinutes(2),
                    reportBudget = Duration.ofMinutes(10),
                    repositories = SAMPLE_REPOSITORIES,
                ),
                context.getBean(LicenseServiceProperties::class.java).notices,
            )
        }
    }

    @Test
    @DisplayName("stopping the service closes the finder: a report still asking gets UNKNOWN, never a wait (D10)")
    fun noticesClosedOnStop() {
        lateinit var finder: CopyrightNoticeFinder
        withAllSettings().run { context -> finder = context.getBean(CopyrightNoticeFinder::class.java) }
        val purl = PackageId.Purl("npm", "left-pad", "1.3.0")
        assertEquals(NoticeOutcome.UNKNOWN, finder.find(setOf(purl)).getValue(purl).outcome)
    }

    @Test
    @DisplayName("the notices settings bind from license-service.notices")
    fun noticesBind() {
        withAllSettings()
            .withPropertyValues(
                "license-service.notices.read-threads=4",
                "license-service.notices.cache-size=100",
                "license-service.notices.read-timeout=PT30S",
                "license-service.notices.report-budget=PT5M",
            ).run { context ->
                assertEquals(
                    NoticesProperties(4, 100, Duration.ofSeconds(30), Duration.ofMinutes(5), SAMPLE_REPOSITORIES),
                    context.getBean(LicenseServiceProperties::class.java).notices,
                )
            }
    }

    @Test
    @DisplayName("a maven key in internal names stops the service, naming internal-groups as the Maven list")
    fun internalNamesMavenKey() {
        withAllSettings()
            .withPropertyValues("license-service.ownership.internal-names.maven=org.example")
            .run { context ->
                val failure = requireNotNull(context.startupFailure) { "the context should fail to start" }
                val messages = generateSequence(failure as Throwable) { it.cause }.mapNotNull { it.message }.toList()
                assertTrue(messages.any { "license-service.ownership.internal-groups" in it }, messages.toString())
            }
    }

    @EnableConfigurationProperties(
        LicenseServiceProperties::class,
        ComponentsRegistryServiceProperties::class,
        BitbucketProperties::class,
        ArtifactoryProperties::class,
    )
    class PropertiesConfig

    private companion object {
        val SAMPLE_REPOSITORIES = NoticesRepositoriesProperties("maven-sample", "npm-sample", "go-sample", "pypi-sample", "pub-sample")

        val REQUIRED =
            arrayOf(
                "components-registry-service.url=http://localhost:1",
                "bitbucket.host=http://localhost:2",
                "bitbucket.token=bitbucket-token",
                "artifactory.url=http://localhost:3",
                "artifactory.token=artifactory-token",
                "license-service.license-registry.project=SAMPLE",
                "license-service.license-registry.repository=sample-license-registry",
                "license-service.ownership.internal-groups=org.example",
                "license-service.ownership.own-repository-prefixes=rnd-",
                "license-service.notices.repositories.maven=maven-sample",
                "license-service.notices.repositories.npm=npm-sample",
                "license-service.notices.repositories.golang=go-sample",
                "license-service.notices.repositories.pypi=pypi-sample",
                "license-service.notices.repositories.pub=pub-sample",
            )
    }
}
