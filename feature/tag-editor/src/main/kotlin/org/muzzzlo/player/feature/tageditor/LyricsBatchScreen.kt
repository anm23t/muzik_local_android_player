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
import androidx.compose.ui.res.pluralStringResource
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
 * "Find lyrics" for tracks picked in a list (task 2.8.10, without a mockup, agent's version): the question before the
 * start, the progress of the search and of the write, and the result.
 */
@Composable
fun LyricsBatchScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LyricsBatchViewModel = hiltViewModel(),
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
            SectionTitle(stringResource(R.string.lyrics_batch_title), Modifier.weight(1f), maxLines = 2)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(MuzzzloDimens.SectionGap),
        ) {
            BatchText(state)
        }
        BatchButton(state, viewModel)
    }

    state.consent?.let { OnlineConsent(it, viewModel::onConsent) }
}

@Composable
private fun BatchText(state: LyricsBatchState) {
    when (state.phase) {
        LyricsBatchPhase.Loading -> Line(stringResource(R.string.tag_editor_loading))
        LyricsBatchPhase.Confirm ->
            Line(pluralStringResource(R.plurals.lyrics_batch_confirm, state.picked, state.picked))
        LyricsBatchPhase.Searching ->
            Line(stringResource(R.string.lyrics_batch_searching, state.position, state.total))
        LyricsBatchPhase.Writing -> Line(stringResource(R.string.lyrics_batch_writing, state.position, state.total))
        LyricsBatchPhase.Finished -> BatchResult(state)
    }
    if (state.running && state.stopped) Note(stringResource(R.string.lyrics_batch_stopping))
}

@Composable
private fun BatchResult(state: LyricsBatchState) {
    Line(stringResource(R.string.lyrics_batch_result, state.written, state.wanted))
    if (state.skipped > 0) Note(stringResource(R.string.lyrics_batch_skipped, state.skipped))
    if (state.stopped) Note(stringResource(R.string.lyrics_batch_stopped))
    if (state.networkFailed) Note(stringResource(R.string.lyrics_batch_network))
    if (state.permissionDenied) Note(stringResource(R.string.lyrics_batch_permission))
    if (state.notWritten.isNotEmpty()) {
        Note(stringResource(R.string.lyrics_batch_not_written, state.notWritten.joinToString("\n")))
    }
}

@Composable
private fun BatchButton(
    state: LyricsBatchState,
    viewModel: LyricsBatchViewModel,
) {
    val (text, action) =
        when (state.phase) {
            LyricsBatchPhase.Loading -> return
            LyricsBatchPhase.Confirm -> R.string.lyrics_batch_start to viewModel::onStart
            LyricsBatchPhase.Searching, LyricsBatchPhase.Writing -> R.string.lyrics_batch_stop to viewModel::onStop
            LyricsBatchPhase.Finished -> R.string.lyrics_batch_done to viewModel::onBack
        }
    PillButton(text = stringResource(text), onClick = action, wide = true, enabled = !(state.running && state.stopped))
}

@Composable
private fun Line(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleMedium, color = MuzzzloColors.TextPrimary)
}

@Composable
private fun Note(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MuzzzloColors.TextSecondary)
}
