package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class MbMatchingTest {
    private fun recording(
        id: String,
        lengthMs: Long?,
        releases: Int = 1,
    ) = MbRecording(
        id = id,
        title = id,
        artists = listOf("A"),
        lengthMs = lengthMs,
        score = 100,
        genres = emptyList(),
        releases = List(releases) { MbReleaseRef("$id-r$it", "Album $it", emptyList(), null, null, null, null, null) },
        firstReleaseYear = 2001,
    )

    @ParameterizedTest(name = "track {0} ms, recording {1} ms: {2}")
    @CsvSource("200000, 203000, true", "200000, 197000, true", "200000, 203001, false", "200000, 196999, false")
    fun `the same length is within three seconds`(
        track: Long,
        recording: Long,
        expected: Boolean,
    ) {
        assertEquals(expected, MbMatching.lengthMatches(track, recording))
    }

    @Test
    fun `a recording without a length never matches`() {
        assertFalse(MbMatching.lengthMatches(200_000, null))
    }

    @Test
    fun `matching lengths first, then the others, then unknown, in the order of MusicBrainz`() {
        val recordings =
            listOf(
                recording("far", 260_000),
                recording("none", null),
                recording("near", 201_000),
                recording("far2", 100_000),
            )

        val order = MbMatching.candidates(recordings, trackLengthMs = 200_000).map { it.recording.id }

        assertEquals(listOf("near", "far", "far2", "none"), order)
    }

    @Test
    fun `every release is its own row, a recording without releases one row`() {
        val rows = MbMatching.candidates(listOf(recording("a", 1_000, releases = 2), recording("b", 1_000, 0)), 1_000)

        assertEquals(listOf("a-r0", "a-r1", null), rows.map { it.release?.id })
    }

    @Test
    fun `the list is cut at twenty rows`() {
        val rows = MbMatching.candidates(listOf(recording("a", 1_000, releases = 30)), 1_000)

        assertEquals(MbMatching.MAX_CANDIDATES, rows.size)
    }

    @Test
    fun `the year falls back to the first release of the recording`() {
        val row = MbMatching.candidates(listOf(recording("a", 1_000, releases = 0)), 1_000).single()

        assertEquals(2001, row.year)
    }

    @Test
    fun `the query has the title and the first artist as escaped phrases`() {
        assertEquals(
            "recording:\"Say \\\"Hi\\\"\" AND artist:\"Ada\"",
            MbMatching.recordingQuery("Ada", "Say \"Hi\""),
        )
        assertEquals("recording:\"Song\"", MbMatching.recordingQuery("  ", "Song"))
        assertTrue(MbMatching.recordingQuery("A\\B", "T").contains("artist:\"A\\\\B\""))
    }
}
