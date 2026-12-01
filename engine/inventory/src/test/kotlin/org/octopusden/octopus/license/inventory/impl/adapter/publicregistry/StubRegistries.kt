package org.octopusden.octopus.license.inventory.impl.adapter.publicregistry

import com.sun.net.httpserver.HttpServer
import org.octopusden.octopus.license.inventory.model.PublicSourcesAccess
import java.net.InetSocketAddress
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Every public registry on one local server, answering by raw path and query as sent. Anything not
 * answered is a 404, as the registries answer a package they do not know.
 */
internal class StubRegistries : AutoCloseable {
    data class Answer(
        val status: Int,
        val body: String = "",
        val headers: Map<String, String> = emptyMap(),
        val delay: Duration = Duration.ZERO,
    )

    data class Request(
        val target: String,
        val headers: Map<String, String?>,
    )

    val requests = CopyOnWriteArrayList<Request>()
    private val answers = mutableMapOf<String, Answer>()
    private val server =
        HttpServer.create(InetSocketAddress("localhost", 0), 0).apply {
            createContext("/") { exchange ->
                val uri = exchange.requestURI
                val target = uri.rawPath + (uri.rawQuery?.let { "?$it" } ?: "")
                requests += Request(target, exchange.requestHeaders.mapValues { it.value.firstOrNull() }.mapKeys { it.key.lowercase() })
                val answer = answers[target] ?: Answer(404, """{"error":"not found"}""")
                Thread.sleep(answer.delay.toMillis())
                val bytes = answer.body.toByteArray()
                answer.headers.forEach { (name, value) -> exchange.responseHeaders.add(name, value) }
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(answer.status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
                exchange.responseBody.use { if (bytes.isNotEmpty()) it.write(bytes) }
            }
            start()
        }

    val url = "http://localhost:${server.address.port}"

    fun access(
        gitHubToken: String? = null,
        timeout: Duration = Duration.ofSeconds(5),
        cacheTtl: Duration = Duration.ofHours(24),
    ) = PublicSourcesAccess(url, url, url, url, gitHubToken, timeout, cacheTtl)

    fun answer(
        target: String,
        status: Int,
        body: String = "",
        headers: Map<String, String> = emptyMap(),
        delay: Duration = Duration.ZERO,
    ) {
        answers[target] = Answer(status, body, headers, delay)
    }

    fun asked(target: String) = requests.count { it.target == target }

    override fun close() = server.stop(0)

    companion object {
        fun goVersion(
            module: String,
            version: String,
        ) = "/v3/systems/go/packages/${module.replace("/", "%2F")}/versions/$version"

        fun pubScore(name: String) = "/api/packages/$name/score"

        fun gitHubLicense(repository: String) = "/repos/$repository/license"

        fun podspec(
            shard: String,
            pod: String,
            version: String,
        ) = "/Specs/$shard/$pod/$version/$pod.podspec.json"
    }
}
