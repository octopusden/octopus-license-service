package org.octopusden.octopus.license.inventory.impl.shared

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.octopusden.octopus.license.inventory.impl.OWNERSHIP
import org.octopusden.octopus.license.inventory.model.PackageId

class OwnershipTest {
    private val ownership = Ownership(OWNERSHIP)
    private val sha256 = "cd".repeat(32)
    private val sdkAar = "org.example.sdk:sample-sdk:aar"

    private val withNames =
        Ownership(
            OWNERSHIP.copy(
                internalNames =
                    mapOf(
                        "golang" to listOf("git.example.com", "github.com/ex/logview"),
                        "cocoapods" to listOf("AuthenticationSdk"),
                        "helm" to listOf("observability-suite"),
                        "npm" to listOf("@ex"),
                    ),
            ),
        )

    @Test
    @DisplayName("a group or dependency id starting with an internal group is ours")
    fun internalGroup() {
        assertTrue(ownership.isInternalGroup("org.example.portal"))
        assertTrue(ownership.isInternalGroup("org.example.portal:portal-plugins:2.4.0"))
        assertFalse(ownership.isInternalGroup("com.google.guava"))
    }

    @Test
    @DisplayName("an internal group matches only up to a boundary: org.examples is not org.example (D11)")
    fun internalGroupBoundary() {
        assertTrue(ownership.isInternalGroup("org.example"))
        assertTrue(ownership.isInternalGroup("org.example:lib:1.0"))
        assertFalse(ownership.isInternalGroup("org.examples"))
        assertFalse(ownership.isInternalGroup("org.examplesoft:lib:1.0"))
    }

    @Test
    @DisplayName("a file named group.artifact-version.jar after an internal group is ours, as Gradle distributions name bundled jars")
    fun internalFileName() {
        assertTrue(ownership.isInternalFileName("org.example.parser-1.2.jar"))
        assertFalse(ownership.isInternalFileName("org.examples-1.2.jar"))
        assertFalse(ownership.isInternalFileName("netty-common-4.1.107.Final.jar"))
    }

    @Test
    @DisplayName("a repository is ours when it starts with an own prefix and ends with local")
    fun ownRepository() {
        assertTrue(ownership.isOwnRepository("rnd-maven-release-local"))
        assertFalse(ownership.isOwnRepository("rnd-maven-virtual"))
        assertFalse(ownership.isOwnRepository("maven-central-local"))
    }

    private fun ownsRepository(
        repo: String,
        vararg patterns: String,
    ) = Ownership(OWNERSHIP.copy(ownRepositories = patterns.toList())).isOwnRepository(repo)

    @Test
    @DisplayName("a repository is ours when its whole name matches a pattern, * matching any run of characters")
    fun ownRepositoryPattern() {
        assertTrue(ownsRepository("rnd-maven-release-local", "rnd-*-local"))
        assertTrue(ownsRepository("rnd-maven-release-cold-cache", "rnd-*-local", "rnd-*-cold-cache"))
        assertFalse(ownsRepository("rnd-maven-remote-cache", "rnd-*-local"))
        assertFalse(ownsRepository("xrnd-maven-local", "rnd-*-local"))
        assertFalse(ownsRepository("rnd-maven-local-old", "rnd-*-local"))
    }

    @Test
    @DisplayName("a pattern without * matches that name only")
    fun ownRepositoryExactName() {
        assertTrue(ownsRepository("vendor-builds", "vendor-builds"))
        assertFalse(ownsRepository("vendor-builds-local", "vendor-builds"))
    }

    @Test
    @DisplayName("every character of a pattern but * matches itself: a dot is not any character")
    fun ownRepositoryLiteralCharacters() {
        assertTrue(ownsRepository("rnd.x", "rnd.x"))
        assertFalse(ownsRepository("rndax", "rnd.x"))
        assertFalse(ownsRepository("rnd-x", "rnd[-]x"))
    }

