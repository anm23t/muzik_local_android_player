package org.muzzzlo.player.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.muzzzlo.player.core.database.dao.LibraryDao
import org.muzzzlo.player.core.database.entity.AlbumEntity
import org.muzzzlo.player.core.database.entity.TrackArtistEntity
import org.muzzzlo.player.core.database.entity.TrackEntity
import org.robolectric.RobolectricTestRunner

/** The counts and sums of albums and artists: ratings (tasks 2.0.3 and 2.8.2) and track counts (2.8.4). */
@RunWith(RobolectricTestRunner::class)
class LibraryDaoCountsTest {
    private lateinit var db: MuzzzloDatabase
    private lateinit var dao: LibraryDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MuzzzloDatabase::class.java).allowMainThreadQueries().build()
        dao = db.libraryDao()
    }

    @After
    fun tearDown() = db.close()

    private fun track(
        uri: String,
        title: String,
        albumId: Long? = null,
        number: Int? = null,
        isMissing: Boolean = false,
        rating: Int? = null,
        trackTotal: Int? = null,
    ) = TrackEntity(
        mediaStoreId = null,
        uri = uri,
        title = title,
        titleKey = title.lowercase(),
        artistTagValues = "[]",
        albumId = albumId,
        trackNumber = number,
        discNumber = null,
        trackTotal = trackTotal,
        discTotal = null,
        durationMs = 1000,
        isMissing = isMissing,
        ratingTenths = rating,
    )

    @Test
    fun `album rating counts rated present tracks only and keeps zero as a rating`() =
        runBlocking {
            val album = dao.insertAlbum(AlbumEntity(title = "Album", titleKey = "album"))
            dao.insertTrack(track("u1", "One", album, 1, rating = 80))
            dao.insertTrack(track("u2", "Two", album, 2, rating = 0))
            dao.insertTrack(track("u3", "Three", album, 3))
            dao.insertTrack(track("u4", "Gone", album, 4, isMissing = true, rating = 100))

            val row = dao.observeAlbums().first().single()

            assertEquals(2, row.ratedCount)
            assertEquals(80L, row.ratingSum)
            assertEquals(3, row.trackCount)
        }

    @Test
    fun `album without rated tracks has no rating`() =
        runBlocking {
            val album = dao.insertAlbum(AlbumEntity(title = "Album", titleKey = "album"))
            dao.insertTrack(track("u1", "One", album, 1))

            val row = dao.observeAlbums().first().single()

            assertEquals(0, row.ratedCount)
            assertEquals(0L, row.ratingSum)
        }

    @Test
    fun `artist rating counts every rated present track they are credited on, features too`() =
        runBlocking {
            val anna = dao.artistId("Anna", "anna")
            val bob = dao.artistId("bob", "bob")
            val solo = dao.insertTrack(track("u1", "Solo", rating = 90))
            val feature = dao.insertTrack(track("u2", "Feature", rating = 0))
            val unrated = dao.insertTrack(track("u3", "Unrated"))
            val gone = dao.insertTrack(track("u4", "Gone", isMissing = true, rating = 100))
            dao.insertTrackArtists(
                listOf(
                    TrackArtistEntity(solo, anna, 0),
                    TrackArtistEntity(feature, bob, 0),
                    TrackArtistEntity(feature, anna, 1),
                    TrackArtistEntity(unrated, anna, 0),
                    TrackArtistEntity(gone, anna, 0),
                ),
            )

            val rows = dao.observeArtists().first().associateBy { it.name }

            assertEquals(2, rows.getValue("Anna").ratedCount)
            assertEquals(90L, rows.getValue("Anna").ratingSum)
            assertEquals(3, rows.getValue("Anna").trackCount)
            assertEquals(1, rows.getValue("bob").ratedCount)
            assertEquals(0L, rows.getValue("bob").ratingSum)
        }

    @Test
    fun `artist without rated tracks has no rating`() =
        runBlocking {
            val anna = dao.artistId("Anna", "anna")
            dao.insertTrackArtists(listOf(TrackArtistEntity(dao.insertTrack(track("u1", "One")), anna, 0)))

            val row = dao.observeArtists().first().single()

            assertEquals(0, row.ratedCount)
            assertEquals(0L, row.ratingSum)
        }

    @Test
    fun `album track count is the files that are there, not the total of the tag`() =
        runBlocking {
            val album = dao.insertAlbum(AlbumEntity(title = "Album", titleKey = "album"))
            dao.insertTrack(track("u1", "One", album, 1, trackTotal = 12))
            dao.insertTrack(track("u2", "Gone", album, 2, isMissing = true, trackTotal = 12))

            assertEquals(1, dao.observeAlbums().first().single().trackCount)
        }
}
