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
        private const val MAX_NAMED = 3
        private const val MAX_NAME_LENGTH = 120
        private const val MAX_REASON_LENGTH = 1000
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
            return BuildProblem(VIOLATIONS_IDENTITY, PREFIX + kinds.joinToString("; ") + SEE_REPORT)
        }

        /** [hasReport] is whether the service sent a report, so there is a readable one to point to. */
        fun ofNoAnswer(
            reason: String,
            hasReport: Boolean,
        ): BuildProblem {
            val shortReason = shortened(reason.lineSequence().first().trim(), MAX_REASON_LENGTH)
            return BuildProblem(NO_ANSWER_IDENTITY, "${PREFIX}nothing was checked, $shortReason${if (hasReport) SEE_REPORT else ""}")
        }

        private fun counted(
            names: List<String>,
            one: String,
            many: String,
        ): String? {
            if (names.isEmpty()) return null
            val more = if (names.size > MAX_NAMED) " and ${names.size - MAX_NAMED} more" else ""
            val named = names.take(MAX_NAMED).joinToString(", ") { shortened(it, MAX_NAME_LENGTH) }
            return "${names.size} ${if (names.size == 1) one else many}: $named$more"
        }

        private fun nameWithLicenses(violation: Violation): String {
            val licenses = if (violation.licenses.isEmpty()) "" else " (${violation.licenses.joinToString(", ")})"
            return LibraryName.of(violation.library) + licenses
        }

        private fun shortened(
            text: String,
            maxLength: Int,
        ) = if (text.length <= maxLength) text else text.take(maxLength - ELLIPSIS.length) + ELLIPSIS
    }
}
