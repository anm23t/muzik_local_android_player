package org.muzzzlo.player.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.muzzzlo.player.core.designsystem.component.ChoiceChip
import org.muzzzlo.player.core.designsystem.component.OutlinedPanel
import org.muzzzlo.player.core.designsystem.component.PillButton
import org.muzzzlo.player.core.designsystem.component.RoundIconButton
import org.muzzzlo.player.core.designsystem.component.RoundIconButtonSize
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.designsystem.theme.MuzzzloTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import org.muzzzlo.player.core.designsystem.R as DesignR

/**
 * The summary button of the statistics screen (tasks 2.5.13, 2.6.7, no mockup, DESIGN.md, section 7): a framed
 * panel as the totals, "Week / Month / Year" chips on their own row, the period between arrows (the current one by
 * default, no arrow into the future), a line "Opens on …" for a year that is not open yet and "Open", which is off
 * while the period has no listens or is not open.
 *
 * @param onOpen opens the slides of the period with this `CalendarPeriod.key`.
 */
@Composable
internal fun SummaryPanel(
    onOpen: (String) -> Unit,
    viewModel: SummaryPickerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    OutlinedPanel {
        Text(
            text = stringResource(R.string.summary_button_title),
            style = MaterialTheme.typography.titleMedium,
            color = MuzzzloColors.TextPrimary,
        )
        // On its own row since "Year" joined (task 2.6.7): three chips and the title did not fit a narrow phone.
        Row(horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.SmallGap)) {
            SummaryKind.entries.forEach { kind ->
                ChoiceChip(
                    text = stringResource(kindName(kind)),
                    selected = kind == state.kind,
                    onClick = { viewModel.onKindChosen(kind) },
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.ItemGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(
                icon = DesignR.drawable.ic_chevron_left,
                contentDescription = stringResource(R.string.summary_previous),
                onClick = viewModel::onPrevious,
                size = RoundIconButtonSize.Small,
            )
            Text(
                text = periodTitle(state.period),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                color = MuzzzloColors.TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // The back chevron mirrored: the icon set has no right one of this size.
            RoundIconButton(
                icon = DesignR.drawable.ic_chevron_left,
                contentDescription = stringResource(R.string.summary_next),
                onClick = viewModel::onNext,
                modifier = Modifier.scale(scaleX = -1f, scaleY = 1f),
                size = RoundIconButtonSize.Small,
                enabled = state.canGoNext,
            )
        }
        state.opensOn?.let { day ->
            Text(
                text = stringResource(R.string.summary_opens_on, openingDay(day)),
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodyMedium,
                color = MuzzzloTheme.accent.accent,
                textAlign = TextAlign.Center,
            )
        }
        // On its own row: next to the arrows a month name ("September 2026") had to wrap.
        PillButton(
            text = stringResource(R.string.summary_open),
            onClick = { onOpen(state.period.key) },
            enabled = state.canOpen,
            wide = true,
        )
    }
}

private fun kindName(kind: SummaryKind): Int =
    when (kind) {
        SummaryKind.WEEK -> R.string.summary_kind_week
        SummaryKind.MONTH -> R.string.summary_kind_month
        SummaryKind.YEAR -> R.string.summary_kind_year
    }

/** "14 December" / "14 декабря". */
@Composable
private fun openingDay(day: LocalDate): String =
    day.format(DateTimeFormatter.ofPattern("d MMMM", LocalConfiguration.current.locales[0]))
