package org.muzzzlo.player

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.designsystem.component.LocalCoverLoader
import org.muzzzlo.player.core.designsystem.theme.FrameStyle
import org.muzzzlo.player.core.designsystem.theme.MuzzzloTheme
import org.muzzzlo.player.core.designsystem.theme.TypefacePair
import org.muzzzlo.player.core.model.AppLanguage
import org.muzzzlo.player.core.model.InterfaceTheme
import org.muzzzlo.player.core.model.PlayerController
import org.muzzzlo.player.core.model.SettingsRepository
import org.muzzzlo.player.feature.settings.LocaleContext
import org.muzzzlo.player.feature.settings.UpdatePrompts
import org.muzzzlo.player.feature.settings.typefaces
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var playerController: PlayerController

    @Inject lateinit var coverLoader: AppCoverLoader

    @Inject lateinit var settings: SettingsRepository

    private val accentViewModel: AccentViewModel by viewModels()
    private val deletionViewModel: TrackDeletionViewModel by viewModels()
    private val backgroundViewModel: LiveBackgroundViewModel by viewModels()
    private val lyricsSyncViewModel: LyricsSyncEntryViewModel by viewModels()

    private var appliedLanguage = AppLanguage.SYSTEM

    /** Counts the requests to open the big player, from a tap on the widget (task 2.8.6). */
    private var openPlayerRequests by mutableIntStateOf(0)

    override fun attachBaseContext(newBase: Context) {
        appliedLanguage = LocaleContext.savedLanguage(newBase)
        super.attachBaseContext(LocaleContext.wrap(newBase, appliedLanguage))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) takeOpenPlayerRequest(intent)
        playerController.connect()
        lifecycleScope.launch {
            // The language applies to the whole activity, so a change restarts it.
            settings.settings.map { it.language }.distinctUntilChanged().collect {
                if (it != appliedLanguage) recreate()
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && savedInstanceState == null) {
            // The playback notification needs this permission; playback works without it.
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        }
        val looks =
            settings.settings.map {
                Look(
                    it.theme.toFrameStyle(),
                    it.fontPair.typefaces(),
                )
            }.distinctUntilChanged()
        setContent {
            val accent by accentViewModel.accent.collectAsStateWithLifecycle()
            // Nothing is drawn until the theme is read (one DataStore read), so frame and fonts do not jump at start.
            val look = looks.collectAsStateWithLifecycle(null).value ?: return@setContent
            CompositionLocalProvider(LocalCoverLoader provides coverLoader) {
                MuzzzloTheme(accent, look.frameStyle, look.typefaces) {
                    TrackDeletionHost(deletionViewModel) {
                        MuzzzloNavHost(backgroundViewModel, lyricsSyncViewModel, openPlayerRequests)
                    }
                    UpdatePrompts()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeOpenPlayerRequest(intent)
    }

    private fun takeOpenPlayerRequest(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_PLAYER, false) == true) openPlayerRequests++
    }

    companion object {
        /** Opens the big player over the screens: a tap on the cover or the title of the widget. */
        const val EXTRA_OPEN_PLAYER = "org.muzzzlo.player.OPEN_PLAYER"
    }
}

/** The settings that change how the whole app is drawn, read before the first frame. */
private data class Look(
    val frameStyle: FrameStyle,
    val typefaces: TypefacePair,
)

private fun InterfaceTheme.toFrameStyle(): FrameStyle =
    when (this) {
        InterfaceTheme.WINDOW -> FrameStyle.Window
        InterfaceTheme.HUGE -> FrameStyle.Huge
    }
