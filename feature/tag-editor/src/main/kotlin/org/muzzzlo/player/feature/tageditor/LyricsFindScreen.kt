package org.muzzzlo.player.feature.tageditor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.muzzzlo.player.core.designsystem.component.PillButton
import org.muzzzlo.player.core.designsystem.component.RoundIconButton
import org.muzzzlo.player.core.designsystem.component.ScreenFrame
import org.muzzzlo.player.core.designsystem.component.SectionTitle
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.designsystem.R as DesignR

/**
 * "Find lyrics online" of the player (task 2.8.10, without a mockup, agent's version): the track, what lrclib.net
 * has for it and "Save".
 */
@Composable
fun LyricsFindScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LyricsFindViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }
    // Leaving during the write would drop the library update that follows it.
    BackHandler(enabled = state.saving) {}
    PermissionPrompt(state.permissionRequest, viewModel::onPermissionResult)

    ScreenFrame(modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.ContentGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(
                icon = DesignR.drawable.ic_chevron_left,
                contentDescription = stringResource(R.string.tag_editor_back),
                onClick = { if (!state.saving) onClose() },
            )
            SectionTitle(stringResource(R.string.lyrics_online_title), Modifier.weight(1f), maxLines = 2)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(MuzzzloDimens.SectionGap),
        ) {
            Text(
                text = listOf(state.title, state.artists).filter { it.isNotEmpty() }.joinToString(" · "),
                style = MaterialTheme.typography.titleMedium,
                color = MuzzzloColors.TextPrimary,
            )
            state.search?.let { LyricsSearchContent(it) }
        }
        when (state.search) {
            is LyricsSearch.Found ->
                PillButton(
                    text = stringResource(if (state.saving) R.string.tag_editor_saving else R.string.tag_editor_save),
                    onClick = viewModel::onSave,
                    wide = true,
                    enabled = state.canSave,
                )
            LyricsSearch.Failed ->
                PillButton(
                    text = stringResource(R.string.lyrics_online_retry),
                    onClick = viewModel::onRetry,
                    wide = true,
                )
            else -> Unit
        }
    }

    state.consent?.let { OnlineConsent(it, viewModel::onConsent) }
    state.problem?.let { ProblemDialog(it, viewModel::onDismissProblem) }
}
