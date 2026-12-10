package org.muzzzlo.player

import android.net.Uri
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.CancellationException
import org.muzzzlo.player.core.designsystem.component.LocalLiveBackground
import org.muzzzlo.player.core.designsystem.component.LocalLyricsBatch
import org.muzzzlo.player.core.designsystem.component.LocalLyricsSync
import org.muzzzlo.player.core.designsystem.component.LyricsBatchEntry
import org.muzzzlo.player.core.designsystem.component.LyricsSyncEntry
import org.muzzzlo.player.feature.library.ALBUM_ID_ARG
import org.muzzzlo.player.feature.library.ARTIST_ID_ARG
import org.muzzzlo.player.feature.library.ARTIST_NAME_ARG
import org.muzzzlo.player.feature.library.AlbumListScreen
import org.muzzzlo.player.feature.library.AlbumScreen
import org.muzzzlo.player.feature.library.ArtistCheckScreen
import org.muzzzlo.player.feature.library.ArtistListScreen
import org.muzzzlo.player.feature.library.ArtistScreen
import org.muzzzlo.player.feature.library.CompoundNamesScreen
import org.muzzzlo.player.feature.library.DuplicatesScreen
import org.muzzzlo.player.feature.library.HomeScreen
import org.muzzzlo.player.feature.library.NO_ARTIST
import org.muzzzlo.player.feature.library.SearchScreen
import org.muzzzlo.player.feature.library.TracksScreen
import org.muzzzlo.player.feature.player.MiniPlayer
import org.muzzzlo.player.feature.player.PlayerScreen
import org.muzzzlo.player.feature.player.QueueScreen
import org.muzzzlo.player.feature.playlists.AUTO_PLAYLIST_ARG
import org.muzzzlo.player.feature.playlists.AutoPlaylistScreen
import org.muzzzlo.player.feature.playlists.GENERATED_KIND_ARG
import org.muzzzlo.player.feature.playlists.GeneratedPlaylistScreen
import org.muzzzlo.player.feature.playlists.PLAYLIST_ID_ARG
import org.muzzzlo.player.feature.playlists.PlaylistListScreen
import org.muzzzlo.player.feature.playlists.PlaylistScreen
import org.muzzzlo.player.feature.playlists.SMART_PLAYLIST_ID_ARG
import org.muzzzlo.player.feature.playlists.SmartEditorScreen
import org.muzzzlo.player.feature.playlists.SmartPlaylistScreen
import org.muzzzlo.player.feature.settings.EqualizerScreen
import org.muzzzlo.player.feature.settings.FoldersScreen
import org.muzzzlo.player.feature.settings.QuarantineScreen
import org.muzzzlo.player.feature.settings.SettingsScreen
import org.muzzzlo.player.feature.stats.SUMMARY_PERIOD_ARG
import org.muzzzlo.player.feature.stats.StatsScreen
import org.muzzzlo.player.feature.stats.SummaryScreen
import org.muzzzlo.player.feature.tageditor.AlbumMusicBrainzScreen
import org.muzzzlo.player.feature.tageditor.ArtistProfileScreen
import org.muzzzlo.player.feature.tageditor.BATCH_ALBUM_ID_ARG
import org.muzzzlo.player.feature.tageditor.BATCH_TRACK_IDS_ARG
import org.muzzzlo.player.feature.tageditor.BatchTagEditorScreen
import org.muzzzlo.player.feature.tageditor.LyricsBatchScreen
import org.muzzzlo.player.feature.tageditor.LyricsFindScreen
import org.muzzzlo.player.feature.tageditor.LyricsSyncScreen
import org.muzzzlo.player.feature.tageditor.PROFILE_ARTIST_ID_ARG
import org.muzzzlo.player.feature.tageditor.RENAME_TRACK_IDS_ARG
import org.muzzzlo.player.feature.tageditor.RenameScreen
import org.muzzzlo.player.feature.tageditor.TRACK_ID_ARG
import org.muzzzlo.player.feature.tageditor.TagEditorScreen
import org.muzzzlo.player.feature.tageditor.trackIdsArgument

