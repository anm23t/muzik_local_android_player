package org.muzzzlo.player.feature.settings

import org.muzzzlo.player.core.model.OnlineSource
import org.muzzzlo.player.core.model.OnlineSourceSwitches
import org.muzzzlo.player.core.model.UpdateCheckStore

/**
 * The switches of the "Network" group for [SettingsViewModel] (task 2.8.7), kept apart so that the view model does
 * not grow. [launch] runs a store call off the screen.
 */
class NetworkSettingsEditor(
    private val updates: UpdateCheckStore,
    private val onlineSources: OnlineSourceSwitches,
    private val launch: (suspend () -> Unit) -> Unit,
) {
    fun onCheckUpdatesChanged(enabled: Boolean) = launch { updates.setEnabled(enabled) }

    fun onOnlineSourceChanged(
        source: OnlineSource,
        enabled: Boolean,
    ) = launch { onlineSources.setEnabled(source, enabled) }
}
