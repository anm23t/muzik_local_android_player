package org.muzzzlo.player.core.model

import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.ErrorHandler
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.SAXParseException
import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToLong

/**
 * Reads lyrics in TTML (task 2.7.3), the format Apple Music and some lyric editors export.
 *
 * - Every `<p>` is a line, with `begin`, `end` or `dur`; times may be clock times (`00:01:02.345`, `1:02.345`,
 *   `00:01:02:15` with frames), offsets (`12.345s`, `500ms`, `2m`, `1h`, `30f`, `100t`) or plain seconds (`12.345`).
 *   Frames follow `ttp:frameRate` (30 when missing), ticks `ttp:tickRate` (1 when missing).
 * - The text of a line is put together from its text and its nested `<span>`; `<br/>` is a line break inside it,
 *   runs of white space are one space.
 * - A `<span>` with its own `begin` and `end` is a word (Apple's word timing, `itunes:timing="Word"`); its times are
 *   taken as absolute unless they lie before the line, then as relative to the line.
 * - `ttm:agent` gives the voice of the line: `v1`, `v2`, … and `v1000` for everyone ([LyricVoices.TOGETHER]); an id
 *   of another form gives no voice. A `<span ttm:role="x-bg">` is backing vocals: kept apart in
 *   [LyricLine.background].
 * - A document without any timed line is plain text, stanzas (`<div>`) apart by an empty line; in a timed document
 *   lines without time are left out, as LRC leaves out lines without a tag; an empty timed line is a pause.
 * - A document that is not well-formed XML gives null; DTDs and external entities are refused (no XXE).
 */
object TtmlParser {
    private val TT_ELEMENT = Regex("""<([A-Za-z_][\w.-]*:)?tt[\s>/]""")
    private val CLOCK = Regex("""^(\d+):(\d{1,2}):(\d{1,2})(?:(\.\d+)|:(\d+(?:\.\d+)?))?$""")
    private val MINUTES_CLOCK = Regex("""^(\d+):(\d{1,2})(\.\d+)?$""")
    private val OFFSET = Regex("""^(\d+(?:\.\d+)?)(h|ms|m|s|f|t)?$""")
    private val VOICE_ID = Regex("""^v(\d+)$""", RegexOption.IGNORE_CASE)
    private val SPACES = Regex("""[ \t\r\n]+""")
    private val DOCTYPE = Regex("""<!(DOCTYPE|ENTITY)""", RegexOption.IGNORE_CASE)

    private const val BYTE_ORDER_MARK = "\uFEFF"
    private const val DEFAULT_FRAME_RATE = 30.0
    private const val MS_PER_SECOND = 1000.0
    private const val SECONDS_PER_MINUTE = 60.0
    private const val SECONDS_PER_HOUR = 3600.0
    private const val CLOCK_SECONDS = 3
    private const val CLOCK_FRACTION = 4
    private const val CLOCK_FRAMES = 5

    /** True when [text] contains a TTML root element `<tt` (with or without a prefix). */
    fun looksLikeTtml(text: String): Boolean = TT_ELEMENT.containsMatchIn(text)

    /** The lyrics of the TTML document [text]; null when it has no text or cannot be read. */
    fun parse(text: String): Lyrics? {
        val root = readDocument(text) ?: return null
        val clock = Clock.of(root)
        val paragraphs = root.descendants("p").toList()
        val timed =
            paragraphs
                .mapIndexedNotNull { index, p -> lineOf(p, clock)?.let { index to it } }
                .sortedBy { it.second.timeMs }
        if (timed.isNotEmpty()) {
            val origin = SyncedOrigin.Ttml(text, timed.map { it.first })
            return Lyrics.Synced(timed.map { it.second }, LyricsFormat.TTML, origin)
        }
        val plain = plainTextOf(root)
        return if (plain.isBlank()) null else Lyrics.Plain(plain)
    }

