package org.muzzzlo.player.feature.settings

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import org.muzzzlo.player.core.model.AppSettings

/**
 * Saves a theme once for an install that has none (task 2.6.10): a new install gets
 * [AppSettings.NEW_INSTALL_THEME]; an app that was already in use keeps the theme it showed without saving one,
 * the default of [AppSettings]. The theme is saved, so a later update does not change it.
 *
 * @param wasUpdated the installed app has replaced an earlier version of itself.
 */
internal class FirstThemeMigration(
    private val wasUpdated: () -> Boolean,
) : DataMigration<Preferences> {
    override suspend fun shouldMigrate(currentData: Preferences): Boolean =
        currentData[DataStoreSettingsRepository.THEME] == null

    override suspend fun migrate(currentData: Preferences): Preferences {
        val theme = if (wasUpdated()) AppSettings().theme else AppSettings.NEW_INSTALL_THEME
        return currentData.toMutablePreferences().apply { this[DataStoreSettingsRepository.THEME] = theme.name }
    }

    override suspend fun cleanUp() = Unit
}

/** True once the package was installed over an earlier version; Android keeps both dates. */
internal fun Context.wasUpdated(): Boolean {
    val info = packageManager.getPackageInfo(packageName, 0)
    return info.lastUpdateTime != info.firstInstallTime
}
