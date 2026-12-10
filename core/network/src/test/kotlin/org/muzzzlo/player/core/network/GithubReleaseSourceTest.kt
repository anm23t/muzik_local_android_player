package org.muzzzlo.player.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.DispatcherProvider
import org.muzzzlo.player.core.model.ReleaseInfo
import org.muzzzlo.player.core.model.ReleaseLookup
import java.io.ByteArrayInputStream

class GithubReleaseSourceTest {
    private val dispatchers =
        object : DispatcherProvider {
            override val io = Dispatchers.Unconfined
            override val main = Dispatchers.Unconfined
            override val default = Dispatchers.Unconfined
        }
    private var asked: String? = null

    private fun source(
        status: Int,
        body: String = "",
    ) = GithubReleaseSource(
        HttpsClient(
            { request ->
                asked = request.url
                HttpResponse(status, ByteArrayInputStream(body.toByteArray()))
            },
            "WUZZZIK/test",
            RateLimiter(emptyMap(), { 0 }, {}),
            dispatchers,
        ),
    )

    @Test
    fun `a release is read from the answer`() =
        runTest {
            val page = "https://github.com/anm23t/wuzzzik_muzik_player/releases/v2.8"
            val json = """{"tag_name":"v2.8","html_url":"$page"}"""
            val result = source(200, json).latest()

            assertEquals(
                ReleaseLookup.Found(
                    ReleaseInfo("v2.8", "https://github.com/anm23t/wuzzzik_muzik_player/releases/v2.8"),
                ),
                result,
            )
            assertEquals("https://api.github.com/repos/anm23t/wuzzzik_muzik_player/releases/latest", asked)
        }

    @Test
    fun `no release yet and errors are told apart`() =
        runTest {
            assertEquals(ReleaseLookup.NoRelease, source(404).latest())
            assertEquals(ReleaseLookup.Failed, source(500).latest())
            assertEquals(ReleaseLookup.Failed, source(200, "not json").latest())
        }
}
