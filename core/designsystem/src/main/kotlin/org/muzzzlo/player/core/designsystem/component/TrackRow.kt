package org.muzzzlo.player.core.designsystem.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import org.muzzzlo.player.core.designsystem.R
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.designsystem.theme.MuzzzloTheme

/**
 * Track row of the album card (4:337), the current track is highlighted as in 4:361.
 *
 * @param enabled false makes the row ignore taps (a track without a file).
 * @param number track number shown on the left ("01"), null hides the column.
 * @param subtitle artists under the title, null hides the line (album card shows only titles).
 * @param cover cover slot on the left (40 dp, rounded as the row), null hides it. Not in the mockup, see DESIGN.md.
 * @param onMoreClick opens the track menu; null hides the "more" button.
 * @param trailing extra controls before the "more" button (for example the queue drag handle).
 * @param transparent no fill under a row that is not current, so the live background shows through (the album card).
 * @param selected the row is picked in a list (task 2.7.8): the elevated fill with an accent border.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    number: String? = null,
    subtitle: String? = null,
    cover: (@Composable (Modifier) -> Unit)? = null,
    isCurrent: Boolean = false,
    onMoreClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    ratingTenths: Int? = null,
    trailing: @Composable RowScope.() -> Unit = {},
    transparent: Boolean = false,
    selected: Boolean = false,
) {
    val accent = MuzzzloTheme.accent
    val textColor = if (isCurrent) accent.accent else MuzzzloColors.TextPrimary
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = MuzzzloDimens.TrackRowMinHeight)
            .clip(MuzzzloDimens.RowShape)
            .then(rowFill(selected, isCurrent, transparent, accent.container, accent.accent))
            .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick)
            .padding(start = MuzzzloDimens.RowPadding, end = MuzzzloDimens.RowEndPadding),
        horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.ItemGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (number != null) {
            Text(
                text = number,
                modifier = Modifier.width(MuzzzloDimens.TrackNumberWidth),
                style = MaterialTheme.typography.bodySmall,
                color = if (isCurrent) accent.accent else MuzzzloColors.TextSecondary,
                maxLines = 1,
            )
        }
        if (cover != null) {
            cover(Modifier.size(MuzzzloDimens.MiniPlayerCover).clip(MuzzzloDimens.RowShape))
        }
        Column(Modifier.weight(1f).padding(vertical = MuzzzloDimens.RowPadding)) {
            Text(
                text = title,
                style =
                    MaterialTheme.typography.bodyLarge.let {
                        if (isCurrent) it.copy(fontWeight = FontWeight.SemiBold) else it
                    },
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MuzzzloColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (ratingTenths != null) RatingBadge(ratingTenths)
        if (isCurrent) NowPlayingIndicator()
        trailing()
        if (onMoreClick != null) TrackMenuButton(onClick = onMoreClick)
    }
}

/** The rating of a track in a row: a small star and the number, "6.7". Not in the mockup, see DESIGN.md, section 7. */
@Composable
fun RatingBadge(
    ratingTenths: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.TinyGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_star),
            contentDescription = null,
            modifier = Modifier.size(MuzzzloDimens.SmallIcon),
            tint = MuzzzloTheme.accent.accent,
        )
        Text(
            text = RatingScale.format(ratingTenths),
            style = MaterialTheme.typography.bodySmall,
            color = MuzzzloColors.TextSecondary,
            maxLines = 1,
        )
    }
}

/** Three static level bars next to the current track (4:364). */
@Composable
fun NowPlayingIndicator(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.designsystem_now_playing)
    Row(
        modifier.semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.TinyGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MuzzzloDimens.LevelBarHeights.forEach { height ->
            Box(
                Modifier
                    .size(width = MuzzzloDimens.LevelBarWidth, height = height)
                    .clip(RoundedCornerShape(MuzzzloDimens.LevelBarRadius))
                    .background(MuzzzloTheme.accent.accent),
            )
        }
    }
}

/** The "more" button of a track row: opens [TrackActionsMenu]. Not in the mockup, see DESIGN.md, section 7. */
@Composable
fun TrackMenuButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RoundIconButton(
        icon = R.drawable.ic_more_horizontal,
        contentDescription = stringResource(R.string.designsystem_track_menu),
        onClick = onClick,
        modifier = modifier,
        size = RoundIconButtonSize.Small,
        containerColor = MuzzzloColors.Surface,
    )
}

/** The fill of a track row and, for a picked row (task 2.7.8), its accent border. */
private fun rowFill(
    selected: Boolean,
    isCurrent: Boolean,
    transparent: Boolean,
    currentFill: Color,
    border: Color,
): Modifier =
    when {
        selected ->
            Modifier
                .background(MuzzzloColors.SurfaceElevated)
                .border(MuzzzloDimens.BorderWidth, border, MuzzzloDimens.RowShape)
        isCurrent -> Modifier.background(currentFill)
        transparent -> Modifier
        else -> Modifier.background(MuzzzloColors.Surface)
    }
