package org.octopusden.octopus.license.policy.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.octopusden.octopus.license.policy.impl.parser.policy
import org.octopusden.octopus.license.policy.impl.parser.registryFiles

class LicensePolicyOverrideTest {
    private fun overriding(overrides: String) = policy(registryFiles(overrides = overrides))

    private fun sampleLib(version: String) = PackageCoordinates.maven("org.example", "sample-lib", version)

    @Test
    @DisplayName("an override whose range holds the version replaces the licenses found")
    fun inRange() {
        assertEquals(
            Judgement(LicenseVerdict.ALLOWED, listOf("MIT"), overridden = true),
            overriding(RANGE_TO_MIT).judge(setOf("GPL-3.0"), sampleLib("1.5")),
        )
    }

    @Test
    @DisplayName("an override whose range does not hold the version leaves the licenses found")
    fun outsideRange() {
        assertEquals(
            Judgement(LicenseVerdict.NOT_ALLOWED, listOf("GPL-3.0"), overridden = false),
            overriding(RANGE_TO_MIT).judge(setOf("GPL-3.0"), sampleLib("2.1")),
        )
    }

    @Test
    @DisplayName("an override with a single version applies to that version only")
    fun singleVersion() {
        val policy = overriding("org.example--sample-lib--1.5=MIT")
        assertEquals(true, policy.judge(setOf("GPL-3.0"), sampleLib("1.5")).overridden)
        assertEquals(false, policy.judge(setOf("GPL-3.0"), sampleLib("1.5.1")).overridden)
    }

    @Test
    @DisplayName("an override value with | gives several licenses, each made canonical")
    fun severalLicenses() {
        assertEquals(
            listOf("Apache-2.0", "MIT"),
            overriding("org.example--sample-lib--1.5=The MIT License|Apache 2").judge(setOf("GPL-3.0"), sampleLib("1.5")).licenses,
        )
    }

    @Test
    @DisplayName("of two matching overrides the greater key wins, as the plugin's last match in sorted order does")
    fun greaterKeyWins() {
        val policy =
            overriding(
                """
                org.example--sample-lib--[1.5,1.6)=Apache-2.0
                org.example--sample-lib--[1.0,2.0)=MIT
                """.trimIndent(),
            )
        assertEquals(listOf("Apache-2.0"), policy.judge(setOf("GPL-3.0"), sampleLib("1.5")).licenses)
    }

    @Test
    @DisplayName("an override with an empty value is ignored, as the plugin ignores it")
    fun emptyValue() {
        val judgement = overriding("org.example--sample-lib--1.5=").judge(setOf("GPL-3.0"), sampleLib("1.5"))
        assertEquals(Judgement(LicenseVerdict.NOT_ALLOWED, listOf("GPL-3.0"), overridden = false), judgement)
    }

    @Test
    @DisplayName("a library judged without Maven coordinates is never overridden")
    fun noCoordinates() {
        assertEquals(false, overriding(RANGE_TO_MIT).judge(setOf("GPL-3.0")).overridden)
    }

    @Test
    @DisplayName("an override for another artifact of the same group does not apply")
    fun otherArtifact() {
        val coordinates = PackageCoordinates.maven("org.example", "other-lib", "1.5")
        assertEquals(false, overriding(RANGE_TO_MIT).judge(setOf("GPL-3.0"), coordinates).overridden)
    }

    @Test
    @DisplayName("an override key is read as Java properties read it, escapes included")
    fun escapedKey() {
        val coordinates = PackageCoordinates.maven("org.example", "sample lib", "1.5")
        assertEquals(true, overriding("org.example--sample\\ lib--1.5=MIT").judge(setOf("GPL-3.0"), coordinates).overridden)
    }

    @ParameterizedTest(name = "override for {0} does not apply to {1}")
    @CsvSource("1.6R1, 1.7R2", "r872-jdk15, r872-jdk5", "1.5, 1.5.0")
    @DisplayName("a single override version applies only to that version as written, never by its numbers alone")
    fun singleVersionAsWritten(
        written: String,
        other: String,
    ) {
        val policy = overriding("org.example--sample-lib--$written=MIT")
        assertEquals(true, policy.judge(setOf("GPL-3.0"), sampleLib(written)).overridden)
        assertEquals(false, policy.judge(setOf("GPL-3.0"), sampleLib(other)).overridden)
    }

    @Test
    @DisplayName("a version range still matches by numbers, as versions-api reads it")
    fun rangeMatchesByNumbers() {
        assertEquals(true, overriding("org.example--sample-lib--[1.0,2.0)=MIT").judge(setOf("GPL-3.0"), sampleLib("1.5.0")).overridden)
    }

    private fun cpp(version: String) = PackageCoordinates("cpp", "apache", "http_server", version)

    @Test
    @DisplayName("a four-part key overrides a library of its type: a C/C++ library in a range")
    fun cppRange() {
        val policy = overriding("cpp--apache--http_server--[2.4,3)=Apache-2.0")
        assertEquals(Judgement(LicenseVerdict.ALLOWED, listOf("Apache-2.0"), overridden = true), policy.judge(emptySet(), cpp("2.4.71")))
        assertEquals(false, policy.judge(emptySet(), cpp("3.0")).overridden)
    }

    @Test
    @DisplayName("a four-part key with a single version applies to that Go module version only")
    fun goExact() {
        val version = "v0.0.0-20240102092130-5ac0b6a4141c"
        val policy = overriding("golang--github.com/pkg--browser--$version=BSD-2-Clause")
        assertEquals(true, policy.judge(emptySet(), PackageCoordinates("golang", "github.com/pkg", "browser", version)).overridden)
        assertEquals(false, policy.judge(emptySet(), PackageCoordinates("golang", "github.com/pkg", "browser", "v0.0.1")).overridden)
    }

    @Test
    @DisplayName("an empty namespace in a key matches a package without a namespace only")
    fun emptyNamespace() {
        val policy = overriding("npm----left-pad--1.3.0=MIT")
        assertEquals(true, policy.judge(emptySet(), PackageCoordinates("npm", "", "left-pad", "1.3.0")).overridden)
        assertEquals(false, policy.judge(emptySet(), PackageCoordinates("npm", "@scope", "left-pad", "1.3.0")).overridden)
    }

    @Test
    @DisplayName("the same namespace and name of another type is not overridden")
    fun otherType() {
        assertEquals(
            false,
            overriding("npm----left-pad--1.3.0=MIT").judge(emptySet(), PackageCoordinates("pypi", "", "left-pad", "1.3.0")).overridden,
        )
    }

    @Test
    @DisplayName("a three-part key never applies to a library that is not Maven")
    fun mavenKeyOnlyForMaven() {
        assertEquals(false, overriding("apache--http_server--2.4.71=Apache-2.0").judge(emptySet(), cpp("2.4.71")).overridden)
    }

    @Test
    @DisplayName("a version versions-api cannot read matches an exact key, and no range")
    fun unreadableVersion() {
        val version = "v1.2.3+incompatible!"
        val coordinates = PackageCoordinates("golang", "github.com/ex", "lib", version)
        assertEquals(true, overriding("golang--github.com/ex--lib--$version=MIT").judge(emptySet(), coordinates).overridden)
        assertEquals(false, overriding("golang--github.com/ex--lib--[1.0,2.0)=MIT").judge(emptySet(), coordinates).overridden)
    }

    private companion object {
        const val RANGE_TO_MIT = "org.example--sample-lib--[1.0,2.0)=MIT"
    }
}
