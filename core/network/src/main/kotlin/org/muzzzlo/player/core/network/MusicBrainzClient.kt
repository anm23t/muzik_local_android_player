package org.muzzzlo.player.core.network

import org.muzzzlo.player.core.model.AlbumTagEdits
import org.muzzzlo.player.core.model.MbMatching
import org.muzzzlo.player.core.model.MbRecording
import org.muzzzlo.player.core.model.MbRelease
import org.muzzzlo.player.core.model.MbReleaseSummary
import org.muzzzlo.player.core.model.MusicBrainzJson
import org.muzzzlo.player.core.model.MusicBrainzReleaseJson
import org.muzzzlo.player.core.model.MusicBrainzReleases
import org.muzzzlo.player.core.model.MusicBrainzSource
import org.muzzzlo.player.core.model.OnlineLookup
import java.net.URLEncoder
import javax.inject.Inject

/**
 * [MusicBrainzSource] and [MusicBrainzReleases] over [HttpsClient] (tasks 2.8.8, 2.8.9): the search of `/ws/2` in
 * JSON, one request a second, the tracks of a release, and the front cover of a release from the Cover Art Archive.
 * Only the artist and the title of the track or the album go out. The server of MusicBrainz often answers "busy"
 * (503), so such a JSON request is sent once more at the pace of the service (found on the phone, task 2.8.12).
 */
internal class MusicBrainzClient
    @Inject
    constructor(
        private val client: HttpsClient,
    ) : MusicBrainzSource,
        MusicBrainzReleases {
        override suspend fun searchRecordings(
            artist: String,
            title: String,
        ): OnlineLookup<List<MbRecording>> {
            val query = MbMatching.recordingQuery(artist, title)
            val url = "$API/recording?query=${encode(query)}&fmt=json&limit=$SEARCH_LIMIT"
            return lookup(url) { text ->
                MusicBrainzJson.recordings(
                    text,
                )?.let { if (it.isEmpty()) OnlineLookup.NotFound else OnlineLookup.Found(it) }
            }
        }

        override suspend fun searchReleases(
            album: String,
            artist: String,
        ): OnlineLookup<List<MbReleaseSummary>> {
            val query = AlbumTagEdits.releaseQuery(album, artist)
            val url = "$API/release?query=${encode(query)}&fmt=json&limit=$SEARCH_LIMIT"
            return lookup(url) { text ->
                MusicBrainzReleaseJson.releases(
                    text,
                )?.let { if (it.isEmpty()) OnlineLookup.NotFound else OnlineLookup.Found(it) }
            }
        }

        override suspend fun release(id: String): OnlineLookup<MbRelease> {
            if (!isId(id)) return OnlineLookup.Failed
            val url = "$API/release/$id?inc=recordings+artist-credits&fmt=json"
            return lookup(url) { text -> MusicBrainzReleaseJson.release(text)?.let { OnlineLookup.Found(it) } }
        }

        /** A JSON request of `/ws/2`; [read] gives null for an answer it cannot read. */
        private suspend fun <T> lookup(
            url: String,
            read: (String) -> OnlineLookup<T>?,
        ): OnlineLookup<T> =
            when (val result = getJson(url)) {
                is HttpResult.Ok -> read(result.text) ?: OnlineLookup.Failed
                HttpResult.NotFound -> OnlineLookup.NotFound
                else -> OnlineLookup.Failed
            }

        private suspend fun getJson(url: String): HttpResult {
            val first = client.get(url, RateLimiter.MUSICBRAINZ, MAX_JSON_BYTES)
            return if (first == HttpResult.RateLimited) {
                client.get(url, RateLimiter.MUSICBRAINZ, MAX_JSON_BYTES)
            } else {
                first
            }
        }

        private fun isId(id: String): Boolean = id.isNotEmpty() && id.all { it.isLetterOrDigit() || it == '-' }

        override suspend fun frontCover(releaseId: String): OnlineLookup<ByteArray> {
            if (!isId(releaseId)) return OnlineLookup.Failed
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
