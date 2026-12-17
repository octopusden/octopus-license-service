package org.octopusden.octopus.license.runner.buildstep

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.octopusden.octopus.license.core.dto.LicenseDisagreement
import org.octopusden.octopus.license.core.dto.Verdict
import org.octopusden.octopus.license.core.dto.Violation

class BuildProblemTest {
    private fun violation(
        library: String,
        verdict: Verdict = Verdict.NOT_ALLOWED,
        licenses: List<String> = listOf("GPL-3.0"),
    ) = Violation(library, verdict, licenses, listOf("app.jar"))

    @Test
    @DisplayName("one not-allowed library is named with its version and license")
    fun oneNotAllowed() {
        val itext = violation("pkg:maven/com.itextpdf/itextpdf@5.5.13.4", licenses = listOf("AGPL-3.0"))
        val problem = BuildProblem.ofViolations(listOf(itext))

        assertEquals("License check: 1 not-allowed library: com.itextpdf:itextpdf:5.5.13.4 (AGPL-3.0)$SEE_REPORT", problem.description)
    }

    @Test
    @DisplayName("more than three libraries of one kind are counted, and only the first three are named")
    fun manyAreCounted() {
        val problem = BuildProblem.ofViolations((1..5).map { violation("pkg:maven/com.example/lib$it@1.0") })

        assertEquals(
            "License check: 5 not-allowed libraries: com.example:lib1:1.0 (GPL-3.0), com.example:lib2:1.0 (GPL-3.0), " +
                "com.example:lib3:1.0 (GPL-3.0) and 2 more$SEE_REPORT",
            problem.description,
        )
    }

    @Test
    @DisplayName("each kind of failure has its own count, not-allowed libraries first")
    fun kindsAreSeparate() {
        val problem =
            BuildProblem.ofViolations(
                listOf(
                    violation("generic://sha256:${"a".repeat(64)}/blob.dll", Verdict.UNIDENTIFIED, emptyList()),
                    violation("pkg:maven/com.example/foo@1.0", Verdict.UNKNOWN, emptyList()),
                    violation("pkg:maven/com.example/bar@2.0"),
                ),
                listOf(LicenseDisagreement("pkg:npm/left-pad@1.3.0", Verdict.ALLOWED, mapOf("SBOM" to listOf("MIT")), listOf("app.jar"))),
            )

        assertEquals(
            "License check: 1 not-allowed library: com.example:bar:2.0 (GPL-3.0); " +
                "1 library with no known license: com.example:foo:1.0; " +
                "1 unidentified file: blob.dll; " +
                "1 library with disagreeing license sources: left-pad:1.3.0$SEE_REPORT",
            problem.description,
        )
    }

    @Test
    @DisplayName("long names and license lists are cut one by one, so every kind keeps its count and the status fits TeamCity's limit")
    fun longNamesKeepCounts() {
        val long = "x".repeat(3000)
        val libraries = (1..5).map { "pkg:maven/com.example/$long$it@1.0" }
        val problem =
            BuildProblem.ofViolations(
                listOf(Verdict.NOT_ALLOWED, Verdict.UNKNOWN, Verdict.UNIDENTIFIED).flatMap { verdict ->
                    libraries.map { violation(it, verdict, List(50) { "GPL-3.0" }) }
                },
                libraries.map { LicenseDisagreement(it, Verdict.ALLOWED, emptyMap(), listOf("app.jar")) },
            )

        val kinds = problem.description.removeSuffix(SEE_REPORT).split("; ")
        assertEquals(
            listOf(
                "License check: 5 not-allowed libraries",
                "5 libraries with no known license",
                "5 unidentified files",
                "5 libraries with disagreeing license sources",
            ),
            kinds.map { it.substringBeforeLast(": com.example") },
        )
        assertTrue(kinds.all { it.endsWith("... and 2 more") }, problem.description)
        assertTrue(problem.description.length <= TEAMCITY_LIMIT, "${problem.description.length}")
    }

    @ParameterizedTest
    @CsvSource(
        "pkg:npm/%40scope/name@1.2.3, @scope/name:1.2.3",
        "pkg:golang/github.com/example/lib@v1.0.0, github.com/example/lib:v1.0.0",
        "pkg:deb/debian/bash@5.2?arch=amd64, debian/bash:5.2",
        "pkg:maven/com.example/lib@1.0%2Bbuild, com.example:lib:1.0+build",
        "some-library, some-library",
        "pkg:maven/com.example/bad%zz@1.0, com.example:bad%zz:1.0",
    )
    @DisplayName("a library id is written as people know it")
    fun libraryNames(
        library: String,
        name: String,
    ) {
        val problem = BuildProblem.ofViolations(listOf(violation(library)))

        assertEquals("License check: 1 not-allowed library: $name (GPL-3.0)$SEE_REPORT", problem.description)
    }

    @Test
    @DisplayName("no answer says nothing was checked, on one line and cut short")
    fun noAnswer() {
        assertEquals(
            "License check: nothing was checked, the license service gave no report: connection refused",
            BuildProblem
                .ofNoAnswer("the license service gave no report: connection refused\n\tat com.example.Foo", hasReport = false)
                .description,
        )
        val long = BuildProblem.ofNoAnswer("x".repeat(5000), hasReport = true).description
        assertTrue(long.length <= TEAMCITY_LIMIT && long.endsWith("...$SEE_REPORT"), long)
    }

    @Test
    @DisplayName("the identity depends on the kind of failure only, and is a Java identifier of at most 60 characters, as TeamCity asks")
    fun identities() {
        val violations = BuildProblem.ofViolations(listOf(violation("a"))).identity
        val noAnswer = BuildProblem.ofNoAnswer("a", hasReport = true).identity

        assertEquals(violations, BuildProblem.ofViolations(listOf(violation("b"), violation("c"))).identity)
        assertEquals(noAnswer, BuildProblem.ofNoAnswer("b", hasReport = false).identity)
        assertTrue(violations != noAnswer)
        listOf(violations, noAnswer).forEach { assertTrue(Regex("[A-Za-z_][A-Za-z0-9_]{0,59}").matches(it), it) }
    }

    private companion object {
        const val TEAMCITY_LIMIT = 4000
        const val SEE_REPORT = ". See license-report.html in the build artifacts for details"
    }
}
