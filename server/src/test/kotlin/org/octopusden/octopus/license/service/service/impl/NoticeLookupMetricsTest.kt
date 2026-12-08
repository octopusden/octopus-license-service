package org.octopusden.octopus.license.service.service.impl

import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.octopusden.octopus.license.inventory.model.PackageId
import org.octopusden.octopus.license.notices.model.Lookup
import org.octopusden.octopus.license.notices.model.LookupOutcome

class NoticeLookupMetricsTest {
    private val meterRegistry = SimpleMeterRegistry()
    private val metrics = NoticeLookupMetrics(meterRegistry)
    private val purl = PackageId.Purl("npm", "is-number", "7.0.0")

    private fun lookups(outcome: String) =
        meterRegistry
            .find("license.notices.lookups")
            .tag("outcome", outcome)
            .counter()
            ?.count() ?: 0.0

    @Test
    @DisplayName("each lookup is counted under its outcome, in lower case (design, Decision 15)")
    fun counted() {
        listOf(LookupOutcome.READ, LookupOutcome.READ, LookupOutcome.CACHED, LookupOutcome.SHARED).forEach {
            metrics.record(Lookup(purl, it))
        }
        metrics.record(Lookup(purl, LookupOutcome.FAILED, "maven-virtual/a.jar: Artifactory answered 500"))
        assertEquals(listOf(2.0, 1.0, 1.0, 1.0), listOf("read", "cached", "shared", "failed").map(::lookups))
    }
}
