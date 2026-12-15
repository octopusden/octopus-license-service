package org.octopusden.octopus.license.runner.polling

import org.octopusden.octopus.license.core.dto.LicenseReport

sealed interface RunOutcome {
    /** [files] is the zip of license files; set only when the report is DONE. */
    class Finished(
        val report: LicenseReport,
        val files: ByteArray?,
    ) : RunOutcome

    class Unavailable(
        val reason: String,
    ) : RunOutcome
}
