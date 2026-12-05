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

/** One centered line in [style], made smaller when it is wider than the slide. */
@Composable
internal fun FittedLine(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val room = constraints.maxWidth
        val scale =
            remember(text, style, room, measurer) {
                fittedScale(measurer.measure(text, style, softWrap = false, maxLines = 1).size.width, room)
            }
        Text(
            text = text,
            style = style.copy(fontSize = style.fontSize * scale, lineHeight = style.lineHeight * scale),
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
        )
    }
}

/** The heading of a slide, up to two centered lines. */
@Composable
internal fun SlideTitle(text: String) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.displaySmall,
        color = MuzzzloColors.TextPrimary,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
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
        FittedLine(value, valueStyle, MuzzzloTheme.accent.accent)
        SlideText(caption, captionStyle)
    }
}
