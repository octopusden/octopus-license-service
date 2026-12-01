package org.octopusden.octopus.license.inventory.impl.completing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.octopusden.octopus.license.inventory.impl.FakeLicenseDatabase
import org.octopusden.octopus.license.inventory.impl.FakePublicRegistry
import org.octopusden.octopus.license.inventory.impl.OWNERSHIP
import org.octopusden.octopus.license.inventory.impl.port.data.PublicLicenses
import org.octopusden.octopus.license.inventory.impl.shared.LibraryTable
import org.octopusden.octopus.license.inventory.impl.shared.Ownership
import org.octopusden.octopus.license.inventory.model.Evidence.BUILD_RECORD
import org.octopusden.octopus.license.inventory.model.LicenseSource
import org.octopusden.octopus.license.inventory.model.PackageId

class LicenseFillerTest {
    private val table = LibraryTable(Ownership(OWNERSHIP))

    private fun found(
        id: String,
        vararg licenses: String,
    ) = table.add(PackageId.parse(id), licenses.toSet(), BUILD_RECORD, "zip")

    @Test
    @DisplayName("Maven and npm packages without a license are asked about, in id order; others are not")
    fun asks() {
        found("pkg:npm/react@18.2.0")
        found("pkg:maven/com.fasterxml.jackson.core/jackson-databind@2.17.0")
        found("pkg:maven/org.springframework/spring-core@6.1.4", "Apache-2.0")
        found("pkg:pypi/requests@2.31.0")
        val database = FakeLicenseDatabase(mapOf("pkg:maven/com.fasterxml.jackson.core/jackson-databind@2.17.0" to setOf("Apache-2.0")))

        LicenseFiller(database).fill(table)

        assertEquals(listOf(listOf("pkg:maven/com.fasterxml.jackson.core/jackson-databind@2.17.0", "pkg:npm/react@18.2.0")), database.asked)
        assertEquals(
            mapOf(
                "pkg:maven/com.fasterxml.jackson.core/jackson-databind@2.17.0" to setOf("Apache-2.0"),
                "pkg:maven/org.springframework/spring-core@6.1.4" to setOf("Apache-2.0"),
                "pkg:npm/react@18.2.0" to emptySet(),
                "pkg:pypi/requests@2.31.0" to emptySet(),
            ),
            table.libraries().associate { it.id.toString() to it.licenses },
        )
    }

    @Test
    @DisplayName("nothing to ask: the database is not called")
    fun nothingToAsk() {
        found("pkg:maven/a/b@1", "MIT")
        val database = FakeLicenseDatabase()

        LicenseFiller(database).fill(table)

        assertEquals(emptyList<List<String>>(), database.asked)
    }

    @Test
    @DisplayName(
        "still without a license after the database: the public registry's, under PUBLIC_REGISTRY for this version, " +
            "PUBLIC_REGISTRY_LATEST otherwise",
    )
    fun publicRegistry() {
        found("pkg:pub/http@0.13.6")
        found("pkg:cocoapods/Alamofire@5.4.4")
        found("pkg:maven/com.fasterxml.jackson.core/jackson-databind@2.17.0")
        val database = FakeLicenseDatabase(mapOf("pkg:maven/com.fasterxml.jackson.core/jackson-databind@2.17.0" to setOf("Apache-2.0")))
        val registry =
            FakePublicRegistry(
                mapOf(
                    "pkg:pub/http@0.13.6" to PublicLicenses(setOf("BSD-3-Clause"), exactVersion = false),
                    "pkg:cocoapods/Alamofire@5.4.4" to PublicLicenses(setOf("MIT"), exactVersion = true),
                ),
            )

        LicenseFiller(database, registry).fill(table)

        assertEquals(listOf("pkg:cocoapods/Alamofire@5.4.4", "pkg:pub/http@0.13.6"), registry.asked)
        assertEquals(
            mapOf(
                "pkg:maven/com.fasterxml.jackson.core/jackson-databind@2.17.0" to
                    mapOf(LicenseSource.LICENSE_DATABASE to setOf("Apache-2.0")),
                "pkg:cocoapods/Alamofire@5.4.4" to mapOf(LicenseSource.PUBLIC_REGISTRY to setOf("MIT")),
                "pkg:pub/http@0.13.6" to mapOf(LicenseSource.PUBLIC_REGISTRY_LATEST to setOf("BSD-3-Clause")),
            ),
            table.libraries().associate { it.id.toString() to it.licensesBySource },
        )
    }

    @Test
    @DisplayName("ours by internal names or as a local Go module: never sent to a public registry")
    fun oursNotSentOut() {
        val ownership = OWNERSHIP.copy(internalNames = mapOf("pub" to listOf("sample_sdk")))
        val table = LibraryTable(Ownership(ownership))
        listOf("pkg:pub/sample_sdk@0.0.1", "pkg:golang/local-module@(devel)", "pkg:pub/http@0.13.6").forEach {
            table.add(PackageId.parse(it), emptySet(), BUILD_RECORD, "zip")
        }
        val registry = FakePublicRegistry()

        LicenseFiller(FakeLicenseDatabase(), registry).fill(table)

        assertEquals(listOf("pkg:pub/http@0.13.6"), registry.asked)
    }

    @Test
    @DisplayName("a package with a license from any source is not sent to a public registry")
    fun licensedNotAsked() {
        found("pkg:pub/http@0.13.6", "BSD-3-Clause")
        val registry = FakePublicRegistry()

        LicenseFiller(FakeLicenseDatabase(), registry).fill(table)

        assertEquals(emptyList<String>(), registry.asked)
    }
}