    /**
     * The root element of [text], null when it is not a `tt` document. A document type declaration is refused before
     * parsing, on every platform: the parsers of the JDK and of Android differ in the features they support, and
     * lyrics never need a DTD.
     */
    internal fun readDocument(text: String): Element? {
        if (DOCTYPE.containsMatchIn(text)) return null
        val factory =
            DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                runCatching { isExpandEntityReferences = false }
                runCatching { isXIncludeAware = false }
                SAFE_FEATURES.forEach { (feature, value) -> runCatching { setFeature(feature, value) } }
                runCatching { setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "") }
                runCatching { setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "") }
            }
        return runCatching {
            val builder = factory.newDocumentBuilder()
            builder.setEntityResolver { _, _ -> throw SAXException("External entities are not read") }
            builder.setErrorHandler(SilentErrors)
            builder.parse(InputSource(StringReader(text.removePrefix(BYTE_ORDER_MARK)))).documentElement
        }.getOrNull()?.takeIf { it.localNameOrName() == "tt" }
    }

    /** Parse errors end the parse without printing anything. */
    private object SilentErrors : ErrorHandler {
        override fun warning(exception: SAXParseException) = Unit

        override fun error(exception: SAXParseException): Unit = throw exception

        override fun fatalError(exception: SAXParseException): Unit = throw exception
    }

    /** The line of the paragraph [p]; null when it has no time. */
    private fun lineOf(
        p: Element,
        clock: Clock,
    ): LyricLine? {
        val begin = clock.time(p.attr("begin")) ?: return null
        val end = clock.time(p.attr("end")) ?: clock.time(p.attr("dur"))?.let { begin + it }
        val main = Collector(clock, begin)
        val background = Collector(clock, begin)
        collect(p, main, background, inBackground = false)
        val backgroundText = background.text()
        return LyricLine(
            timeMs = begin,
            text = main.text(),
            endMs = end,
            voice = voiceOf(p.attr("agent")),
            words = main.words(),
            background =
                backgroundText.takeIf { it.isNotEmpty() }?.let {
                    LyricBackground(it, background.words())
                },
        )
    }

    /** Walks the content of [element], sending text to [main] or, inside an `x-bg` span, to [background]. */
    private fun collect(
        element: Element,
        main: Collector,
        background: Collector,
        inBackground: Boolean,
    ) {
        val children = element.childNodes
        for (index in 0 until children.length) {
            val child = children.item(index)
            val target = if (inBackground) background else main
            when (child.nodeType) {
                Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> target.text(child.nodeValue)
                Node.ELEMENT_NODE -> collectElement(child as Element, main, background, inBackground)
            }
        }
    }

    private fun collectElement(
        element: Element,
        main: Collector,
        background: Collector,
        inBackground: Boolean,
    ) {
        when (element.localNameOrName()) {
            "br" -> (if (inBackground) background else main).lineBreak()
            "span" -> {
                val isBackground = inBackground || element.attr("role") == "x-bg"
                if (element.isWord()) {
                    (if (isBackground) background else main).word(element)
                } else {
                    collect(element, main, background, isBackground)
                }
            }
            else -> collect(element, main, background, inBackground)
        }
    }

    /** A span with its own begin and end and only text in it is a timed word. */
    internal fun Element.isWord(): Boolean =
        attr("begin") != null && attr("end") != null &&
            (0 until childNodes.length).none { childNodes.item(it).nodeType == Node.ELEMENT_NODE }

    private fun voiceOf(agent: String?): Int? =
        agent?.trim()?.let { VOICE_ID.matchEntire(it) }?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }

    /** The text of a document without times: the paragraphs line by line, the stanzas apart by an empty line. */
    private fun plainTextOf(root: Element): String {
        val divs = root.descendants("div").toList().ifEmpty { listOf(root) }
        return divs.joinToString("\n\n") { div ->
            div.descendants("p").mapNotNull { p ->
                val collector = Collector(Clock.NONE, 0)
                collect(p, collector, Collector(Clock.NONE, 0), inBackground = false)
                collector.text().takeIf { it.isNotEmpty() }
            }.joinToString("\n")
        }.trim()
    }

    /** Puts together the text and the words of one line (or of its backing vocals). */
    private class Collector(
        private val clock: Clock,
        private val lineBeginMs: Long,
    ) {
        private val parts = mutableListOf<Part>()

        fun text(value: String) {
            parts += Part(value, null, null)
        }

        fun lineBreak() {
            parts += Part("\n", null, null)
        }

        fun word(span: Element) {
            val begin = clock.time(span.attr("begin")) ?: return text(span.textContent)
            val end = clock.time(span.attr("end")) ?: begin
            // Apple writes absolute times; TTML proper counts a span from its line.
            val relative = begin < lineBeginMs
            val start = if (relative) lineBeginMs + begin else begin
            val stop = if (relative) lineBeginMs + end else end
            parts += Part(span.textContent, start, stop.coerceAtLeast(start))
        }

        /** The text with runs of white space made one space, line breaks kept, trimmed at both ends. */
        fun text(): String = normalized().joinToString("") { it.text }.trim(' ', '\n')

        /** The timed words, each with the white space that follows it, so they add up to [text]. */
        fun words(): List<LyricWord> {
            val pieces = normalized()
            if (pieces.none { it.startMs != null }) return emptyList()
            val words = mutableListOf<LyricWord>()
            var pending = ""
            for (piece in pieces) {
                if (piece.startMs != null) {
                    words += LyricWord(pending + piece.text, piece.startMs, piece.endMs ?: piece.startMs)
                    pending = ""
                } else if (words.isEmpty()) {
                    pending += piece.text
                } else {
                    val last = words.removeAt(words.lastIndex)
                    words += last.copy(text = last.text + piece.text)
                }
            }
            return trimWords(words)
        }

        private fun normalized(): List<Part> {
            val result = mutableListOf<Part>()
            var previousEndsWithSpace = true
            for (part in parts) {
                var text = if (part.text == "\n") "\n" else SPACES.replace(part.text, " ")
                if (previousEndsWithSpace && text.startsWith(' ')) text = text.drop(1)
                if (text.isEmpty()) continue
                result += part.copy(text = text)
                previousEndsWithSpace = text.endsWith(' ') || text.endsWith('\n')
            }
            return result
        }

        private fun trimWords(words: List<LyricWord>): List<LyricWord> {
            if (words.isEmpty()) return words
            val first = words.first().let { it.copy(text = it.text.trimStart(' ', '\n')) }
            val trimmed = listOf(first) + words.drop(1)
            val last = trimmed.last().let { it.copy(text = it.text.trimEnd(' ', '\n')) }
            return (trimmed.dropLast(1) + last).filter { it.text.isNotEmpty() }
        }

        private data class Part(
            val text: String,
            val startMs: Long?,
            val endMs: Long?,
        )
    }

    /** Turns TTML time expressions into milliseconds, with the frame and tick rates of the document. */
    internal class Clock(
        private val frameRate: Double,
        private val tickRate: Double,
    ) {
        fun time(value: String?): Long? {
            val text = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val seconds = clockSeconds(text) ?: minutesSeconds(text) ?: offsetSeconds(text) ?: return null
            return (seconds * MS_PER_SECOND).roundToLong().coerceAtLeast(0)
        }

        private fun clockSeconds(text: String): Double? {
            val groups = CLOCK.matchEntire(text)?.groupValues ?: return null
            val hours = groups[1].toDouble() * SECONDS_PER_HOUR
            val minutes = groups[2].toDouble() * SECONDS_PER_MINUTE
            val fraction = groups[CLOCK_FRACTION].toDoubleOrNull() ?: 0.0
            val frames = groups[CLOCK_FRAMES].toDoubleOrNull()?.div(frameRate) ?: 0.0
            return hours + minutes + groups[CLOCK_SECONDS].toDouble() + fraction + frames
        }

        private fun minutesSeconds(text: String): Double? {
            val match = MINUTES_CLOCK.matchEntire(text) ?: return null
            val (minutes, seconds, fraction) = match.destructured
            return minutes.toDouble() * SECONDS_PER_MINUTE + seconds.toDouble() + (fraction.toDoubleOrNull() ?: 0.0)
        }

        private fun offsetSeconds(text: String): Double? {
            val match = OFFSET.matchEntire(text) ?: return null
            val number = match.groupValues[1].toDouble()
            return when (match.groupValues[2]) {
                "h" -> number * SECONDS_PER_HOUR
                "m" -> number * SECONDS_PER_MINUTE
                "ms" -> number / MS_PER_SECOND
                "f" -> number / frameRate
                "t" -> number / tickRate
                else -> number
            }
        }

        companion object {
            val NONE = Clock(DEFAULT_FRAME_RATE, 1.0)

            fun of(root: Element): Clock {
                val frameRate = root.attr("frameRate")?.toDoubleOrNull()?.takeIf { it > 0 } ?: DEFAULT_FRAME_RATE
                val multiplier =
                    root.attr("frameRateMultiplier")?.trim()?.split(' ')?.mapNotNull { it.toDoubleOrNull() }
                        ?.takeIf { it.size == 2 && it[1] > 0 }?.let { it[0] / it[1] } ?: 1.0
                val tickRate = root.attr("tickRate")?.toDoubleOrNull()?.takeIf { it > 0 } ?: 1.0
                return Clock(frameRate * multiplier, tickRate)
            }
        }
    }

    /** Features that keep the parser from reading DTDs and external entities; each is tried, some parsers lack them. */
    private val SAFE_FEATURES =
        listOf(
            "http://apache.org/xml/features/disallow-doctype-decl" to true,
            "http://xml.org/sax/features/external-general-entities" to false,
            "http://xml.org/sax/features/external-parameter-entities" to false,
            "http://apache.org/xml/features/nonvalidating/load-external-dtd" to false,
            XMLConstants.FEATURE_SECURE_PROCESSING to true,
        )
}

/** The attribute whose local name is [localName], in any namespace or none. */
internal fun Element.attr(localName: String): String? {
    val attributes = attributes
    for (index in 0 until attributes.length) {
        val node = attributes.item(index)
        if (node.localNameOrName() == localName) return node.nodeValue
    }
    return null
}

internal fun Node.localNameOrName(): String = localName ?: nodeName.substringAfter(':')

/** Every element below this one whose local name is [localName], in document order. */
internal fun Element.descendants(localName: String): Sequence<Element> =
    sequence {
        val children = childNodes
        for (index in 0 until children.length) {
            val child = children.item(index) as? Element ?: continue
            if (child.localNameOrName() == localName) yield(child)
            yieldAll(child.descendants(localName))
        }
    }
