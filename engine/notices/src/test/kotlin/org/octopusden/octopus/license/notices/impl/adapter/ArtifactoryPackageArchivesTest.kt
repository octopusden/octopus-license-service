package org.octopusden.octopus.license.notices.impl.adapter

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.octopusden.octopus.license.inventory.model.ArtifactoryAccess
import java.io.IOException
import java.net.InetSocketAddress
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/** Design, Decision 8: one call, its retries, and what never leaves the adapter. */
internal class ArtifactoryPackageArchivesTest {
    private val calls = ConcurrentHashMap<String, AtomicInteger>()
    private val received = CopyOnWriteArrayList<Pair<String, String?>>()
    private val sleeps = CopyOnWriteArrayList<Duration>()
    private val server =
        HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = Executors.newCachedThreadPool()
            createContext("/") { exchange ->
                val path = exchange.requestURI.rawPath.removePrefix("/artifactory/")
                received += exchange.requestURI.rawPath to exchange.requestHeaders.getFirst("Authorization")
                val call = calls.computeIfAbsent(path) { AtomicInteger() }.incrementAndGet()
                answer(path, call, exchange)
            }
            start()
        }
    private val access = ArtifactoryAccess("http://127.0.0.1:${server.address.port}/artifactory/", TOKEN)
    private val archives = ArtifactoryPackageArchives(access, Duration.ofMillis(TIMEOUT_MILLIS)) { sleeps += it }

    @AfterEach
    fun stop() = server.stop(0)

    private fun answer(
        path: String,
        call: Int,
        exchange: HttpExchange,
    ) {
        when (path) {
            "missing.jar" -> exchange.sendResponseHeaders(404, -1)
            "broken.jar" -> exchange.sendResponseHeaders(500, -1)
            "forbidden.jar" -> exchange.sendResponseHeaders(403, -1)
            "moved.jar" -> exchange.responseHeaders.add("Location", "http://elsewhere.example.com/a.jar").also {
                exchange.sendResponseHeaders(302, -1)
            }
            "flaky.jar" -> if (call < 3) exchange.sendResponseHeaders(503, -1) else body(exchange, "third time")
            "dropped.jar" -> if (call < 3) Unit else body(exchange, "third call")
            "cut.jar" -> {
                exchange.sendResponseHeaders(200, 1000)
                exchange.responseBody.write("only part".toByteArray())
                exchange.responseBody.flush()
            }
            "stalled.jar" -> {
                exchange.sendResponseHeaders(200, 0)
                exchange.responseBody.write("partial".toByteArray())
                exchange.responseBody.flush()
                Thread.sleep(TIMEOUT_MILLIS * 10)
            }
            else -> body(exchange, "body of $path")
        }
        exchange.close()
    }

    private fun body(
        exchange: HttpExchange,
        text: String,
    ) {
        val bytes = text.toByteArray()
        exchange.sendResponseHeaders(200, bytes.size.toLong())
        exchange.responseBody.write(bytes)
    }

    private fun read(path: String) = archives.open(path)?.use { String(it.readBytes()) }

    @Test
    @DisplayName("200 is the body, read from the access URL and the path, with the token as a bearer")
    fun ok() {
        assertEquals("body of maven-virtual/a/b/1/b-1.jar", read("maven-virtual/a/b/1/b-1.jar"))
        assertEquals(listOf("/artifactory/maven-virtual/a/b/1/b-1.jar" to "Bearer $TOKEN"), received)
    }

    @Test
    @DisplayName("a decoded path is encoded once: a space is %20, a plus and an at sign stay")
    fun encoded() {
        read("api/npm/npm/@scope/a b/-/a b-1.0.0+build.tgz")
        assertEquals("/artifactory/api/npm/npm/@scope/a%20b/-/a%20b-1.0.0+build.tgz", received.single().first)
    }

    @Test
    @DisplayName("404 is null, at once")
    fun missing() {
        assertNull(read("missing.jar"))
        assertEquals(1, calls["missing.jar"]!!.get())
    }

    @Test
    @DisplayName("a server error is tried three times, 1 s then 2 s apart, then fails")
    fun serverError() {
        assertThrows<IOException> { read("broken.jar") }
        assertEquals(3, calls["broken.jar"]!!.get())
        assertEquals(listOf(Duration.ofSeconds(1), Duration.ofSeconds(2)), sleeps)
    }

    @Test
    @DisplayName("a server error that clears within the attempts is the body")
    fun flaky() {
        assertEquals("third time", read("flaky.jar"))
    }

    @Test
    @DisplayName("a connection dropped before the answer's headers is retried: the JDK's own retry once, then ours")
    fun droppedBeforeHeaders() {
        assertEquals("third call", read("dropped.jar"))
        assertEquals(listOf(Duration.ofSeconds(1)), sleeps)
    }

    @Test
    @DisplayName("403 and a redirect fail at once: neither is retried, and a redirect is never followed with the token")
    fun clientErrors() {
        assertThrows<IOException> { read("forbidden.jar") }
        assertThrows<IOException> { read("moved.jar") }
        assertEquals(1, calls["forbidden.jar"]!!.get())
        assertEquals(1, calls["moved.jar"]!!.get())
        assertTrue(sleeps.isEmpty())
    }

    @Test
    @DisplayName("a body cut short throws while it is read, and is not retried")
    fun cutMidBody() {
        assertThrows<IOException> { read("cut.jar") }
        assertEquals(1, calls["cut.jar"]!!.get())
    }

    @Test
    @DisplayName("a body that stalls fails the read once the read timeout has passed")
    fun stalled() {
        val started = System.nanoTime()
        assertThrows<IOException> { read("stalled.jar") }
        val millis = Duration.ofNanos(System.nanoTime() - started).toMillis()
        assertTrue(millis < TIMEOUT_MILLIS * 5, "took $millis ms")
    }

    @Test
    @DisplayName("no failure names the token")
    fun tokenNeverInAFailure() {
        val failures =
            listOf("broken.jar", "forbidden.jar", "moved.jar", "cut.jar", "stalled.jar")
                .map { path -> assertThrows<IOException> { read(path) } }
        failures.forEach { failure ->
            generateSequence<Throwable>(failure) { it.cause }.forEach { assertFalse(TOKEN in it.toString(), it.toString()) }
        }
    }

    private companion object {
        const val TOKEN = "s3cr3t-t0ken"
        const val TIMEOUT_MILLIS = 300L
    }
}
