package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class DuplicatesTest {
    private fun track(
        id: Long,
        durationMs: Long = 200_000,
        title: String = "song",
        artists: Set<Long> = setOf(1),
        plays: Int = 0,
        album: String? = null,
    ) = DuplicateTrack(id, title, title, emptyList(), artists, durationMs, album = album, plays = plays)

    private fun ids(groups: List<DuplicateGroup>) = groups.map { group -> group.tracks.map { it.trackId }.sorted() }

    @ParameterizedTest(name = "lengths 200000 and {0} -> duplicates {1}")
    @CsvSource("200000, true", "201999, true", "202000, true", "202001, false", "198000, true", "197999, false")
    fun `two lengths within two seconds are duplicates`(
        other: Long,
        duplicate: Boolean,
    ) {
        val groups = Duplicates.groups(listOf(track(1), track(2, other)))

        assertEquals(if (duplicate) listOf(listOf(1L, 2L)) else emptyList<List<Long>>(), ids(groups))
    }

    @Test
    fun `a chain of small steps does not stretch a group past the tolerance`() {
        val groups = Duplicates.groups(listOf(track(1, 200_000), track(2, 201_500), track(3, 203_000)))

        assertEquals(listOf(listOf(1L, 2L)), ids(groups))
    }

    @Test
    fun `the order of the artists does not matter, another artist does`() {
        val groups =
            Duplicates.groups(
                listOf(track(1, artists = setOf(1, 2)), track(2, artists = setOf(2, 1)), track(3, artists = setOf(1))),
            )

        assertEquals(listOf(listOf(1L, 2L)), ids(groups))
    }

    @Test
    fun `different albums are still duplicates, different titles are not`() {
        val groups =
            Duplicates.groups(listOf(track(1, album = "LP"), track(2, album = "Best of"), track(3, title = "other")))

        assertEquals(listOf(listOf(1L, 2L)), ids(groups))
    }

    @Test
    fun `a dismissed group stays hidden until its tracks change`() {
        val tracks = listOf(track(1), track(2))
        val dismissed = setOf(Duplicates.keyOf(listOf(2, 1)))

        assertEquals(emptyList<DuplicateGroup>(), Duplicates.groups(tracks, dismissed))
        assertEquals(listOf(listOf(1L, 2L, 3L)), ids(Duplicates.groups(tracks + track(3), dismissed)))
    }

    @Test
    fun `the tracks of a group come by most plays and the keeper is the most played one left`() {
        val group = Duplicates.groups(listOf(track(1, plays = 2), track(2, plays = 9), track(3, plays = 5))).single()

        assertEquals(listOf(2L, 3L, 1L), group.tracks.map { it.trackId })
        assertEquals(3L, Duplicates.keeperAfterDeleting(group, 2)?.trackId)
        assertEquals(2L, Duplicates.keeperAfterDeleting(group, 1)?.trackId)
        assertNull(Duplicates.keeperAfterDeleting(DuplicateGroup(listOf(track(1))), 1))
    }

    @Test
    fun `the copy that stays keeps its own rating and takes a favorite`() {
        val keep = DuplicateMarks(ratingTenths = 80, favorite = false)
        val removed = DuplicateMarks(ratingTenths = 50, favorite = true, favoritedAtMs = 7)

        assertEquals(DuplicateMarks(80, favorite = true, favoritedAtMs = 7), Duplicates.mergedMarks(keep, removed))
        assertEquals(
            DuplicateMarks(50, favorite = true, favoritedAtMs = 3),
            Duplicates.mergedMarks(DuplicateMarks(null, true, 3), removed),
        )
        assertEquals(
            DuplicateMarks(null, false, null),
            Duplicates.mergedMarks(DuplicateMarks(null, false), DuplicateMarks(null, false, 9)),
        )
    }
}
