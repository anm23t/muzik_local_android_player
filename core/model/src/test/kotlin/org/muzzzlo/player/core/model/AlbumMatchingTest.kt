package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AlbumMatchingTest {
    private fun track(
        position: Int,
        title: String,
        lengthMs: Long? = position * 100_000L,
    ) = MbTrack(position, title, listOf("A"), lengthMs)

    private val oneDisc =
        MbRelease(
            "r",
            "Album",
            listOf("A"),
            2020,
            listOf(MbMedium(1, listOf(track(1, "One"), track(2, "Two"), track(3, "Three")))),
        )

    private fun file(
        id: Long,
        title: String,
        number: Int?,
        lengthMs: Long,
        disc: Int? = null,
    ) = LocalAlbumTrack(id, title, disc, number, lengthMs)

    private fun AlbumMatch.byFile() = pairs.associate { it.local.id to (it.disc to it.track.position) }

    @Test
    fun `a full release pairs every file by its number`() {
        val match =
            AlbumMatching.match(
                listOf(file(1, "one", 1, 100_000), file(2, "two", 2, 200_000), file(3, "three", 3, 300_000)),
                oneDisc,
            )

        assertEquals(mapOf(1L to (1 to 1), 2L to (1 to 2), 3L to (1 to 3)), match.byFile())
        assertTrue(match.extraLocal.isEmpty())
        assertTrue(match.missing.isEmpty())
    }

    @Test
    fun `an extra file is not on the release`() {
        val bonus = file(9, "Bonus", 4, 50_000)
        val match =
            AlbumMatching.match(
                listOf(file(1, "One", 1, 100_000), file(2, "Two", 2, 200_000), file(3, "Three", 3, 300_000), bonus),
                oneDisc,
            )

        assertEquals(listOf(bonus), match.extraLocal)
        assertTrue(match.missing.isEmpty())
    }

    @Test
    fun `a missing track of the release is told`() {
        val match = AlbumMatching.match(listOf(file(1, "One", 1, 100_000), file(3, "Three", 3, 300_000)), oneDisc)

        assertEquals(listOf(MissingTrack(1, track(2, "Two"))), match.missing)
    }

    @Test
    fun `files without numbers in another order are matched by title`() {
        val match =
            AlbumMatching.match(
                listOf(file(3, "THREE", null, 300_000), file(1, "One!", null, 100_000), file(2, "two", null, 200_000)),
                oneDisc,
            )

        assertEquals(mapOf(1L to (1 to 1), 2L to (1 to 2), 3L to (1 to 3)), match.byFile())
        assertEquals(listOf(1L, 2L, 3L), match.pairs.map { it.local.id })
    }

    @Test
    fun `a wrong number with another title and length goes to the title pass`() {
        val match = AlbumMatching.match(listOf(file(1, "Three", 1, 300_000)), oneDisc)

        assertEquals(mapOf(1L to (1 to 3)), match.byFile())
    }

    @Test
    fun `a number with the same length but another title still pairs`() {
        val match = AlbumMatching.match(listOf(file(1, "Track 01", 1, 101_000)), oneDisc)

        assertEquals(mapOf(1L to (1 to 1)), match.byFile())
    }

    @Test
    fun `a file that fits nothing stays apart`() {
        val odd = file(1, "Intro", 7, 5_000)

        assertEquals(listOf(odd), AlbumMatching.match(listOf(odd), oneDisc).extraLocal)
    }

    @Test
    fun `two discs pair by disc and number`() {
        val release =
            MbRelease(
                "r",
                "Album",
                listOf("A"),
                2020,
                listOf(
                    MbMedium(1, listOf(track(1, "A1"), track(2, "A2"))),
                    MbMedium(2, listOf(track(1, "B1"), track(2, "B2"))),
                ),
            )
        val match =
            AlbumMatching.match(
                listOf(
                    file(1, "B1", 1, 100_000, disc = 2),
                    file(2, "A1", 1, 100_000, disc = 1),
                    file(3, "A2", 2, 200_000),
                ),
                release,
            )

        assertEquals(mapOf(1L to (2 to 1), 2L to (1 to 1), 3L to (1 to 2)), match.byFile())
        assertEquals(listOf(MissingTrack(2, track(2, "B2"))), match.missing)
        assertEquals(listOf(2L, 3L, 1L), match.pairs.map { it.local.id })
    }

    @Test
    fun `titles compare by letters and digits in any case, Cyrillic too`() {
        assertTrue(AlbumMatching.sameTitle("Don't Stop", "dont stop"))
        assertTrue(AlbumMatching.sameTitle("Ёлка", "ёлка!"))
        assertFalse(AlbumMatching.sameTitle("...", "!!!"))
        assertFalse(AlbumMatching.sameTitle("One", "Two"))
    }
}
