package org.muzzzlo.player.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.DispatcherProvider
import org.muzzzlo.player.core.model.OnlineLookup
import java.io.ByteArrayInputStream

class MusicBrainzClientTest {
    private val dispatchers =
        object : DispatcherProvider {
            override val io = Dispatchers.Unconfined
            override val main = Dispatchers.Unconfined
            override val default = Dispatchers.Unconfined
        }
    private val asked = mutableListOf<HttpRequest>()

    private fun client(
        status: Int,
        body: String = "",
    ) = MusicBrainzClient(
        HttpsClient(
            { request ->
                asked += request
                HttpResponse(status, ByteArrayInputStream(body.toByteArray()))
            },
            "WUZZZIK/test",
            RateLimiter(emptyMap(), { 0 }, {}),
            dispatchers,
        ),
    )

    @Test
    fun `the search asks for json with the encoded query`() =
        runTest {
            client(200, """{"recordings":[{"id":"r","title":"T"}]}""").searchRecordings("Ada & Co", "Song")

            assertEquals(
                "https://musicbrainz.org/ws/2/recording?query=" +
                    "recording%3A%22Song%22%20AND%20artist%3A%22Ada%20%26%20Co%22&fmt=json&limit=10",
                asked.single().url,
            )
        }

    @Test
    fun `answers map to found, not found and failed`() =
        runTest {
            assertTrue(
                client(
                    200,
                    """{"recordings":[{"id":"r","title":"T"}]}""",
                ).searchRecordings("A", "T") is OnlineLookup.Found,
            )
            assertEquals(OnlineLookup.NotFound, client(200, """{"recordings":[]}""").searchRecordings("A", "T"))
            assertEquals(OnlineLookup.Failed, client(200, "<html>").searchRecordings("A", "T"))
            assertEquals(OnlineLookup.Failed, client(503).searchRecordings("A", "T"))
        }

    @Test
    fun `the cover is the front picture of 1200 px of the release`() =
        runTest {
            val result = client(200, "JPEG").frontCover("0a1b-2c")

            assertEquals("https://coverartarchive.org/release/0a1b-2c/front-1200", asked.single().url)
            assertEquals("image/*", asked.single().headers["Accept"])
            assertEquals("JPEG", String((result as OnlineLookup.Found).value))
        }

    @Test
    fun `a release without a cover is not found and an odd id is never sent`() =
        runTest {
            assertEquals(OnlineLookup.NotFound, client(404).frontCover("abc"))
            assertEquals(OnlineLookup.Failed, client(200).frontCover("../x"))
            assertEquals(1, asked.size)
        }
}
