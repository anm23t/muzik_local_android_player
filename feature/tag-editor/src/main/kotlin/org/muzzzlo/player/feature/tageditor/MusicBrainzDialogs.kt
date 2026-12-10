package org.muzzzlo.player.feature.tageditor

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import org.muzzzlo.player.core.designsystem.component.ActionRow
import org.muzzzlo.player.core.designsystem.component.MuzzzloDialog
import org.muzzzlo.player.core.designsystem.component.NetworkConsentDialog
import org.muzzzlo.player.core.designsystem.component.PillButton
import org.muzzzlo.player.core.designsystem.component.RadioOptionRow
import org.muzzzlo.player.core.designsystem.component.SwitchRow
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.model.MbCandidate
import org.muzzzlo.player.core.model.MbMatching
import org.muzzzlo.player.core.model.OnlineSource
import org.muzzzlo.player.core.designsystem.R as DesignR

/** The consent window of a network button of the tag editor (task 2.8.7). */
@Composable
internal fun OnlineConsent(
    source: OnlineSource,
    onAnswer: (Boolean) -> Unit,
) {
    val (name, sends) =
        when (source) {
            OnlineSource.MUSICBRAINZ -> DesignR.string.network_musicbrainz to DesignR.string.network_musicbrainz_sends
            OnlineSource.LRCLIB -> DesignR.string.network_lrclib to DesignR.string.network_lrclib_sends
        }
    NetworkConsentDialog(stringResource(name), stringResource(sends), onAnswer)
}

/**
 * The window of "Find in MusicBrainz" (task 2.8.8, without a mockup, agent's version): the search, the candidates
 * with the switch for the cover, the cover preview and the messages.
 */
@Composable
internal fun MusicBrainzDialog(
    search: MbSearch,
    lookup: TrackMusicBrainz,
) {
    MuzzzloDialog(title = stringResource(R.string.tag_editor_mb_title), onDismiss = lookup::dismiss) {
        when (search) {
            MbSearch.Searching -> Message(stringResource(R.string.tag_editor_mb_searching))
            MbSearch.NothingFound -> Message(stringResource(R.string.tag_editor_mb_nothing))
            MbSearch.Failed -> Message(stringResource(R.string.tag_editor_mb_failed))
            MbSearch.LoadingCover -> Message(stringResource(R.string.tag_editor_mb_loading_cover))
            MbSearch.CoverMissing -> Message(stringResource(R.string.tag_editor_mb_cover_missing))
            is MbSearch.Results -> Candidates(search, lookup)
            is MbSearch.CoverPreview -> CoverPreview(search, lookup)
        }
    }
}

@Composable
private fun Candidates(
    results: MbSearch.Results,
    lookup: TrackMusicBrainz,
) {
    Text(
        text = stringResource(R.string.tag_editor_mb_pick_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MuzzzloColors.TextSecondary,
    )
    SwitchRow(
        text = stringResource(R.string.tag_editor_mb_cover),
        checked = results.withCover,
        onCheckedChange = lookup::onCoverWanted,
        secondary = stringResource(R.string.tag_editor_mb_cover_hint),
    )
    results.candidates.forEach { candidate ->
        RadioOptionRow(
            text = candidate.recording.title,
            selected = false,
            onClick = { lookup.choose(candidate) },
            secondary = candidateLine(candidate, results.trackLengthMs),
            maxLines = 2,
            secondaryMaxLines = 3,
        )
    }
}

@Composable
private fun CoverPreview(
    preview: MbSearch.CoverPreview,
    lookup: TrackMusicBrainz,
) {
    rememberPicture(preview.picture)?.let { bitmap ->
        Image(
            bitmap = bitmap,
            contentDescription = stringResource(R.string.tag_editor_mb_cover),
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(MuzzzloDimens.ContentGap)),
            contentScale = ContentScale.Crop,
        )
    }
    PillButton(text = stringResource(R.string.tag_editor_mb_cover_use), onClick = lookup::acceptCover, wide = true)
    ActionRow(
        icon = DesignR.drawable.ic_close,
        text = stringResource(R.string.tag_editor_mb_cover_skip),
        onClick = lookup::dismiss,
    )
}

@Composable
private fun Message(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyLarge, color = MuzzzloColors.TextPrimary)
}

/** "Artists · Album · Year · 3:21 · same length". */
@Composable
private fun candidateLine(
    candidate: MbCandidate,
    trackLengthMs: Long,
): String {
    val length = candidate.recording.lengthMs
    val sameLength = length != null && MbMatching.lengthMatches(trackLengthMs, length)
    return listOfNotNull(
        candidate.recording.artists.joinToString(", ").ifEmpty { null },
        candidate.release?.title?.ifBlank { null },
        candidate.year?.toString(),
        length?.let(::minutesAndSeconds),
        if (sameLength) stringResource(R.string.tag_editor_mb_same_length) else null,
    ).joinToString(" · ")
}

private fun minutesAndSeconds(ms: Long): String {
    val seconds = ms / MS_PER_SECOND
    return "%d:%02d".format(seconds / SECONDS_PER_MINUTE, seconds % SECONDS_PER_MINUTE)
}

private const val MS_PER_SECOND = 1000
private const val SECONDS_PER_MINUTE = 60

/** "Find in MusicBrainz" and, after a candidate was taken, "Undo MusicBrainz" (task 2.8.8). */
@Composable
internal fun MusicBrainzButtons(
    canSearch: Boolean,
    canUndo: Boolean,
    lookup: TrackMusicBrainz,
) {
    Column(verticalArrangement = Arrangement.spacedBy(MuzzzloDimens.ContentGap)) {
        PillButton(
            text = stringResource(R.string.tag_editor_mb_find),
            onClick = lookup::find,
            icon = DesignR.drawable.ic_search,
            enabled = canSearch,
        )
        if (canUndo) {
            ActionRow(
                icon = DesignR.drawable.ic_rotate_ccw,
                text = stringResource(R.string.tag_editor_mb_undo),
                onClick = lookup::undo,
            )
        }
    }
}
