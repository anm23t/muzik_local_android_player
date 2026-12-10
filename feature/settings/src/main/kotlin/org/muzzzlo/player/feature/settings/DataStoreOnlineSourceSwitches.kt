package org.muzzzlo.player.feature.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.muzzzlo.player.core.model.OnlineSource
import org.muzzzlo.player.core.model.OnlineSourceSwitches
import javax.inject.Inject

/**
 * [OnlineSourceSwitches] in the DataStore file of the settings under their own keys (task 2.8.7). The backup reads
 * only [org.muzzzlo.player.core.model.AppSettings], so the switches stay on this device. A missing key is off.
 */
class DataStoreOnlineSourceSwitches
    @Inject
    constructor(
        private val store: DataStore<Preferences>,
    ) : OnlineSourceSwitches {
        override val enabled: Flow<Set<OnlineSource>> =
            store.data.map {
                    preferences ->
                OnlineSource.entries.filterTo(mutableSetOf()) { preferences[keyOf(it)] == true }
            }

        override suspend fun setEnabled(
            source: OnlineSource,
            enabled: Boolean,
        ) {
            store.edit { it[keyOf(source)] = enabled }
        }

        internal companion object {
            fun keyOf(source: OnlineSource) = booleanPreferencesKey("online_${source.name.lowercase()}")
        }
    }
