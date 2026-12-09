package org.octopusden.octopus.license.policy.impl.parser

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.octopusden.octopus.license.policy.model.Judgement
import org.octopusden.octopus.license.policy.model.LicenseVerdict
import org.octopusden.octopus.license.policy.model.PackageCoordinates

class ExceptionRulesParserTest {
    private val subscriptionManager = PackageCoordinates("pypi", "", "subscription-manager", "1.29.40")

    private fun excepting(yaml: String) = policy(registryFiles(exceptions = yaml))

    private fun problems(yaml: String) = excepting(yaml).problems

    @Test
    @DisplayName("the worked example's file reads as two rules, the second for one component only")
    fun workedExample() {
        val policy = excepting(WORKED_EXAMPLE)
        val loki = PackageCoordinates("golang", "github.com/grafana", "loki/v3", "v3.5.0")

        assertEquals(
            Judgement(LicenseVerdict.ALLOWED, listOf("GPL-2.0", "GPL-3.0"), overridden = false, exception = OS_TOOLS),
            policy.judge(setOf("GPL-2.0", "GPL-3.0"), subscriptionManager, "solution-a"),
        )
        assertEquals(
            Judgement(LicenseVerdict.ALLOWED, listOf("AGPL-3.0"), overridden = false, exception = AGPL_SERVER),
            policy.judge(setOf("AGPL-3.0"), loki, "dashboard-plugin"),
        )
        assertEquals(LicenseVerdict.NOT_ALLOWED, policy.judge(setOf("AGPL-3.0"), loki, "other-service").verdict)
        val otherTool = PackageCoordinates("pypi", "", "other-tool", "2.0")
        assertEquals(LicenseVerdict.NOT_ALLOWED, policy.judge(setOf("GPL-3.0"), otherTool, "solution-a").verdict)
        val libcomps = PackageCoordinates("pypi", "", "libcomps", "0.1.20")
        assertEquals(LicenseVerdict.UNKNOWN, policy.judge(emptySet(), libcomps, "solution-a").verdict)
        assertTrue(policy.problems.isEmpty(), policy.problems.toString())
    }

    @Test
    @DisplayName("no exceptions file: no exception and no problem, so older registry commits stay valid")
    fun noFile() {
        val policy = policy(registryFiles(exceptions = null))
        assertEquals(LicenseVerdict.NOT_ALLOWED, policy.judge(setOf("GPL-3.0"), subscriptionManager, "solution-a").verdict)
        assertTrue(policy.problems.isEmpty(), policy.problems.toString())
    }

    @Test
    @DisplayName("an empty file has no rule and no problem")
    fun emptyFile() {
        assertTrue(problems("# no exceptions yet\n").isEmpty())
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = [
            "licenses: [GPL-3.0]\n  packages: [pkg:pypi/subscription-manager]",
            "reason: ' '\n  licenses: [GPL-3.0]\n  packages: [pkg:pypi/subscription-manager]",
            "reason: r\n  packages: [pkg:pypi/subscription-manager]",
            "reason: r\n  licenses: []\n  packages: [pkg:pypi/subscription-manager]",
            "reason: r\n  licenses: GPL-3.0\n  packages: [pkg:pypi/subscription-manager]",
            "reason: r\n  licenses: [GPL-3.0]",
            "reason: r\n  licenses: [GPL-3.0]\n  packages: []",
            "reason: r\n  licenses: [GPL-3.0]\n  packages: [pkg:pypi/subscription-manager]\n  components: []",
            "reason: r\n  licenses: [GPL-3.0]\n  packages: [pkg:pypi/subscription-manager]\n  component: [solution-a]",
        ],
    )
    @DisplayName("a rule missing a field, with an empty or wrong-typed list, or an unknown field is skipped; the others hold")
    fun badRule(rule: String) {
        val policy = excepting("- $rule\n- $GOOD_RULE")
        assertEquals(1, policy.problems.size, policy.problems.toString())
        assertTrue(policy.problems.single().contains("rule 1"), policy.problems.single())
        assertEquals("good", policy.judge(setOf("GPL-3.0"), subscriptionManager, "solution-a").exception)
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = [
            "pkg:pypi/subscription-manager@1.29.40",
            "pkg:npm/@angular/core@17.3.1",
            "pypi/subscription-manager",
            "pkg:pypi/sub*manager",
            "pkg:/x",
            "pkg:pypi/",
        ],
    )
    @DisplayName("a package with a version, without pkg:{type}/, or with * before the end skips its rule, named in a problem")
    fun badPackage(pattern: String) {
        val problems = problems("- reason: r\n  licenses: [GPL-3.0]\n  packages: ['$pattern']")
        assertEquals(1, problems.size, problems.toString())
        assertTrue(problems.single().contains(pattern), problems.single())
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["pkg:npm/@angular/core", "pkg:npm/@angular/*"])
    @DisplayName("a scoped npm package keeps the @ of its scope; only a version after it skips the rule")
    fun scopedNpm(pattern: String) {
        val policy = excepting("- reason: r\n  licenses: [GPL-3.0]\n  packages: ['$pattern']")
        val core = PackageCoordinates("npm", "@angular", "core", "17.3.1")
        assertEquals(LicenseVerdict.ALLOWED, policy.judge(setOf("GPL-3.0"), core).verdict)
        assertTrue(policy.problems.isEmpty(), policy.problems.toString())
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["reason: r\nlicenses: [GPL-3.0]", "- reason: [unclosed"])
    @DisplayName("a file that is not a YAML list has no rule and one problem")
    fun notAList(yaml: String) {
        val policy = excepting(yaml)
        assertEquals(1, policy.problems.size, policy.problems.toString())
        assertTrue(policy.problems.single().startsWith("license-exceptions.yml"), policy.problems.single())
    }

    @Test
    @DisplayName("a byte order mark at the start of the file reads as without")
    fun byteOrderMark() {
        val policy = excepting("﻿- $GOOD_RULE")
        assertTrue(policy.problems.isEmpty(), policy.problems.toString())
        assertEquals("good", policy.judge(setOf("GPL-3.0"), subscriptionManager, "solution-a").exception)
    }

    private companion object {
        const val OS_TOOLS = "Tools of the operating-system base image, shipped unmodified next to our software (aggregate)"
        const val AGPL_SERVER = "Unmodified AGPL server shipped next to our plugin (aggregate)"
        const val GOOD_RULE = "reason: good\n  licenses: [GPL-3.0]\n  packages: [pkg:pypi/subscription-manager]"
        val WORKED_EXAMPLE =
            """
            - reason: $OS_TOOLS
              licenses: [GPL-2.0, GPL-2.0-or-later, GPL-3.0]
              packages: [pkg:pypi/subscription-manager, pkg:pypi/libcomps]
            - reason: $AGPL_SERVER
              licenses: [AGPL-3.0, AGPL-3.0-or-later]
              packages: ["pkg:golang/github.com/grafana/*"]
              components: [dashboard-plugin]
            """.trimIndent()
    }
}
