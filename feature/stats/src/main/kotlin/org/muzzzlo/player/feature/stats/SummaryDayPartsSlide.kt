package org.muzzzlo.player.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import org.muzzzlo.player.core.designsystem.component.ProgressBar
import org.muzzzlo.player.core.designsystem.component.SectionTitle
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.designsystem.theme.MuzzzloTheme
import org.muzzzlo.player.core.model.DayPart
import org.muzzzlo.player.core.model.DayPartsHighlight
import kotlin.math.roundToInt

private const val PERCENT = 100

/** The width of the names of the parts of the day, in shares of the slide. */
private const val DAY_PART_LABEL_SHARE = 0.3f

/** The part of the day with the most listens and a bar with the share of every part. */
@Composable
internal fun ColumnScope.DayPartsSlide(parts: DayPartsHighlight) {
    SectionTitle(stringResource(R.string.summary_day_parts_title))
    Spacer(Modifier.weight(1f))
    Text(
        text = stringResource(topPartText(parts.top)),
        style = MaterialTheme.typography.headlineMedium,
        color = MuzzzloTheme.accent.accent,
    )
    Spacer(Modifier.weight(1f))
    val total = parts.plays.values.sum().coerceAtLeast(1)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val labelWidth = maxWidth * DAY_PART_LABEL_SHARE
        Column(verticalArrangement = Arrangement.spacedBy(MuzzzloDimens.RowGap)) {
            DayPart.entries.forEach { part ->
                DayPartRow(part, parts.plays.getValue(part), total, highlighted = part == parts.top, labelWidth)
            }
        }
    }
    Spacer(Modifier.weight(1f))
}

@Composable
private fun DayPartRow(
    part: DayPart,
    plays: Int,
    total: Int,
    highlighted: Boolean,
    labelWidth: Dp,
) {
    val share = plays.toFloat() / total
    Row(
        horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.ContentGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(partName(part)),
            modifier = Modifier.width(labelWidth),
            style = MaterialTheme.typography.titleSmall,
            color = if (highlighted) MuzzzloTheme.accent.accent else MuzzzloColors.TextPrimary,
            maxLines = 1,
        )
        ProgressBar(progress = share, modifier = Modifier.weight(1f))
        Text(
            text = stringResource(R.string.summary_percent, (share * PERCENT).roundToInt()),
            modifier = Modifier.width(MuzzzloDimens.ButtonMedium),
            style = MaterialTheme.typography.bodyMedium,
            color = MuzzzloColors.TextSecondary,
            textAlign = TextAlign.End,
        )
    }
}

private fun partName(part: DayPart): Int =
    when (part) {
        DayPart.MORNING -> R.string.summary_day_part_morning
        DayPart.AFTERNOON -> R.string.summary_day_part_afternoon
        DayPart.EVENING -> R.string.summary_day_part_evening
        DayPart.NIGHT -> R.string.summary_day_part_night
    }

private fun topPartText(part: DayPart): Int =
    when (part) {
        DayPart.MORNING -> R.string.summary_day_part_top_morning
        DayPart.AFTERNOON -> R.string.summary_day_part_top_afternoon
        DayPart.EVENING -> R.string.summary_day_part_top_evening
        DayPart.NIGHT -> R.string.summary_day_part_top_night
    }
