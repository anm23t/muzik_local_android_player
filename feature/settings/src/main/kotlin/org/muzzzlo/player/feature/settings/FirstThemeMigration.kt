package org.muzzzlo.player.feature.settings

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import org.muzzzlo.player.core.model.AppSettings
import java.io.File

/**
 * Saves a theme once for an install that has none (task 2.6.10): a new install gets
 * [AppSettings.NEW_INSTALL_THEME]; an app that was already in use keeps the theme it showed without saving one,
 * the default of [AppSettings]. The theme is saved, so what happens to the app later does not change it.
 *
 * "Already in use" means the library database exists: the app creates it when it is first opened, and the settings
 * are first read before that. The install and update dates of the package are not used: Android reports a zero
 * install date after some reinstalls.
 *
 * @param libraryDatabase the file of the library database; asked only when a theme has to be chosen.
 */
internal class FirstThemeMigration(
    private val libraryDatabase: () -> File,
) : DataMigration<Preferences> {
    override suspend fun shouldMigrate(currentData: Preferences): Boolean =
        currentData[DataStoreSettingsRepository.THEME] == null

    override suspend fun migrate(currentData: Preferences): Preferences {
        val theme = if (libraryDatabase().exists()) AppSettings().theme else AppSettings.NEW_INSTALL_THEME
        return currentData.toMutablePreferences().apply { this[DataStoreSettingsRepository.THEME] = theme.name }
    }

    override suspend fun cleanUp() = Unit
}
