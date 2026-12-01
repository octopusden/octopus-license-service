package org.octopusden.octopus.license.inventory.impl.adapter.publicregistry

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.octopusden.octopus.license.inventory.exception.PublicRegistryUnavailableException
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.StubRegistries.Companion.gitHubLicense
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.StubRegistries.Companion.goVersion
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.StubRegistries.Companion.podspec
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.StubRegistries.Companion.pubScore
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.client.CocoaPodsCdnClient
import org.octopusden.octopus.license.inventory.model.PackageId
import java.time.Duration

/** Each registry's client against the answers the real registry gives, as recorded on 2026-12-01. */
class PublicRegistryAdaptersTest {
    private val stub = StubRegistries()
    private val sources = PublicSources(stub.access(gitHubToken = "gh-token", timeout = Duration.ofMillis(500)))

    @AfterEach
    fun stop() = stub.close()

    @Test
    @DisplayName("deps.dev: a Go module version's licenses")
    fun goLicenses() {
        stub.answer(goVersion("github.com/blevesearch/segment", "v0.9.1"), 200, """{"licenses":["Apache-2.0"]}""")

        assertEquals(setOf("Apache-2.0"), sources.depsDev.goLicenses("github.com/blevesearch/segment", "v0.9.1"))
    }

    @Test
    @DisplayName("deps.dev: an unknown version is not known, an empty license list too")
    fun goUnknown() {
        stub.answer(goVersion("github.com/a/b", "v1.0.0"), 200, """{"licenses":[]}""")

        assertNull(sources.depsDev.goLicenses("github.com/a/b", "v1.0.0"))
        assertNull(sources.depsDev.goLicenses("github.com/a/b", "v2.0.0"))
    }

    @Test
    @DisplayName("deps.dev: 500, 429 and a timeout make it unavailable")
    fun unavailable() {
        stub.answer(goVersion("github.com/a/b", "v1"), 500)
        stub.answer(goVersion("github.com/a/b", "v2"), 429)
        stub.answer(goVersion("github.com/a/b", "v3"), 200, """{"licenses":["MIT"]}""", delay = Duration.ofSeconds(2))

        listOf("v1", "v2", "v3").forEach { version ->
            val e = assertThrows<PublicRegistryUnavailableException> { sources.depsDev.goLicenses("github.com/a/b", version) }
            assertEquals("deps.dev", e.source)
        }
    }

    @Test
    @DisplayName("deps.dev: a sha256 is asked as base64 and its Maven packages are kept, others dropped")
    fun bySha256() {
        stub.answer(
            "/v3/query?hash.type=SHA256&hash.value=q6urq6urq6urq6urq6urq6urq6urq6urq6urq6urq6s%3D",
            200,
            """{"results":[
              {"version":{"versionKey":{"system":"NPM","name":"tomcat","version":"1.0.0"}}},
              {"version":{"versionKey":{"system":"MAVEN","name":"org.apache.tomcat:tomcat-catalina-ha","version":"11.0.29"}}}]}""",
        )

        assertEquals(
            listOf(PackageId.parse("pkg:maven/org.apache.tomcat/tomcat-catalina-ha@11.0.29")),
            sources.depsDev.mavenBySha256("ab".repeat(32)),
        )
    }

    @Test
    @DisplayName("pub.dev: license tags in SPDX spelling; categories and 'unknown' are not licenses")
    fun pubDev() {
        stub.answer(pubScore("http"), 200, """{"tags":["sdk:dart","license:bsd-3-clause","license:fsf-libre","license:osi-approved"]}""")
        stub.answer(pubScore("odd"), 200, """{"tags":["license:unknown"]}""")
        stub.answer(pubScore("rare"), 200, """{"tags":["license:wtfpl"]}""")

        assertEquals(setOf("BSD-3-Clause"), sources.pubDev.licenses("http"))
        assertNull(sources.pubDev.licenses("odd"))
        assertEquals(setOf("wtfpl"), sources.pubDev.licenses("rare"))
        assertNull(sources.pubDev.licenses("absent"))
    }

    @Test
    @DisplayName("CocoaPods: the shard of a pod is the first three hex characters of its name's md5")
    fun shard() {
        assertEquals("d/a/2", CocoaPodsCdnClient.shard("Alamofire"))
        assertEquals("0/8/4", CocoaPodsCdnClient.shard("GoogleUtilities"))
    }

    @Test
    @DisplayName("CocoaPods: a license given as a string or as {type}")
    fun podLicense() {
        stub.answer(podspec("d/a/2", "Alamofire", "5.4.4"), 200, """{"name":"Alamofire","license":"MIT"}""")
        stub.answer(podspec("0/8/4", "GoogleUtilities", "7.13.3"), 200, """{"license":{"type":"Apache-2.0","file":"LICENSE"}}""")

        assertEquals(setOf("MIT"), sources.cocoaPods.license("Alamofire", "5.4.4"))
        assertEquals(setOf("Apache-2.0"), sources.cocoaPods.license("GoogleUtilities", "7.13.3"))
        assertNull(sources.cocoaPods.license("Alamofire", "0.0.1"))
    }

    @Test
    @DisplayName("GitHub: the repository's SPDX id, the token as a bearer token; NOASSERTION is not a license")
    fun gitHub() {
        stub.answer(gitHubLicense("SwiftyBeaver/SwiftyBeaver"), 200, """{"license":{"key":"mit","spdx_id":"MIT"}}""")
        stub.answer(gitHubLicense("a/custom"), 200, """{"license":{"key":"other","spdx_id":"NOASSERTION"}}""")

        assertEquals(setOf("MIT"), sources.gitHub.repositoryLicense("SwiftyBeaver", "SwiftyBeaver"))
        assertNull(sources.gitHub.repositoryLicense("a", "custom"))
        assertEquals("Bearer gh-token", stub.requests.first().headers["authorization"])
    }

    @Test
    @DisplayName("GitHub: 403 with the limit exhausted is unavailable; 403 otherwise is not known")
    fun gitHubLimit() {
        stub.answer(gitHubLicense("a/limited"), 403, """{"message":"API rate limit exceeded"}""", mapOf("x-ratelimit-remaining" to "0"))
        stub.answer(gitHubLicense("a/hidden"), 403, """{"message":"Forbidden"}""", mapOf("x-ratelimit-remaining" to "4999"))

        assertThrows<PublicRegistryUnavailableException> { sources.gitHub.repositoryLicense("a", "limited") }
        assertNull(sources.gitHub.repositoryLicense("a", "hidden"))
    }

    @Test
    @DisplayName("GitHub: no token, no Authorization header")
    fun gitHubWithoutToken() {
        val anonymous = PublicSources(stub.access())
        stub.answer(gitHubLicense("a/b"), 200, """{"license":{"spdx_id":"MIT"}}""")

        anonymous.gitHub.repositoryLicense("a", "b")

        assertNull(stub.requests.single().headers["authorization"])
    }
}
