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
    fun `a busy server is asked once more`() =
        runTest {
            val answers = mutableListOf(503, 200)
            val body = """{"recordings":[{"id":"r","title":"T"}]}"""
            val busyOnce =
                MusicBrainzClient(
                    HttpsClient(
                        { request ->
                            asked += request
                            HttpResponse(answers.removeAt(0), ByteArrayInputStream(body.toByteArray()))
                        },
                        "WUZZZIK/test",
                        RateLimiter(emptyMap(), { 0 }, {}),
                        dispatchers,
                    ),
                )

            assertTrue(busyOnce.searchRecordings("A", "T") is OnlineLookup.Found)
            assertEquals(2, asked.size)
        }

    @Test
    fun `a server busy twice is a failure`() =
        runTest {
            assertEquals(OnlineLookup.Failed, client(503).searchReleases("A", "B"))
            assertEquals(2, asked.size)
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

    @Test
    fun `the release search asks for the album and its artist`() =
        runTest {
            val result = client(200, """{"releases":[{"id":"x","title":"Harbour"}]}""").searchReleases("Harbour", "Ada")

            assertEquals(
                "https://musicbrainz.org/ws/2/release?query=release%3A%22Harbour%22%20AND%20artist%3A%22Ada%22" +
                    "&fmt=json&limit=10",
                asked.single().url,
            )
            assertTrue(result is OnlineLookup.Found)
        }

    @Test
    fun `a release is asked with its recordings and credits`() =
        runTest {
            val result = client(200, """{"id":"rel-1","title":"T","media":[]}""").release("rel-1")

            assertEquals(
                "https://musicbrainz.org/ws/2/release/rel-1?inc=recordings+artist-credits&fmt=json",
                asked.single().url,
            )
            assertEquals("rel-1", (result as OnlineLookup.Found).value.id)
            assertEquals(OnlineLookup.Failed, client(200).release("a/b"))
            assertEquals(OnlineLookup.NotFound, client(200, """{"releases":[]}""").searchReleases("A", "B"))
        }
}
