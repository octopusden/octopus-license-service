package org.octopusden.octopus.license.inventory.impl.adapter.publicregistry

import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Answers of public registries shared by every scan, "not known" included, each for [ttl] from when
 * it was received. A failure is never kept: the next scan asks again. Two scans asking the same key
 * at once may both ask; the later answer wins, which is harmless.
 */
internal class AnswerCache(
    private val ttl: Duration,
    private val clock: () -> Instant = Instant::now,
) {
    private class Entry(
        val answer: Any?,
        val receivedAt: Instant,
    )

    private val entries = ConcurrentHashMap<String, Entry>()

    fun <T> answer(
        key: String,
        ask: () -> T?,
    ): T? {
        val now = clock()
        entries[key]?.takeIf { it.isFresh(now) }?.let {
            @Suppress("UNCHECKED_CAST")
            return it.answer as T?
        }
        val answer = ask()
        if (entries.size >= PURGE_AT) entries.values.removeIf { !it.isFresh(now) }
        entries[key] = Entry(answer, now)
        return answer
    }

    private fun Entry.isFresh(now: Instant) = Duration.between(receivedAt, now) < ttl

    private companion object {
        const val PURGE_AT = 50_000
    }
}
