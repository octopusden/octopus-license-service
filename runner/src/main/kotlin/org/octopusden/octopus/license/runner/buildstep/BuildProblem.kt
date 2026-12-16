package org.octopusden.octopus.license.runner.buildstep

import org.octopusden.octopus.license.core.dto.LicenseDisagreement
import org.octopusden.octopus.license.core.dto.Verdict
import org.octopusden.octopus.license.core.dto.Violation
import org.octopusden.octopus.license.runner.packaging.LicensePackage

/**
 * Why the build fails, short enough for TeamCity's build status; the log has every reason in full.
 * [identity] names the kind of failure and not the libraries, so TeamCity follows one problem
 * across builds while the list changes.
 */
data class BuildProblem(
    val identity: String,
    val description: String,
) {
    companion object {
        const val MAX_DESCRIPTION_LENGTH = 1000
        private const val MAX_NAMED = 3
        private const val ELLIPSIS = "..."
        private const val SEE_REPORT = ". See ${LicensePackage.HTML_FILE} in the build artifacts for details"
        private const val PREFIX = "License check: "
        private const val VIOLATIONS_IDENTITY = "license_check_violations"
        private const val NO_ANSWER_IDENTITY = "license_check_no_answer"

        fun ofViolations(
            violations: List<Violation>,
            disagreements: List<LicenseDisagreement> = emptyList(),
        ): BuildProblem {
            fun named(verdict: Verdict) = violations.filter { it.verdict == verdict }.map(::nameWithLicenses)
            val kinds =
                listOfNotNull(
                    counted(named(Verdict.NOT_ALLOWED), "not-allowed library", "not-allowed libraries"),
                    counted(named(Verdict.UNKNOWN), "library with no known license", "libraries with no known license"),
                    counted(named(Verdict.UNIDENTIFIED), "unidentified file", "unidentified files"),
                    counted(
                        disagreements.map { LibraryName.of(it.library) },
                        "library with disagreeing license sources",
                        "libraries with disagreeing license sources",
                    ),
                )
            return BuildProblem(VIOLATIONS_IDENTITY, shortened(PREFIX + kinds.joinToString("; "), SEE_REPORT))
        }

        /** [hasReport] is whether the service sent a report, so there is a readable one to point to. */
        fun ofNoAnswer(
            reason: String,
            hasReport: Boolean,
        ) = BuildProblem(
            NO_ANSWER_IDENTITY,
            shortened("${PREFIX}nothing was checked, ${reason.lineSequence().first().trim()}", if (hasReport) SEE_REPORT else ""),
        )

        private fun counted(
            names: List<String>,
            one: String,
            many: String,
        ): String? {
            if (names.isEmpty()) return null
            val more = if (names.size > MAX_NAMED) " and ${names.size - MAX_NAMED} more" else ""
            return "${names.size} ${if (names.size == 1) one else many}: ${names.take(MAX_NAMED).joinToString(", ")}$more"
        }

        private fun nameWithLicenses(violation: Violation): String {
            val licenses = if (violation.licenses.isEmpty()) "" else " (${violation.licenses.joinToString(", ")})"
            return LibraryName.of(violation.library) + licenses
        }

        private fun shortened(
            text: String,
            ending: String,
        ): String {
            val room = MAX_DESCRIPTION_LENGTH - ending.length
            return (if (text.length <= room) text else text.take(room - ELLIPSIS.length) + ELLIPSIS) + ending
        }
    }
}
