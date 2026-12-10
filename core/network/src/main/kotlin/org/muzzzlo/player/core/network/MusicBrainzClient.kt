package org.muzzzlo.player.core.network

import org.muzzzlo.player.core.model.MbMatching
import org.muzzzlo.player.core.model.MbRecording
import org.muzzzlo.player.core.model.MusicBrainzJson
import org.muzzzlo.player.core.model.MusicBrainzSource
import org.muzzzlo.player.core.model.OnlineLookup
import java.net.URLEncoder
import javax.inject.Inject

/**
 * [MusicBrainzSource] over [HttpsClient] (task 2.8.8): the search of `/ws/2` in JSON, one request a second, and the
 * front cover of a release from the Cover Art Archive. Only the artist and the title of the track go out.
 */
internal class MusicBrainzClient
    @Inject
    constructor(
        private val client: HttpsClient,
    ) : MusicBrainzSource {
        override suspend fun searchRecordings(
            artist: String,
            title: String,
        ): OnlineLookup<List<MbRecording>> {
            val query = MbMatching.recordingQuery(artist, title)
            val url = "$API/recording?query=${encode(query)}&fmt=json&limit=$SEARCH_LIMIT"
            return when (val result = client.get(url, RateLimiter.MUSICBRAINZ, MAX_JSON_BYTES)) {
                is HttpResult.Ok ->
                    MusicBrainzJson.recordings(result.text)
                        ?.let { if (it.isEmpty()) OnlineLookup.NotFound else OnlineLookup.Found(it) }
                        ?: OnlineLookup.Failed
                HttpResult.NotFound -> OnlineLookup.NotFound
                else -> OnlineLookup.Failed
            }
        }

        override suspend fun frontCover(releaseId: String): OnlineLookup<ByteArray> {
            if (!releaseId.all { it.isLetterOrDigit() || it == '-' }) return OnlineLookup.Failed
            val url = "$COVER_ART_ARCHIVE/release/$releaseId/front-$COVER_SIZE"
            return when (val result = client.get(url, RateLimiter.COVER_ART_ARCHIVE, MAX_PICTURE_BYTES, "image/*")) {
                is HttpResult.Ok -> OnlineLookup.Found(result.body)
                HttpResult.NotFound -> OnlineLookup.NotFound
                else -> OnlineLookup.Failed
            }
        }

        private fun encode(text: String): String = URLEncoder.encode(text, Charsets.UTF_8.name()).replace("+", "%20")

        internal companion object {
            const val API = "https://musicbrainz.org/ws/2"
            const val COVER_ART_ARCHIVE = "https://coverartarchive.org"
            const val SEARCH_LIMIT = 10
            const val COVER_SIZE = 1200
            const val MAX_JSON_BYTES = 1024 * 1024
            const val MAX_PICTURE_BYTES = 5 * 1024 * 1024
        }
    }
