package org.octopusden.octopus.license.inventory.impl.completing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.octopusden.octopus.license.inventory.exception.InventorySourceUnavailableException
import org.octopusden.octopus.license.inventory.impl.FakeArtifactStore
import org.octopusden.octopus.license.inventory.impl.OWNERSHIP
import org.octopusden.octopus.license.inventory.impl.build
import org.octopusden.octopus.license.inventory.impl.module
import org.octopusden.octopus.license.inventory.impl.port.ArtifactStore
import org.octopusden.octopus.license.inventory.impl.shared.LibraryTable
import org.octopusden.octopus.license.inventory.impl.shared.Ownership
import org.octopusden.octopus.license.inventory.impl.stored
import org.octopusden.octopus.license.inventory.model.Evidence.BINARY_SCAN
import org.octopusden.octopus.license.inventory.model.Evidence.CHECKSUM_MATCH
import org.octopusden.octopus.license.inventory.model.Finding
import org.octopusden.octopus.license.inventory.model.FindingCode
import org.octopusden.octopus.license.inventory.model.FoundLibrary
import org.octopusden.octopus.license.inventory.model.LicenseSource
import org.octopusden.octopus.license.inventory.model.PackageId

class ChecksumNamerTest {
    private val sha256 = "ab".repeat(32)
    private val store = FakeArtifactStore()
    private val table = LibraryTable(Ownership(OWNERSHIP))
    private val namer = ChecksumNamer(store, Ownership(OWNERSHIP))
    private val cold = FakeArtifactStore()
    private val namerWithCold = ChecksumNamer(store, Ownership(OWNERSHIP), cold)

    private fun unnamed(fileName: String) =
        PackageId.parse("generic://sha256:$sha256/$fileName").also {
            table.add(it, setOf("Unknown"), BINARY_SCAN, "zip")
        }

    @Test
    @DisplayName("a renamed copy of a Maven Central jar is named by the copy stored under its coordinates")
    fun renamedCopy() {
        unnamed("io.netty.netty-common-4.1.107.Final.jar")
        store.add(
            stored(
                "netty-common-4.1.107.Final.jar",
                path = "io/netty/netty-common/4.1.107.Final",
                repo = "maven-central-cache",
                sha256 = sha256,
            ),
        )

        namer.name(table)

        assertEquals(
            listOf(
                FoundLibrary(
                    PackageId.parse("pkg:maven/io.netty/netty-common@4.1.107.Final"),
                    emptySet(),
                    setOf(BINARY_SCAN, CHECKSUM_MATCH),
                    setOf("zip"),
                    false,
                ),
            ),
            table.libraries(),
        )
    }

    @Test
    @DisplayName("copies are tried in the order Artifactory answers; one not in a Maven layout is passed over")
    fun firstMavenLayout() {
        unnamed("lib.jar")
        store.add(stored("renamed.jar", path = "some/folder", repo = "generic-local", sha256 = sha256))
        store.add(stored("lib-2.0.jar", path = "org/example2/lib/2.0", repo = "maven-central-cache", sha256 = sha256))

        namer.name(table)

        assertEquals(listOf("pkg:maven/org.example2/lib@2.0"), table.libraries().map { it.id.toString() })
    }

    @Test
    @DisplayName("ours by file name: not looked up, stays checksum-only")
    fun oursByName() {
        val id = unnamed("org.example.parser-1.2.jar")

        namer.name(table)

        assertEquals(listOf(id), table.libraries().map { it.id })
        assertEquals(emptyList<String>(), store.asked)
    }

    @Test
    @DisplayName("an image layer of a docker save archive is never looked up: no layer is stored on its own")
    fun imageLayerNotLookedUp() {
        val id = unnamed("3f1a2b3c4d5e6f708192a3b4c5d6e7f8091a2b3c4d5e6f708192a3b4c5d6e7f8.tar")

        namer.name(table)

        assertEquals(listOf(id), table.libraries().map { it.id })
        assertEquals(emptyList<String>(), store.asked)
    }

    @Test
    @DisplayName("a tar not named as a layer is looked up like any other file")
    fun otherTarLookedUp() {
        unnamed("config-bundle.tar")

        namer.name(table)

        assertEquals(1, store.asked.size)
    }

    @Test
    @DisplayName("ours by a copy in an own repository that names nothing: stays checksum-only, and is ours (D2, D5)")
    fun oursByRepository() {
        val id = unnamed("parser.jar")
        store.add(stored("parser.jar", path = "client/lib", repo = "rnd-generic-local", sha256 = sha256))

        namer.name(table)

        assertEquals(listOf(id to true), table.libraries().map { it.id to it.ours })
    }

