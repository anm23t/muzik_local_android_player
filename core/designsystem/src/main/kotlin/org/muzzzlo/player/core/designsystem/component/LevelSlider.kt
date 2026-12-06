package org.muzzzlo.player.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.designsystem.theme.MuzzzloTheme

/**
 * A horizontal slider in the look of the player's progress bar (3:20): the 8 high rounded track, the accent fill up
 * to the value and a round accent thumb at its end (task 2.7.2, no mockup). A tap or a drag reports the raw value
 * under the finger on every move, so the caller can snap it and apply it at once.
 *
 * @param value the shown value, inside [range].
 * @param label what the slider sets, for accessibility; [valueText] is read as its state.
 */
@Composable
fun LevelSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    label: String,
    valueText: String,
    modifier: Modifier = Modifier,
) {
    val change by rememberUpdatedState(onValueChange)
    val span = (range.endInclusive - range.start).takeIf { it > 0f } ?: 1f
    val share = ((value - range.start) / span).coerceIn(0f, 1f)

    fun valueAt(
        x: Float,
        width: Int,
    ): Float = range.start + (if (width <= 0) 0f else (x / width).coerceIn(0f, 1f)) * span
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(MuzzzloDimens.ButtonSmall)
            .semantics {
                contentDescription = label
                stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(value, range)
                setProgress { target ->
                    change(target.coerceIn(range.start, range.endInclusive))
                    true
                }
            }.pointerInput(range) { detectTapGestures { change(valueAt(it.x, size.width)) } }
            .pointerInput(range) {
                detectHorizontalDragGestures { pointer, _ -> change(valueAt(pointer.position.x, size.width)) }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val thumb = MuzzzloDimens.IconMedium
        Box(
            Modifier
                .fillMaxWidth()
                .height(MuzzzloDimens.ProgressThick)
                .clip(MuzzzloDimens.PillShape)
                .background(MuzzzloColors.Outline),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(share)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(percent = 50))
                    .background(MuzzzloTheme.accent.accent),
            )
        }
        Box(
            Modifier
                .padding(start = (maxWidth - thumb) * share)
                .size(thumb)
                .clip(CircleShape)
                .background(MuzzzloTheme.accent.accent),
        )
    }
}
