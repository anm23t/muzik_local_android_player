package org.muzzzlo.player.feature.library

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.muzzzlo.player.core.designsystem.component.ActionRow
import org.muzzzlo.player.core.designsystem.component.LocalTrackDeleter
import org.muzzzlo.player.core.designsystem.component.OutlinedPanel
import org.muzzzlo.player.core.designsystem.component.RoundIconButton
import org.muzzzlo.player.core.designsystem.component.RoundIconButtonSize
import org.muzzzlo.player.core.designsystem.component.ScreenFrame
import org.muzzzlo.player.core.designsystem.component.SectionTitle
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.model.DuplicateGroup
import org.muzzzlo.player.core.model.DuplicateTrack
import org.muzzzlo.player.core.designsystem.R as DesignR

/**
 * The duplicates of the library (task 2.7.10, no mockup, DESIGN.md, section 7): each group in a panel of the artist
 * card (33:714), a row per copy with its format, bitrate, size, folder and plays and the delete button, then
 * "Not duplicates". Deleting goes through the app's track deleter with its warnings; the copy that stays takes over
 * the listens, the favorite, the rating and the playlist places of the deleted one.
 */
@Composable
fun DuplicatesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DuplicatesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val deleter = LocalTrackDeleter.current
    ScreenFrame(modifier) {
        ScreenHeader(onBack = onBack)
        SectionTitle(stringResource(R.string.duplicates_title))
        val groups = state.groups
        when {
            groups == null -> Notice(stringResource(R.string.duplicates_searching), Modifier.weight(1f))
            groups.isEmpty() -> Notice(stringResource(R.string.duplicates_none), Modifier.weight(1f))
            else ->
                LazyColumn(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(MuzzzloDimens.SectionGap),
                ) {
                    items(groups, key = { it.key }) { group ->
                        DuplicateGroupPanel(
                            group = group,
                            onDelete = { track ->
                                val keeper = viewModel.keeperFor(group, track)
                                if (keeper != null) deleter?.deleteDuplicate(track.trackId, track.title, keeper.trackId)
                            },
                            canDelete = deleter != null,
                            onNotDuplicates = { viewModel.onNotDuplicates(group) },
                        )
                    }
                }
        }
    }
}

@Composable
private fun DuplicateGroupPanel(
    group: DuplicateGroup,
    onDelete: (DuplicateTrack) -> Unit,
    canDelete: Boolean,
    onNotDuplicates: () -> Unit,
) {
    val first = group.tracks.first()
    OutlinedPanel {
        Column(verticalArrangement = Arrangement.spacedBy(MuzzzloDimens.ContentGap)) {
            Text(
                text = first.title,
                style = MaterialTheme.typography.titleMedium,
                color = MuzzzloColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (first.artists.isNotEmpty()) {
                Text(
                    text = first.artists.joinToString(", "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MuzzzloColors.TextSecondary,
                )
            }
            group.tracks.forEach { track -> DuplicateRow(track, onDelete, canDelete) }
            ActionRow(
                icon = DesignR.drawable.ic_close,
                text = stringResource(R.string.duplicates_not_duplicates),
                onClick = onNotDuplicates,
            )
        }
    }
}

@Composable
private fun DuplicateRow(
    track: DuplicateTrack,
    onDelete: (DuplicateTrack) -> Unit,
    canDelete: Boolean,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.ContentGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = detailsOf(track),
                style = MaterialTheme.typography.bodyLarge,
                color = MuzzzloColors.TextPrimary,
            )
            Text(
                text = listOfNotNull(track.album, track.folder).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MuzzzloColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (canDelete) {
            RoundIconButton(
                icon = DesignR.drawable.ic_trash_2,
                contentDescription = stringResource(DesignR.string.track_action_delete_file),
                onClick = { onDelete(track) },
                size = RoundIconButtonSize.Small,
            )
        }
    }
}

/** "FLAC · 1024 kbps · 32 MB · 12 plays"; parts that are not known are left out. */
@Composable
private fun detailsOf(track: DuplicateTrack): String {
    val context = LocalContext.current
    return listOfNotNull(
        track.format?.uppercase(),
        track.bitrate?.let { stringResource(R.string.duplicates_bitrate, it) },
        track.fileSize?.let { Formatter.formatShortFileSize(context, it) },
        pluralStringResource(R.plurals.duplicates_plays, track.plays, track.plays),
    ).joinToString(" · ")
}
