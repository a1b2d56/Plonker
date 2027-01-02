package com.music.bitchord.ui.navigation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.SongSwipeAction
import com.music.bitchord.R
import com.music.bitchord.auth.WebSessionMode
import com.music.bitchord.data.model.Account
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.download.SavedCollection
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.TopPickMood
import com.music.bitchord.data.spotify.SPOTIFY_PAGE_PREFIX
import com.music.bitchord.data.stats.ReplayPeriod
import com.music.bitchord.playback.PlayerState
import com.music.bitchord.playback.QueueSource
import com.music.bitchord.ui.MainViewModel
import com.music.bitchord.ui.components.DownloadManagerPage
import com.music.bitchord.ui.components.LibraryFastScrollerBox
import com.music.bitchord.ui.replay.ReplayScreen
import com.music.bitchord.ui.replay.ReplayState
import com.music.bitchord.ui.replay.ReplayStoryPage
import com.music.bitchord.ui.screens.AccountAndScrobblingScreen
import com.music.bitchord.ui.screens.DiscordDialog
import com.music.bitchord.ui.screens.DiscordScreen
import com.music.bitchord.ui.screens.AutoEqPage
import com.music.bitchord.ui.screens.EqualizerPresetPage
import com.music.bitchord.ui.screens.EqualizerScreen
import com.music.bitchord.ui.screens.FlowPage
import com.music.bitchord.ui.screens.HistoryScreen
import com.music.bitchord.ui.screens.JamesDspPageScreen
import com.music.bitchord.ui.screens.JamesDspScreen
import com.music.bitchord.ui.screens.LibraryCollectionPage
import com.music.bitchord.ui.screens.libraryDeviceItems
import com.music.bitchord.ui.screens.ListenTogetherScreen
import com.music.bitchord.ui.screens.MoodGridPage
import com.music.bitchord.ui.screens.ChangelogScreen
import com.music.bitchord.ui.screens.DriveBackupScreen
import com.music.bitchord.ui.screens.DriveDevicesScreen
import com.music.bitchord.ui.screens.SettingsScreen
import com.music.bitchord.ui.screens.SourcesScreen
import com.music.bitchord.ui.screens.SpotifyLibraryScreen
import com.music.bitchord.ui.screens.TidalLibraryScreen
import com.music.bitchord.data.tidal.TIDAL_PAGE_PREFIX
import com.music.bitchord.ui.screens.WearOsScreen

internal enum class LosslessPanel { PROVIDERS, TIDAL, MONOCHROME }

/**
 * The sheets and full-screen sign-ins the pushed pages ask for, which are drawn
 * at the app root (over the tab bar and mini player) rather than on the page.
 * One flag each; [webSession] is what the in-app browser is open for, or null.
 */
@Stable
class AppOverlayState {
    var webSession by mutableStateOf<WebSessionMode?>(null)
    var showSpotifyCanvasAuth by mutableStateOf(false)
    var showLyricsSources by mutableStateOf(false)
    var showAppLanguage by mutableStateOf(false)
    var showTranslationLanguage by mutableStateOf(false)
    var showAccountSelector by mutableStateOf(false)
    var showListenBrainzLogin by mutableStateOf(false)
    var showLastfmLogin by mutableStateOf(false)
    var showWebDavEditor by mutableStateOf(false)
    var showSmbEditor by mutableStateOf(false)
    var showJellyfinEditor by mutableStateOf(false)
    var showSubsonicEditor by mutableStateOf(false)
    var showDiscordLogin by mutableStateOf(false)
    var showSpotifyLogin by mutableStateOf(false)
    var showTidalLogin by mutableStateOf(false)
    internal var losslessPanel by mutableStateOf<LosslessPanel?>(null)
    var showBedsideMode by mutableStateOf(false)

    /** What the playlist tags sheet is open on, or null when it is shut. */
    var editingTags by mutableStateOf<com.music.bitchord.ui.components.PlaylistTagsTarget?>(null)

