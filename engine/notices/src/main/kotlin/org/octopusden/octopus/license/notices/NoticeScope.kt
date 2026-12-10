package org.octopusden.octopus.license.notices

import org.octopusden.octopus.license.evaluation.model.LibraryVerdict
import org.octopusden.octopus.license.evaluation.model.LicenseAssessment
import org.octopusden.octopus.license.inventory.model.PackageId
import org.octopusden.octopus.license.policy.model.LicensePolicy

/**
 * The library versions a report looks up (design, Decision 11): allowed third-party packages with a
 * license whose holders or `NOTICE` file must ship. Ours and violations are never looked up.
 */
object NoticeScope {
    fun libraries(
        assessment: LicenseAssessment,
        policy: LicensePolicy,
    ): Set<PackageId.Purl> =
        assessment.libraries
            .filter { it.verdict == LibraryVerdict.ALLOWED }
            .filter { library -> library.licenses.any { policy.requiresCopyright(it) || policy.requiresNoticeFile(it) } }
            .mapNotNull { it.library.id as? PackageId.Purl }
            .toSet()
}
