package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.io.File

/** The lyrics in these tests are made up for them. */
class TtmlParserTest {
    private fun doc(
        body: String,
        rootAttributes: String = "",
    ) = """<?xml version="1.0" encoding="UTF-8"?>
        |<tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata"
        |    xmlns:ttp="http://www.w3.org/ns/ttml#parameter" xmlns:itunes="http://music.apple.com/lyric-ttml-internal"
        |    $rootAttributes>
        |<head><metadata><ttm:agent type="person" xml:id="v1"/><ttm:agent type="person" xml:id="v2"/></metadata></head>
        |<body><div>$body</div></body></tt>
        """.trimMargin()

    private fun synced(text: String): List<LyricLine> = (TtmlParser.parse(text) as Lyrics.Synced).lines

    @ParameterizedTest(name = "begin=\"{0}\" is {1} ms")
    @CsvSource(
        "12.345s, 12345",
        "12s, 12000",
        "1:02.345, 62345",
        "00:01:02.345, 62345",
        "01:00:00, 3600000",
        "500ms, 500",
        "2m, 120000",
        "0.5h, 1800000",
        "12.345, 12345",
        "45f, 1500",
        "00:00:01:15, 1500",
        "20t, 2000",
    )
    fun `every form of time is read`(
        begin: String,
        expectedMs: Long,
    ) {
        val text = doc("""<p begin="$begin">Line</p>""", """ttp:frameRate="30" ttp:tickRate="10"""")

        assertEquals(expectedMs, synced(text).single().timeMs)
    }

    @Test
    fun `frames follow the frame rate and its multiplier`() {
        val text = doc("""<p begin="00:00:00:24">Line</p>""", """ttp:frameRate="24" ttp:frameRateMultiplier="1 1"""")

        assertEquals(1_000, synced(text).single().timeMs)
    }

    @Test
    fun `the end comes from end or from begin and dur`() {
        val lines = synced(doc("""<p begin="1s" end="3s">A</p><p begin="4s" dur="1.5s">B</p><p begin="6s">C</p>"""))

        assertEquals(listOf(3_000L, 5_500L, null), lines.map { it.endMs })
    }

    @Test
    fun `lines are put in time order`() {
        val lines = synced(doc("""<p begin="5s">Second</p><p begin="1s">First</p>"""))

        assertEquals(listOf("First", "Second"), lines.map { it.text })
    }

    @Test
    fun `nested spans make up the text of the line and white space is one space`() {
        val text = doc("""<p begin="1s"><span>Over</span> <span>the <span>quiet</span></span>   hill</p>""")

        assertEquals("Over the quiet hill", synced(text).single().text)
    }

    @Test
    fun `a line break stays inside the line`() {
        val text = doc("""<p begin="1s">First half<br/>second half</p>""")

        assertEquals("First half\nsecond half", synced(text).single().text)
    }

    @Test
    fun `XML entities and character references are decoded`() {
        val text = doc("""<p begin="1s">Rock &amp; roll &lt;3 &#233;t&#xE9;</p>""")

        assertEquals("Rock & roll <3 été", synced(text).single().text)
    }

    @Test
    fun `in a timed document lines without time are left out and empty timed lines are pauses`() {
        val lines = synced(doc("""<p begin="1s">A</p><p>No time</p><p begin="2s"></p><p begin="3s">B</p>"""))

        assertEquals(listOf("A", "", "B"), lines.map { it.text })
    }

    @Test
    fun `a document without times is plain text with stanzas apart`() {
        val text =
            """<tt xmlns="http://www.w3.org/ns/ttml"><body><div><p>One</p><p>Two</p></div>""" +
                """<div><p>Three</p><p/></div></body></tt>"""

        assertEquals(Lyrics.Plain("One\nTwo\n\nThree"), TtmlParser.parse(text))
    }

    @Test
    fun `a document without text gives none`() {
        assertNull(TtmlParser.parse("""<tt xmlns="http://www.w3.org/ns/ttml"><body><div><p/></div></body></tt>"""))
    }

    @Test
    fun `broken XML or another root element gives none and no error`() {
        assertNull(TtmlParser.parse("""<tt><body><p begin="1s">Open"""))
        assertNull(TtmlParser.parse("""<html><p begin="1s">Not lyrics</p></html>"""))
        assertNull(TtmlParser.parse("[00:01.00]Not XML"))
    }

    @Test
    fun `an external entity is not expanded`(
        @TempDir dir: File,
    ) {
        val secret = File(dir, "secret.txt").apply { writeText("TOP SECRET") }
        val text =
            """<?xml version="1.0"?><!DOCTYPE tt [<!ENTITY x SYSTEM "${secret.toURI()}">]>""" +
                """<tt xmlns="http://www.w3.org/ns/ttml"><body><div><p begin="1s">&x;</p></div></body></tt>"""

        val lyrics = TtmlParser.parse(text)

        assertFalse(lyrics.toString().contains("TOP SECRET"))
    }

    @Test
    fun `agents and backing vocals are kept`() {
        val text =
            doc(
                """<p begin="1s" ttm:agent="v1">Lead line<span ttm:role="x-bg">(echo)</span></p>""" +
                    """<p begin="2s" ttm:agent="v2">Second voice</p>""" +
                    """<p begin="3s" ttm:agent="v1000">Everyone</p>""" +
                    """<p begin="4s" ttm:agent="singer">Unknown</p>""",
            )

        val lines = synced(text)

        assertEquals(listOf(1, 2, LyricVoices.TOGETHER, null), lines.map { it.voice })
        assertEquals("Lead line", lines[0].text)
        assertEquals(LyricBackground("(echo)"), lines[0].background)
        assertNull(lines[1].background)
    }

    @Test
    fun `word times are kept and the words add up to the line`() {
        val text =
            doc(
                """<p begin="10.0" end="12.0" itunes:timing="Word">""" +
                    """<span begin="10.0" end="10.4">Walk</span> <span begin="10.4" end="11.0">the</span> """ +
                    """<span begin="11.0" end="12.0">line</span></p>""",
            )

        val line = synced(text).single()

        val expected =
            listOf(
                LyricWord("Walk ", 10_000, 10_400),
                LyricWord("the ", 10_400, 11_000),
                LyricWord("line", 11_000, 12_000),
            )
        assertEquals(expected, line.words)
        assertEquals(line.text, line.words.joinToString("") { it.text })
    }

    @Test
    fun `word times before the line count from the line`() {
        val text =
            doc("""<p begin="10s"><span begin="0s" end="0.5s">Hey</span> <span begin="0.5s" end="1s">you</span></p>""")

        assertEquals(listOf(10_000L, 10_500L), synced(text).single().words.map { it.startMs })
    }

    @Test
    fun `backing vocals keep their own word times`() {
        val text =
            doc(
                """<p begin="1s"><span begin="1s" end="2s">Main</span>""" +
                    """<span ttm:role="x-bg"><span begin="1.5s" end="1.8s">(oh</span> """ +
                    """<span begin="1.8s" end="2s">oh)</span></span></p>""",
            )

        val line = synced(text).single()

        assertEquals("Main", line.text)
        assertEquals(listOf(LyricWord("Main", 1_000, 2_000)), line.words)
        assertEquals(
            LyricBackground("(oh oh)", listOf(LyricWord("(oh ", 1_500, 1_800), LyricWord("oh)", 1_800, 2_000))),
            line.background,
        )
    }

    @Test
    fun `the root element is recognised with or without a prefix`() {
        assertTrue(TtmlParser.looksLikeTtml("""<?xml version="1.0"?><tt xmlns="x">"""))
        assertTrue(TtmlParser.looksLikeTtml("""<tt:tt xmlns:tt="x">"""))
        assertTrue(TtmlParser.looksLikeTtml("<tt>"))
        assertFalse(TtmlParser.looksLikeTtml("[00:01.00]<tttt> is not a tag"))
        assertFalse(TtmlParser.looksLikeTtml("Plain lyrics about a cat"))
    }
}
