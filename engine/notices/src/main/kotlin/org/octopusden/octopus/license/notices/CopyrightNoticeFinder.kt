package org.octopusden.octopus.license.notices

import org.octopusden.octopus.license.inventory.model.PackageId
import org.octopusden.octopus.license.notices.model.CopyrightNotice

/** Answers what each library version's own package says about its copyright. */
interface CopyrightNoticeFinder {
    /**
     * Never throws for a library: one that could not be read gets [CopyrightNotice] with
     * `UNKNOWN`, so a report always finishes (design, Decision 9).
     *
     * @return a notice for every one of [libraries].
     */
    fun find(libraries: Set<PackageId.Purl>): Map<PackageId.Purl, CopyrightNotice>
}
