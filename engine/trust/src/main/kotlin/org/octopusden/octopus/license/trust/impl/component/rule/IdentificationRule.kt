package org.octopusden.octopus.license.trust.impl.component.rule

import org.octopusden.octopus.license.evaluation.model.LibraryVerdict
import org.octopusden.octopus.license.trust.impl.component.ComponentRule
import org.octopusden.octopus.license.trust.impl.shared.GradingSubject
import org.octopusden.octopus.license.trust.impl.shared.IdentificationShare
import org.octopusden.octopus.license.trust.impl.shared.IdentificationShare.isLatestOnly
import org.octopusden.octopus.license.trust.model.TrustReason
import org.octopusden.octopus.license.trust.model.TrustReasonCode

/**
 * Are too many third-party libraries unnamed, without a known license, or licensed only for their latest
 * version? Over all of them (D4, D7).
 */
internal object IdentificationRule : ComponentRule {
    override fun reasons(subject: GradingSubject): List<TrustReason> {
        val total = subject.thirdParty.size
        val unidentified = subject.thirdParty.count { it.verdict == LibraryVerdict.UNIDENTIFIED }
        val unknown = subject.thirdParty.count { it.verdict == LibraryVerdict.UNKNOWN }
        val latestOnly = subject.thirdParty.count { it.isLatestOnly() }
        return listOfNotNull(
            TrustReason(TrustReasonCode.UNIDENTIFIED_BINARIES, "$unidentified of $total outside files identified by checksum only")
                .takeIf { IdentificationShare.tooManyUnidentified(unidentified, total) },
            TrustReason(TrustReasonCode.UNKNOWN_LICENSES, "$unknown of $total outside libraries have no known license")
                .takeIf { IdentificationShare.tooManyUnknown(unknown, total) },
            TrustReason(
                TrustReasonCode.LICENSE_NOT_FOR_THIS_VERSION,
                "$latestOnly of $total outside libraries have a license only for their latest version",
            ).takeIf { IdentificationShare.tooManyLatestOnly(latestOnly, total) },
        )
    }
}
