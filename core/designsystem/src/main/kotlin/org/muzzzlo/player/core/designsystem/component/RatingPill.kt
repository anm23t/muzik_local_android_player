package org.muzzzlo.player.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import org.muzzzlo.player.core.designsystem.R
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens

/**
 * The rating of an album on a rounded pill colored by its [RatingBand] (task 2.7.13, no mockup, see DESIGN.md,
 * section 7): a white star and the number, "8.7". Track rows keep the plain [RatingBadge].
 */
@Composable
fun RatingPill(
    ratingTenths: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(MuzzzloDimens.PillShape)
            .background(ratingBandColor(RatingBand.of(ratingTenths)))
            .padding(PillPadding),
        horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.TinyGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_star_filled),
            contentDescription = null,
            modifier = Modifier.size(MuzzzloDimens.SmallIcon),
            tint = MuzzzloColors.TextPrimary,
        )
        Text(
            text = RatingScale.format(ratingTenths),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MuzzzloColors.TextPrimary,
            maxLines = 1,
        )
    }
}

/** The pill color of a rating band. */
fun ratingBandColor(band: RatingBand): Color =
    when (band) {
        RatingBand.PERFECT -> MuzzzloColors.RatingPerfect
        RatingBand.HIGH -> MuzzzloColors.RatingHigh
        RatingBand.MIDDLE -> MuzzzloColors.RatingMiddle
        RatingBand.LOW -> MuzzzloColors.RatingLow
        RatingBand.BOTTOM -> MuzzzloColors.RatingBottom
    }

private val PillPadding = PaddingValues(horizontal = MuzzzloDimens.SmallGap, vertical = MuzzzloDimens.TinyGap)