private const val ROUTE_HOME = "home"
private const val ROUTE_ALBUMS = "albums"
private const val ROUTE_ALBUM = "album/{$ALBUM_ID_ARG}"
private const val ROUTE_TRACKS = "tracks?$ARTIST_ID_ARG={$ARTIST_ID_ARG}"
private const val ROUTE_ARTISTS = "artists"
private const val ROUTE_ARTIST_CHECK = "artistCheck"
private const val ROUTE_COMPOUND_NAMES = "compoundNames"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_STATS = "stats"

/** The slides of a period summary; the argument is `CalendarPeriod.key`. */
private const val ROUTE_SUMMARY = "summary/{$SUMMARY_PERIOD_ARG}"
private const val ROUTE_SEARCH = "search"
private const val ROUTE_SETTINGS_FOLDERS = "settingsFolders"
private const val ROUTE_SETTINGS_EQUALIZER = "settingsEqualizer"
private const val ROUTE_SETTINGS_QUARANTINE = "settingsQuarantine"
private const val ROUTE_ARTIST = "artist?$ARTIST_ID_ARG={$ARTIST_ID_ARG}&$ARTIST_NAME_ARG={$ARTIST_NAME_ARG}"
private const val ROUTE_QUEUE = "queue"
private const val ROUTE_PLAYLISTS = "playlists"
private const val ROUTE_PLAYLIST = "playlist/{$PLAYLIST_ID_ARG}"
private const val ROUTE_AUTO_PLAYLIST = "auto-playlist/{$AUTO_PLAYLIST_ARG}"
private const val ROUTE_GENERATED_PLAYLIST = "generated/{$GENERATED_KIND_ARG}"
private const val ROUTE_SMART_PLAYLIST = "smart/{$SMART_PLAYLIST_ID_ARG}"

/** The rules editor of a smart playlist; the id 0 makes a new one. */
private const val ROUTE_SMART_EDITOR = "smartEditor/{$SMART_PLAYLIST_ID_ARG}"
private const val ROUTE_TAG_EDITOR = "tagEditor/{$TRACK_ID_ARG}"
private const val ROUTE_LYRICS_SYNC = "lyricsSync/{$TRACK_ID_ARG}"
private const val ROUTE_LYRICS_FIND = "lyricsFind/{$TRACK_ID_ARG}"
private const val ROUTE_LYRICS_BATCH = "lyricsBatch/{$BATCH_TRACK_IDS_ARG}"
private const val ROUTE_BATCH_TAG_EDITOR = "tagEditorAlbum/{$BATCH_ALBUM_ID_ARG}"
private const val ROUTE_TRACKS_TAG_EDITOR = "tagEditorTracks/{$BATCH_TRACK_IDS_ARG}"
private const val ROUTE_RENAME = "renameFiles/{$RENAME_TRACK_IDS_ARG}"
private const val ROUTE_DUPLICATES = "duplicates"
private const val ROUTE_ARTIST_PROFILE = "artistProfile/{$PROFILE_ARTIST_ID_ARG}"

private fun albumRoute(albumId: Long) = "album/$albumId"

private fun tagEditorRoute(trackId: Long) = "tagEditor/$trackId"

private fun batchTagEditorRoute(albumId: Long) = "tagEditorAlbum/$albumId"

private const val ROUTE_ALBUM_MUSICBRAINZ = "tagEditorAlbumMb/{$BATCH_ALBUM_ID_ARG}"

private fun artistProfileRoute(artistId: Long) = "artistProfile/$artistId"

private fun tracksRoute(artistId: Long = NO_ARTIST) = "tracks?$ARTIST_ID_ARG=$artistId"

