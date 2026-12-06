package org.muzzzlo.player.core.model

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** The lyrics in these tests are made up for them. */
class LyricsSaverTest {
    private val tagsOfFile = TrackTags(title = "Song", artists = listOf("A", "B"), lyrics = "Old lyrics")

    /** Tag storage in memory: a stand-in for the safe tag write. */
    private class FakeTags(
        var tags: TrackTags,
        private val answer: TagWriteResult = TagWriteResult.Success,
    ) : TrackTagRepository {
        val written = mutableListOf<TagEdit>()

        override suspend fun readTags(trackId: Long): TagReadResult =
            TagReadResult.Success(FileTags(AudioFormat.entries.first(), null, tags, null))

        override suspend fun readCover(trackId: Long): EmbeddedPicture? = null

        override suspend fun writeTags(
            trackId: Long,
            edit: TagEdit,
        ): TagWriteResult {
            written += edit
            if (answer == TagWriteResult.Success) tags = tags.copy(lyrics = edit.lyrics)
            return answer
        }
    }

    private class FakeFiles(
        private val answer: LyricsFileResult = LyricsFileResult.Success,
    ) : LyricsFileStore {
        val written = mutableListOf<Pair<LyricsFileType, String>>()

        override suspend fun replace(
            trackId: Long,
            type: LyricsFileType,
            text: String,
        ): LyricsFileResult {
            written += type to text
            return answer
        }

        override suspend fun grantFolder(treeUri: String) = Unit
    }

    private val lyrics = Lyrics.Synced(listOf(LyricLine(8_000, "Morning", voice = 1)))

    @Test
    fun `lyrics of the tag go into the tag as LRC and every other tag stays`() =
        runBlocking {
            val tags = FakeTags(tagsOfFile)

            val result = LyricsSaver(tags, FakeFiles()).save(1, lyrics, LyricsTarget.Tag(LyricsFormat.LRC))

            assertEquals(LyricsSaveResult.Saved, result)
            assertEquals(TagEdit.from(tagsOfFile).copy(lyrics = "[00:08.00] v1:Morning\n"), tags.written.single())
        }

    @Test
    fun `TTML lyrics of the tag are written back as TTML`() =
        runBlocking {
            val tags = FakeTags(tagsOfFile)

            val ttmlLyrics = lyrics.copy(format = LyricsFormat.TTML)
            LyricsSaver(tags, FakeFiles()).save(1, ttmlLyrics, LyricsTarget.Tag(LyricsFormat.TTML))

            val written = tags.written.single().lyrics.orEmpty()
            assertEquals(listOf("Morning"), (TtmlParser.parse(written) as Lyrics.Synced).lines.map { it.text })
        }

    @Test
    fun `a refused or failed tag write leaves the old lyrics`() =
        runBlocking {
            val refused = FakeTags(tagsOfFile, TagWriteResult.NeedsPermission)
            val broken = FakeTags(tagsOfFile, TagWriteResult.ReplaceFailed(restored = true))

            val target = LyricsTarget.Tag(LyricsFormat.LRC)
            assertEquals(LyricsSaveResult.NeedsPermission, LyricsSaver(refused, FakeFiles()).save(1, lyrics, target))
            assertEquals(
                LyricsSaveResult.Failed(TagWriteResult.ReplaceFailed(restored = true)),
                LyricsSaver(broken, FakeFiles()).save(1, lyrics, target),
            )
            assertEquals("Old lyrics", refused.tags.lyrics)
            assertEquals("Old lyrics", broken.tags.lyrics)
        }

    @Test
    fun `lyrics of a file go into that file and the tag is not touched`() =
        runBlocking {
            val tags = FakeTags(tagsOfFile)
            val files = FakeFiles()

            val result = LyricsSaver(tags, files).save(1, lyrics, LyricsTarget.File(LyricsFileType.LRC))

            assertEquals(LyricsSaveResult.Saved, result)
            assertEquals(listOf(LyricsFileType.LRC to "[00:08.00] v1:Morning\n"), files.written)
            assertEquals(emptyList<TagEdit>(), tags.written)
        }

    @Test
    fun `a file without write access asks for the folder, a failed file write fails`() =
        runBlocking {
            val tags = FakeTags(tagsOfFile)
            val target = LyricsTarget.File(LyricsFileType.TTML)

            assertEquals(
                LyricsSaveResult.NeedsFolderAccess,
                LyricsSaver(tags, FakeFiles(LyricsFileResult.NeedsFolderAccess)).save(1, lyrics, target),
            )
            val failed = LyricsSaver(tags, FakeFiles(LyricsFileResult.Failed(restored = true))).save(1, lyrics, target)
            assertNull((failed as LyricsSaveResult.Failed).tagResult)
        }
}
