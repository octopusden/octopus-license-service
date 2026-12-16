package org.octopusden.octopus.license.runner.buildstep

import org.octopusden.octopus.license.core.dto.Verdict

/** Which violation verdicts fail the build; all off unless the step asks (license files design, D11). */
data class FailOn(
    val notAllowed: Boolean,
    val unknown: Boolean,
    val unidentified: Boolean,
    val disagreement: Boolean,
) {
    val any get() = notAllowed || unknown || unidentified || disagreement

    fun covers(verdict: Verdict) =
        when (verdict) {
            Verdict.NOT_ALLOWED -> notAllowed
            Verdict.UNKNOWN -> unknown
            Verdict.UNIDENTIFIED -> unidentified
            Verdict.ALLOWED -> false
        }
}
