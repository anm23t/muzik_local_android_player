package org.muzzzlo.player.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.muzzzlo.player.core.database.entity.ArtistEntity
import org.muzzzlo.player.core.database.entity.ListenEventEntity
import org.muzzzlo.player.core.database.entity.PlaylistEntity
import org.muzzzlo.player.core.database.entity.TrackArtistEntity
import org.muzzzlo.player.core.database.entity.TrackEntity
import org.muzzzlo.player.core.model.DispatcherProvider
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class DuplicateRepositoryTest {
    private lateinit var db: MuzzzloDatabase
    private lateinit var repository: DefaultDuplicateRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MuzzzloDatabase::class.java).allowMainThreadQueries().build()
        val dispatchers =
            object : DispatcherProvider {
                override val io: CoroutineDispatcher = Dispatchers.Unconfined
                override val main: CoroutineDispatcher = Dispatchers.Unconfined
                override val default: CoroutineDispatcher = Dispatchers.Unconfined
            }
        val clock = Clock.fixed(Instant.ofEpochMilli(9), ZoneOffset.UTC)
        repository = DefaultDuplicateRepository(db.duplicateDao(), dispatchers, clock)
    }

    @After
    fun tearDown() = db.close()

    private var artistId = 0L
    private var nextUri = 0

    private suspend fun track(
        title: String,
        durationMs: Long,
        uri: String = "content://media/${++nextUri}",
        missing: Boolean = false,
        rating: Int? = null,
        favorite: Boolean = false,
    ): Long {
        val library = db.libraryDao()
        val id =
            library.insertTrack(
                TrackEntity(
                    mediaStoreId = null,
                    uri = uri,
                    title = title,
                    titleKey = title.lowercase(),
                    artistTagValues = "[\"A\"]",
                    durationMs = durationMs,
                    isMissing = missing,
                    ratingTenths = rating,
                    isFavorite = favorite,
                    favoritedAt = if (favorite) 77 else null,
                ),
            )
        if (artistId == 0L) artistId = library.insertArtist(ArtistEntity(name = "A", nameKey = "a"))
        library.insertTrackArtists(listOf(TrackArtistEntity(id, artistId, 0)))
        return id
    }

    private suspend fun listen(trackId: Long) =
        db.listenEventDao().insert(
            ListenEventEntity(
                trackId = trackId,
                startedAt = 1,
                playedMs = 1_000,
                durationMs = 1_000,
                counted = true,
                skipped = false,
                titleSnapshot = "Song",
                artistsSnapshot = "[\"A\"]",
            ),
        )

    @Test
    fun `copies of one song form a group, missing files and other songs do not`() =
        runBlocking {
            val a = track("Song", 200_000)
            val b = track("song", 201_000)
            track("Song", 200_500, missing = true)
            track("Other", 200_000)
            listen(b)

            val groups = repository.observeGroups().first()

            assertEquals(listOf(listOf(b, a)), groups.map { group -> group.tracks.map { it.trackId } })
            assertEquals(listOf(1, 0), groups.single().tracks.map { it.plays })
            assertEquals(listOf("A"), groups.single().tracks.first().artists)
        }

    @Test
    fun `a dismissed group is hidden`() =
        runBlocking {
            track("Song", 200_000)
            track("Song", 200_000)
            val group = repository.observeGroups().first().single()

            repository.dismiss(group)

            assertEquals(emptyList<Any>(), repository.observeGroups().first())
        }

    @Test
    fun `deleting a copy moves its listens, playlist places, favorite and rating to the one that stays`() =
        runBlocking {
            val keep = track("Song", 200_000)
            val removed = track("Song", 200_000, rating = 60, favorite = true)
            listen(removed)
            listen(removed)
            val playlists = db.playlistDao()
            val playlist = playlists.insertPlaylist(PlaylistEntity(name = "P", createdAt = 1))
            playlists.append(playlist, listOf(removed, keep))

            repository.moveData(removed, keep)

            val keptMarks = db.duplicateDao().marks(keep)!!
            assertEquals(60, keptMarks.ratingTenths)
            assertEquals(true, keptMarks.isFavorite)
            assertEquals(77L, keptMarks.favoritedAt)
            assertEquals(2, repository.observeGroups().first().single().tracks.first { it.trackId == keep }.plays)
            assertEquals(listOf(keep, keep), playlists.observeEntries(playlist).first().map { it.track.id })
        }

    @Test
    fun `the rating of the copy that stays wins`() =
        runBlocking {
            val keep = track("Song", 200_000, rating = 90)
            val removed = track("Song", 200_000, rating = 40)

            repository.moveData(removed, keep)

            assertEquals(90, db.duplicateDao().marks(keep)!!.ratingTenths)
        }
}