private fun artistRoute(artistId: Long) = "artist?$ARTIST_ID_ARG=$artistId"

/** The player and the album card know artists by name only; the card finds the artist by it. */
private fun artistRoute(name: String) = "artist?$ARTIST_NAME_ARG=${Uri.encode(name)}"

private val artistArguments =
    listOf(
        navArgument(ARTIST_ID_ARG) {
            type = NavType.LongType
            defaultValue = NO_ARTIST
        },
        navArgument(ARTIST_NAME_ARG) {
            type = NavType.StringType
            nullable = true
            defaultValue = null
        },
    )

/** Every home button goes back to the home screen instead of stacking a new one (DESIGN.md, section 3). */
private fun NavHostController.goHome() {
    popBackStack(ROUTE_HOME, inclusive = false)
}

/** Wires the feature screens together; features do not know about each other. */
@Composable
fun MuzzzloNavHost(
    backgroundViewModel: LiveBackgroundViewModel,
    lyricsSyncViewModel: LyricsSyncEntryViewModel,
    openPlayerRequests: Int = 0,
) {
    val navController = rememberNavController()
    val background by backgroundViewModel.state.collectAsStateWithLifecycle()
    val route = navController.currentBackStackEntryAsState().value?.destination?.route
    val backgroundColors = animatedPalette(background.palette)
    val backgroundClock = rememberLiveBackgroundClock(enabled = background.enabled && background.palette != null)
    val openTagEditor: (Long) -> Unit = { navController.navigate(tagEditorRoute(it)) }
    val openTracksEditor: (List<Long>) -> Unit = { navController.navigate("tagEditorTracks/${trackIdsArgument(it)}") }
    val openRename: (List<Long>) -> Unit = { navController.navigate("renameFiles/${trackIdsArgument(it)}") }
    val openArtist: (Long) -> Unit = { navController.navigate(artistRoute(it)) }
    // The key of a period has a colon; it goes into the route encoded.
    val openSummary: (String) -> Unit = { navController.navigate("summary/${Uri.encode(it)}") }
    val sheetScope = rememberCoroutineScope()
    val sheet = remember { PlayerSheetState(sheetScope) }
    // A tap on the widget (task 2.8.6); 0 is the start, not a request.
    LaunchedEffect(openPlayerRequests) { if (openPlayerRequests > 0) sheet.open() }
    // The screen the player was raised over, when the player sent the user to another screen: coming
    // back to it raises the player again. `left` turns true once another screen has been shown.
    var parked by remember { mutableStateOf<ParkedPlayer?>(null) }
    val goHome: () -> Unit = {
        parked = null
        sheet.close()
        navController.goHome()
    }
    // A screen opened from the player slides in over the screen under it, so the layer steps aside.
    val fromPlayer: (String) -> Unit = { route ->
        parked = ParkedPlayer(navController.currentBackStackEntry?.id)
        sheet.hide()
        navController.navigate(route)
    }
    LaunchedEffect(navController) {
        navController.currentBackStackEntryFlow.collect { entry ->
            val waiting = parked ?: return@collect
            if (entry.id != waiting.entryId) {
                waiting.left = true
            } else if (waiting.left) {
                parked = null
                sheet.open()
            }
        }
    }
    val miniPlayer: @Composable () -> Unit = {
        MiniPlayer(
            onOpen = sheet::open,
            onSheetDrag = sheet::dragBy,
            onSheetRelease = sheet::release,
            onOpenAlbum = { navController.navigate(albumRoute(it)) },
            onEditTags = openTagEditor,
            onOpenArtist = openArtist,
        )
    }
    // "Sync lyrics" of every track menu (task 2.7.7); from the player the sync screen slides in over it.
    val lyricsSync =
        remember(lyricsSyncViewModel) {
            object : LyricsSyncEntry {
                override suspend fun canSync(trackId: Long) = lyricsSyncViewModel.hasLyrics(trackId)

                override fun open(trackId: Long) {
                    val target = "lyricsSync/$trackId"
                    if (sheet.progress > 0f) fromPlayer(target) else navController.navigate(target)
                }
            }
        }
    // One live background for the whole app (task 2.0.8): the screens are transparent over it. Without the Surface
    // that used to fill the window, the content color is set here, so Material parts (the queue) keep light text.
    CompositionLocalProvider(
        LocalLiveBackground provides true,
        LocalContentColor provides MaterialTheme.colorScheme.onBackground,
        LocalLyricsSync provides lyricsSync,
        LocalLyricsBatch provides
            LyricsBatchEntry { navController.navigate("lyricsBatch/${trackIdsArgument(it)}") },
    ) {
        Box(Modifier.fillMaxSize().onSizeChanged { sheet.heightPx = it.height.toFloat() }) {
            AppBackgroundLayer(
                backgroundColored(background, route),
                backgroundColors,
                backgroundClock,
                forPlayer = false,
            )
            NavHost(
                navController,
                startDestination = ROUTE_HOME,
                enterTransition = ScreenTransitions.enter,
                exitTransition = ScreenTransitions.exit,
                popEnterTransition = ScreenTransitions.popEnter,
                popExitTransition = ScreenTransitions.popExit,
            ) {
                composable(ROUTE_HOME) {
                    HomeScreen(
                        onOpenArtists = { navController.navigate(ROUTE_ARTISTS) },
                        onOpenAlbums = { navController.navigate(ROUTE_ALBUMS) },
                        onOpenAlbum = { navController.navigate(albumRoute(it)) },
                        onOpenTracks = { navController.navigate(tracksRoute()) },
                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                        onOpenSearch = { navController.navigate(ROUTE_SEARCH) },
                        onOpenStats = { navController.navigate(ROUTE_STATS) },
                        onOpenPlaylists = { navController.navigate(ROUTE_PLAYLISTS) },
                        onOpenPlaylist = { navController.navigate("playlist/$it") },
                        onOpenGenerated = { navController.navigate("generated/${it.key}") },
                        onOpenSummary = openSummary,
                        miniPlayer = miniPlayer,
                    )
                }
                composable(
                    ROUTE_GENERATED_PLAYLIST,
                    arguments = listOf(navArgument(GENERATED_KIND_ARG) { type = NavType.StringType }),
                ) {
                    GeneratedPlaylistScreen(
                        onBack = { navController.popBackStack() },
                        onHome = { navController.goHome() },
                        onOpenAlbum = { navController.navigate(albumRoute(it)) },
                        onEditTags = openTagEditor,
                        onOpenArtist = openArtist,
                        miniPlayer = miniPlayer,
                    )
                }
                composable(ROUTE_PLAYLISTS) {
                    PlaylistListScreen(
                        onBack = { navController.popBackStack() },
                        onOpenPlaylist = { navController.navigate("playlist/$it") },
                        onOpenAutoPlaylist = { navController.navigate("auto-playlist/${it.key}") },
                        onOpenSmart = { navController.navigate("smart/$it") },
                        onNewSmart = { navController.navigate("smartEditor/0") },
                        miniPlayer = miniPlayer,
                    )
                }
                composable(
                    ROUTE_SMART_PLAYLIST,
                    arguments = listOf(navArgument(SMART_PLAYLIST_ID_ARG) { type = NavType.LongType }),
                ) {
                    SmartPlaylistScreen(
                        onBack = { navController.popBackStack() },
                        onHome = { navController.goHome() },
                        onEditRules = { navController.navigate("smartEditor/$it") },
                        onOpenAlbum = { navController.navigate(albumRoute(it)) },
                        onEditTags = openTagEditor,
                        onOpenArtist = openArtist,
                        miniPlayer = miniPlayer,
                    )
                }
                composable(
                    ROUTE_SMART_EDITOR,
                    arguments = listOf(navArgument(SMART_PLAYLIST_ID_ARG) { type = NavType.LongType }),
                ) { entry ->
                    val isNew = entry.arguments?.getLong(SMART_PLAYLIST_ID_ARG) == 0L
                    SmartEditorScreen(
                        onBack = { navController.popBackStack() },
                        onSaved = { id ->
                            // A new playlist opens its card in place of the editor; an edited one goes back to it.
                            if (isNew) {
                                navController.navigate("smart/$id") {
                                    popUpTo(ROUTE_SMART_EDITOR) { inclusive = true }
                                }
                            } else {
                                navController.popBackStack()
                            }
                        },
                    )
                }
                composable(
                    ROUTE_AUTO_PLAYLIST,
                    arguments = listOf(navArgument(AUTO_PLAYLIST_ARG) { type = NavType.StringType }),
                ) {
                    AutoPlaylistScreen(
                        onBack = { navController.popBackStack() },
                        onHome = { navController.goHome() },
                        onOpenAlbum = { navController.navigate(albumRoute(it)) },
                        onEditTags = openTagEditor,
                        onOpenArtist = openArtist,
                        miniPlayer = miniPlayer,
                        onEditTracks = openTracksEditor,
                        onRenameFiles = openRename,
                    )
                }
                composable(
                    ROUTE_PLAYLIST,
                    arguments = listOf(navArgument(PLAYLIST_ID_ARG) { type = NavType.LongType }),
                ) {
                    PlaylistScreen(
                        onBack = { navController.popBackStack() },
                        onHome = { navController.goHome() },
                        onOpenAlbum = { navController.navigate(albumRoute(it)) },
                        onEditTags = openTagEditor,
                        onOpenArtist = openArtist,
                        miniPlayer = miniPlayer,
                        onEditTracks = openTracksEditor,
                        onRenameFiles = openRename,
                    )
                }
                composable(ROUTE_SEARCH) {
                    SearchScreen(
                        onBack = { navController.popBackStack() },
                        onOpenAlbum = { navController.navigate(albumRoute(it)) },
                        onOpenArtist = openArtist,
                        onOpenPlaylist = { navController.navigate("playlist/$it") },
                        onEditTags = openTagEditor,
                        miniPlayer = miniPlayer,
                        onEditTracks = openTracksEditor,
                        onRenameFiles = openRename,
                    )
                }
                composable(
                    ROUTE_SUMMARY,
                    arguments = listOf(navArgument(SUMMARY_PERIOD_ARG) { type = NavType.StringType }),
                ) {
                    SummaryScreen(onBack = { navController.popBackStack() })
                }
                composable(ROUTE_STATS) {
                    StatsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenAlbum = { navController.navigate(albumRoute(it)) },
                        onOpenArtist = { id, name ->
                            navController.navigate(if (id != null) artistRoute(id) else artistRoute(name))
                        },
                        onOpenSummary = openSummary,
                    )
                }
                composable(ROUTE_ALBUMS) {
                    AlbumListScreen(
                        onBack = { navController.popBackStack() },
                        onOpenAlbum = { navController.navigate(albumRoute(it)) },
                        miniPlayer = miniPlayer,
                    )
                }
                composable(ROUTE_ARTISTS) {
                    ArtistListScreen(
                        onBack = { navController.popBackStack() },
                        onOpenArtist = { navController.navigate(artistRoute(it)) },
                        onCheck = { navController.navigate(ROUTE_ARTIST_CHECK) },
                        miniPlayer = miniPlayer,
                    )
                }
                composable(ROUTE_ARTIST_CHECK) {
                    ArtistCheckScreen(
                        onBack = { navController.popBackStack() },
                        onOpenCompoundNames = { navController.navigate(ROUTE_COMPOUND_NAMES) },
                    )
                }
                composable(ROUTE_COMPOUND_NAMES) {
                    CompoundNamesScreen(onBack = { navController.popBackStack() })
                }
                composable(ROUTE_SETTINGS) {
                    SettingsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenFolders = { navController.navigate(ROUTE_SETTINGS_FOLDERS) },
                        onOpenQuarantine = { navController.navigate(ROUTE_SETTINGS_QUARANTINE) },
                        onOpenCompoundNames = { navController.navigate(ROUTE_COMPOUND_NAMES) },
                        onOpenEqualizer = { navController.navigate(ROUTE_SETTINGS_EQUALIZER) },
                        onOpenDuplicates = { navController.navigate(ROUTE_DUPLICATES) },
                    )
                }
                composable(ROUTE_DUPLICATES) { DuplicatesScreen(onBack = { navController.popBackStack() }) }
                composable(ROUTE_SETTINGS_EQUALIZER) { EqualizerScreen(onBack = { navController.popBackStack() }) }
                composable(ROUTE_SETTINGS_FOLDERS) { FoldersScreen(onBack = { navController.popBackStack() }) }
                composable(ROUTE_SETTINGS_QUARANTINE) { QuarantineScreen(onBack = { navController.popBackStack() }) }
                composable(ROUTE_ARTIST, arguments = artistArguments) {
                    ArtistScreen(
                        onBack = { navController.popBackStack() },
                        onHome = { goHome() },
                        onOpenAlbum = { navController.navigate(albumRoute(it)) },
                        onOpenSongs = { navController.navigate(tracksRoute(it)) },
                        onEditArtist = { navController.navigate(artistProfileRoute(it)) },
                        miniPlayer = miniPlayer,
                    )
                }
                composable(ROUTE_ALBUM, arguments = listOf(navArgument(ALBUM_ID_ARG) { type = NavType.LongType })) {
                    AlbumScreen(
                        onBack = { navController.popBackStack() },
                        onHome = { goHome() },
                        onOpenArtist = { navController.navigate(artistRoute(it)) },
                        onOpenArtistById = openArtist,
                        onEditTags = openTagEditor,
                        onEditAlbumTags = { navController.navigate(batchTagEditorRoute(it)) },
                        miniPlayer = miniPlayer,
                        onRenameFiles = openRename,
                        onTagsFromMusicBrainz = { navController.navigate("tagEditorAlbumMb/$it") },
                    )
                }
                composable(ROUTE_TRACKS, arguments = artistArguments.take(1)) {
                    TracksScreen(
                        onBack = { navController.popBackStack() },
                        onOpenAlbum = { navController.navigate(albumRoute(it)) },
                        onEditTags = openTagEditor,
                        onOpenArtist = openArtist,
                        miniPlayer = miniPlayer,
                        onEditTracks = openTracksEditor,
                        onRenameFiles = openRename,
                    )
                }
                composable(ROUTE_QUEUE) {
                    QueueScreen(
                        onBack = { navController.popBackStack() },
                        onEditTags = openTagEditor,
                        onOpenArtist = openArtist,
                        onOpenAlbum = { navController.navigate(albumRoute(it)) },
                    )
                }
                composable(
                    ROUTE_TAG_EDITOR,
                    arguments = listOf(navArgument(TRACK_ID_ARG) { type = NavType.LongType }),
                ) {
                    TagEditorScreen(onClose = { navController.popBackStack() })
                }
                composable(
                    ROUTE_LYRICS_SYNC,
                    arguments = listOf(navArgument(TRACK_ID_ARG) { type = NavType.LongType }),
                ) {
                    LyricsSyncScreen(onClose = { navController.popBackStack() })
                }
                composable(
                    ROUTE_LYRICS_FIND,
                    arguments = listOf(navArgument(TRACK_ID_ARG) { type = NavType.LongType }),
                ) {
                    LyricsFindScreen(onClose = { navController.popBackStack() })
                }
                composable(
                    ROUTE_LYRICS_BATCH,
                    arguments = listOf(navArgument(BATCH_TRACK_IDS_ARG) { type = NavType.StringType }),
                ) {
                    LyricsBatchScreen(onClose = { navController.popBackStack() })
                }
                composable(
                    ROUTE_RENAME,
                    arguments = listOf(navArgument(RENAME_TRACK_IDS_ARG) { type = NavType.StringType }),
                ) {
                    RenameScreen(onClose = { navController.popBackStack() })
                }
                composable(
                    ROUTE_TRACKS_TAG_EDITOR,
                    arguments = listOf(navArgument(BATCH_TRACK_IDS_ARG) { type = NavType.StringType }),
                ) {
                    BatchTagEditorScreen(onClose = { navController.popBackStack() })
                }
                composable(
                    ROUTE_BATCH_TAG_EDITOR,
                    arguments = listOf(navArgument(BATCH_ALBUM_ID_ARG) { type = NavType.LongType }),
                ) {
                    BatchTagEditorScreen(onClose = { navController.popBackStack() })
                }
                composable(
                    ROUTE_ALBUM_MUSICBRAINZ,
                    arguments = listOf(navArgument(BATCH_ALBUM_ID_ARG) { type = NavType.LongType }),
                ) {
                    AlbumMusicBrainzScreen(onClose = { navController.popBackStack() })
                }
                composable(
                    ROUTE_ARTIST_PROFILE,
                    arguments = listOf(navArgument(PROFILE_ARTIST_ID_ARG) { type = NavType.LongType }),
                ) {
                    ArtistProfileScreen(
                        onClose = { navController.popBackStack() },
                        // The old artist card is gone after a rename or merge: replace it with the new one.
                        onSaved = { artistId ->
                            navController.popBackStack()
                            navController.popBackStack()
                            artistId?.let { navController.navigate(artistRoute(it)) }
                        },
                    )
                }
            }
            PlayerLayer(sheet, fromPlayer, goHome) {
                AppBackgroundLayer(
                    backgroundColored(background, null),
                    backgroundColors,
                    backgroundClock,
                    forPlayer = true,
                )
            }
        }
    }
}

