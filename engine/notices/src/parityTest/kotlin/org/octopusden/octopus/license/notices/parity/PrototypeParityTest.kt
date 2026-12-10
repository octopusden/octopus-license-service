package org.octopusden.octopus.license.notices.parity

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.octopusden.octopus.license.inventory.model.ArtifactoryAccess
import org.octopusden.octopus.license.inventory.model.PackageId
import org.octopusden.octopus.license.notices.impl.ArchiveLocator
import org.octopusden.octopus.license.notices.impl.CachingCopyrightNoticeFinder
import org.octopusden.octopus.license.notices.impl.PackageReader
import org.octopusden.octopus.license.notices.impl.adapter.ArtifactoryPackageArchives
import org.octopusden.octopus.license.notices.impl.port.PackageArchives
import org.octopusden.octopus.license.notices.impl.rules.HolderWords
import org.octopusden.octopus.license.notices.model.CopyrightNotice
import org.octopusden.octopus.license.notices.model.Lookup
import org.octopusden.octopus.license.notices.model.NoticeOutcome
import org.octopusden.octopus.license.notices.model.PackageRepositories
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.time.Duration
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/**
 * Looks up a sample of a prototype run's library versions against the real Artifactory and compares each
 * outcome and holder list with the prototype's `notices/libraries.csv` (design, Decision 14). Writes
 * `build/parity/report.md`. Run it soon after the prototype, so both read the same Artifactory:
 * `./gradlew :license-notices:parityTest`.
 *
 * Environment: `PROTOTYPE_RUN_DIR` (holding `notices/libraries.csv`), `JFROG_URL`, `JFROG_TOKEN`; optionally
 * `PARITY_SAMPLE` (default 300; `all` for every version) and `PARITY_SEED` (default 3248). Fails when a
 * difference is none of Decision 14's expected ones.
 */
class PrototypeParityTest {
    private fun env(name: String) = requireNotNull(System.getenv(name)?.takeIf { it.isNotBlank() }) { "$name is not set" }

    @Test
    @DisplayName("the notices found equal the prototype's, but for Decision 14's expected differences")
    fun parity() {
        val rows = PrototypeCsv.read(File(env("PROTOTYPE_RUN_DIR"), "notices/libraries.csv").readText())
        val sample = sample(rows, System.getenv("PARITY_SAMPLE") ?: "300", System.getenv("PARITY_SEED")?.toInt() ?: SEED)
        val archives = CountingArchives(ArtifactoryPackageArchives(ArtifactoryAccess(env("JFROG_URL"), env("JFROG_TOKEN")), READ_TIMEOUT))
        val lookups = ConcurrentLinkedQueue<Lookup>()
        val pool = Executors.newFixedThreadPool(READ_THREADS)
        val started = System.nanoTime()
        val found =
            try {
                val read = PackageReader(ArchiveLocator(archives, PROTOTYPE_REPOSITORIES), archives)::read
                CachingCopyrightNoticeFinder(read, sample.size, Duration.ofHours(1), pool) { lookups += it }
                    .find(sample.map { PackageId.parse(it.getValue("purl")) as PackageId.Purl }.toSet())
            } finally {
                pool.shutdownNow()
            }
        val elapsed = Duration.ofNanos(System.nanoTime() - started)
        val compared = sample.map { row -> compare(row, found.getValue(PackageId.parse(row.getValue("purl")) as PackageId.Purl)) }

        val report = File("build/parity/report.md").apply { parentFile.mkdirs() }
        report.writeText(report(compared, lookups.toList(), archives, elapsed, rows.size))
        val unexpected = compared.filter { it.kind == Kind.UNEXPECTED }
        assertEquals(emptyList<String>(), unexpected.map { it.purl }, "unexpected differences, see ${report.absolutePath}")
    }

    private fun sample(
        rows: List<Map<String, String>>,
        size: String,
        seed: Int,
    ): List<Map<String, String>> {
        val supported = rows.filter { it.getValue("type") in TYPES }
        if (size == "all") return supported
        val wanted = size.toInt()
        val random = Random(seed)
        return supported
            .groupBy { it.getValue("source") }
            .toSortedMap()
            .flatMap { (_, group) ->
                val share = maxOf(1, Math.round(wanted.toDouble() * group.size / supported.size).toInt())
                group.sortedBy { it.getValue("purl") }.shuffled(random).take(share)
            }
    }

    private enum class Kind { SAME, EXPECTED, UNEXPECTED }

    private class Compared(
        val purl: String,
        val prototype: String,
        val service: NoticeOutcome,
        val kind: Kind,
        val why: String,
        val prototypeHolders: List<String>,
        val serviceHolders: List<String>,
    )

    private fun compare(
        row: Map<String, String>,
        notice: CopyrightNotice,
    ): Compared {
        val source = row.getValue("source")
        val holders = row.getValue("holders").split(" | ").filter { it.isNotBlank() }
        val sameLayer = OUTCOMES[source] == notice.outcome
        val (kind, why) =
            when {
                sameLayer && holders == notice.holders -> Kind.SAME to ""
                else -> (if (sameLayer) sameLayerReason(holders, notice) else otherLayerReason(row, notice))
                    ?.let { Kind.EXPECTED to it } ?: (Kind.UNEXPECTED to "")
            }
        return Compared(row.getValue("purl"), source, notice.outcome, kind, why, holders, notice.holders)
    }

