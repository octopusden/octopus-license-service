package org.octopusden.octopus.license.inventory.impl.adapter.publicregistry

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.StubRegistries.Companion.gitHubLicense
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.StubRegistries.Companion.goVersion
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.StubRegistries.Companion.podspec
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.StubRegistries.Companion.pubScore
import org.octopusden.octopus.license.inventory.impl.port.data.PublicLicenses
import org.octopusden.octopus.license.inventory.model.PackageId
import java.time.Duration
import java.time.Instant

/** Ids as the run over every external component found them. */
class RoutingPublicRegistryTest {
    private val stub = StubRegistries()
    private var clock = Instant.parse("2026-12-01T00:00:00Z")
    private val sources = PublicSources(stub.access(timeout = Duration.ofMillis(500), cacheTtl = Duration.ofHours(24))) { clock }

    private fun purl(raw: String) = PackageId.parse(raw) as PackageId.Purl

    private fun exact(vararg names: String) = PublicLicenses(names.toSet(), exactVersion = true)

    private fun latest(vararg names: String) = PublicLicenses(names.toSet(), exactVersion = false)

    @AfterEach
    fun stop() = stub.close()

    @Test
    @DisplayName("Go: a published version is asked of deps.dev with its v, and GitHub is not asked")
    fun goPublished() {
        stub.answer(goVersion("github.com/blevesearch/segment", "v0.9.1"), 200, """{"licenses":["Apache-2.0"]}""")

        assertEquals(exact("Apache-2.0"), sources.forScan().licensesOf(purl("pkg:golang/github.com/blevesearch/segment@0.9.1")))
        assertEquals(0, stub.asked(gitHubLicense("blevesearch/segment")))
    }

    @Test
    @DisplayName("Go: a version already starting with v is not prefixed again")
    fun goWithV() {
        stub.answer(goVersion("github.com/a/b", "v1.2.0"), 200, """{"licenses":["MIT"]}""")

        assertEquals(exact("MIT"), sources.forScan().licensesOf(purl("pkg:golang/github.com/a/b@v1.2.0")))
    }

    @Test
    @DisplayName("Go: a version deps.dev does not know falls back to the repository on GitHub, not for this version exactly")
    fun goFallback() {
        stub.answer(gitHubLicense("grafana/memberlist"), 200, """{"license":{"spdx_id":"MPL-2.0"}}""")

        assertEquals(
            latest("MPL-2.0"),
            sources.forScan().licensesOf(purl("pkg:golang/github.com/grafana/memberlist@0.3.1-0.20251126142931-6f9f62ab6f86")),
        )
    }

    @Test
    @DisplayName("Go: (devel) and a build hash are no module versions; only GitHub is asked, by the path's repository")
    fun goSourceTree() {
        stub.answer(gitHubLicense("grafana/grafana"), 200, """{"license":{"spdx_id":"AGPL-3.0"}}""")
        val scan = sources.forScan()

        assertEquals(latest("AGPL-3.0"), scan.licensesOf(purl("pkg:golang/github.com/grafana/grafana/apps/dashboard@(devel)")))
        assertEquals(
            latest("AGPL-3.0"),
            scan.licensesOf(purl("pkg:golang/github.com/grafana/grafana@837cd696e86e4d4902e44347ddd74b3ff0f573d347a18d0e412d418b33446ece")),
        )
        assertEquals(0, stub.requests.count { it.target.startsWith("/v3/") })
        assertEquals(1, stub.asked(gitHubLicense("grafana/grafana")))
    }

    @Test
    @DisplayName("Go: off github.com, nothing but deps.dev")
    fun goOtherHost() {
        assertNull(sources.forScan().licensesOf(purl("pkg:golang/golang.org/x/text@0.14.0")))
        assertEquals(listOf(goVersion("golang.org/x/text", "v0.14.0")), stub.requests.map { it.target })
    }

    @Test
    @DisplayName("pub: the package's license whatever the version, so not for this version exactly")
    fun pub() {
        stub.answer(pubScore("http"), 200, """{"tags":["license:bsd-3-clause"]}""")

        assertEquals(latest("BSD-3-Clause"), sources.forScan().licensesOf(purl("pkg:pub/http@0.13.6")))
    }

    @Test
    @DisplayName("CocoaPods: a subspec is asked as its root pod at the purl's version")
    fun podSubspec() {
        stub.answer(podspec("GoogleUtilities", "7.13.3"), 200, """{"license":{"type":"Apache-2.0"}}""")
        val scan = sources.forScan()

        assertEquals(exact("Apache-2.0"), scan.licensesOf(purl("pkg:cocoapods/GoogleUtilities@7.13.3#Logger")))
        assertEquals(exact("Apache-2.0"), scan.licensesOf(purl("pkg:cocoapods/GoogleUtilities@7.13.3#Network")))
        assertEquals(1, stub.asked(podspec("GoogleUtilities", "7.13.3")))
    }

