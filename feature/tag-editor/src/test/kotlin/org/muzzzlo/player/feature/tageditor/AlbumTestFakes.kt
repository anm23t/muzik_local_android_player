package org.muzzzlo.player.feature.tageditor

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import org.muzzzlo.player.core.model.Album
import org.muzzzlo.player.core.model.Artist
import org.muzzzlo.player.core.model.ArtistDiscography
import org.muzzzlo.player.core.model.ArtistRef
import org.muzzzlo.player.core.model.AudioFormat
import org.muzzzlo.player.core.model.EmbeddedPicture
import org.muzzzlo.player.core.model.FileTags
import org.muzzzlo.player.core.model.LibraryRepository
import org.muzzzlo.player.core.model.TagEdit
import org.muzzzlo.player.core.model.TagReadResult
import org.muzzzlo.player.core.model.TagWriteResult
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.model.TrackTagRepository
import org.muzzzlo.player.core.model.TrackTags

/** Fakes shared by the tests of the album editor and of the tags of an album from MusicBrainz. */
internal class AlbumFakeTags(
    private val tags: Map<Long, TrackTags>,
    private val covers: Map<Long, EmbeddedPicture>,
) : TrackTagRepository {
    val writes = mutableListOf<Pair<Long, TagEdit>>()
    val unreadable = mutableSetOf<Long>()

    /** The next write of the track fails with this result, once. */
    val results = mutableMapOf<Long, TagWriteResult>()

    /** Tracks whose restoring write (the second write of the same track) fails. */
    val restoreFails = mutableSetOf<Long>()

    override suspend fun readTags(trackId: Long): TagReadResult =
        if (trackId in unreadable) {
            TagReadResult.Unreadable
        } else {
            TagReadResult.Success(FileTags(AudioFormat.MP3, 4, tags.getValue(trackId), null))
        }

    override suspend fun readCover(trackId: Long): EmbeddedPicture? = covers[trackId]

    override suspend fun writeTags(
        trackId: Long,
        edit: TagEdit,
    ): TagWriteResult {
        val isRestore = writes.any { it.first == trackId }
        writes += trackId to edit
        if (isRestore && trackId in restoreFails) return TagWriteResult.WriteFailed
        return results.remove(trackId) ?: TagWriteResult.Success
    }
}

internal class AlbumFakeLibrary(private val tracks: List<Track>) : LibraryRepository {
    override fun observeTracks(): Flow<List<Track>> = emptyFlow()

    override fun observeAlbums(): Flow<List<Album>> = emptyFlow()

    override fun observeAlbumTracks(albumId: Long): Flow<List<Track>> = flowOf(tracks)

    override fun observeArtists(): Flow<List<Artist>> = emptyFlow()

    override fun observeArtistTracks(artistId: Long): Flow<List<Track>> = emptyFlow()

    override fun observeArtistAlbums(artistId: Long): Flow<ArtistDiscography> = emptyFlow()

    override suspend fun artistId(name: String): Long? = null

    override suspend fun artistsOfTrack(trackId: Long): List<ArtistRef> = emptyList()

    override suspend fun setArtistPhoto(
        artistId: Long,
        sourceUri: String,
    ) = Unit

    override suspend fun removeArtistPhoto(artistId: Long) = Unit

    override suspend fun tracksByIds(ids: List<Long>): List<Track> = tracks.filter { it.id in ids }

    override suspend fun scan() = Unit
}
