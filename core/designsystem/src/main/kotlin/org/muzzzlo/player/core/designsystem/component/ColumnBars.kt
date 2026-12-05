package org.muzzzlo.player.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.designsystem.theme.MuzzzloTheme

/**
 * Vertical bars side by side with a short label under each (task 2.6.8, no mockup, DESIGN.md, section 7): the time
 * of each month on a summary slide. The bars are as thick as the player progress bar and rounded like it; the
 * highest value fills the height, an empty one is a dot; the bar at [highlighted] is in the accent, the rest in the
 * color of the border.
 *
 * @param values not negative; all zero draws empty tracks.
 */
@Composable
fun ColumnBars(
    values: List<Float>,
    labels: List<String>,
    highlighted: Int?,
    modifier: Modifier = Modifier,
) {
    val highest = values.maxOrNull()?.takeIf { it > 0f } ?: 1f
    Row(modifier, horizontalArrangement = Arrangement.SpaceBetween) {
        values.forEachIndexed { index, value ->
            Column(
                Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(MuzzzloDimens.SmallGap),
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier
                            .width(MuzzzloDimens.ProgressThick)
                            .fillMaxHeight((value / highest).coerceIn(0f, 1f))
                            // An empty month stays a dot, so the row of months keeps its rhythm.
                            .heightIn(min = MuzzzloDimens.ProgressThick)
                            .clip(MuzzzloDimens.PillShape)
                            .background(barColor(index == highlighted)),
                    )
                }
                Text(
                    text = labels.getOrElse(index) { "" },
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (index == highlighted) MuzzzloTheme.accent.accent else MuzzzloColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun barColor(highlighted: Boolean) = if (highlighted) MuzzzloTheme.accent.accent else MuzzzloColors.Outline
