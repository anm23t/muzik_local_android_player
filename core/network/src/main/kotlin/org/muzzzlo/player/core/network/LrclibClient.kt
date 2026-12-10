package org.muzzzlo.player.core.network

import org.muzzzlo.player.core.model.FoundLyrics
import org.muzzzlo.player.core.model.LrclibJson
import org.muzzzlo.player.core.model.LyricsChoice
import org.muzzzlo.player.core.model.LyricsQuery
import org.muzzzlo.player.core.model.OnlineLookup
import org.muzzzlo.player.core.model.OnlineLyricsSource
import java.net.URLEncoder
import javax.inject.Inject

/**
 * [OnlineLyricsSource] over lrclib.net (task 2.8.10). With artist, album and length known it asks `/api/get` for the
 * exact recording; when that has nothing it searches by title and artist and takes the best of the same length
 * ([LyricsChoice.best]). Only the artist, the title, the album and the length go out.
 */
internal class LrclibClient
    @Inject
    constructor(
        private val client: HttpsClient,
    ) : OnlineLyricsSource {
        override suspend fun find(query: LyricsQuery): OnlineLookup<FoundLyrics> {
            if (query.title.isBlank()) return OnlineLookup.NotFound
            return exact(query) ?: search(query)
        }

        /** Null when the search has to be asked. */
        private suspend fun exact(query: LyricsQuery): OnlineLookup<FoundLyrics>? {
            if (query.artist.isBlank() || query.album.isBlank() || query.durationMs <= 0) return null
            val seconds = (query.durationMs + HALF_SECOND_MS) / MS_PER_SECOND
            val url =
                "$API/get?${names(query)}&album_name=${encode(query.album.trim())}&duration=$seconds"
            return when (val result = get(url)) {
                is HttpResult.Ok -> {
                    val track = LrclibJson.track(result.text) ?: return OnlineLookup.Failed
                    LyricsChoice.found(track)?.let { OnlineLookup.Found(it) }
                }
                HttpResult.NotFound -> null
                else -> OnlineLookup.Failed
            }
        }

        private suspend fun search(query: LyricsQuery): OnlineLookup<FoundLyrics> =
            when (val result = get("$API/search?${names(query)}")) {
                is HttpResult.Ok -> {
                    val tracks = LrclibJson.tracks(result.text)
                    if (tracks == null) {
                        OnlineLookup.Failed
                    } else {
                        LyricsChoice.best(tracks, query.durationMs)
                            ?.let { OnlineLookup.Found(it) }
                            ?: OnlineLookup.NotFound
                    }
                }
                HttpResult.NotFound -> OnlineLookup.NotFound
                else -> OnlineLookup.Failed
            }

        private suspend fun get(url: String): HttpResult = client.get(url, RateLimiter.LRCLIB, MAX_JSON_BYTES)

        private fun names(query: LyricsQuery): String {
            val title = "track_name=${encode(query.title.trim())}"
            val artist = query.artist.trim()
            return if (artist.isEmpty()) title else "$title&artist_name=${encode(artist)}"
        }

        private fun encode(text: String): String = URLEncoder.encode(text, Charsets.UTF_8.name()).replace("+", "%20")

        internal companion object {
            const val API = "https://lrclib.net/api"
            const val MAX_JSON_BYTES = 1024 * 1024
            private const val MS_PER_SECOND = 1000
            private const val HALF_SECOND_MS = 500
        }
    }
