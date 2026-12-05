package org.muzzzlo.player.feature.stats

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloTheme

// The words of the summary slides: all of them centered (task 2.6.11, the owner's remarks).

/** How much a line [textWidth] wide has to shrink to go into [room]; 1 when it fits or there is nothing to fit. */
internal fun fittedScale(
    textWidth: Int,
    room: Int,
): Float = if (textWidth <= room || room <= 0) 1f else room.toFloat() / textWidth

/**
 * Centered text in [style] that breaks only where [text] has a line break, made smaller when its widest line does
 * not fit the slide.
 */
@Composable
internal fun FittedText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val lines = text.count { it == '\n' } + 1
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val room = constraints.maxWidth
        val scale =
            remember(text, style, room, measurer) {
                fittedScale(measurer.measure(text, style, softWrap = false, maxLines = lines).size.width, room)
            }
        Text(
            text = text,
            style = style.copy(fontSize = style.fontSize * scale, lineHeight = style.lineHeight * scale),
            color = color,
            textAlign = TextAlign.Center,
            maxLines = lines,
            softWrap = false,
            overflow = TextOverflow.Visible,
        )
    }
}

/** The heading of a slide: whole in its lines, never wrapped inside one or cut. */
@Composable
internal fun SlideTitle(
    text: String,
    style: TextStyle = MaterialTheme.typography.displaySmall,
    color: Color = MuzzzloColors.TextPrimary,
) {
    FittedText(text, style, color)
}

/** A text of a slide, centered, cut after [maxLines]. */
@Composable
internal fun SlideText(
    text: String,
    style: TextStyle,
    color: Color = MuzzzloColors.TextPrimary,
    maxLines: Int = 2,
) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth(),
        style = style,
        color = color,
        textAlign = TextAlign.Center,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A big number or name in the accent with its caption under it. */
@Composable
internal fun BigFigure(
    value: String,
    caption: String,
    modifier: Modifier = Modifier,
    valueStyle: TextStyle = MaterialTheme.typography.displaySmall,
    captionStyle: TextStyle = MaterialTheme.typography.titleSmall,
) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        FittedText(value, valueStyle, MuzzzloTheme.accent.accent)
        SlideText(caption, captionStyle)
    }
}
