package org.octopusden.octopus.license.notices.impl

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.octopusden.octopus.license.inventory.model.PackageId
import org.octopusden.octopus.license.notices.impl.reading.PackageReading
import org.octopusden.octopus.license.notices.impl.rules.licenseFile
import org.octopusden.octopus.license.notices.impl.rules.reading
import org.octopusden.octopus.license.notices.model.Lookup
import org.octopusden.octopus.license.notices.model.LookupOutcome
import org.octopusden.octopus.license.notices.model.NoticeOutcome
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Design, Decisions 9, 10 and 15, with a reader that counts its reads. */
internal class CachingCopyrightNoticeFinderTest {
    private val pool = Executors.newFixedThreadPool(4)
    private val lookups = CopyOnWriteArrayList<Lookup>()
    private val reads = ConcurrentHashMap<String, AtomicInteger>()

    @AfterEach
    fun stop() {
        pool.shutdownNow()
    }

    private fun purl(name: String) = PackageId.Purl("npm", name, "1.0.0")

    private fun holder(purl: PackageId.Purl) = reading(listOf(licenseFile("LICENSE", "Copyright 2020 ${purl.name}")))

    private fun finder(
        cacheSize: Int = 10,
        pool: ExecutorService = this.pool,
        read: (PackageId.Purl) -> PackageReading = ::holder,
    ) = CachingCopyrightNoticeFinder(
        { purl ->
            reads.computeIfAbsent(purl.name) { AtomicInteger() }.incrementAndGet()
            read(purl)
        },
        cacheSize,
        pool,
    ) { lookups += it }

    private fun reads(name: String) = reads[name]?.get() ?: 0

    private fun outcomes() = lookups.map { it.purl.name to it.outcome }

    @Test
    @DisplayName("every library asked for gets its notice, read and decided")
    fun everyOne() {
        val notices = finder().find(setOf(purl("a"), purl("b")))
        assertEquals(listOf("Copyright 2020 a"), notices.getValue(purl("a")).holders)
        assertEquals(listOf("Copyright 2020 b"), notices.getValue(purl("b")).holders)
        assertEquals(setOf("a" to LookupOutcome.READ, "b" to LookupOutcome.READ), outcomes().toSet())
    }

    @Test
    @DisplayName("a version already decided is not read again, and counts as cached")
    fun cached() {
        val finder = finder()
        val first = finder.find(setOf(purl("a")))
        val second = finder.find(setOf(purl("a")))
        assertEquals(first, second)
        assertEquals(1, reads("a"))
        assertEquals(listOf("a" to LookupOutcome.READ, "a" to LookupOutcome.CACHED), outcomes())
    }

    @Test
    @DisplayName("two reports asking for one version at once wait for one read; the waiter counts as shared")
    fun shared() {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val finder =
            finder { purl ->
                started.countDown()
                release.await(5, TimeUnit.SECONDS)
                holder(purl)
            }
        val other = Executors.newFixedThreadPool(2)
        try {
            val first = other.submit<Any> { finder.find(setOf(purl("a"))) }
            started.await(5, TimeUnit.SECONDS)
            val second = other.submit<Any> { finder.find(setOf(purl("a"))) }
            waitFor { lookups.any { it.outcome == LookupOutcome.SHARED } }
            release.countDown()
            assertEquals(first.get(5, TimeUnit.SECONDS), second.get(5, TimeUnit.SECONDS))
        } finally {
            other.shutdownNow()
        }
        assertEquals(1, reads("a"))
        assertEquals(listOf("a" to LookupOutcome.SHARED, "a" to LookupOutcome.READ), outcomes())
    }

    @Test
    @DisplayName("a failed reading is answered but not kept: it counts as failed, with its problem, and is read again next time")
    fun failed() {
        val finder = finder { reading(failed = true) }
        val notice = finder.find(setOf(purl("a"))).getValue(purl("a"))
        finder.find(setOf(purl("a")))
        assertEquals(NoticeOutcome.UNKNOWN, notice.outcome)
        assertEquals(2, reads("a"))
        assertEquals(listOf(LookupOutcome.FAILED, LookupOutcome.FAILED), lookups.map { it.outcome })
        assertNotNull(lookups.first().problem)
    }

    @Test
    @DisplayName("past its size the cache forgets the least recently used version")
    fun leastRecentlyUsed() {
        val finder = finder(cacheSize = 2)
        finder.find(setOf(purl("a")))
        finder.find(setOf(purl("b")))
        finder.find(setOf(purl("a")))
        finder.find(setOf(purl("c")))
        finder.find(setOf(purl("a")))
        finder.find(setOf(purl("b")))
        assertEquals(mapOf("a" to 1, "b" to 2, "c" to 1), reads.mapValues { it.value.get() })
    }

    @Test
    @DisplayName("reads run on the given pool, never more at once than its threads")
    fun pool() {
        val running = AtomicInteger()
        val most = AtomicInteger()
        val two = Executors.newFixedThreadPool(2)
        try {
            finder(pool = two) { purl ->
                most.accumulateAndGet(running.incrementAndGet(), ::maxOf)
                Thread.sleep(50)
                running.decrementAndGet()
                holder(purl)
            }.find((1..6).map { purl("p$it") }.toSet())
        } finally {
            two.shutdownNow()
        }
        assertEquals(2, most.get())
    }

    @Test
    @DisplayName("an unexpected error reading one version makes it UNKNOWN and leaves the others alone")
    fun unexpected() {
        val notices = finder { purl -> if (purl.name == "bad") error("boom") else holder(purl) }.find(setOf(purl("bad"), purl("good")))
        assertEquals(NoticeOutcome.UNKNOWN, notices.getValue(purl("bad")).outcome)
        assertEquals(listOf("Copyright 2020 good"), notices.getValue(purl("good")).holders)
        val failed = lookups.single { it.purl.name == "bad" }
        assertEquals(LookupOutcome.FAILED, failed.outcome)
        assertNotNull(failed.problem)
    }

    private fun waitFor(condition: () -> Boolean) {
        val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!condition()) {
            check(System.nanoTime() < until) { "condition not met within 5 s" }
            Thread.onSpinWait()
        }
    }
}
