package org.octopusden.octopus.license.notices.impl.adapter

import org.octopusden.octopus.license.inventory.model.ArtifactoryAccess
import org.octopusden.octopus.license.notices.impl.port.PackageArchives
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/** Artifactory could not give an archive. Names the path and the answer, never the token. */
internal class ArchiveReadFailed(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

/**
 * [PackageArchives] over the JDK's HTTP client (design, Decision 8). A call that gets no answer, or a server
 * error, is tried three times, 1 s then 2 s apart; a body is never retried once it streams, since its reader
 * has consumed part of it. Each read, headers and body together, is bounded by [readTimeout].
 *
 * Redirects are not followed: the token goes to [ArtifactoryAccess.url] only, and a redirect fails the read.
 */
internal class ArtifactoryPackageArchives(
    private val access: ArtifactoryAccess,
    private val readTimeout: Duration,
    private val sleep: (Duration) -> Unit = { Thread.sleep(it) },
) : PackageArchives {
    private val client =
        HttpClient
            .newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build()
    private val root = URI.create(access.url)

    override fun open(path: String): InputStream? {
        val uri = URI(root.scheme, root.userInfo, root.host, root.port, root.path.trimEnd('/') + "/" + path, null, null)
        repeat(ATTEMPTS - 1) { attempt ->
            when (val answer = call(uri, path)) {
                is Answer.Retry -> sleep(Duration.ofSeconds(1L shl attempt))
                is Answer.Done -> return answer.body
            }
        }
        return when (val answer = call(uri, path)) {
            is Answer.Retry -> throw answer.failure
            is Answer.Done -> answer.body
        }
    }

    private sealed interface Answer {
        class Done(
            val body: InputStream?,
        ) : Answer

        class Retry(
            val failure: ArchiveReadFailed,
        ) : Answer
    }

    private fun call(
        uri: URI,
        path: String,
    ): Answer {
        val request =
            HttpRequest
                .newBuilder(uri)
                .timeout(readTimeout)
                .header("Authorization", "Bearer ${access.token}")
                .GET()
                .build()
        val deadline = Deadline(readTimeout)
        val response =
            try {
                client.send(request, HttpResponse.BodyHandlers.ofInputStream())
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw InterruptedIOException("reading $path was interrupted").apply { initCause(e) }
            } catch (e: IOException) {
                return Answer.Retry(ArchiveReadFailed("Artifactory did not answer for $path: $e", e))
            }
        val status = response.statusCode()
        return when {
            status in SUCCESS -> Answer.Done(deadline.guard(response.body(), path))
            else -> {
                response.body().close()
                val failure = ArchiveReadFailed("Artifactory answered $status for $path")
                when {
                    status == NOT_FOUND -> Answer.Done(null)
                    status == TOO_MANY_REQUESTS || status >= SERVER_ERROR -> Answer.Retry(failure)
                    else -> throw failure
                }
            }
        }
    }

    /** The read's time limit, from the call on: past it, the body is closed under its reader. */
    private class Deadline(
        private val limit: Duration,
    ) {
        private val endsAt = System.nanoTime() + limit.toNanos()

        fun guard(
            body: InputStream,
            path: String,
        ): InputStream = Guarded(body, path)

        private inner class Guarded(
            body: InputStream,
            private val path: String,
        ) : FilterInputStream(body) {
            @Volatile private var expired = false
            private val alarm: ScheduledFuture<*> =
                WATCHDOG.schedule(
                    {
                        expired = true
                        // Closing is what wakes a reader blocked on a stalled body.
                        runCatching { `in`.close() }
                    },
                    maxOf(0, endsAt - System.nanoTime()),
                    TimeUnit.NANOSECONDS,
                )

            override fun read(): Int = guarded { super.read() }

            override fun read(
                b: ByteArray,
                off: Int,
                len: Int,
            ): Int = guarded { super.read(b, off, len) }

            override fun skip(n: Long): Long = guarded { super.skip(n) }

            override fun close() {
                alarm.cancel(false)
                super.close()
            }

            private fun <T> guarded(block: () -> T): T =
                try {
                    stopIfExpired()
                    block().also { stopIfExpired() }
                } catch (e: IOException) {
                    throw e as? ArchiveReadFailed ?: failure(e)
                }

            private fun stopIfExpired() {
                if (expired) throw timedOut()
            }

            private fun failure(e: IOException) =
                if (expired) {
                    ArchiveReadFailed("$path was not read within $limit", e)
                } else {
                    ArchiveReadFailed("reading $path broke off: $e", e)
                }

            private fun timedOut() = ArchiveReadFailed("$path was not read within $limit")
        }
    }

    private companion object {
        const val ATTEMPTS = 3
        const val NOT_FOUND = 404
        const val TOO_MANY_REQUESTS = 429
        const val SERVER_ERROR = 500
        val SUCCESS = 200..299
        val CONNECT_TIMEOUT: Duration = Duration.ofSeconds(10)

        // One daemon thread for every read's deadline: it only closes streams, so it is never busy.
        val WATCHDOG =
            Executors.newSingleThreadScheduledExecutor { task ->
                Thread(task, "notices-read-deadline").apply { isDaemon = true }
            }
    }
}
