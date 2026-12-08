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
import java.util.concurrent.ExecutorService

/**
 * [CopyrightNoticeFinder] that reads each version once per process (design, Decision 10): decided notices
 * are kept, least recently used first out past [cacheSize]; a version another report is reading is waited
 * for; reads run on [pool], shared by every report. A failed reading is answered, never kept.
 *
 * @param listener told of every version asked for, as it is settled; the server counts and logs it.
 */
class CachingCopyrightNoticeFinder internal constructor(
    private val read: (PackageId.Purl) -> PackageReading,
    private val cacheSize: Int,
    private val pool: ExecutorService,
    private val listener: (Lookup) -> Unit,
) : CopyrightNoticeFinder {
    private val decided =
        object : LinkedHashMap<PackageId.Purl, CopyrightNotice>(INITIAL_CAPACITY, LOAD_FACTOR, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<PackageId.Purl, CopyrightNotice>) = size > cacheSize
        }
    private val inFlight = ConcurrentHashMap<PackageId.Purl, CompletableFuture<CopyrightNotice>>()

    constructor(
        access: ArtifactoryAccess,
        repositories: PackageRepositories,
        readTimeout: Duration,
        cacheSize: Int,
        pool: ExecutorService,
        listener: (Lookup) -> Unit,
    ) : this(
        ArtifactoryPackageArchives(access, readTimeout).let { archives ->
            PackageReader(ArchiveLocator(archives, repositories), archives)::read
        },
        cacheSize,
        pool,
        listener,
    )

    override fun find(libraries: Set<PackageId.Purl>): Map<PackageId.Purl, CopyrightNotice> {
        val pending = libraries.associateWith(::settle)
        return pending.mapValues { it.value.join() }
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
        pool.execute { readInto(purl, mine) }
        return mine
    }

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