/** Remembers the screen under the player while another screen opened from the player is shown. */
private class ParkedPlayer(val entryId: String?) {
    var left = false
}

/** The player over the `NavHost`: follows the finger, closes with "back" and hands navigation to the screens. */
@Composable
private fun PlayerLayer(
    sheet: PlayerSheetState,
    fromPlayer: (String) -> Unit,
    goHome: () -> Unit,
    background: @Composable () -> Unit,
) {
    PredictiveBackHandler(enabled = sheet.progress > 0f) { backEvents ->
        try {
            backEvents.collect { sheet.moveTo(1f - it.progress) }
            sheet.close()
        } catch (cancelled: CancellationException) {
            sheet.open()
            throw cancelled
        }
    }
    if (sheet.progress <= 0f) return
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = (1f - sheet.progress) * sheet.heightPx }
            // Blocks touches from reaching the screen below while the layer is on top.
            .pointerInput(Unit) {},
    ) {
        // Its own copy of the live background at the same moment, so the screen below does not show through.
        background()
        PlayerScreen(
            onBack = sheet::close,
            onOpenQueue = { fromPlayer(ROUTE_QUEUE) },
            onOpenArtists = { fromPlayer(ROUTE_ARTISTS) },
            onOpenAlbums = { fromPlayer(ROUTE_ALBUMS) },
            onOpenArtist = { fromPlayer(artistRoute(it)) },
            onOpenAlbum = { fromPlayer(albumRoute(it)) },
            onHome = goHome,
            onEditTags = { fromPlayer(tagEditorRoute(it)) },
            onFindLyrics = { fromPlayer("lyricsFind/$it") },
            onSheetDrag = sheet::dragBy,
            onSheetRelease = sheet::release,
        )
    }
}