    @Test
    @DisplayName("a copy in an own repository in a Maven layout under an internal group names the file, ours by its new id (D5)")
    fun ownCopyInMavenLayoutNamed() {
        unnamed("parser.jar")
        store.add(stored("parser-1.2.jar", path = "org/example/parser/1.2", repo = "rnd-maven-release-local", sha256 = sha256))

        namer.name(table)

        assertEquals(listOf("pkg:maven/org.example/parser@1.2" to true), table.libraries().map { it.id.toString() to it.ours })
    }

    @Test
    @DisplayName("a vendor jar stored in our repository in a Maven layout is named by its path, not ours (D5)")
    fun vendorCopyInOwnRepositoryNamed() {
        unnamed("hsm.jar")
        store.add(stored("hsm-provider-7.4.jar", path = "com/vendor/hsm-provider/7.4", repo = "rnd-maven-release-local", sha256 = sha256))

        namer.name(table)

        assertEquals(listOf("pkg:maven/com.vendor/hsm-provider@7.4" to false), table.libraries().map { it.id.toString() to it.ours })
    }

    @Test
    @DisplayName("copies naming it under an internal group and under another: the other name wins, whatever the answer order (D5)")
    fun outsideNameWins() {
        unnamed("hsm.jar")
        store.add(stored("hsm-7.4.jar", path = "org/example/vendor/hsm/7.4", repo = "rnd-maven-release-local", sha256 = sha256))
        store.add(stored("hsm-7.4.jar", path = "com/vendor/hsm/7.4", repo = "maven-central-cache", sha256 = sha256))

        namer.name(table)

        assertEquals(listOf("pkg:maven/com.vendor/hsm@7.4" to false), table.libraries().map { it.id.toString() to it.ours })
    }

    @Test
    @DisplayName("named after a copy under an internal group: ours by its new id (D2)")
    fun namedOurs() {
        unnamed("plugins.zip")
        store.add(
            stored(
                "portal-plugins-2.4.0.zip",
                path = "org/example/portal/portal-plugins/2.4.0",
                repo = "maven-central-cache",
                sha256 = sha256,
            ),
        )

        namer.name(table)

        assertEquals(
            listOf("pkg:maven/org.example.portal/portal-plugins@2.4.0" to true),
            table.libraries().map { it.id.toString() to it.ours },
        )
    }

    @Test
    @DisplayName("found nowhere: stays checksum-only with its licenses, and is not ours")
    fun nowhere() {
        unnamed("mystery.jar")

        namer.name(table)

        assertEquals(setOf("Unknown"), table.libraries().single().licenses)
        assertEquals(false, table.libraries().single().ours)
    }

    @Test
    @DisplayName("named into a package already found keeps that package's licenses and joins the evidence")
    fun mergedIntoExisting() {
        val netty = PackageId.parse("pkg:maven/io.netty/netty-common@4.1.107.Final")
        table.add(netty, setOf("Apache-2.0"), BINARY_SCAN, "image")
        unnamed("netty.jar")
        store.add(
            stored(
                "netty-common-4.1.107.Final.jar",
                path = "io/netty/netty-common/4.1.107.Final",
                repo = "maven-central-cache",
                sha256 = sha256,
            ),
        )

        namer.name(table)

        assertEquals(
            listOf(
                FoundLibrary(
                    netty,
                    setOf("Apache-2.0"),
                    setOf(BINARY_SCAN, CHECKSUM_MATCH),
                    setOf("image", "zip"),
                    false,
                    mapOf(LicenseSource.BINARY_SCAN to setOf("Apache-2.0")),
                ),
            ),
            table.libraries(),
        )
    }

    private fun ours() = table.libraries().map { it.id.toString() to it.ours }

    @Test
    @DisplayName("a jar named after a module of an internal group in a build read, found nowhere by checksum, is ours with no name search")
    fun ownModuleAfterChecksum() {
        val id = unnamed("portal-core-2.4.0.jar")
        table.recordBuildModules(build("portal", "2.4.0", module("org.example.portal:portal-core:2.4.0")))

        namer.name(table)

        assertEquals(listOf(id.toString() to true), ours())
        assertEquals(listOf("sha256:$sha256"), store.asked)
    }

    @Test
    @DisplayName("an outside jar whose name starts with one of our modules is named by its checksum copy, not taken as ours")
    fun outsideJarSharingModuleName() {
        unnamed("junit-4.13-beta-1.jar")
        table.recordBuildModules(build("portal", "4.13", module("org.example.portal:junit:4.13")))
        store.add(stored("junit-4.13-beta-1.jar", path = "junit/junit/4.13-beta-1", repo = "maven-central-cache", sha256 = sha256))

        namer.name(table)

        assertEquals(listOf("pkg:maven/junit/junit@4.13-beta-1" to false), ours())
    }