    /** The lyric translator whose API key is being edited, or null. */
    var editingTranslatorKey by mutableStateOf<com.music.bitchord.data.lyrics.LyricsTranslation.Provider?>(null)
    var showProxyEditor by mutableStateOf(false)
}

/** What the pushed pages reach that lives with the app: playback, menus, Replay. */
class RouteActions(
    val playFrom: (List<Song>, Int, QueueSource) -> Unit,
    val playShuffled: (List<Song>, QueueSource) -> Unit,
    val openSongMenu: (Song) -> Unit,
    /** The track menu, marked as opened from History so it offers "Remove from history". */
    val openSongMenuFromHistory: (Song) -> Unit,
    val onSongSwipe: (Song, SongSwipeAction) -> Unit,
    val onLibraryItemClick: (ShelfItem) -> Unit,
    val onBrowseLongPress: (ShelfItem) -> Unit,
    val playMood: (TopPickMood, String) -> Unit,
    val playRadio: (Song, QueueSource) -> Unit,
    /** Browse id (if known), name, subtitle, type, artwork. */
    val openByName: (String?, String, String?, BrowseType, String?) -> Unit,
    val setReplayPeriod: (ReplayPeriod) -> Unit,
    val openReplayStory: (ReplayStoryPage) -> Unit,
    /** The share sheet for the whole Replay. */
    val shareReplay: () -> Unit,
    /** Replay from its first page — the Settings row's way in. */
    val openReplay: () -> Unit,
    val createPlaylist: () -> Unit,
    /** A Jam invite has been taken up by the Listen Together page. */
    val inviteHandled: () -> Unit,
    /** Plays Flow from its top, or shuffled — see [com.music.bitchord.playback.QueueController.startFlow]. */
    val startFlow: (shuffled: Boolean) -> Unit,
)

/** Whether [route] is one [RoutePage] draws — the rest are release pages or tabs. */
fun handlesRoute(route: AppRoute?): Boolean = when (route) {
    AppRoute.History, is AppRoute.LibraryShowAll, AppRoute.Moods, AppRoute.Replay,
    AppRoute.Spotify, AppRoute.Tidal, AppRoute.Discord, AppRoute.AccountScrobbling, AppRoute.Sources,
    AppRoute.Downloads, AppRoute.WearOs, AppRoute.ListenTogether, AppRoute.Equalizer, AppRoute.SoundFx,
    AppRoute.EqualizerPresets, AppRoute.EqualizerHeadphones, AppRoute.Settings,
    is AppRoute.SettingsSection, AppRoute.Changelog, AppRoute.Flow, AppRoute.DriveBackup,
    AppRoute.DriveDevices, AppRoute.JamesDsp, is AppRoute.JamesDspModule -> true
    else -> false
}

/**
 * The pages pushed over the tabs: History, Replay, the settings tree and its
 * sub-pages, and the account and service pages. Only call it for a route
 * [handlesRoute] accepts.
 */
