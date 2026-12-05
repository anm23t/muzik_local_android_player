package org.muzzzlo.player.feature.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.muzzzlo.player.core.model.AppSettings
import org.muzzzlo.player.core.model.InterfaceTheme
import org.muzzzlo.player.core.model.SettingsRepository
import java.io.File

class FirstThemeMigrationTest {
    @TempDir lateinit var directory: File

    /** One run of the app: opens the settings file as the app does, works with it and closes it. */
    private fun <T> start(
        wasUpdated: Boolean,
        block: suspend (SettingsRepository) -> T,
    ): T =
        runBlocking {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val store =
                PreferenceDataStoreFactory.create(
                    migrations = listOf(FirstThemeMigration { wasUpdated }),
                    scope = scope,
                ) { File(directory, "settings.preferences_pb") }
            try {
                block(DataStoreSettingsRepository(store))
            } finally {
                scope.coroutineContext.job.cancelAndJoin()
            }
        }

    private fun themeAtStart(wasUpdated: Boolean) = start(wasUpdated) { it.settings.first().theme }

    @Test
    fun `a new install gets the Huge theme`() {
        assertEquals(InterfaceTheme.HUGE, themeAtStart(wasUpdated = false))
    }

    @Test
    fun `an app updated without a saved theme keeps the Window theme`() {
        assertEquals(InterfaceTheme.WINDOW, themeAtStart(wasUpdated = true))
    }

    @Test
    fun `a new install keeps its theme through later updates`() {
        themeAtStart(wasUpdated = false)

        assertEquals(InterfaceTheme.HUGE, themeAtStart(wasUpdated = true))
    }

    @Test
    fun `a chosen theme is not touched`() {
        InterfaceTheme.entries.forEach { chosen ->
            start(wasUpdated = false) { it.setTheme(chosen) }

            assertEquals(chosen, themeAtStart(wasUpdated = false))
            assertEquals(chosen, themeAtStart(wasUpdated = true))
        }
    }

    @Test
    fun `the other settings stay as they were`() {
        val settings =
            start(wasUpdated = true) {
                it.setMinTrackSeconds(60)
                it.settings.first()
            }

        assertEquals(AppSettings(minTrackSeconds = 60), settings)
    }
}
