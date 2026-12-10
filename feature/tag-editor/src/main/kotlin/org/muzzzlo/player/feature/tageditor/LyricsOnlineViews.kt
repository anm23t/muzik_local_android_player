package org.muzzzlo.player.feature.tageditor

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import org.muzzzlo.player.core.designsystem.component.MuzzzloDialog
import org.muzzzlo.player.core.designsystem.component.PillButton
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.model.Lyrics
import org.muzzzlo.player.core.model.parseLyrics

/** The words of [text] as the preview shows them: synchronised lyrics without their times. */
internal fun previewText(text: String): String =
    (parseLyrics(text) as? Lyrics.Synced)?.lines?.joinToString("\n") { it.text } ?: text

/**
 * The window of "Find lyrics online" in the tag editor (task 2.8.10, without a mockup, agent's version): the
 * messages of the search and the preview, "Use" above it so a long text does not hide the button.
 */
@Composable
internal fun LyricsSearchDialog(
    search: LyricsSearch,
    onUse: () -> Unit,
    onDismiss: () -> Unit,
) {
    MuzzzloDialog(title = stringResource(R.string.lyrics_online_title), onDismiss = onDismiss) {
        if (search is LyricsSearch.Found) {
            PillButton(text = stringResource(R.string.lyrics_online_use), onClick = onUse, wide = true)
        }
        LyricsSearchContent(search)
    }
}

/** What a search says: a message, or the found words under the note whether they have times. */
@Composable
internal fun LyricsSearchContent(search: LyricsSearch) {
    when (search) {
        LyricsSearch.Searching -> LyricsMessage(stringResource(R.string.lyrics_online_searching))
        LyricsSearch.NothingFound -> LyricsMessage(stringResource(R.string.lyrics_online_nothing))
        LyricsSearch.Instrumental -> LyricsMessage(stringResource(R.string.lyrics_online_instrumental))
        LyricsSearch.Failed -> LyricsMessage(stringResource(R.string.lyrics_online_failed))
        is LyricsSearch.Found -> {
            Text(
                text =
                    stringResource(
                        if (search.synced) R.string.lyrics_online_synced else R.string.lyrics_online_plain,
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MuzzzloColors.TextSecondary,
            )
            LyricsMessage(remember(search.text) { previewText(search.text) })
        }
    }
}

@Composable
private fun LyricsMessage(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyLarge, color = MuzzzloColors.TextPrimary)
}
