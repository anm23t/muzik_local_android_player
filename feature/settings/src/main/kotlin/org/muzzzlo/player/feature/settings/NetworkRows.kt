package org.muzzzlo.player.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.muzzzlo.player.core.designsystem.component.SwitchRow
import org.muzzzlo.player.core.model.OnlineSource
import org.muzzzlo.player.core.designsystem.R as DesignR

/**
 * The "Network" group (task 2.8.7): the check for updates and the online services, all off after installation.
 * Under each switch a line says what goes out; files and statistics never do.
 */
@Composable
internal fun NetworkRows(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
) {
    SwitchRow(
        text = stringResource(R.string.settings_check_updates),
        checked = state.checkUpdates,
        onCheckedChange = viewModel.network::onCheckUpdatesChanged,
        secondary = stringResource(R.string.settings_check_updates_hint),
        secondaryMaxLines = Int.MAX_VALUE,
    )
    OnlineSource.entries.forEach { source ->
        SwitchRow(
            text = stringResource(sourceTitle(source)),
            checked = source in state.onlineSources,
            onCheckedChange = { viewModel.network.onOnlineSourceChanged(source, it) },
            secondary = stringResource(sourceSends(source)),
            secondaryMaxLines = Int.MAX_VALUE,
        )
    }
}

private fun sourceTitle(source: OnlineSource): Int =
    when (source) {
        OnlineSource.MUSICBRAINZ -> R.string.settings_online_musicbrainz
        OnlineSource.LRCLIB -> R.string.settings_online_lrclib
    }

private fun sourceSends(source: OnlineSource): Int =
    when (source) {
        OnlineSource.MUSICBRAINZ -> DesignR.string.network_musicbrainz_sends
        OnlineSource.LRCLIB -> DesignR.string.network_lrclib_sends
    }
