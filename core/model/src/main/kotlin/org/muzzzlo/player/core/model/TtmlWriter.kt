package org.muzzzlo.player.core.model

import org.muzzzlo.player.core.model.LyricsWriter.escape
import org.muzzzlo.player.core.model.LyricsWriter.ttmlTime
import org.w3c.dom.Attr
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.StringWriter
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

/**
 * The TTML part of [LyricsWriter] (task 2.7.6). With the source document, the document is kept and only `begin`,
 * `end` (instead of `dur`) and the word times of the `<p>` of each line change; without one, a new document with the
 * lines, their voices (`ttm:agent` with the agents in the head), backing vocals (`x-bg`) and word times.
 */
internal object TtmlWriter {
    private const val TTML_NS = "http://www.w3.org/ns/ttml"
    private const val TTM_NS = "http://www.w3.org/ns/ttml#metadata"

    /** [lyrics] as a TTML document. */
    fun write(lyrics: Lyrics.Synced): String {
        val origin = lyrics.origin as? SyncedOrigin.Ttml
        val root = origin?.let { TtmlParser.readDocument(it.document) }
        return if (origin != null && root != null) {
            updated(root, lyrics.lines, origin.paragraphs)
        } else {
            newDocument(lyrics.lines)
        }
    }

    /** The source document with the times of [lines] put into their paragraphs. */
    private fun updated(
        root: Element,
        lines: List<LyricLine>,
        paragraphs: List<Int>,
    ): String {
        val all = root.descendants("p").toList()
        lines.forEachIndexed { index, line ->
            val p = paragraphs.getOrNull(index)?.let(all::getOrNull) ?: return@forEachIndexed
            setTime(p, "begin", line.timeMs)
            p.removeTiming("dur")
            val end = line.endMs ?: lines.getOrNull(index + 1)?.timeMs
            if (end != null) setTime(p, "end", end)
            val (mainSpans, backgroundSpans) = wordSpans(p)
            applyWords(mainSpans, line.words)
            applyWords(backgroundSpans, line.background?.words.orEmpty())
        }
        return serialize(root)
    }

    /** The word spans of [p] in document order, apart for the main text and the backing vocals. */
    private fun wordSpans(p: Element): Pair<List<Element>, List<Element>> {
        val main = mutableListOf<Element>()
        val background = mutableListOf<Element>()
        collectSpans(p, inBackground = false, main, background)
        return main to background
    }

    private fun collectSpans(
        element: Element,
        inBackground: Boolean,
        main: MutableList<Element>,
        background: MutableList<Element>,
    ) {
        val spans = (0 until element.childNodes.length).mapNotNull { element.childNodes.item(it) as? Element }
        spans.filter { it.localNameOrName() == "span" }.forEach { span ->
            val isBackground = inBackground || span.attr("role") == "x-bg"
            when {
                !with(TtmlParser) { span.isWord() } -> collectSpans(span, isBackground, main, background)
                isBackground -> background += span
                else -> main += span
            }
        }
    }

    /** Gives the spans the times of [words] one by one; nothing changes when their counts differ. */
    private fun applyWords(
        spans: List<Element>,
        words: List<LyricWord>,
    ) {
        if (spans.size != words.size) return
        spans.zip(words).forEach { (span, word) ->
            setTime(span, "begin", word.startMs)
            setTime(span, "end", word.endMs)
        }
    }

    /** Sets the timing attribute [name] in whatever namespace the element already uses for it, or none. */
    private fun setTime(
        element: Element,
        name: String,
        ms: Long,
    ) {
        val existing = element.attributeNamed(name)
        val value = ttmlTime(ms)
        if (existing != null) existing.nodeValue = value else element.setAttribute(name, value)
    }

    private fun serialize(root: Element): String {
        val transformer = TransformerFactory.newInstance().newTransformer()
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8")
        transformer.setOutputProperty(OutputKeys.INDENT, "no")
        val writer = StringWriter()
        transformer.transform(DOMSource(root.ownerDocument), StreamResult(writer))
        return writer.toString()
    }

    /** A new TTML document for lyrics that come from no TTML source. */
    private fun newDocument(lines: List<LyricLine>): String {
        val voices = lines.mapNotNull { it.voice }.distinct().sorted()
        val out = StringBuilder()
        out.append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        out.append("""<tt xmlns="$TTML_NS" xmlns:ttm="$TTM_NS">""")
        if (voices.isNotEmpty()) {
            out.append("<head><metadata>")
            voices.forEach { voice ->
                val type = if (voice == LyricVoices.TOGETHER) "group" else "person"
                out.append("""<ttm:agent type="$type" xml:id="v$voice"/>""")
            }
            out.append("</metadata></head>")
        }
        out.append("<body><div>")
        lines.forEachIndexed { index, line ->
            out.append("""<p begin="${ttmlTime(line.timeMs)}"""")
            val end = line.endMs ?: lines.getOrNull(index + 1)?.timeMs
            if (end != null) out.append(""" end="${ttmlTime(end)}"""")
            line.voice?.let { out.append(""" ttm:agent="v$it"""") }
            out.append('>')
            appendText(out, line.text, line.words)
            line.background?.let { background ->
                out.append("""<span ttm:role="x-bg">""")
                appendText(out, background.text, background.words)
                out.append("</span>")
            }
            out.append("</p>")
        }
        out.append("</div></body></tt>\n")
        return out.toString()
    }

    private fun appendText(
        out: StringBuilder,
        text: String,
        words: List<LyricWord>,
    ) {
        if (words.isEmpty()) {
            out.append(escape(text).replace("\n", "<br/>"))
            return
        }
        words.forEach { word ->
            val core = word.text.trimEnd()
            out.append("""<span begin="${ttmlTime(word.startMs)}"""")
            out.append(""" end="${ttmlTime(word.endMs)}">""")
            out.append(escape(core)).append("</span>")
            out.append(escape(word.text.substring(core.length)).replace("\n", "<br/>"))
        }
    }
}

/** Removes the attribute whose local name is [name], in any namespace. */
private fun Element.removeTiming(name: String) {
    (attributeNamed(name) as? Attr)?.let(::removeAttributeNode)
}

/** The attribute node whose local name is [name], in any namespace or none. */
private fun Element.attributeNamed(name: String): Node? =
    (0 until attributes.length).map(attributes::item).firstOrNull { it.localNameOrName() == name }
