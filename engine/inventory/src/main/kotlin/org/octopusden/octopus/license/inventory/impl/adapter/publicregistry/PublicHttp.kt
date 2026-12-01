package org.octopusden.octopus.license.inventory.impl.adapter.publicregistry

import com.fasterxml.jackson.core.JacksonException
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import org.octopusden.octopus.license.inventory.exception.PublicRegistryUnavailableException
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * GET of a public JSON API. A 404 is "not known" (`null`); a 429, a 5xx, a network error or a
 * timeout is [PublicRegistryUnavailableException]; any other status is "not known" as well, since
 * no registry here answers a known package with one.
 */
internal class PublicHttp(
    private val timeout: Duration,
    private val client: HttpClient =
        HttpClient
            .newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build(),
) {
    private val mapper = ObjectMapper()

    /** [exhausted] tells a rate limit apart from another status, for a registry that answers one with 403. */
    fun json(
        source: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        exhausted: (HttpResponse<String>) -> Boolean = { false },
    ): JsonNode? {
        val request =
            HttpRequest
                .newBuilder(URI.create(url))
                .timeout(timeout)
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)
                .apply { headers.forEach { (name, value) -> header(name, value) } }
                .GET()
                .build()
        val response = send(source, request)
        val status = response.statusCode()
        return when {
            status == HTTP_OK -> parse(source, url, response.body())
            status == HTTP_TOO_MANY_REQUESTS || status >= HTTP_SERVER_ERROR || exhausted(response) ->
                throw PublicRegistryUnavailableException(source, "$source: HTTP $status for $url")
            else -> null
        }
    }

    /** A proxy's login or error page answered with 200 is a failure to reach the registry, not its answer. */
    private fun parse(
        source: String,
        url: String,
        body: String,
    ): JsonNode =
        try {
            mapper.readTree(body)
        } catch (e: JacksonException) {
            throw PublicRegistryUnavailableException(source, "$source: no JSON in the answer for $url", e)
        }

    private fun send(
        source: String,
        request: HttpRequest,
    ): HttpResponse<String> {
        val failure =
            try {
                return client.send(request, HttpResponse.BodyHandlers.ofString())
            } catch (e: IOException) {
                e
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                e
            }
        throw PublicRegistryUnavailableException(source, "$source: ${failure.javaClass.simpleName} for ${request.uri()}", failure)
    }

    companion object {
        private const val USER_AGENT = "octopus-license-service"
        private const val HTTP_OK = 200
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val HTTP_SERVER_ERROR = 500
        private val CONNECT_TIMEOUT: Duration = Duration.ofSeconds(5)

        fun encode(part: String): String = URLEncoder.encode(part, Charsets.UTF_8).replace("+", "%20")
    }
}