@Composable
fun RoutePage(
    pageRoute: AppRoute,
    viewModel: MainViewModel,
    navigator: AppNavigator,
    alerts: AppAlertState,
    overlays: AppOverlayState,
    actions: RouteActions,
    player: PlayerState,
    downloadedReleases: List<SavedCollection>,
    moodsGridState: LazyGridState,
    replay: ReplayState,
    replayListState: LazyListState,
    replayLandingPage: ReplayStoryPage,
    account: Account?,
    selectedChannelName: String?,
    signedIn: Boolean,
    activeJamInviteCode: String?,
    activeJamInviteServer: String?,
    windowWidth: Dp,
    listPadding: PaddingValues,
) {
    val context = LocalContext.current
    val replayLabel = stringResource(R.string.replay)
    // Inside these, the page callbacks below read exactly as they did when
    // they were written inline in the activity: `showSmbEditor = true` is the
    // overlay's flag, `editingSource = it` the alert's slot, `playFrom` the
    // app's.
    with(alerts) { with(overlays) { with(actions) {
        if (pageRoute == AppRoute.History) {
            val accountId by viewModel.activeAccountId.collectAsStateWithLifecycle()
            val profileId by viewModel.activeProfileId.collectAsStateWithLifecycle()
            val history by viewModel.history.collectAsStateWithLifecycle()
            val source = QueueSource(stringResource(R.string.history), PlaybackSourceType.HISTORY)
            key(accountId, profileId) {
                HistoryScreen(
                    state = history,
                    listState = rememberLazyListState(),
                    currentSong = player.song,
                    isPlaying = player.isPlaying,
                    onSongClick = { songs, index -> playFrom(songs, index, source) },
                    onShuffle = { songs -> playShuffled(songs, source) },
                    onSongLongPress = openSongMenuFromHistory,
                    onSongSwipe = onSongSwipe,
                    onRetry = if (signedIn) viewModel::loadHistory else null,
                    contentPadding = listPadding,
                )
            }
        } else if (pageRoute is AppRoute.LibraryShowAll) {
            val libraryState by viewModel.library.collectAsStateWithLifecycle()
            val view by AppSettings.libraryShelfView.collectAsStateWithLifecycle()
            val gridState = rememberLazyGridState()
            LibraryFastScrollerBox(
                gridState = gridState,
                contentDescription = pageRoute.collection.title,
                scrollbarModifier = androidx.compose.ui.Modifier.padding(
                    top = listPadding.calculateTopPadding(),
                    bottom = listPadding.calculateBottomPadding(),
                ),
            ) {
                LibraryCollectionPage(
                    collection = pageRoute.collection,
                    view = view,
                    state = libraryState,
                    deviceItems = if (pageRoute.collection.onDevice) libraryDeviceItems(downloadedReleases) else emptyList(),
                    initialQuery = pageRoute.initialQuery,
                    gridState = gridState,
                    onItemClick = onLibraryItemClick,
                    onItemLongPress = onBrowseLongPress,
                    onNewPlaylist = if (pageRoute.collection.canCreatePlaylist) createPlaylist else null,
                    contentPadding = listPadding,
                )
            }
        } else if (pageRoute == AppRoute.Moods) {
            MoodGridPage(
                gridState = moodsGridState,
                onClick = playMood,
                contentPadding = listPadding,
            )
        } else if (pageRoute == AppRoute.Replay) {
            ReplayScreen(
                state = replay,
                holder = account?.name.orEmpty(),
                onPeriodChange = setReplayPeriod,
                onOpenStory = openReplayStory,
                // A track tapped on a chart is one the user already
                // knows they like, so it starts a station off itself
                // rather than queueing the chart it was on — the
                // same reading [playRadio] makes of a search hit.
                onPlaySong = { song ->
                    playRadio(song, QueueSource(replayLabel, PlaybackSourceType.REPLAY))
                },
                // Pushed over Replay, so back returns to it.
                onOpenArtist = { id, name ->
                    openByName(id, name, null, BrowseType.ARTIST, null)
                },
                onOpenAlbum = { id, title, artist, art ->
                    openByName(id, title, artist, BrowseType.ALBUM, art)
                },
                onShare = shareReplay,
                contentPadding = listPadding,
                // The app resets the top-level list when Replay leaves the stack.
                // Keep this slot's scroll position until the return morph finishes.
                listState = remember { replayListState },
                landingPage = replayLandingPage,
            )
        } else if (pageRoute == AppRoute.Spotify) {
            SpotifyLibraryScreen(
                onOpenPlaylist = { playlist ->
                    viewModel.openDetail(
                        browseId = SPOTIFY_PAGE_PREFIX + playlist.id,
                        title = playlist.name,
                        subtitle = playlist.owner ?: context.getString(R.string.spotify),
                        thumbnailUrl = playlist.imageUrl,
                        type = BrowseType.PLAYLIST,
                    )
                },
                onOpenLogin = { showSpotifyLogin = true },
                onOpenTokenSetup = { showSpotifyCanvasAuth = true },
                contentPadding = listPadding,
            )
        } else if (pageRoute == AppRoute.Tidal) {
            TidalLibraryScreen(
                onOpenPlaylist = { playlist ->
                    viewModel.openDetail(
                        browseId = TIDAL_PAGE_PREFIX + playlist.id,
                        title = playlist.name,
                        subtitle = playlist.owner ?: context.getString(R.string.tidal),
                        thumbnailUrl = playlist.imageUrl,
                        type = BrowseType.PLAYLIST,
                    )
                },
                onOpenLogin = { showTidalLogin = true },
                contentPadding = listPadding,
            )
        } else if (pageRoute == AppRoute.Discord) {
            DiscordScreen(
                song = player.song,
                positionMs = player.position.positionMs,
                durationMs = player.durationMs,
                onOpenLogin = { showDiscordLogin = true },
                onOpenDialog = { discordDialog = it },
                contentPadding = listPadding,
            )
        } else if (pageRoute == AppRoute.AccountScrobbling) {
            AccountAndScrobblingScreen(
                signedIn = signedIn,
                account = account,
                channelName = selectedChannelName,
                onSignIn = {
                    navigator.clear()
                    webSession = WebSessionMode.SIGN_IN
                },
                onSwitchChannel = {
                    viewModel.loadChannels()
                    showAccountSelector = true
                },
                onSignOut = { viewModel.signOut() },
                onOpenListenBrainzLogin = { showListenBrainzLogin = true },
                onOpenLastfmLogin = { showLastfmLogin = true },
                onOpenDiscord = { navigator.push(AppRoute.Discord) },
                onDisconnectDiscord = { discordDialog = DiscordDialog.DISCONNECT },
                onOpenSpotify = { navigator.push(AppRoute.Spotify) },
                onOpenTidal = { navigator.push(AppRoute.Tidal) },
                contentPadding = listPadding,
            )
        } else if (pageRoute == AppRoute.Sources) {
            SourcesScreen(
                contentPadding = listPadding,
                onEditSource = { editingSource = it },
                onChooseSourceQuality = { choosingSourceQuality = it },
                onExplainOutdatedAddon = { explainingOutdatedAddon = it },
                onEditWebDav = { showWebDavEditor = true },
                onEditSmb = { showSmbEditor = true },
                onEditJellyfin = { showJellyfinEditor = true },
                onEditSubsonic = { showSubsonicEditor = true },
                onManageLossless = { losslessPanel = LosslessPanel.PROVIDERS },
                onConfirmJioSaavn = { confirmJioSaavn = true },
            )
        } else if (pageRoute == AppRoute.Downloads) {
            DownloadManagerPage(
                onCleared = { navigator.pop() },
                contentPadding = listPadding,
            )
        } else if (pageRoute == AppRoute.WearOs) {
            WearOsScreen(contentPadding = listPadding)
        } else if (pageRoute == AppRoute.DriveBackup) {
            DriveBackupScreen(
                contentPadding = listPadding,
                onOpenDevices = { navigator.push(AppRoute.DriveDevices) },
                onConfirmDisconnect = { alerts.drive.disconnect = true },
                onConfirmRemove = { alerts.drive.remove = it },
                onRename = { alerts.drive.renaming = it },
            )
        } else if (pageRoute == AppRoute.DriveDevices) {
            DriveDevicesScreen(
                contentPadding = listPadding,
                onConfirmRestore = { alerts.drive.restore = it },
                onDone = { navigator.pop() },
            )
        } else if (pageRoute == AppRoute.ListenTogether) {
            ListenTogetherScreen(
                signedIn = signedIn,
                inviteCode = activeJamInviteCode,
                inviteServer = activeJamInviteServer,
                onInviteHandled = inviteHandled,
                onSignIn = {
                    navigator.clear()
                    webSession = WebSessionMode.SIGN_IN
                },
                contentPadding = listPadding,
                onEditServer = { editingPartyServer = true },
            )
        } else if (pageRoute == AppRoute.Equalizer || pageRoute == AppRoute.SoundFx) {
            // One page, two ways in: Sound FX opens it on its effects tab.
            EqualizerScreen(
                contentPadding = listPadding,
                initialTab = if (pageRoute == AppRoute.SoundFx) 1 else 0,
                onOpenPresets = { navigator.push(AppRoute.EqualizerPresets) },
                onOpenHeadphones = { navigator.push(AppRoute.EqualizerHeadphones) },
            )
        } else if (pageRoute == AppRoute.EqualizerPresets) {
            EqualizerPresetPage(
                onChosen = { navigator.pop() },
                contentPadding = listPadding,
            )
        } else if (pageRoute == AppRoute.EqualizerHeadphones) {
            AutoEqPage(
                onApplied = { navigator.pop() },
                contentPadding = listPadding,
            )
        } else if (pageRoute == AppRoute.JamesDsp) {
            JamesDspScreen(
                contentPadding = listPadding,
                onOpen = { navigator.push(AppRoute.JamesDspModule(it)) },
            )
        } else if (pageRoute is AppRoute.JamesDspModule) {
            JamesDspPageScreen(
                page = pageRoute.page,
                contentPadding = listPadding,
            )
        } else if (pageRoute == AppRoute.Changelog) {
            ChangelogScreen(contentPadding = listPadding)
        } else if (pageRoute == AppRoute.Flow) {
            FlowPage(
                viewModel = viewModel,
                player = player,
                onPlay = startFlow,
                playFrom = playFrom,
                openSongMenu = openSongMenu,
                onSongSwipe = onSongSwipe,
                contentPadding = listPadding,
            )
        } else if (pageRoute == AppRoute.Settings || pageRoute is AppRoute.SettingsSection) {
            // The main page and every category's page are the
            // one screen, each showing its own share of the rows.
            SettingsScreen(
                section = (pageRoute as? AppRoute.SettingsSection)?.category,
                onOpenSection = { navigator.push(AppRoute.SettingsSection(it)) },
                windowWidth = windowWidth,
                signedIn = signedIn,
                account = account,
                onSignIn = {
                    navigator.clear()
                    webSession = WebSessionMode.SIGN_IN
                },
                onSignOut = { viewModel.signOut() },
                onAccountScrobbling = { navigator.push(AppRoute.AccountScrobbling) },
                onEqualizer = { navigator.push(AppRoute.Equalizer) },
                onSoundFx = { navigator.push(AppRoute.SoundFx) },
                onJamesDsp = { navigator.push(AppRoute.JamesDsp) },
                onOpenReplay = openReplay,
                onDriveBackup = { navigator.push(AppRoute.DriveBackup) },
                onLyricsSources = { showLyricsSources = true },
                onTranslationLanguage = { showTranslationLanguage = true },
                onSources = { navigator.push(AppRoute.Sources) },
                onListenTogether = { navigator.push(AppRoute.ListenTogether) },
                onWearOs = { navigator.push(AppRoute.WearOs) },
                onSpotifyCanvasAuth = { showSpotifyCanvasAuth = true },
                onAppLanguage = { showAppLanguage = true },
                onEditSignatureApi = { editingSignatureApi = true },
                onConfirmBitPerfect = { confirmBitPerfect = it },
                onConfirmFixedVolume = { confirmFixedVolume = true },
                onOpenChangelog = { navigator.push(AppRoute.Changelog) },
                onEditTranslatorKey = { editingTranslatorKey = it },
                onEditProxy = { showProxyEditor = true },
                contentPadding = listPadding,
            )
        }
    } } }
}
