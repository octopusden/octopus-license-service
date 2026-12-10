package org.octopusden.octopus.license.policy.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.octopusden.octopus.license.policy.impl.parser.policy
import org.octopusden.octopus.license.policy.impl.parser.registryFiles

class LicensePolicyExceptionTest {
    private fun excepting(
        vararg rules: String,
        overrides: String = "",
    ) = policy(registryFiles(overrides = overrides, exceptions = rules.joinToString("\n")))

    private fun rule(
        reason: String = OS_TOOLS,
        licenses: List<String> = listOf("GPL-2.0", "GPL-3.0"),
        packages: List<String> = listOf("pkg:pypi/subscription-manager"),
        components: List<String>? = null,
    ) = listOfNotNull(
        "- reason: ${quoted(reason)}",
        "  licenses: ${licenses.map(::quoted)}",
        "  packages: ${packages.map(::quoted)}",
        components?.let { "  components: ${it.map(::quoted)}" },
    ).joinToString("\n")

    private fun quoted(value: String) = "'$value'"

    private fun pypi(name: String) = PackageCoordinates("pypi", "", name, "1.29.40")

    private fun grafana(name: String) = PackageCoordinates("golang", "github.com/grafana", name, "v3.5.0")

    @Test
    @DisplayName("a rule without components allows a not-allowed library in any component, keeping its licenses")
    fun anyComponent() {
        val policy = excepting(rule())
        val expected = Judgement(LicenseVerdict.ALLOWED, listOf("GPL-2.0", "GPL-3.0"), overridden = false, exception = OS_TOOLS)
        assertEquals(expected, policy.judge(setOf("GPL-2.0", "GPL-3.0"), pypi("subscription-manager"), "solution-a"))
        assertEquals(expected, policy.judge(setOf("GPL-2.0", "GPL-3.0"), pypi("subscription-manager"), "other-service"))
    }

    @Test
    @DisplayName("a rule with components applies in a listed component only")
    fun listedComponent() {
        val policy = excepting(rule(packages = listOf(GRAFANA), licenses = listOf("AGPL-3.0"), components = listOf(DASHBOARD)))
        assertEquals(LicenseVerdict.ALLOWED, policy.judge(setOf("AGPL-3.0"), grafana("loki/v3"), DASHBOARD).verdict)
        assertEquals(
            Judgement(LicenseVerdict.NOT_ALLOWED, listOf("AGPL-3.0"), overridden = false),
            policy.judge(setOf("AGPL-3.0"), grafana("loki/v3"), "other-service"),
        )
    }

    @Test
    @DisplayName("a rule with components never applies to a library judged without one")
    fun noComponent() {
        val policy = excepting(rule(components = listOf(DASHBOARD)))
        assertEquals(LicenseVerdict.NOT_ALLOWED, policy.judge(setOf("GPL-3.0"), pypi("subscription-manager")).verdict)
    }

    @Test
    @DisplayName("a pattern ending in * matches by prefix: the grafana prefix holds loki/v3, not grafanax")
    fun prefix() {
        val policy = excepting(rule(packages = listOf(GRAFANA), licenses = listOf("AGPL-3.0")))
        assertEquals(LicenseVerdict.ALLOWED, policy.judge(setOf("AGPL-3.0"), grafana("loki/v3"), DASHBOARD).verdict)
        val other = PackageCoordinates("golang", "github.com/grafanax", "y", "v1.0.0")
        assertEquals(LicenseVerdict.NOT_ALLOWED, policy.judge(setOf("AGPL-3.0"), other, DASHBOARD).verdict)
    }

    @Test
    @DisplayName("an exact pattern does not match a longer name, and case is compared as written")
    fun exact() {
        val policy = excepting(rule())
        assertEquals(LicenseVerdict.NOT_ALLOWED, policy.judge(setOf("GPL-3.0"), pypi("subscription-manager-extra"), "solution-a").verdict)
        assertEquals(LicenseVerdict.NOT_ALLOWED, policy.judge(setOf("GPL-3.0"), pypi("Subscription-Manager"), "solution-a").verdict)
    }

