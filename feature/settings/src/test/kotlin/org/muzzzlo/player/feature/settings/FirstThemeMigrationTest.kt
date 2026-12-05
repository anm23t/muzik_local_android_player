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

    /** The library database of the app: an app that was opened before has it. */
    private val library by lazy { File(directory, "library.db") }

    /** One run of the app: opens the settings file as the app does, works with it and closes it. */
    private fun <T> start(block: suspend (SettingsRepository) -> T): T =
        runBlocking {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val store =
                PreferenceDataStoreFactory.create(
                    migrations = listOf(FirstThemeMigration { library }),
                    scope = scope,
                ) { File(directory, "settings.preferences_pb") }
            try {
                block(DataStoreSettingsRepository(store))
            } finally {
                scope.coroutineContext.job.cancelAndJoin()
            }
        }

    private fun themeAtStart() = start { it.settings.first().theme }

    @Test
    fun `a new install gets the Huge theme`() {
        assertEquals(InterfaceTheme.HUGE, themeAtStart())
    }

    @Test
    fun `an app already in use without a saved theme keeps the Window theme`() {
        library.createNewFile()

        assertEquals(InterfaceTheme.WINDOW, themeAtStart())
    }

    @Test
    fun `a new install keeps its theme once the library exists`() {
        themeAtStart()
        library.createNewFile()

        assertEquals(InterfaceTheme.HUGE, themeAtStart())
    }

    @Test
    fun `a chosen theme is not touched`() {
        InterfaceTheme.entries.forEach { chosen ->
            library.delete()
            start { it.setTheme(chosen) }

            assertEquals(chosen, themeAtStart())
            library.createNewFile()
            assertEquals(chosen, themeAtStart())
        }
    }

    @Test
    fun `the other settings stay as they were`() {
        library.createNewFile()
        val settings =
            start {
                it.setMinTrackSeconds(60)
                it.settings.first()
            }

        assertEquals(AppSettings(minTrackSeconds = 60), settings)
    }
}
