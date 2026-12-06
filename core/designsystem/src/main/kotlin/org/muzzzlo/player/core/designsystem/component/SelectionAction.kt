package org.muzzzlo.player.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import org.muzzzlo.player.core.designsystem.R
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens

/** What can be done with tracks picked in a list (task 2.7.8), in the order of the bar. */
enum class SelectionAction(
    @DrawableRes val icon: Int,
    @StringRes val label: Int,
) {
    EditTags(R.drawable.ic_pencil, R.string.selection_edit_tags),
    AddToPlaylist(R.drawable.ic_list_plus, R.string.track_action_add_to_playlist),
    RenameFiles(R.drawable.ic_file_pen, R.string.selection_rename_files),
}

/**
 * The header of a list while tracks are picked (task 2.7.8, no mockup, DESIGN.md, section 7): the close button and
 * the number picked on the left, "Select all" and the round buttons of [actions] on the right, in the place of the
 * screen's own header row (3:6, 41:894).
 */
@Composable
fun SelectionBar(
    count: Int,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onAction: (SelectionAction) -> Unit,
    modifier: Modifier = Modifier,
    actions: List<SelectionAction> = SelectionAction.entries,
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.SmallGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIconButton(
            icon = R.drawable.ic_close,
            contentDescription = stringResource(R.string.selection_close),
            onClick = onClose,
        )
        // Only the number is shown: the whole phrase ("Выбрано 2") does not fit beside "Select all" and three buttons.
        val description = pluralStringResource(R.plurals.selection_count, count, count)
        Text(
            text = count.toString(),
            modifier = Modifier.weight(1f).semantics { contentDescription = description },
            style = MaterialTheme.typography.titleMedium,
            color = MuzzzloColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        ChoiceChip(stringResource(R.string.selection_select_all), selected = false, onClick = onSelectAll)
        actions.forEach { action ->
            RoundIconButton(
                icon = action.icon,
                contentDescription = stringResource(action.label),
                onClick = { onAction(action) },
                accented = true,
            )
        }
    }
}

/**
 * [SelectionBar] with the actions carried out: "Edit tags" and "Rename files" go to [onEditTags] and
 * [onRenameFiles] (null leaves the button out), "Add to playlist" opens the picker of [addToPlaylist] for the picked
 * tracks.
 */
@Composable
fun PickedTracksBar(
    count: Int,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onEditTags: () -> Unit,
    addToPlaylist: () -> AddToPlaylist,
    modifier: Modifier = Modifier,
    onRenameFiles: (() -> Unit)? = null,
) {
    var target by remember { mutableStateOf<AddToPlaylist?>(null) }
    SelectionBar(
        count = count,
        onClose = onClose,
        onSelectAll = onSelectAll,
        onAction = { action ->
            when (action) {
                SelectionAction.EditTags -> onEditTags()
                SelectionAction.AddToPlaylist -> target = addToPlaylist()
                SelectionAction.RenameFiles -> onRenameFiles?.invoke()
            }
        },
        modifier = modifier,
        actions = SelectionAction.entries.filter { it != SelectionAction.RenameFiles || onRenameFiles != null },
    )
    target?.let { AddToPlaylistDialogs(it, onDismiss = { target = null }) }
}