    private fun sameLayerReason(
        holders: List<String>,
        notice: CopyrightNotice,
    ) = when {
        onlyCopyrightC(holders, notice.holders) -> "`(c) <year>` statements now count (Decision 4)"
        likelyTie(holders, notice.holders) -> "another statement of the same holder, a tie (Decision 4)"
        holders.toSet() == notice.holders.toSet() -> "equal holders ordered alphabetically, not by read order (Decision 4)"
        else -> null
    }

    private fun otherLayerReason(
        row: Map<String, String>,
        notice: CopyrightNotice,
    ): String? {
        val source = row.getValue("source")
        val problems = row["artifactory_problem"].orEmpty() + " " + row["source_problem"].orEmpty()
        return when {
            source in DROPPED && notice.holders.isEmpty() -> "the prototype's $source layer is dropped"
            source in UNREAD && notice.holders.isNotEmpty() && TOO_LARGE in problems ->
                "an archive the prototype didn't read for its size is read now"
            source == "UNKNOWN" && row["type"] == "pypi" && PYPI_MISSED in problems -> "a hyphenated PyPI name is found now (7.1.10)"
            else -> null
        }
    }

    private fun onlyCopyrightC(
        prototype: List<String>,
        service: List<String>,
    ) = (service.toSet() - prototype.toSet()).let { added ->
        added.isNotEmpty() && added.all { YEAR_AFTER_C.containsMatchIn(it) } && service.filter { it !in added } == prototype
    }

    private fun likelyTie(
        prototype: List<String>,
        service: List<String>,
    ) = prototype.size == service.size && prototype.zip(service).all { (a, b) -> HolderWords.covers(a, b) }

    private class CountingArchives(
        private val archives: PackageArchives,
    ) : PackageArchives {
        val requests = AtomicLong()
        val bytes = AtomicLong()

        override fun open(path: String): InputStream? {
            requests.incrementAndGet()
            val body = archives.open(path) ?: return null
            return object : FilterInputStream(body) {
                override fun read(): Int = super.read().also { if (it >= 0) bytes.incrementAndGet() }

                override fun read(
                    b: ByteArray,
                    off: Int,
                    len: Int,
                ): Int = super.read(b, off, len).also { if (it > 0) bytes.addAndGet(it.toLong()) }
            }
        }
    }

    private fun report(
        compared: List<Compared>,
        lookups: List<Lookup>,
        archives: CountingArchives,
        elapsed: Duration,
        runSize: Int,
    ) = buildString {
        appendLine("# Copyright notice parity: ${compared.size} of $runSize versions")
        appendLine()
        appendLine("- same: ${compared.count { it.kind == Kind.SAME }}")
        appendLine("- expected differences: ${compared.count { it.kind == Kind.EXPECTED }}")
        appendLine("- unexpected differences: ${compared.count { it.kind == Kind.UNEXPECTED }}")
        appendLine("- requests: ${archives.requests.get()}, bytes: ${archives.bytes.get() / MEGABYTE} MB, time: ${elapsed.toSeconds()} s")
        appendLine("- lookups: ${lookups.groupingBy { it.outcome }.eachCount()}")
        appendLine()
        appendLine("| Prototype | Service | Versions |")
        appendLine("| --- | --- | --- |")
        compared
            .groupingBy { it.prototype to it.service }
            .eachCount()
            .toSortedMap(compareBy({ it.first }, { it.second }))
            .forEach { (key, count) -> appendLine("| ${key.first} | ${key.second} | $count |") }
        listOf(Kind.UNEXPECTED, Kind.EXPECTED).forEach { kind ->
            appendLine()
            appendLine("## ${kind.name.lowercase().replaceFirstChar { it.uppercase() }}")
            compared.filter { it.kind == kind }.forEach {
                appendLine()
                appendLine("- `${it.purl}`: ${it.prototype} → ${it.service}${if (it.why.isEmpty()) "" else " (${it.why})"}")
                appendLine("  - prototype: ${it.prototypeHolders}")
                appendLine("  - service: ${it.serviceHolders}")
            }
        }
        val problems = lookups.mapNotNull { it.problem?.let { problem -> "${it.purl}: $problem" } }
        if (problems.isNotEmpty()) {
            appendLine()
            appendLine("## Failed reads")
            appendLine()
            problems.forEach { appendLine("- $it") }
        }
    }

    private companion object {
        const val SEED = 3248
        const val READ_THREADS = 16

        // The repositories the prototype read, so its answers are comparable.
        val PROTOTYPE_REPOSITORIES = PackageRepositories("maven-virtual", "npm", "go-virtual", "pypi", "pub-virtual")
        const val MEGABYTE = 1024 * 1024
        val READ_TIMEOUT: Duration = Duration.ofMinutes(2)
        val TYPES = setOf("maven", "npm", "golang", "pypi", "pub")
        val OUTCOMES =
            mapOf(
                "ARTIFACTORY" to NoticeOutcome.LICENSE_FILES,
                "SOURCE_HEADERS" to NoticeOutcome.SOURCE_HEADERS,
                "NONE_IN_SOURCES" to NoticeOutcome.NONE_IN_SOURCES,
                "NO_SOURCES" to NoticeOutcome.NO_SOURCES,
                "UNKNOWN" to NoticeOutcome.UNKNOWN,
            )
        val DROPPED = setOf("CLEARLYDEFINED", "NEAREST")
        val UNREAD = setOf("UNKNOWN", "NO_SOURCES")
        const val TOO_LARGE = "too large"
        const val PYPI_MISSED = "not in the pypi index"
        val YEAR_AFTER_C = Regex("""(?i)\(c\)\s*\d""")
    }
}
