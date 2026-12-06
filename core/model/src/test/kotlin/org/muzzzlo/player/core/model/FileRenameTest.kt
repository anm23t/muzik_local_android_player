package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class FileRenameTest {
    private val full =
        RenameValues(
            title = "Night Drive",
            artists = listOf("Anna", "Bob"),
            albumArtists = listOf("Anna"),
            album = "Roads",
            trackNumber = 3,
            trackTotal = 12,
            discNumber = 1,
            year = 2024,
            genres = listOf("Synth", "Pop"),
        )

    private fun name(
        template: String,
        values: RenameValues = full,
        current: String = "old.flac",
    ) = RenameTemplate.fileName(template, values, current)

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(
        delimiter = '|',
        value = [
            "{track} - {title}|03 - Night Drive.flac",
            "{artist} - {title}|Anna, Bob - Night Drive.flac",
            "{albumartist}/{album}/{track}|Anna_Roads_03.flac",
            "{disc}-{track} {title} ({year})|1-03 Night Drive (2024).flac",
            "{genre}|Synth, Pop.flac",
            "{title} {unknown}|Night Drive {unknown}.flac",
        ],
    )
    fun `fields are filled from the tags`(
        template: String,
        expected: String,
    ) {
        assertEquals(expected, name(template))
    }

    @ParameterizedTest(name = "track {0} of {1} -> {2}")
    @CsvSource("3, 12, 03", "3, , 03", "7, 9, 07", "12, 120, 012", "120, 120, 120", "1, 1000, 0001")
    fun `the track number has leading zeros to the width of the total`(
        number: Int,
        total: Int?,
        expected: String,
    ) {
        assertEquals("$expected.mp3", name("{track}", RenameValues(trackNumber = number, trackTotal = total), "a.mp3"))
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(
        delimiter = '|',
        value = [
            "{track} - {title}|Night Drive.flac",
            "{title} - {track}|Night Drive.flac",
            "{artist} - {track} - {title}|Anna, Bob - Night Drive.flac",
            "{track}. {title} [{year}]|Night Drive [2024].flac",
        ],
    )
    fun `an empty field takes a separator along`(
        template: String,
        expected: String,
    ) {
        assertEquals(expected, name(template, full.copy(trackNumber = null)))
    }

    @Test
    fun `a template that gives nothing keeps the old name`() {
        assertEquals("old.flac", name("{track}", RenameValues()))
        assertEquals("old.flac", name("  ", full))
    }

    @Test
    fun `forbidden characters are replaced and the name does not end in a dot`() {
        val values = RenameValues(title = "What? A/B: \"live\" <*> | end...", artists = listOf("x\ty"))

        assertEquals("What_ A_B_ _live_ ___ _ end.mp3", name("{title}", values, "a.mp3"))
        assertEquals("x y.mp3", name("{artist}", values, "a.mp3"))
    }

    @Test
    fun `the extension stays as it was`() {
        assertEquals("03 - Night Drive.M4A", name("{track} - {title}", current = "Song.M4A"))
        assertEquals("03 - Night Drive", name("{track} - {title}", current = "noextension"))
    }

    @Test
    fun `a long name is cut to 255 bytes with its extension, by whole characters`() {
        val long = "Ж".repeat(200) + "😀".repeat(20)
        val result = name("{title}", RenameValues(title = long), "a.flac")

        assertTrue(result.toByteArray(Charsets.UTF_8).size <= RenameTemplate.MAX_NAME_BYTES)
        assertTrue(result.endsWith(".flac"))
        assertTrue(result.startsWith("Ж".repeat(124)))
        assertEquals(result, String(result.toByteArray(Charsets.UTF_8), Charsets.UTF_8))
    }

    @Test
    fun `unicode names stay`() {
        assertEquals(
            "01 - Ночной город — ремикс.mp3",
            name("{track} - {title}", RenameValues("Ночной город — ремикс", trackNumber = 1), "a.mp3"),
        )
    }

    private fun source(
        id: Long,
        current: String,
        title: String,
        folder: String = "Music/A/",
    ) = RenameSource(id, current, folder, RenameValues(title = title))

    @Test
    fun `files get their new names, a name already right is left alone`() {
        val plans =
            RenamePlanner.plan(
                listOf(source(1, "a.mp3", "One"), source(2, "Two.mp3", "Two")),
                "{title}",
                mapOf("Music/A/" to setOf("a.mp3", "Two.mp3")),
            )

        assertEquals(listOf(RenameStatus.RENAME, RenameStatus.SAME), plans.map { it.status })
        assertEquals("One.mp3", plans.first().to)
    }

    @Test
    fun `a name taken by another file of the folder, in any case, is a conflict`() {
        val plans =
            RenamePlanner.plan(listOf(source(1, "a.mp3", "One")), "{title}", mapOf("Music/A/" to setOf("ONE.mp3")))

        assertEquals(RenameStatus.CONFLICT, plans.single().status)
    }

    @Test
    fun `two files wanting one name both stay, other folders do not clash`() {
        val plans =
            RenamePlanner.plan(
                listOf(source(1, "a.mp3", "Same"), source(2, "b.mp3", "Same"), source(3, "c.mp3", "Same", "Music/B/")),
                "{title}",
                emptyMap(),
            )

        assertEquals(listOf(RenameStatus.CONFLICT, RenameStatus.CONFLICT, RenameStatus.RENAME), plans.map { it.status })
    }

    @Test
    fun `a name held by another file of the run is not swapped`() {
        val plans =
            RenamePlanner.plan(listOf(source(1, "a.mp3", "b"), source(2, "b.mp3", "c")), "{title}", emptyMap())

        assertEquals(listOf(RenameStatus.CONFLICT, RenameStatus.RENAME), plans.map { it.status })
    }

    @Test
    fun `a change of case only is a rename`() {
        val plans =
            RenamePlanner.plan(
                listOf(source(1, "one.mp3", "One")),
                "{title}",
                mapOf("Music/A/" to setOf("one.mp3")),
            )

        assertEquals(RenameStatus.RENAME, plans.single().status)
    }
}
