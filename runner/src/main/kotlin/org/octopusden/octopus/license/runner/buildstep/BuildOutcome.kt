package org.octopusden.octopus.license.runner.buildstep

import org.octopusden.octopus.license.core.dto.LicenseDisagreement
import org.octopusden.octopus.license.core.dto.LicenseReportMode
import org.octopusden.octopus.license.core.dto.LicenseReportStatus
import org.octopusden.octopus.license.core.dto.LicenseReportSummary
import org.octopusden.octopus.license.core.dto.TrustLevel
import org.octopusden.octopus.license.core.dto.Violation
import org.octopusden.octopus.license.runner.polling.RunOutcome

/**
 * Whether the build passes, decided from the verdicts and, with its flag, from the sources that
 * disagree; missing license texts never fail it. With a flag on, no answer fails a FULL report, so
 * nothing ships unchecked, and passes a CHECK, so Xray being down never breaks a regular build. A
 * report that read no released file (trust NONE) has no verdicts, so it is no answer too. A CHECK's
 * preliminary violation, found only in files Xray has not scanned yet, never fails (D11).
 */
sealed interface BuildOutcome {
    data object Pass : BuildOutcome

    data class Fail(
        val reasons: List<String>,
        val problem: BuildProblem,
    ) : BuildOutcome

    companion object {
        fun of(
            failOn: FailOn,
            mode: LicenseReportMode,
            outcome: RunOutcome,
        ): BuildOutcome {
            if (!failOn.any) return Pass
            return when (outcome) {
                is RunOutcome.Unavailable -> noAnswer(mode, "the license service gave no report: ${outcome.reason}", hasReport = false)
                is RunOutcome.Finished ->
                    when (outcome.report.status) {
                        LicenseReportStatus.EXCLUDED -> Pass
                        LicenseReportStatus.FAILED -> noAnswer(mode, "the license report FAILED: ${outcome.report.error}", hasReport = true)
                        LicenseReportStatus.RUNNING -> error("A finished outcome cannot be RUNNING")
                        LicenseReportStatus.DONE ->
                            outcome.report.summary?.let { summary -> judge(failOn, mode, summary) }
                                ?: noAnswer(mode, "the license report is DONE without a summary", hasReport = true)
                    }
            }
        }

        fun ofRunnerError(
            failOn: FailOn,
            mode: LicenseReportMode,
            message: String,
        ): BuildOutcome = if (failOn.any) noAnswer(mode, "the license runner failed: $message", hasReport = false) else Pass

        private fun judge(
            failOn: FailOn,
            mode: LicenseReportMode,
            summary: LicenseReportSummary,
        ): BuildOutcome {
            if (summary.trust.level == TrustLevel.NONE) {
                return noAnswer(mode, "no released file could be read (trust NONE)", hasReport = true)
            }
            val violations =
                summary.violations
                    .filter { failOn.covers(it.verdict) && !(mode == LicenseReportMode.CHECK && it.preliminary) }
            val disagreements = if (failOn.disagreement) summary.licenseDisagreements else emptyList()
            val reasons = violations.map(::reason) + disagreements.map(::reason)
            return if (reasons.isEmpty()) Pass else Fail(reasons, BuildProblem.ofViolations(violations, disagreements))
        }

        private fun reason(disagreement: LicenseDisagreement): String {
            val sources = disagreement.bySource.entries.joinToString(", ") { (source, names) -> "$source (${names.joinToString(", ")})" }
            return "${disagreement.library} is ${disagreement.verdict}, but its sources disagree: $sources"
        }

        private fun reason(violation: Violation): String {
            val licenses = violation.licenses.joinToString(", ")
            val files = violation.files.joinToString(", ")
            return "${violation.library} is ${violation.verdict} ($licenses) in $files"
        }

        private fun noAnswer(
            mode: LicenseReportMode,
            reason: String,
            hasReport: Boolean,
        ) = when (mode) {
            LicenseReportMode.FULL -> Fail(listOf("No verdicts to check, $reason"), BuildProblem.ofNoAnswer(reason, hasReport))
            LicenseReportMode.CHECK -> Pass
        }
    }
}
