package org.muzzzlo.player.feature.player

import android.os.SystemClock
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import org.muzzzlo.player.core.model.LyricWord
import org.muzzzlo.player.core.model.PositionClock
import org.muzzzlo.player.core.model.WordHighlight

/**
 * What the lyrics need to know of the playback to move the word fill between position updates (task 2.7.5).
 *
 * @property positionMs the position the player reported last.
 * @property durationMs the length of the track; 0 while unknown.
 */
internal data class LyricsPlayback(
    val positionMs: Long,
    val isPlaying: Boolean = false,
    val speed: Float = 1f,
    val durationMs: Long = 0,
)

/**
 * The playback position on every frame: the reported position moved on by the time since the report at the playback
 * speed ([PositionClock]). Paused, it stands; a seek starts the count again from the new report. A report a little
 * behind the position already shown does not pull the fill back ([PositionClock.smoothed]).
 */
@Composable
internal fun rememberFramePosition(playback: LyricsPlayback): State<Long> {
    val frame = remember { mutableLongStateOf(playback.positionMs) }
    LaunchedEffect(playback) {
        val reported = playback.positionMs
        val base = if (playback.isPlaying) PositionClock.smoothed(frame.longValue, reported) else reported
        val reportedAt = SystemClock.uptimeMillis()
        frame.longValue = base
        if (!playback.isPlaying) return@LaunchedEffect
        while (true) {
            withFrameNanos {
                frame.longValue =
                    PositionClock.positionAt(
                        base,
                        reportedAt,
                        SystemClock.uptimeMillis(),
                        isPlaying = true,
                        speed = playback.speed,
                        durationMs = playback.durationMs,
                    )
            }
        }
    }
    return frame
}

/** Colors of the word fill: words sung, the word being filled, words to come. */
internal data class WordFillColors(
    val sung: Color,
    val filling: Color,
    val coming: Color,
)

/**
 * A line of lyrics lit word by word (task 2.7.5, no mockup): the words to come in [WordFillColors.coming], the word
 * being sung fills with [WordFillColors.filling] from left to right over its time (white since task 2.7.14), the
 * words sung take the color of the current line. The text is laid out once; every frame only redraws the laid-out
 * text clipped to the parts, reading [position] in the draw phase, so nothing is composed or measured again.
 * [words] must add up to [text]; otherwise the line is drawn whole in the sung color.
 */
@Composable
internal fun WordFillText(
    text: String,
    words: List<LyricWord>,
    position: State<Long>,
    style: TextStyle,
    colors: WordFillColors,
    textAlign: TextAlign,
    modifier: Modifier = Modifier,
) {
    val starts = remember(text, words) { wordStarts(text, words) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val cache = remember(text, words) { SungPathCache() }
    Text(
        text = text,
        modifier =
            modifier.fillMaxWidth().drawWithContent {
                val laidOut = layout
                if (starts == null || laidOut == null) {
                    drawContent()
                    return@drawWithContent
                }
                drawContent()
                drawFill(laidOut, words, starts, position.value, colors, cache)
            },
        style = style,
        color = if (starts == null) colors.sung else colors.coming,
        textAlign = textAlign,
        onTextLayout = { layout = it },
    )
}

/** Where each word starts in [text]; null when the words do not add up to it. */
internal fun wordStarts(
    text: String,
    words: List<LyricWord>,
): List<Int>? {
    if (words.isEmpty() || words.joinToString("") { it.text } != text) return null
    var offset = 0
    return words.map { word -> offset.also { offset += word.text.length } }
}

private fun DrawScope.drawFill(
    layout: TextLayoutResult,
    words: List<LyricWord>,
    starts: List<Int>,
    positionMs: Long,
    colors: WordFillColors,
    cache: SungPathCache,
) {
    val index = WordHighlight.wordAt(words, positionMs)
    if (index < 0) return
    val start = starts[index]
    if (start > 0) clipPath(cache.pathBefore(layout, start)) { drawText(layout, color = colors.sung) }
    val word = words[index]
    val end = start + word.text.trimEnd().length
    if (end <= start) return
    val bounds = layout.getPathForRange(start, end).getBounds()
    val fill = WordHighlight.fillOf(word, positionMs)
    clipRect(bounds.left, bounds.top, bounds.left + bounds.width * fill, bounds.bottom) {
        drawText(layout, color = colors.filling)
    }
}

/** The outline of the text before the current word, kept while the word and the layout stay the same. */
private class SungPathCache {
    private var layout: TextLayoutResult? = null
    private var end = -1
    private var path = Path()

    fun pathBefore(
        current: TextLayoutResult,
        offset: Int,
    ): Path {
        if (current !== layout || offset != end) {
            layout = current
            end = offset
            path = current.getPathForRange(0, offset)
        }
        return path
    }
}
