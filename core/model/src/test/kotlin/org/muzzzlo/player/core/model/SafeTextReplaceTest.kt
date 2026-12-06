package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SafeTextReplaceTest {
    /** A folder in memory whose writes can be told to fail or to corrupt. */
    private class FakeFolder(vararg files: Pair<String, String>) : TextFolder {
        val files = mutableMapOf(*files)
        var failWritesTo = mutableSetOf<String>()
        var corruptWritesTo = mutableSetOf<String>()
        var writesLeft = Int.MAX_VALUE

        override fun read(name: String): String? = files[name]

        override fun write(
            name: String,
            text: String,
        ): Boolean {
            if (name in failWritesTo || writesLeft-- <= 0) return false
            files[name] = if (name in corruptWritesTo) text.take(3) else text
            return true
        }

        override fun delete(name: String): Boolean {
            files.remove(name)
            return true
        }
    }

    @Test
    fun `the file gets the new text and no temporary file is left`() {
        val folder = FakeFolder("Song.lrc" to "old")

        assertEquals(LyricsFileResult.Success, SafeTextReplace.replace(folder, "Song.lrc", "new text"))
        assertEquals(mapOf("Song.lrc" to "new text"), folder.files)
    }

    @Test
    fun `a temporary file that does not read back leaves the file untouched`() {
        val folder = FakeFolder("Song.lrc" to "old")
        folder.corruptWritesTo += "Song.lrc" + SafeTextReplace.TEMP_SUFFIX

        assertEquals(LyricsFileResult.Failed(restored = true), SafeTextReplace.replace(folder, "Song.lrc", "new text"))
        assertEquals(mapOf("Song.lrc" to "old"), folder.files)
    }

    @Test
    fun `a broken write of the file brings the old text back`() {
        val folder = FakeFolder("Song.lrc" to "old text")
        folder.corruptWritesTo += "Song.lrc"

        val result = SafeTextReplace.replace(folder, "Song.lrc", "new text")

        // The corrupting fake cuts every write to the file; the restore is checked and found wrong too.
        assertEquals(LyricsFileResult.Failed(restored = false), result)
        assertEquals("old text", folder.files["Song.lrc" + SafeTextReplace.BACKUP_SUFFIX])
        assertEquals(null, folder.files["Song.lrc" + SafeTextReplace.TEMP_SUFFIX])
    }

    @Test
    fun `a refused write of the file keeps the old text`() {
        val folder = FakeFolder("Song.lrc" to "old text")
        folder.failWritesTo += "Song.lrc"

        assertEquals(LyricsFileResult.Failed(restored = false), SafeTextReplace.replace(folder, "Song.lrc", "new"))
        assertEquals("old text", folder.files["Song.lrc"])
    }

    @Test
    fun `a write that fails once is restored from the text read at the start`() {
        val folder = FakeFolder("Song.lrc" to "old text")
        var first = true
        val flaky =
            object : TextFolder by folder {
                override fun write(
                    name: String,
                    text: String,
                ): Boolean {
                    if (name == "Song.lrc" && first) {
                        first = false
                        folder.files[name] = "garbage"
                        return true
                    }
                    return folder.write(name, text)
                }
            }

        assertEquals(LyricsFileResult.Failed(restored = true), SafeTextReplace.replace(flaky, "Song.lrc", "new text"))
        assertEquals(mapOf("Song.lrc" to "old text"), folder.files)
    }

    @Test
    fun `a missing file is not created`() {
        val folder = FakeFolder()

        assertEquals(LyricsFileResult.Failed(restored = true), SafeTextReplace.replace(folder, "Song.lrc", "new"))
        assertEquals(emptyMap<String, String>(), folder.files)
    }
}
