package org.muzzzlo.player.feature.tageditor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.muzzzlo.player.core.designsystem.component.PillButton
import org.muzzzlo.player.core.designsystem.component.RadioOptionRow
import org.muzzzlo.player.core.designsystem.component.RoundIconButton
import org.muzzzlo.player.core.designsystem.component.ScreenFrame
import org.muzzzlo.player.core.designsystem.component.SectionTitle
import org.muzzzlo.player.core.designsystem.component.SwitchRow
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.model.MbReleaseSummary
import org.muzzzlo.player.core.designsystem.R as DesignR

/**
 * "Tags from MusicBrainz" of an album (task 2.8.9, without a mockup, agent's version, DESIGN.md, section 7): the
 * releases found, then the review with a row "was → will be" per file, each with a switch, the files that are not on
 * the release and the tracks of the release that are not in the library. "Apply" writes the checked files.
 *
 * @param onClose leaves the screen: after the write, after "no" in the consent window, or back.
 */
@Composable
fun AlbumMusicBrainzScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AlbumMusicBrainzViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }
    BackHandler(onBack = viewModel::onBack)
    PermissionPrompt(state.permissionRequest, viewModel::onPermissionResult)

    ScreenFrame(modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.ContentGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(
                icon = DesignR.drawable.ic_chevron_left,
                contentDescription = stringResource(R.string.tag_editor_back),
                onClick = viewModel::onBack,
            )
            SectionTitle(stringResource(R.string.album_mb_title), Modifier.weight(1f), maxLines = 2)
        }
        PhaseContent(state, viewModel)
    }
    state.consent?.let { OnlineConsent(it, viewModel::onConsent) }
    state.failure?.let { AlbumFailedDialog(it, viewModel::onFailureClosed) }
}

@Composable
private fun ColumnScope.PhaseContent(
    state: AlbumMbState,
    viewModel: AlbumMusicBrainzViewModel,
) {
    when (val phase = state.phase) {
        AlbumMbPhase.Loading -> Notice(stringResource(R.string.tag_editor_loading), Modifier.weight(1f))
        AlbumMbPhase.Unreadable -> Notice(loadErrorText(LoadError.Unreadable), Modifier.weight(1f))
        AlbumMbPhase.Searching ->
            Notice(stringResource(R.string.album_mb_searching, state.albumTitle), Modifier.weight(1f))
        AlbumMbPhase.NothingFound -> Notice(stringResource(R.string.album_mb_nothing), Modifier.weight(1f))
        AlbumMbPhase.Failed -> Notice(stringResource(R.string.tag_editor_mb_failed), Modifier.weight(1f))
        AlbumMbPhase.LoadingRelease -> Notice(stringResource(R.string.album_mb_loading_release), Modifier.weight(1f))
        is AlbumMbPhase.Releases -> ReleaseList(phase.releases, viewModel::onReleaseChosen)
        is AlbumMbPhase.Review -> {
            ReviewList(phase, state.cover, viewModel)
            PillButton(
                text = applyText(state, phase),
                onClick = viewModel::onApply,
                wide = true,
                enabled = state.canApply,
            )
        }
    }
}

@Composable
private fun ColumnScope.ReleaseList(
    releases: List<MbReleaseSummary>,
    onChosen: (MbReleaseSummary) -> Unit,
) {
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(MuzzzloDimens.ContentGap),
    ) {
        Hint(stringResource(R.string.album_mb_choose))
        releases.forEach { release ->
            RadioOptionRow(
                text = release.title,
                selected = false,
                onClick = { onChosen(release) },
                secondary = releaseLine(release),
                maxLines = 2,
                secondaryMaxLines = 2,
            )
        }
    }
}

@Composable
private fun ColumnScope.ReviewList(
    review: AlbumMbPhase.Review,
    cover: ReleaseCover,
    viewModel: AlbumMusicBrainzViewModel,
) {
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(MuzzzloDimens.ContentGap),
    ) {
        Text(
            text = listOfNotNull(review.release.title, review.release.year?.toString()).joinToString(" · "),
            style = MaterialTheme.typography.titleMedium,
            color = MuzzzloColors.TextPrimary,
        )
        Hint(stringResource(R.string.album_mb_hint))
        CoverRow(cover, viewModel::onCoverWanted)
        review.rows.forEach { row ->
            SwitchRow(
                text = row.fileTitle,
                checked = row.checked,
                onCheckedChange = { viewModel.onRowChecked(row.trackId, it) },
                secondary = rowChanges(row),
            )
        }
        if (review.extraFiles.isNotEmpty()) {
            Hint(stringResource(R.string.album_mb_extra_title))
            Hint(review.extraFiles.joinToString("\n"))
        }
        if (review.missing.isNotEmpty()) {
            Hint(stringResource(R.string.album_mb_missing_title))
            Hint(review.missing.joinToString("\n") { "${it.disc}.${it.track.position} ${it.track.title}" })
        }
    }
}

@Composable
private fun CoverRow(
    cover: ReleaseCover,
    onWanted: (Boolean) -> Unit,
) {
    SwitchRow(
        text = stringResource(R.string.tag_editor_mb_cover),
        checked = cover is ReleaseCover.Ready || cover == ReleaseCover.Loading,
        onCheckedChange = onWanted,
        secondary =
            stringResource(
                when (cover) {
                    ReleaseCover.Loading -> R.string.tag_editor_mb_loading_cover
                    ReleaseCover.Missing -> R.string.album_mb_cover_missing
                    else -> R.string.album_mb_cover_hint
                },
            ),
    )
    (cover as? ReleaseCover.Ready)?.let { ready ->
        rememberPicture(ready.picture)?.let { bitmap ->
            Image(
                bitmap = bitmap,
                contentDescription = stringResource(R.string.tag_editor_mb_cover),
                modifier = Modifier.size(MuzzzloDimens.AlbumCardCover).clip(MuzzzloDimens.TileShape),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MuzzzloColors.TextSecondary)
}

/** "Field: was → will be" per line, or "Nothing changes". */
@Composable
private fun rowChanges(row: ReviewRow): String {
    if (row.changes.isEmpty()) return stringResource(R.string.album_mb_no_changes)
    return row.changes.map { change ->
        "${fieldLabel(change.field)}: ${changeText(change, coverRemoved = false, showBefore = true)}"
    }.joinToString("\n")
}

@Composable
private fun releaseLine(release: MbReleaseSummary): String =
    listOfNotNull(
        release.artists.joinToString(", ").ifEmpty { null },
        release.year?.toString(),
        release.country,
        release.formats.joinToString(", ").ifEmpty { null },
        release.trackCount?.let { pluralStringResource(R.plurals.album_mb_track_count, it, it) },
    ).joinToString(" · ")

@Composable
private fun applyText(
    state: AlbumMbState,
    review: AlbumMbPhase.Review,
): String {
    val progress = state.progress
    val total = review.rows.count { it.checked }
    return if (progress != null) {
        stringResource(R.string.album_mb_writing, minOf(progress + 1, total), total)
    } else {
        pluralStringResource(R.plurals.album_mb_apply, state.checkedCount, state.checkedCount)
    }
}
