package org.octopusden.octopus.license.notices.impl

import org.octopusden.octopus.license.inventory.model.ArtifactoryAccess
import org.octopusden.octopus.license.inventory.model.PackageId
import org.octopusden.octopus.license.notices.CopyrightNoticeFinder
import org.octopusden.octopus.license.notices.impl.adapter.ArtifactoryPackageArchives
import org.octopusden.octopus.license.notices.impl.reading.PackageReading
import org.octopusden.octopus.license.notices.impl.rules.NoticeDecider
import org.octopusden.octopus.license.notices.model.CopyrightNotice
import org.octopusden.octopus.license.notices.model.Lookup
import org.octopusden.octopus.license.notices.model.LookupOutcome
import org.octopusden.octopus.license.notices.model.PackageRepositories
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * [CopyrightNoticeFinder] that reads each version once per process (design, Decision 10): decided notices
 * are kept, least recently used first out past [cacheSize]; a version another report is reading is waited
 * for; reads run on [pool], shared by every report. A failed reading is answered, never kept.
 *
 * Every wait ends: a report waits at most [budget] for all its versions, a read the pool refuses is
 * answered at once, and [close] answers every report still waiting. Each such version is `UNKNOWN`.
 *
 * @param listener told of every version asked for, as it is settled; the server counts and logs it.
 */
class CachingCopyrightNoticeFinder internal constructor(
    private val read: (PackageId.Purl) -> PackageReading,
    private val cacheSize: Int,
    private val budget: Duration,
    private val pool: ExecutorService,
    private val listener: (Lookup) -> Unit,
) : CopyrightNoticeFinder,
    AutoCloseable {
    private val decided =
        object : LinkedHashMap<PackageId.Purl, CopyrightNotice>(INITIAL_CAPACITY, LOAD_FACTOR, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<PackageId.Purl, CopyrightNotice>) = size > cacheSize
        }
    private val inFlight = ConcurrentHashMap<PackageId.Purl, CompletableFuture<CopyrightNotice>>()

    @Volatile private var closed = false

    constructor(
        access: ArtifactoryAccess,
        repositories: PackageRepositories,
        readTimeout: Duration,
        cacheSize: Int,
        budget: Duration,
        pool: ExecutorService,
        listener: (Lookup) -> Unit,
    ) : this(
        ArtifactoryPackageArchives(access, readTimeout).let { archives ->
            PackageReader(ArchiveLocator(archives, repositories), archives)::read
        },
        cacheSize,
        budget,
        pool,
        listener,
    )

    override fun find(libraries: Set<PackageId.Purl>): Map<PackageId.Purl, CopyrightNotice> {
        val endsAt = System.nanoTime() + budget.toNanos()
        val pending = libraries.associateWith(::settle)
        return pending.mapValues { (purl, notice) -> awaited(purl, notice, endsAt) }
    }

    /** Fails every read still waited for; a later [find] answers without reading. Reads already running end on their own. */
    override fun close() {
        closed = true
        inFlight.forEach { (purl, notice) -> abandon(purl, notice, "the service is stopping") }
    }

    private fun awaited(
        purl: PackageId.Purl,
        notice: CompletableFuture<CopyrightNotice>,
        endsAt: Long,
    ): CopyrightNotice =
        try {
            notice.get(maxOf(0, endsAt - System.nanoTime()), TimeUnit.NANOSECONDS)
        } catch (_: TimeoutException) {
            // Only this report stops waiting: the read goes on, and a later report finds it kept.
            listener(Lookup(purl, LookupOutcome.TIMED_OUT, "not read within the report's $budget"))
            unread("not read within the report's $budget")
        } catch (e: ExecutionException) {
            throw e.cause ?: e
        }

    private fun settle(purl: PackageId.Purl): CompletableFuture<CopyrightNotice> {
        cached(purl)?.let { return CompletableFuture.completedFuture(it) }
        val mine = CompletableFuture<CopyrightNotice>()
        inFlight.putIfAbsent(purl, mine)?.let { running ->
            listener(Lookup(purl, LookupOutcome.SHARED))
            return running
        }
        // A read may have finished between the cache check and taking the version.
        cached(purl)?.let {
            inFlight.remove(purl, mine)
            return mine.apply { complete(it) }
        }
        // Checked once the version is taken, so a close() in between still reaches it.
        if (closed) return mine.also { abandon(purl, it, "the service is stopping") }
        try {
            pool.execute { readInto(purl, mine) }
        } catch (e: RejectedExecutionException) {
            abandon(purl, mine, "the read was refused: $e")
        }
        return mine
    }

    /** Answers [mine] as a failed read, unless its read already did, and lets the version go. */
    private fun abandon(
        purl: PackageId.Purl,
        mine: CompletableFuture<CopyrightNotice>,
        problem: String,
    ) {
        inFlight.remove(purl, mine)
        if (mine.complete(unread(problem))) listener(Lookup(purl, LookupOutcome.FAILED, problem))
    }

    private fun unread(problem: String) = NoticeDecider.decide(PackageReading(null, null, problem = problem))

    private fun cached(purl: PackageId.Purl): CopyrightNotice? =
        synchronized(decided) { decided[purl] }?.also { listener(Lookup(purl, LookupOutcome.CACHED)) }

    @Suppress("TooGenericExceptionCaught") // Any reader bug must still answer this version and release its waiters.
    private fun readInto(
        purl: PackageId.Purl,
        mine: CompletableFuture<CopyrightNotice>,
    ) {
        try {
            val reading =
                try {
                    read(purl)
                } catch (e: RuntimeException) {
                    PackageReading(null, null, problem = "reading $purl: $e")
                }
            val notice = NoticeDecider.decide(reading)
            // Published before the version is let go, so no report starts a second read in between.
            if (reading.failed) {
                listener(Lookup(purl, LookupOutcome.FAILED, reading.problem))
            } else {
                synchronized(decided) { decided[purl] = notice }
                listener(Lookup(purl, LookupOutcome.READ))
            }
            // Let go before answering: a report that asks once this one has its answer reads again after a
            // failure, instead of sharing this read.
            inFlight.remove(purl, mine)
            mine.complete(notice)
        } catch (e: Throwable) {
            mine.completeExceptionally(e)
            throw e
        } finally {
            inFlight.remove(purl, mine)
        }
    }

    private companion object {
        const val INITIAL_CAPACITY = 256
        const val LOAD_FACTOR = 0.75f
    }
}