    @Test
    @DisplayName("a package with a namespace renders pkg:{type}/{namespace}/{name}; without, pkg:{type}/{name}")
    fun rendering() {
        val policy = excepting(rule(packages = listOf("pkg:golang/github.com/grafana/loki/v3", "pkg:pypi/libcomps")))
        assertEquals(LicenseVerdict.ALLOWED, policy.judge(setOf("GPL-3.0"), grafana("loki/v3"), "solution-a").verdict)
        assertEquals(LicenseVerdict.ALLOWED, policy.judge(setOf("GPL-3.0"), pypi("libcomps"), "solution-a").verdict)
    }

    @Test
    @DisplayName("a license the rule does not name stays not allowed")
    fun otherLicense() {
        assertEquals(
            Judgement(LicenseVerdict.NOT_ALLOWED, listOf("LGPL-2.1"), overridden = false),
            excepting(rule()).judge(setOf("LGPL-2.1"), pypi("subscription-manager"), "solution-a"),
        )
    }

    @Test
    @DisplayName("one of several found licenses named by the rule is enough, as for the allowed list")
    fun oneOfSeveral() {
        val judgement = excepting(rule()).judge(setOf("GPL-3.0", "LGPL-2.1"), pypi("subscription-manager"), "solution-a")
        assertEquals(Judgement(LicenseVerdict.ALLOWED, listOf("GPL-3.0", "LGPL-2.1"), overridden = false, exception = OS_TOOLS), judgement)
    }

    @Test
    @DisplayName("a synonym in the rule or in the library matches its canonical name")
    fun synonyms() {
        val merges = "GPL-3.0|GNU GPL v3\nMIT|The MIT License"
        val inRule = policy(registryFiles(merges = merges, exceptions = rule(licenses = listOf("GNU GPL v3"))))
        assertEquals(LicenseVerdict.ALLOWED, inRule.judge(setOf("GPL-3.0"), pypi("subscription-manager"), "solution-a").verdict)
        val inLibrary = policy(registryFiles(merges = merges, exceptions = rule(licenses = listOf("GPL-3.0"))))
        val judgement = inLibrary.judge(setOf("GNU GPL v3"), pypi("subscription-manager"), "solution-a")
        assertEquals(Judgement(LicenseVerdict.ALLOWED, listOf("GPL-3.0"), overridden = false, exception = OS_TOOLS), judgement)
    }

    @Test
    @DisplayName("an unknown or an already allowed library carries no exception")
    fun onlyNotAllowed() {
        val policy = excepting(rule(licenses = listOf("GPL-3.0", "MIT")))
        assertEquals(
            Judgement(LicenseVerdict.UNKNOWN, emptyList(), overridden = false),
            policy.judge(emptySet(), pypi("subscription-manager"), "solution-a"),
        )
        assertEquals(
            Judgement(LicenseVerdict.ALLOWED, listOf("MIT"), overridden = false),
            policy.judge(setOf("MIT"), pypi("subscription-manager"), "solution-a"),
        )
    }

    @Test
    @DisplayName("an override applies first: the exception sees the overridden licenses")
    fun overrideFirst() {
        val coordinates = PackageCoordinates.maven("org.example", "sample-lib", "1.5")
        val policy =
            excepting(
                rule(licenses = listOf("GPL-3.0"), packages = listOf("pkg:maven/org.example/sample-lib")),
                overrides = "org.example--sample-lib--1.5=GPL-3.0",
            )
        assertEquals(
            Judgement(LicenseVerdict.ALLOWED, listOf("GPL-3.0"), overridden = true, exception = OS_TOOLS),
            policy.judge(setOf("LGPL-2.1"), coordinates, "solution-a"),
        )
    }

    @Test
    @DisplayName("of two matching rules the first written wins")
    fun firstWins() {
        val policy = excepting(rule(reason = "first"), rule(reason = "second"))
        assertEquals("first", policy.judge(setOf("GPL-3.0"), pypi("subscription-manager"), "solution-a").exception)
    }

    @Test
    @DisplayName("a library without coordinates is never excepted")
    fun noCoordinates() {
        val judgement = excepting(rule(packages = listOf("pkg:pypi/*"))).judge(setOf("GPL-3.0"), null, "solution-a")
        assertNull(judgement.exception)
        assertEquals(LicenseVerdict.NOT_ALLOWED, judgement.verdict)
    }

    private companion object {
        const val OS_TOOLS = "Tools of the operating-system base image"
        const val GRAFANA = "pkg:golang/github.com/grafana/*"
        const val DASHBOARD = "dashboard-plugin"
    }
}
