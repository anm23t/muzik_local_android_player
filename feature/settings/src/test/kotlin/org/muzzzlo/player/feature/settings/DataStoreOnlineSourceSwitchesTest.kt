package org.muzzzlo.player.feature.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.muzzzlo.player.core.model.AppSettings
import org.muzzzlo.player.core.model.OnlineSource
import java.io.File

class DataStoreOnlineSourceSwitchesTest {
    @TempDir lateinit var directory: File

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val dataStore by lazy {
        PreferenceDataStoreFactory.create(scope = scope) { File(directory, "settings.preferences_pb") }
    }
    private val switches by lazy { DataStoreOnlineSourceSwitches(dataStore) }

    @AfterEach
    fun tearDown() = scope.cancel()

    @Test
    fun `every source is off after installation`() =
        runBlocking {
            assertEquals(emptySet<OnlineSource>(), switches.enabled.first())
        }

    @Test
    fun `a source is turned on and off on its own`() =
        runBlocking {
            switches.setEnabled(OnlineSource.MUSICBRAINZ, true)
            assertEquals(setOf(OnlineSource.MUSICBRAINZ), switches.enabled.first())

            switches.setEnabled(OnlineSource.LRCLIB, true)
            switches.setEnabled(OnlineSource.MUSICBRAINZ, false)
            assertEquals(setOf(OnlineSource.LRCLIB), switches.enabled.first())
        }

    @Test
    fun `the switches are not part of the settings that go into the backup`() =
        runBlocking {
            switches.setEnabled(OnlineSource.MUSICBRAINZ, true)
            val settings = DataStoreSettingsRepository(dataStore).settings.first()

            assertEquals(AppSettings(), settings)
        }
}