    private fun isOurs(
        id: String,
        copyInOwnRepository: Boolean = false,
    ) = ownership.isOurs(PackageId.parse(id), OwnershipFacts(ownChecksums = if (copyInOwnRepository) setOf(sha256) else emptySet()))

    @Test
    @DisplayName("a Maven library is ours by its group, wherever it is stored (D2)")
    fun oursMaven() {
        assertTrue(isOurs("pkg:maven/org.example.portal/portal-plugins@2.4.0-118"))
        assertTrue(isOurs("pkg:maven/org.example/parser@1.2"))
        assertFalse(isOurs("pkg:maven/org.springframework/spring-core@6.1.4", copyInOwnRepository = true))
    }

    @Test
    @DisplayName("a checksum-only file named after an internal group is ours, with no copy in our repositories (D2)")
    fun oursChecksumOnlyByName() {
        assertTrue(isOurs("generic://sha256:$sha256/org.example.portal.portal-core-2.4.0.jar"))
    }

    @Test
    @DisplayName("any other checksum-only file is ours exactly when a copy is stored in one of our repositories (D2)")
    fun oursChecksumOnlyByCopy() {
        assertTrue(isOurs("generic://sha256:$sha256/vendor-blob.so", copyInOwnRepository = true))
        assertFalse(isOurs("generic://sha256:$sha256/vendor-blob.so", copyInOwnRepository = false))
    }

    @Test
    @DisplayName("a Maven id an SBOM wrote without a version is still ours by its group, as the prototype reads the rendering (D2)")
    fun oursMavenWithoutVersion() {
        assertTrue(isOurs("pkg:maven/org.example.portal/portal-plugins"))
        assertFalse(isOurs("pkg:maven/org.springframework/spring-core"))
    }

    private fun isOursByName(id: String) = withNames.isOurs(PackageId.parse(id), OwnershipFacts())

    @Test
    @DisplayName("a Go module under an internal name, followed by /, is ours")
    fun internalNameGo() {
        assertTrue(isOursByName("pkg:golang/git.example.com/system/config-service/core@v1.4.0"))
        assertTrue(isOursByName("pkg:golang/git.example.com@v1.0.0"))
    }

    @Test
    @DisplayName("an internal name matches only up to a boundary: git.example.community is not git.example.com")
    fun internalNameBoundary() {
        assertFalse(isOursByName("pkg:golang/git.example.community/tools@v1.0.0"))
    }

    @Test
    @DisplayName("an exact module path as an internal name matches that module and its packages only")
    fun internalNameExactPath() {
        assertTrue(isOursByName("pkg:golang/github.com/ex/logview@v0.3.0"))
        assertTrue(isOursByName("pkg:golang/github.com/ex/logview/pkg@v0.3.0"))
        assertFalse(isOursByName("pkg:golang/github.com/ex/other@v1.0.0"))
    }

    @Test
    @DisplayName("a pod named as an internal name is ours")
    fun internalNamePod() {
        assertTrue(isOursByName("pkg:cocoapods/AuthenticationSdk@2.3.0"))
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = [
            "pkg:cocoapods/AuthenticationSdk",
            "pkg:cocoapods/AuthenticationSdk?repository_url=https://cdn.example.com",
            "pkg:golang/git.example.com/system/core",
            "pkg:golang/git.example.com/system/core#cmd/server",
            "pkg:npm/@ex/ui",
            "pkg:npm/@ex/ui@1.2.0",
        ],
    )
    @DisplayName("a purl without a version, which parses as unrecognized, is still ours by its internal name")
    fun internalNameWithoutVersion(id: String) {
        assertTrue(isOursByName(id))
    }

    @Test
    @DisplayName("an id that is not a purl is matched by its name, between :// and the last :")
    fun internalNameUnrecognized() {
        assertTrue(isOursByName("helm://observability-suite:1.0.280"))
        assertFalse(isOursByName("helm://grafana:7.3.0"))
    }

    @Test
    @DisplayName("a type with no internal names is not ours by name")
    fun internalNameOtherType() {
        assertFalse(isOursByName("pkg:npm/left-pad@1.3.0"))
    }

