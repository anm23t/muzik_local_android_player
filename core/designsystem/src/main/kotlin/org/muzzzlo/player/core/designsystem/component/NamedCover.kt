package org.muzzzlo.player.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.designsystem.theme.PlayfairDisplay

/**
 * What a generated playlist shows as its cover (task 2.7.11): the artist photo at [photoPath], else the cover of the
 * album [albumId], else the gradient at [gradient]. The design system does not know the model, so it takes values.
 */
fun generatedCoverSource(
    photoPath: String?,
    albumId: Long?,
    gradient: Int,
): CoverSource =
    when {
        photoPath != null -> CoverSource.File(photoPath)
        albumId != null -> CoverSource.Album(albumId)
        else -> CoverSource.Gradient(gradient)
    }

/**
 * The cover of a generated playlist with its [name] over a picture (task 2.7.11, no mockup, `DESIGN.md`, section 7):
 * Playfair Display on a darkening at the bottom, so the name reads on any picture. A gradient cover stays as it is,
 * without the name over it.
 */
@Composable
fun NamedCover(
    source: CoverSource,
    name: String,
    modifier: Modifier = Modifier,
    shape: Shape = MuzzzloDimens.RowShape,
) {
    if (source is CoverSource.Gradient) {
        CoverImage(source, modifier, shape)
        return
    }
    Box(modifier) {
        CoverImage(source, Modifier.matchParentSize(), shape)
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, MuzzzloColors.CoverScrim)))
                .padding(start = NAME_PADDING, end = NAME_PADDING, top = NAME_TOP_PADDING, bottom = NAME_PADDING),
        ) {
            // The name stands under the tile and next to the card cover too, so a screen reader skips this copy.
            Text(
                text = name,
                modifier = Modifier.clearAndSetSemantics {},
                style =
                    MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = PlayfairDisplay,
                        fontWeight = FontWeight.Bold,
                        fontSize = NAME_SIZE,
                        lineHeight = NAME_LINE_HEIGHT,
                    ),
                color = MuzzzloColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val NAME_PADDING = 8.dp
private val NAME_TOP_PADDING = 24.dp
private val NAME_SIZE = 14.sp
private val NAME_LINE_HEIGHT = 18.sp
