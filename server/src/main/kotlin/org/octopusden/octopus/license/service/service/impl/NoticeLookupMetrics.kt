package org.octopusden.octopus.license.service.service.impl

import io.micrometer.core.instrument.MeterRegistry
import org.octopusden.octopus.license.notices.model.Lookup
import org.slf4j.LoggerFactory

/**
 * Counts each library version a FULL report looks up, `license.notices.lookups{outcome}`, and logs a failed
 * read once with its problem: the notices module neither counts nor logs (notices design, Decisions 9, 15).
 */
class NoticeLookupMetrics(
    private val meterRegistry: MeterRegistry,
) {
    fun record(lookup: Lookup) {
        meterRegistry.counter(METRIC, "outcome", lookup.outcome.name.lowercase()).increment()
        lookup.problem?.let { log.warn("Copyright notice of {} not fully read: {}", lookup.purl, it) }
    }

    private companion object {
        const val METRIC = "license.notices.lookups"
        val log = LoggerFactory.getLogger(NoticeLookupMetrics::class.java)
    }
}