    @Test
    @DisplayName("internal names of one type never match another type")
    fun internalNameTypeBound() {
        assertFalse(isOursByName("pkg:cocoapods/git.example.com@1.0.0"))
        assertFalse(isOursByName("pkg:golang/AuthenticationSdk.io/core@v1.0.0"))
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = [
            "pkg:golang/../shared-lib@v0.0.0",
            "pkg:golang/./tools@v0.0.0",
            "pkg:golang/./tools",
            "pkg:golang/shared-lib@v1.0.0",
            "pkg:golang/local-tool@v0.0.0",
            "pkg:golang/command-line-arguments@(devel)",
            "pkg:golang/local/pkg/x@v0.0.0",
        ],
    )
    @DisplayName("a Go module built from local source is ours: Go downloads a module only by a path starting with a host")
    fun goWithoutHost(id: String) {
        assertTrue(isOurs(id))
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = [
            "pkg:golang/github.com/prometheus/client_golang@v1.19.0",
            "pkg:golang/golang.org/x/net@v0.20.0",
            "pkg:golang/gopkg.in/yaml.v3@v3.0.1",
            "pkg:golang/std@1.22.1",
            "pkg:golang/stdlib@1.22.1",
            "pkg:golang/github.com/prometheus/client_golang",
            "pkg:npm/shared-lib@1.0.0",
        ],
    )
    @DisplayName("a Go module with a host, Go's standard library, or another type without a dot is not ours by this rule")
    fun goWithHost(id: String) {
        assertFalse(isOurs(id))
    }

    @Test
    @DisplayName("an npm, Python or unrecognized package is not ours by a copy in our repositories (D2)")
    fun neverOurs() {
        assertFalse(isOurs("pkg:npm/left-pad@1.3.0", copyInOwnRepository = true))
        assertFalse(isOurs("pkg:pypi/org.example@1.0", copyInOwnRepository = true))
        assertFalse(isOurs("generic://org.example.thing", copyInOwnRepository = true))
    }

    private fun isOursInBuild(
        id: String,
        vararg modules: String,
    ) = ownership.isOurs(PackageId.parse(id), OwnershipFacts(buildModules = modules.toSet()))

    @Test
    @DisplayName("a sibling subproject under Gradle's default group is ours: its dotless group is the group of a module of the build")
    fun defaultGroupOfModule() {
        assertTrue(isOursInBuild("pkg:maven/nfc_card/hexec@4.13.3", "nfc_card:sdk:4.13.3"))
    }

    @Test
    @DisplayName("a subproject under the root project's name is ours: its dotless group is the artifact of a module of the build")
    fun defaultGroupOfRootProject() {
        assertTrue(isOursInBuild("pkg:maven/simicx-tests/message-defs@1.0.158", "org.example.tf:simicx-tests:1.0.158"))
    }

    @Test
    @DisplayName("a dotless third-party group no module of the build carries is not ours")
    fun dotlessThirdParty() {
        assertFalse(isOursInBuild("pkg:maven/xerces/xmlParserAPIs@2.6.2", "nfc_card:sdk:4.13.3"))
    }

    @Test
    @DisplayName("a dotless group equal to a module's name is not ours at another version: a third-party library may share the name")
    fun defaultGroupOtherVersion() {
        assertFalse(isOursInBuild("pkg:maven/log4j/log4j@1.2.17", "org.example:log4j:2.4.0"))
        assertFalse(isOursInBuild("pkg:maven/nfc_card/hexec@4.13.2", "nfc_card:sdk:4.13.3"))
    }

    @Test
    @DisplayName("a dotted group equal to a module's group is not ours by this rule: only Gradle's default group has no dot")
    fun dottedGroupOfModule() {
        assertFalse(isOursInBuild("pkg:maven/org.acme/acme-client@3.0", "org.acme:app:1.0"))
    }