    @Test
    @DisplayName("a copy outside our repositories that names nothing blocks both name matches: the file stays unidentified")
    fun copyOutsideMavenLayoutBlocksNameMatch() {
        val id = unnamed("junit-4.13-beta-1.jar")
        table.recordBuildModules(build("portal", "4.13", module("org.example.portal:junit:4.13")))
        store.add(stored("junit-4.13-beta-1.jar", path = "downloads", repo = "generic-remote", sha256 = sha256))

        namer.name(table)

        assertEquals(listOf(id.toString() to false), ours())
        assertEquals(listOf("sha256:$sha256"), store.asked)
    }

    @Test
    @DisplayName("the name search runs after the checksum lookup found nothing, once, with every candidate")
    fun nameSearchAfterChecksum() {
        unnamed("portal-core-2.4.0-plain.jar")

        namer.name(table)

        assertEquals(listOf("sha256:$sha256", "names:portal-core-2.4.0-plain,portal-core-2.4.0,portal-core"), store.asked)
    }

    @Test
    @DisplayName("a checksum copy that names the file wins: no name search")
    fun renamedNoNameSearch() {
        unnamed("netty-common-4.1.107.Final.jar")
        store.add(
            stored(
                "netty-common-4.1.107.Final.jar",
                path = "io/netty/netty-common/4.1.107.Final",
                repo = "maven-central-cache",
                sha256 = sha256,
            ),
        )

        namer.name(table)

        assertEquals(listOf("sha256:$sha256"), store.asked)
    }

    @Test
    @DisplayName("a file of that name and version stored in our repository under an internal group makes it ours")
    fun ownArtifactByName() {
        val id = unnamed("portal-core-2.4.0.jar")
        store.add(stored("portal-core-2.4.0.pom", path = "org/example/portal/portal-core/2.4.0", sha256 = "other"))

        namer.name(table)

        assertEquals(listOf(id.toString() to true), ours())
    }

    @Test
    @DisplayName("a vendor jar stored in our repository under its own group proves nothing")
    fun vendorJarInOwnRepository() {
        val id = unnamed("hsm-provider-7.4.jar")
        store.add(stored("hsm-provider-7.4.jar", path = "com/vendor/hsm-provider/7.4", sha256 = "other"))

        namer.name(table)

        assertEquals(listOf(id.toString() to false), ours())
    }

    @Test
    @DisplayName("a file of that name under an internal group, but in a repository not ours, proves nothing")
    fun ownGroupInOtherRepository() {
        val id = unnamed("portal-core-2.4.0.jar")
        store.add(
            stored("portal-core-2.4.0.pom", path = "org/example/portal/portal-core/2.4.0", repo = "maven-remote-cache", sha256 = "other"),
        )

        namer.name(table)

        assertEquals(listOf(id.toString() to false), ours())
    }

    @Test
    @DisplayName("a stored file whose path is not artifactId/version of the candidate proves nothing")
    fun nameWithoutMatchingPath() {
        val id = unnamed("portal-core-2.4.0.jar")
        store.add(stored("portal-core-2.4.0.pom", path = "org/example/portal/portal-core/2.4.1", sha256 = "other"))

        namer.name(table)

        assertEquals(listOf(id.toString() to false), ours())
    }

    @Test
    @DisplayName("no copy in the main Artifactory: a Maven copy in the cold one names the file, ours by its internal group")
    fun coldMavenCopy() {
        unnamed("processing-client.jar")
        cold.add(
            stored(
                "processing-client-3.1.0.jar",
                path = "org/example/processing/processing-client/3.1.0",
                repo = "maven-archive",
                sha256 = sha256,
            ),
        )

        namerWithCold.name(table)

        assertEquals(listOf("pkg:maven/org.example.processing/processing-client@3.1.0" to true), ours())
    }

    @Test
    @DisplayName("a cold copy in one of our repositories makes the file ours, not renamed")
    fun coldOwnRepository() {
        val id = unnamed("blob.so")
        cold.add(stored("blob.so", path = "some/folder", repo = "rnd-archive-local", sha256 = sha256))

        namerWithCold.name(table)

        assertEquals(listOf(id.toString() to true), ours())
    }

    @Test
    @DisplayName("any copy in the main Artifactory, even one that names nothing: the cold one is not asked")
    fun coldNotAskedWhenMainHasCopy() {
        unnamed("blob.so")
        store.add(stored("renamed.so", path = "some/folder", repo = "generic-remote-cache", sha256 = sha256))

        namerWithCold.name(table)

        assertEquals(emptyList<String>(), cold.asked)
    }

    @Test
    @DisplayName("without a cold Artifactory only the main one is asked")
    fun noCold() {
        unnamed("blob.so")

        namer.name(table)

        assertEquals(listOf("sha256:$sha256"), store.asked)
    }

