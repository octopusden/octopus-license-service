package org.octopusden.octopus.license.notices.model

import org.octopusden.octopus.license.inventory.model.PackageId

/**
 * One library version's lookup, for the server to count and, when it failed, to log: the module itself
 * neither counts nor logs (design, Decision 15).
 *
 * @param problem why the read failed, naming the path read; set only with [LookupOutcome.FAILED].
 */
data class Lookup(
    val purl: PackageId.Purl,
    val outcome: LookupOutcome,
    val problem: String? = null,
)
