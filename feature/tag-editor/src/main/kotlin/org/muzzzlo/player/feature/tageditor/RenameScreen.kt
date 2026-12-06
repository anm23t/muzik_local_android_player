package org.muzzzlo.player.feature.tageditor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.muzzzlo.player.core.designsystem.component.MuzzzloDialog
import org.muzzzlo.player.core.designsystem.component.PillButton
import org.muzzzlo.player.core.designsystem.component.RoundIconButton
import org.muzzzlo.player.core.designsystem.component.ScreenFrame
import org.muzzzlo.player.core.designsystem.component.SectionTitle
import org.muzzzlo.player.core.designsystem.component.TagTextField
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.designsystem.theme.MuzzzloTheme
import org.muzzzlo.player.core.model.RenamePlan
import org.muzzzlo.player.core.model.RenameStatus
import org.muzzzlo.player.core.model.RenameTemplate
import org.muzzzlo.player.core.designsystem.R as DesignR

/**
 * Renaming files by a template (task 2.7.9, no mockup, DESIGN.md, section 7): the template field with the fields it
 * knows, the list of old and new names (names that stay and names taken by other files are marked and left alone)
 * and the "Rename" button. A run ends with what it did.
 */
@Composable
fun RenameScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RenameViewModel = hiltViewModel(),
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
            SectionTitle(stringResource(R.string.rename_title), Modifier.weight(1f))
        }
        TagTextField(
            label = stringResource(R.string.rename_template),
            value = state.template,
            onValueChange = viewModel::onTemplateChange,
            hint = stringResource(R.string.rename_fields, RenameTemplate.FIELDS.joinToString(" ") { "{$it}" }),
        )
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(MuzzzloDimens.TinyGap),
        ) {
            items(state.plans, key = { it.trackId }) { plan -> RenameRow(plan) }
        }
        PillButton(
            text = buttonText(state),
            onClick = viewModel::onRename,
            wide = true,
            enabled = state.canRename,
        )
    }
    state.result?.let { result ->
        MuzzzloDialog(stringResource(R.string.rename_done_title), viewModel::onResultDismissed) {
            Text(
                text = pluralStringResource(R.plurals.rename_done, result.renamed, result.renamed),
                style = MaterialTheme.typography.bodyMedium,
                color = MuzzzloColors.TextSecondary,
            )
            if (result.failed.isNotEmpty()) {
                Text(
                    text =
                        stringResource(
                            if (result.refused) R.string.rename_refused else R.string.rename_failed,
                            result.failed.joinToString(", "),
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MuzzzloColors.TextSecondary,
                )
            }
            PillButton(stringResource(R.string.tag_editor_ok), onClick = viewModel::onResultDismissed, wide = true)
        }
    }
}

/** The old name small and secondary, the new one under it; a file left alone says why in the accent. */
@Composable
private fun RenameRow(plan: RenamePlan) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MuzzzloDimens.RowShape)
            .background(MuzzzloColors.Surface)
            .padding(horizontal = MuzzzloDimens.RowPadding, vertical = MuzzzloDimens.SmallGap),
    ) {
        Text(
            text = plan.from,
            style = MaterialTheme.typography.bodySmall,
            color = MuzzzloColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = stringResource(R.string.rename_arrow, plan.to),
            style = MaterialTheme.typography.bodyLarge,
            color = if (plan.status == RenameStatus.RENAME) MuzzzloColors.TextPrimary else MuzzzloColors.TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        statusText(plan.status)?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MuzzzloTheme.accent.accent)
        }
    }
}

@Composable
private fun statusText(status: RenameStatus): String? =
    when (status) {
        RenameStatus.RENAME -> null
        RenameStatus.SAME -> stringResource(R.string.rename_same)
        RenameStatus.CONFLICT -> stringResource(R.string.rename_conflict)
    }

@Composable
private fun buttonText(state: RenameState): String {
    val progress = state.progress
    return if (progress == null) {
        pluralStringResource(R.plurals.rename_button, state.toRename, state.toRename)
    } else {
        stringResource(R.string.rename_progress, progress + 1, state.toRename)
    }
}