    @Test
    @DisplayName("a cold Artifactory that cannot be asked is asked once, leaves the files unidentified and is one finding")
    fun coldUnavailable() {
        val other = "cd".repeat(32)
        unnamed("blob.so")
        table.add(PackageId.ChecksumOnly(other, "other.so"), setOf("Unknown"), BINARY_SCAN, "zip")
        var asked = 0
        val unavailable =
            object : ArtifactStore by FakeArtifactStore() {
                override fun bySha256(sha256: String): Nothing {
                    asked++
                    throw InventorySourceUnavailableException("Artifactory", "down")
                }
            }

        val findings = ChecksumNamer(store, Ownership(OWNERSHIP), unavailable).name(table)

        assertEquals(1, asked)
        assertEquals(listOf(Finding(FindingCode.COLD_ARTIFACTORY_UNAVAILABLE, "cold Artifactory", "down")), findings)
        assertEquals(
            setOf("blob.so", "other.so"),
            table
                .libraries()
                .filterNot { it.ours }
                .map { (it.id as PackageId.ChecksumOnly).fileName }
                .toSet(),
        )
    }

    @Test
    @DisplayName("a cold Artifactory that cannot be asked rules the name match out: a jar named after our module stays unidentified (D5)")
    fun coldUnavailableNoNameMatch() {
        val id = unnamed("portal-core-2.4.0.jar")
        table.recordBuildModules(build("portal", "2.4.0", module("org.example.portal:portal-core:2.4.0")))
        val unavailable =
            object : ArtifactStore by FakeArtifactStore() {
                override fun bySha256(sha256: String): Nothing = throw InventorySourceUnavailableException("Artifactory", "down")
            }

        val findings = ChecksumNamer(store, Ownership(OWNERSHIP), unavailable).name(table)

        assertEquals(listOf(id.toString() to false), ours())
        assertEquals(listOf(FindingCode.COLD_ARTIFACTORY_UNAVAILABLE), findings.map { it.code })
    }

    @Test
    @DisplayName("once a cold Artifactory could not be asked, a later jar named after our module stays unidentified too")
    fun coldUnavailableEarlierNoNameMatchLater() {
        unnamed("blob.so")
        val later = PackageId.ChecksumOnly("cd".repeat(32), "portal-core-2.4.0.jar")
        table.add(later, setOf("Unknown"), BINARY_SCAN, "zip")
        table.recordBuildModules(build("portal", "2.4.0", module("org.example.portal:portal-core:2.4.0")))
        var asked = 0
        val unavailable =
            object : ArtifactStore by FakeArtifactStore() {
                override fun bySha256(sha256: String): Nothing {
                    asked++
                    throw InventorySourceUnavailableException("Artifactory", "down")
                }
            }

        ChecksumNamer(store, Ownership(OWNERSHIP), unavailable).name(table)

        assertEquals(1, asked)
        assertEquals(false, table.libraries().single { it.id == later }.ours)
    }

    private fun failingNameSearch(onSearch: () -> Unit = {}) =
        object : ArtifactStore by store {
            override fun byNames(
                prefixes: List<String>,
                repositories: List<String>,
            ): Nothing {
                onSearch()
                throw InventorySourceUnavailableException("Artifactory", "timed out")
            }
        }

    @Test
    @DisplayName("a name search Artifactory cannot answer is tried once, leaves the jars unidentified and is one finding")
    fun nameSearchUnavailable() {
        unnamed("portal-core-2.4.0.jar")
        table.add(PackageId.ChecksumOnly("cd".repeat(32), "portal-api-2.4.0.jar"), setOf("Unknown"), BINARY_SCAN, "zip")
        var searched = 0

        val findings = ChecksumNamer(failingNameSearch { searched++ }, Ownership(OWNERSHIP)).name(table)

        assertEquals(1, searched)
        assertEquals(listOf(Finding(FindingCode.NAME_SEARCH_UNAVAILABLE, "Artifactory", "timed out")), findings)
        assertEquals(listOf(false, false), table.libraries().map { it.ours })
    }

    @Test
    @DisplayName("with the name search down, a jar named after our module is still ours: that match asks nothing")
    fun nameSearchUnavailableModuleMatch() {
        val id = unnamed("portal-core-2.4.0.jar")
        table.recordBuildModules(build("portal", "2.4.0", module("org.example.portal:portal-core:2.4.0")))

        val findings = ChecksumNamer(failingNameSearch(), Ownership(OWNERSHIP)).name(table)

        assertEquals(listOf(id.toString() to true), ours())
        assertEquals(emptyList<Finding>(), findings)
    }

    @Test
    @DisplayName("a cold Artifactory that answers gives no finding")
    fun coldAvailable() {
        unnamed("blob.so")

        assertEquals(emptyList<Finding>(), namerWithCold.name(table))
    }
}
