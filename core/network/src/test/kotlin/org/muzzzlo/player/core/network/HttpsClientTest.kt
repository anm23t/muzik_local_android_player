package org.muzzzlo.player.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.DispatcherProvider
import java.io.ByteArrayInputStream
import java.io.IOException

class HttpsClientTest {
    private val dispatchers =
        object : DispatcherProvider {
            override val io = Dispatchers.Unconfined
            override val main = Dispatchers.Unconfined
            override val default = Dispatchers.Unconfined
        }
    private val sent = mutableListOf<HttpRequest>()

    private fun client(
        status: Int = 200,
        body: String = "{}",
    ) = client { request ->
        sent += request
        HttpResponse(status, ByteArrayInputStream(body.toByteArray()))
    }

    private fun client(transport: HttpTransport) =
        HttpsClient(transport, "WUZZZIK/2.8 ( page )", RateLimiter(emptyMap(), { 0 }, {}), dispatchers)

    @Test
    fun `a 200 answer gives its body`() =
        runTest {
            val result = client(body = "hello").get("https://x.org/a", null, maxBytes = 100)

            assertEquals("hello", (result as HttpResult.Ok).text)
        }

    @Test
    fun `the user agent and accept headers are sent and nothing else`() =
        runTest {
            client().get("https://x.org/a", null, maxBytes = 100, accept = "image/jpeg")

            assertEquals(mapOf("User-Agent" to "WUZZZIK/2.8 ( page )", "Accept" to "image/jpeg"), sent.single().headers)
        }

    @Test
    fun `an address that is not https is never sent`() =
        runTest {
            val result = client().get("http://x.org/a", null, maxBytes = 100)

            assertEquals(HttpResult.Failed, result)
            assertTrue(sent.isEmpty())
        }

    @Test
    fun `statuses map to results`() =
        runTest {
            assertEquals(HttpResult.NotFound, client(status = 404).get("https://x.org", null, 100))
            assertEquals(HttpResult.RateLimited, client(status = 503).get("https://x.org", null, 100))
            assertEquals(HttpResult.RateLimited, client(status = 429).get("https://x.org", null, 100))
            assertEquals(HttpResult.Failed, client(status = 500).get("https://x.org", null, 100))
        }

    @Test
    fun `an answer over the limit is too large`() =
        runTest {
            assertEquals(HttpResult.TooLarge, client(body = "x".repeat(101)).get("https://x.org", null, maxBytes = 100))
        }

    @Test
    fun `a network error is a failure`() =
        runTest {
            val result = client { throw IOException("offline") }.get("https://x.org", null, 100)

            assertEquals(HttpResult.Failed, result)
        }

    @Test
    fun `reading stops past the limit`() {
        assertNull(readLimited(ByteArrayInputStream(ByteArray(20_000)), maxBytes = 10_000))
        assertArrayEquals(ByteArray(10_000), readLimited(ByteArrayInputStream(ByteArray(10_000)), maxBytes = 10_000))
    }

    @Test
    fun `the user agent names the app, version and project page only`() {
        assertEquals(
            "WUZZZIK/2.8 ( https://github.com/anm23t/wuzzzik_muzik_player )",
            UserAgent.of("2.8"),
        )
    }
}
