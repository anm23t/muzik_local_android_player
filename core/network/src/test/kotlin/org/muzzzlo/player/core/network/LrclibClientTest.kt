package org.muzzzlo.player.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.DispatcherProvider
import org.muzzzlo.player.core.model.FoundLyrics
import org.muzzzlo.player.core.model.LyricsQuery
import org.muzzzlo.player.core.model.OnlineLookup
import java.io.ByteArrayInputStream

class LrclibClientTest {
    private val dispatchers =
        object : DispatcherProvider {
            override val io = Dispatchers.Unconfined
            override val main = Dispatchers.Unconfined
            override val default = Dispatchers.Unconfined
        }
    private val asked = mutableListOf<String>()

    /** Answers the requests in order. */
    private fun client(vararg answers: Pair<Int, String>): LrclibClient {
        val left = answers.toMutableList()
        return LrclibClient(
            HttpsClient(
                { request ->
                    asked += request.url
                    val (status, body) = left.removeAt(0)
                    HttpResponse(status, ByteArrayInputStream(body.toByteArray()))
                },
                "WUZZZIK/test",
                RateLimiter(emptyMap(), { 0 }, {}),
                dispatchers,
            ),
        )
    }

    private val query = LyricsQuery(artist = "Ada & Co", title = "Song", album = "Low Tide", durationMs = 201_400)

    private val found = """{"duration":201,"plainLyrics":"words"}"""

    @Test
    fun `the exact track is asked first, with the length in seconds`() =
        runTest {
            val result = client(200 to found).find(query)

            assertEquals(OnlineLookup.Found(FoundLyrics.Text("words", synced = false)), result)
            assertEquals(
                listOf(
                    "https://lrclib.net/api/get?track_name=Song&artist_name=Ada%20%26%20Co" +
                        "&album_name=Low%20Tide&duration=201",
                ),
                asked,
            )
        }

    @Test
    fun `an unknown track is searched for by title and artist`() =
        runTest {
            val result = client(404 to "", 200 to "[$found]").find(query)

            assertEquals(OnlineLookup.Found(FoundLyrics.Text("words", synced = false)), result)
            assertEquals("https://lrclib.net/api/search?track_name=Song&artist_name=Ada%20%26%20Co", asked.last())
        }

    @Test
    fun `without an album or a length only the search is asked`() =
        runTest {
            client(200 to "[]").find(query.copy(album = ""))
            client(200 to "[]").find(query.copy(durationMs = 0, artist = ""))

            assertEquals(
                listOf(
                    "https://lrclib.net/api/search?track_name=Song&artist_name=Ada%20%26%20Co",
                    "https://lrclib.net/api/search?track_name=Song",
                ),
                asked,
            )
        }

    @Test
    fun `answers map to not found and failed`() =
        runTest {
            assertEquals(OnlineLookup.NotFound, client(404 to "", 200 to "[]").find(query))
            assertEquals(OnlineLookup.Failed, client(503 to "").find(query))
            assertEquals(OnlineLookup.Failed, client(200 to "<html>").find(query))
            assertEquals(OnlineLookup.Failed, client(404 to "", 500 to "").find(query))
        }

    @Test
    fun `a track without a title is never sent`() =
        runTest {
            assertEquals(OnlineLookup.NotFound, client().find(query.copy(title = " ")))
            assertEquals(emptyList<String>(), asked)
        }
}