    @Test
    @DisplayName("a module id that is not group:artifact:version proves nothing and fails nothing")
    fun malformedModuleId() {
        assertFalse(isOursInBuild("pkg:maven/sdk/hexec@1.0", "sdk", "sdk:1.0", ""))
    }

    private fun isOursFoundIn(
        id: String,
        vararg foundIn: String,
    ) = ownership.isOurs(PackageId.parse(id), OwnershipFacts(aarEntries = setOf(sdkAar)), foundIn.toSet())

    @Test
    @DisplayName("an app in our release is ours: third-party apps are not shipped inside our distributions")
    fun ourApp() {
        assertTrue(isOursFoundIn("generic://sha256:$sha256/wallet-app-release.apk", "org.example:wallet:zip"))
    }

    @Test
    @DisplayName("classes.jar found only in our released aar files is that SDK's own compiled code")
    fun classesJarOfOurAar() {
        assertTrue(isOursFoundIn("generic://sha256:$sha256/classes.jar", sdkAar))
    }

    @Test
    @DisplayName("classes.jar found in an aar and a zip is not ours: the zip may carry a third-party aar")
    fun classesJarAlsoInZip() {
        assertFalse(isOursFoundIn("generic://sha256:$sha256/classes.jar", sdkAar, "org.example:bundle:zip"))
    }

    @Test
    @DisplayName("classes.jar found in no released file is not ours")
    fun classesJarFoundNowhere() {
        assertFalse(isOursFoundIn("generic://sha256:$sha256/classes.jar"))
    }

    @Test
    @DisplayName("a package Xray named is not ours by an apk-like or classes.jar name")
    fun namedPackageNotByFileName() {
        assertFalse(isOursFoundIn("pkg:npm/wallet-app-release.apk@1.0.0", sdkAar))
        assertFalse(isOursFoundIn("pkg:maven/com.vendor/classes.jar@1.0", sdkAar))
    }

    private fun unnamedInBuild(
        fileName: String,
        vararg modules: String,
    ) = ownership.isNamedAfterOwnModule(fileName, modules.toSet())

    @Test
    @DisplayName(
        "a jar named after an own module is not ours by its name alone: only the checksum namer, which asked Artifactory, decides that",
    )
    fun moduleNameAloneNotOurs() {
        assertFalse(isOursInBuild("generic://sha256:$sha256/portal-core-2.4.0.jar", "org.example.portal:portal-core:2.4.0"))
    }

    @Test
    @DisplayName("a jar named artifactId-version after a module of an internal group in a build read is ours")
    fun jarOfOwnModule() {
        assertTrue(unnamedInBuild("portal-core-2.4.0.jar", "org.example.portal:portal-core:2.4.0"))
    }

    @Test
    @DisplayName("a jar of an own module with a classifier is ours")
    fun jarOfOwnModuleWithClassifier() {
        assertTrue(unnamedInBuild("portal-core-2.4.0-plain.jar", "org.example.portal:portal-core:2.4.0"))
    }

    @Test
    @DisplayName("another version of an own module is not ours: the version is part of the evidence")
    fun jarOfOtherVersion() {
        assertFalse(unnamedInBuild("portal-core-2.3.9.jar", "org.example.portal:portal-core:2.4.0"))
    }

    @Test
    @DisplayName("a name that runs on past the version without a - is not that module")
    fun jarWithoutBoundaryAfterVersion() {
        assertFalse(unnamedInBuild("portal-core-2.4.0x.jar", "org.example.portal:portal-core:2.4.0"))
    }

    @Test
    @DisplayName("a module of a third-party group in a build read proves nothing")
    fun jarOfThirdPartyModule() {
        assertFalse(unnamedInBuild("widget-1.0.jar", "org.thirdparty:widget:1.0"))
    }

    @Test
    @DisplayName("a file that is not a jar is not matched to a module")
    fun notAJar() {
        assertFalse(unnamedInBuild("portal-core-2.4.0.zip", "org.example.portal:portal-core:2.4.0"))
    }
}