    @Test
    @DisplayName("Swift: the package's GitHub repository, not for this version exactly")
    fun swift() {
        stub.answer(gitHubLicense("SwiftyBeaver/SwiftyBeaver"), 200, """{"license":{"spdx_id":"MIT"}}""")

        assertEquals(latest("MIT"), sources.forScan().licensesOf(purl("pkg:swift/github.com/SwiftyBeaver/SwiftyBeaver@1.9.3")))
    }

    @Test
    @DisplayName("types without a public registry here are not asked")
    fun otherTypes() {
        val scan = sources.forScan()

        listOf("pkg:pypi/requests@2.31.0", "pkg:maven/a/b@1", "pkg:npm/react@18.2.0").forEach { assertNull(scan.licensesOf(purl(it))) }
        assertEquals(emptyList<StubRegistries.Request>(), stub.requests)
    }

    @Test
    @DisplayName("by sha256: the Maven answer whose artifact the file is named after, else the first by name and version")
    fun bySha256Choice() {
        val query = "/v3/query?hash.type=SHA256&hash.value=q6urq6urq6urq6urq6urq6urq6urq6urq6urq6urq6s%3D"
        stub.answer(
            query,
            200,
            """{"results":[
              {"version":{"versionKey":{"system":"MAVEN","name":"org.apache.tomcat.embed:tomcat-embed-core","version":"11.0.29"}}},
              {"version":{"versionKey":{"system":"MAVEN","name":"org.apache.tomcat:tomcat-catalina-ha","version":"11.0.29"}}}]}""",
        )
        val scan = sources.forScan()

        assertEquals(
            PackageId.parse("pkg:maven/org.apache.tomcat/tomcat-catalina-ha@11.0.29"),
            scan.mavenIdBySha256("ab".repeat(32), "catalina-ha.jar"),
        )
        assertEquals(
            PackageId.parse("pkg:maven/org.apache.tomcat.embed/tomcat-embed-core@11.0.29"),
            scan.mavenIdBySha256("ab".repeat(32), "renamed.jar"),
        )
        assertEquals(1, stub.asked(query))
    }

    @Test
    @DisplayName("a source that fails is not asked again in the scan, and every lookup it left is counted")
    fun stopsAfterFailure() {
        stub.answer(pubScore("a"), 503)
        stub.answer(pubScore("b"), 200, """{"tags":["license:mit"]}""")
        stub.answer(gitHubLicense("x/y"), 200, """{"license":{"spdx_id":"MIT"}}""")
        val scan = sources.forScan()

        assertNull(scan.licensesOf(purl("pkg:pub/a@1.0.0")))
        assertNull(scan.licensesOf(purl("pkg:pub/b@1.0.0")))
        assertEquals(latest("MIT"), scan.licensesOf(purl("pkg:swift/github.com/x/y@1.0.0")))

        assertEquals(0, stub.asked(pubScore("b")))
        assertEquals(mapOf("pub.dev" to 2), scan.unavailable())
    }

    @Test
    @DisplayName("Go: deps.dev failing leaves the module unasked; GitHub is not asked in its place")
    fun goNoFallbackOnFailure() {
        stub.answer(goVersion("github.com/a/b", "v1.0.0"), 500)

        val scan = sources.forScan()

        assertNull(scan.licensesOf(purl("pkg:golang/github.com/a/b@1.0.0")))
        assertEquals(0, stub.asked(gitHubLicense("a/b")))
        assertEquals(mapOf("deps.dev" to 1), scan.unavailable())
    }

    @Test
    @DisplayName("across scans an answer and a 'not known' are reused until the cache time, then asked again")
    fun cacheAcrossScans() {
        stub.answer(pubScore("http"), 200, """{"tags":["license:bsd-3-clause"]}""")
        val http = purl("pkg:pub/http@0.13.6")
        val absent = purl("pkg:pub/absent@1.0.0")

        sources.forScan().run {
            licensesOf(http)
            licensesOf(absent)
        }
        clock += Duration.ofHours(23)
        sources.forScan().run {
            licensesOf(http)
            licensesOf(absent)
        }
        assertEquals(1, stub.asked(pubScore("http")))
        assertEquals(1, stub.asked(pubScore("absent")))

        clock += Duration.ofHours(2)
        sources.forScan().licensesOf(http)
        assertEquals(2, stub.asked(pubScore("http")))
    }

    @Test
    @DisplayName("a failure is not reused by the next scan")
    fun failureNotCached() {
        stub.answer(pubScore("http"), 503)
        val first = sources.forScan()
        first.licensesOf(purl("pkg:pub/http@0.13.6"))

        stub.answer(pubScore("http"), 200, """{"tags":["license:mit"]}""")
        val second = sources.forScan()

        assertEquals(latest("MIT"), second.licensesOf(purl("pkg:pub/http@0.13.6")))
        assertEquals(emptyMap<String, Int>(), second.unavailable())
    }
}
