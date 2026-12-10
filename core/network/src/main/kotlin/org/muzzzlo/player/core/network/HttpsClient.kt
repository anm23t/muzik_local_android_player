package org.muzzzlo.player.core.network

import kotlinx.coroutines.withContext
import org.muzzzlo.player.core.model.DispatcherProvider
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection

/** How a request ended (task 2.8.7). */
sealed interface HttpResult {
    /** 200 with a body no longer than the limit of the request. */
    class Ok(val body: ByteArray) : HttpResult {
        val text: String get() = body.toString(Charsets.UTF_8)
    }

    /** 404: the service has nothing under this address. */
    data object NotFound : HttpResult

    /** 429 or 503: the service asks to come back later. */
    data object RateLimited : HttpResult

    /** The answer was longer than the limit; it is not read to the end. */
    data object TooLarge : HttpResult

    /** No network, a timeout, another status, an address that is not https. */
    data object Failed : HttpResult
}

/**
 * One GET request as the transport sees it.
 *
 * @property headers sent as they are; [HttpsClient] adds the `User-Agent`.
 */
data class HttpRequest(
    val url: String,
    val headers: Map<String, String>,
)

/** The answer of a transport: the status and, for 200, the body, which the caller closes. */
class HttpResponse(
    val status: Int,
    val body: InputStream?,
)

/** Sends a request; [UrlConnectionTransport] in the app, a fake in tests. Throws [IOException] on network errors. */
fun interface HttpTransport {
    fun send(request: HttpRequest): HttpResponse
}

/**
 * The one HTTPS client of the app (task 2.8.7). Only `https` addresses, a fixed `User-Agent` without any data of
 * the user, a size limit for every answer, and the pace of each service kept by [RateLimiter]. Runs on the I/O
 * dispatcher.
 */
class HttpsClient(
    private val transport: HttpTransport,
    private val userAgent: String,
    private val limiter: RateLimiter,
    private val dispatchers: DispatcherProvider,
) {
    /**
     * @param service the key of the pace of the service (see [RateLimiter]); null for a service without one.
     * @param maxBytes the longest answer that is read.
     */
    suspend fun get(
        url: String,
        service: String?,
        maxBytes: Int,
        accept: String = "application/json",
    ): HttpResult {
        if (!url.startsWith(HTTPS)) return HttpResult.Failed
        if (service != null) limiter.awaitTurn(service)
        return withContext(dispatchers.io) {
            try {
                send(HttpRequest(url, mapOf("User-Agent" to userAgent, "Accept" to accept)), maxBytes)
            } catch (_: IOException) {
                HttpResult.Failed
            }
        }
    }

    private fun send(
        request: HttpRequest,
        maxBytes: Int,
    ): HttpResult {
        val response = transport.send(request)
        return response.body.use { body ->
            when (response.status) {
                HttpURLConnection.HTTP_OK ->
                    body?.let { readLimited(it, maxBytes) }?.let(HttpResult::Ok) ?: HttpResult.TooLarge
                HttpURLConnection.HTTP_NOT_FOUND -> HttpResult.NotFound
                TOO_MANY_REQUESTS, HttpURLConnection.HTTP_UNAVAILABLE -> HttpResult.RateLimited
                else -> HttpResult.Failed
            }
        }
    }

    private companion object {
        const val HTTPS = "https://"
        const val TOO_MANY_REQUESTS = 429
    }
}

/** The bytes of [input], or null as soon as there are more than [maxBytes]. */
fun readLimited(
    input: InputStream,
    maxBytes: Int,
): ByteArray? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(BUFFER_BYTES)
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        out.write(buffer, 0, count)
        if (out.size() > maxBytes) return null
    }
    return out.toByteArray()
}

private const val BUFFER_BYTES = 8 * 1024
