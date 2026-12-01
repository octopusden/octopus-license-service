package org.octopusden.octopus.license.trust.impl.component.rule

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.octopusden.octopus.license.evaluation.model.AssessedLibrary
import org.octopusden.octopus.license.evaluation.model.LibraryVerdict
import org.octopusden.octopus.license.inventory.model.LicenseSource
import org.octopusden.octopus.license.trust.assessment
import org.octopusden.octopus.license.trust.impl.shared.GradingSubject
import org.octopusden.octopus.license.trust.latestOnly
import org.octopusden.octopus.license.trust.lib
import org.octopusden.octopus.license.trust.libs
import org.octopusden.octopus.license.trust.model.TrustReasonCode.LICENSE_NOT_FOR_THIS_VERSION
import org.octopusden.octopus.license.trust.model.TrustReasonCode.UNIDENTIFIED_BINARIES
import org.octopusden.octopus.license.trust.model.TrustReasonCode.UNKNOWN_LICENSES
import org.octopusden.octopus.license.trust.reasons

class IdentificationRuleTest {
    private fun grade(libraries: List<AssessedLibrary>) =
        IdentificationRule.reasons(GradingSubject.of(assessment(libraries = libraries), emptySet()))

    @Test
    @DisplayName("6 of 42 unknown: UNKNOWN_LICENSES, the worked example's detail")
    fun unknown() {
        assertEquals(
            reasons(UNKNOWN_LICENSES to "6 of 42 outside libraries have no known license"),
            grade(libs(36) + libs(6, LibraryVerdict.UNKNOWN)),
        )
    }

    @Test
    @DisplayName("10 of 50 unidentified: UNIDENTIFIED_BINARIES")
    fun unidentified() {
        assertEquals(
            reasons(UNIDENTIFIED_BINARIES to "10 of 50 outside files identified by checksum only"),
            grade(libs(40) + libs(10, LibraryVerdict.UNIDENTIFIED)),
        )
    }

    @Test
    @DisplayName("5 of 50 licensed only by a registry's latest version: LICENSE_NOT_FOR_THIS_VERSION")
    fun latestVersionOnly() {
        assertEquals(
            reasons(LICENSE_NOT_FOR_THIS_VERSION to "5 of 50 outside libraries have a license only for their latest version"),
            grade(libs(45) + latestOnly(5)),
        )
    }

    @Test
    @DisplayName("a latest version's license next to another source's, or below the threshold: no reason")
    fun latestVersionConfirmed() {
        val confirmed =
            (1..5).map {
                lib(
                    "pkg:pub/confirmed-$it@1.0.0",
                    licensesBySource =
                        mapOf(LicenseSource.PUBLIC_REGISTRY_LATEST to setOf("MIT"), LicenseSource.BINARY_SCAN to setOf("MIT")),
                )
            }
        assertEquals(emptyList<Any>(), grade(libs(45) + confirmed))
        assertEquals(emptyList<Any>(), grade(libs(45) + latestOnly(4)))
    }

    @Test
    @DisplayName("our own libraries are not in the total")
    fun oursNotCounted() {
        assertEquals(
            reasons(UNKNOWN_LICENSES to "5 of 5 outside libraries have no known license"),
            grade(libs(5, LibraryVerdict.UNKNOWN) + libs(100, LibraryVerdict.INTERNAL)),
        )
    }

    @Test
    @DisplayName("below either threshold: no reason")
    fun below() {
        assertEquals(emptyList<Any>(), grade(libs(190) + libs(9, LibraryVerdict.UNIDENTIFIED) + libs(4, LibraryVerdict.UNKNOWN)))
    }
}
