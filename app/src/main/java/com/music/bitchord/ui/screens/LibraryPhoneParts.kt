package com.music.bitchord.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.spotify_logo
import com.music.bitchord.sharedui.resources.tidal_logo
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.download.Downloads
import com.music.bitchord.download.SavedCollection
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.ReplayCardRowSkeleton
import com.music.bitchord.ui.replay.ReplayCardRow
import com.music.bitchord.ui.replay.ReplayHeroCard
import com.music.bitchord.ui.replay.ReplayStoryPage

// The phone's halves of the shared Library page: its list of folders, what
// sits on its "On device" shelf, and the way in to Replay at its head.

/**
 * The phone's folders, drawn as a list under the Replay cards: Downloads and
 * Local Music, the song cache when Settings has it shown, and the two remote
 * libraries it can reach.
 */
@Composable
fun libraryLinks(): List<LibraryLink> {
    val webdavConfigured by AppSettings.webdavUrl.collectAsStateWithLifecycle()
    val smbHost by AppSettings.smbHost.collectAsStateWithLifecycle()
    val smbShare by AppSettings.smbShare.collectAsStateWithLifecycle()
    val jellyfinUrl by AppSettings.jellyfinUrl.collectAsStateWithLifecycle()
    val subsonicUrl by AppSettings.subsonicUrl.collectAsStateWithLifecycle()
    val spotifyConnected by AppSettings.spotifySpdcToken.collectAsStateWithLifecycle()
    val tidalConnected by AppSettings.tidalToken.collectAsStateWithLifecycle()
    return deviceFolderLinks() + listOfNotNull(
        // Only once set up in Sources; unconfigured, they'd just be dead ends.
        link(
            stringResource(R.string.webdav),
            stringResource(R.string.webdav_subtitle),
            com.music.bitchord.data.webdav.WebDavConfig.BROWSE_ID,
        ).takeIf { webdavConfigured.isNotBlank() },
        link(
            stringResource(R.string.smb),
            stringResource(R.string.smb_subtitle),
            com.music.bitchord.data.smb.SmbConfig.BROWSE_ID,
        ).takeIf { smbHost.isNotBlank() && smbShare.isNotBlank() },
        link(
            stringResource(R.string.jellyfin),
            stringResource(R.string.jellyfin_subtitle),
            com.music.bitchord.data.jellyfin.JellyfinConfig.BROWSE_ID,
        ).takeIf { jellyfinUrl.isNotBlank() },
        link(
            stringResource(R.string.subsonic),
            stringResource(R.string.subsonic_subtitle),
            com.music.bitchord.data.subsonic.SubsonicConfig.BROWSE_ID,
        ).takeIf { subsonicUrl.isNotBlank() },
        // Only while signed in to Spotify in Settings → Accounts; it opens that
        // account's playlists rather than a browse page.
        link(
            stringResource(R.string.spotify),
            stringResource(R.string.spotify_library_subtitle),
            SPOTIFY_BROWSE_ID,
        ).takeIf { spotifyConnected.isNotBlank() }?.copy(logo = Res.drawable.spotify_logo),
        // Only while signed in to Tidal in Settings → Accounts; it opens that
        // account's playlists and liked songs.
        link(
            stringResource(R.string.tidal),
            stringResource(R.string.tidal_library_subtitle),
            TIDAL_BROWSE_ID,
        ).takeIf { tidalConnected.isNotBlank() }?.copy(logo = Res.drawable.tidal_logo),
    )
}

private fun link(
    title: String,
    subtitle: String,
    browseId: String,
    icon: ImageVector = deviceFolderIcon(browseId) ?: Icons.Rounded.Cloud,
) = LibraryLink(ShelfItem(title, subtitle, thumbnailUrl = null, videoId = null, browseId = browseId), icon)

/** Offline Home and Library honour the same cache visibility preference. */
@Composable
internal fun deviceFolderLinks(): List<LibraryLink> {
    val showCacheFolder by AppSettings.showCacheFolder.collectAsStateWithLifecycle()
    return listOfNotNull(
        link(
            stringResource(R.string.downloads),
            stringResource(R.string.downloaded_songs),
            "local:downloads",
        ),
        link(
            stringResource(R.string.local_music),
            stringResource(R.string.audio_files_on_device),
            "local:all",
        ),
        // Opt-in from Settings → Storage: what the song cache is holding from
        // YouTube and JioSaavn. See [com.music.bitchord.playback.AudioCache.cachedSongs].
        link(
            stringResource(R.string.cached_songs),
            stringResource(R.string.cached_songs_subtitle),
            CACHE_FOLDER_BROWSE_ID,
        ).takeIf { showCacheFolder },
    )
}

const val TIDAL_BROWSE_ID = "app:tidal"

/** Only Library pages need the imported playlists and their artwork. */
@Composable
fun libraryDeviceItems(downloadedReleases: List<SavedCollection>): List<ShelfItem> {
    val context = LocalContext.current
    val localPlaylists by LocalPlaylistStore.playlists.collectAsStateWithLifecycle()
    val imported = remember(localPlaylists, context, LocalConfiguration.current) {
        importedPlaylistCards(localPlaylists) { count -> context.getString(R.string.local_playlist_subtitle, count) }
    }
    val downloadedPlaylist = stringResource(R.string.downloaded_playlist)
    val downloaded = remember(downloadedReleases, downloadedPlaylist) {
        downloadedReleases.map { release ->
            ShelfItem(
                title = release.title,
                // The release page also reads the kind and owner from this credit.
                subtitle = release.subtitle.ifBlank { if (release.playlist) downloadedPlaylist else "" },
                thumbnailUrl = release.thumbnailUrl,
                videoId = null,
                browseId = Downloads.pageIdFor(release.id),
            )
        }
    }
    return remember(downloaded, imported) { downloaded + imported }
}

internal fun importedPlaylistCards(
    playlists: List<LocalPlaylist>,
    subtitle: (Int) -> String,
): List<ShelfItem> = playlists.map { playlist ->
    ShelfItem(
        title = playlist.title,
        subtitle = subtitle(playlist.songs.size),
        thumbnailUrl = playlist.songs.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl,
        videoId = null,
        browseId = playlist.browseId,
    )
}

/**
 * The glyph a device folder is drawn with — its row on the Library page, and
 * the placeholder cover its own page opens on. Null for anything that isn't
 * one of the folders.
 */
fun deviceFolderIcon(browseId: String): ImageVector? = when (browseId) {
    "local:downloads" -> Icons.Rounded.Download
    "local:all" -> Icons.Rounded.Folder
    CACHE_FOLDER_BROWSE_ID -> Icons.Rounded.Storage
    com.music.bitchord.data.webdav.WebDavConfig.BROWSE_ID -> Icons.Rounded.Cloud
    com.music.bitchord.data.smb.SmbConfig.BROWSE_ID -> Icons.Rounded.Lan
    com.music.bitchord.data.jellyfin.JellyfinConfig.BROWSE_ID -> Icons.Rounded.LibraryMusic
    com.music.bitchord.data.subsonic.SubsonicConfig.BROWSE_ID -> Icons.Rounded.Album
    else -> null
}

/** The Library row that opens the connected Spotify account; handled by the app, not a browse page. */
const val SPOTIFY_BROWSE_ID = "app:spotify"

/** The Cached songs folder's page id — one of the `local:` device folders. */
const val CACHE_FOLDER_BROWSE_ID = "local:cache"

/**
 * The phone's way in to Replay: its row of headline cards, placeholders for
 * them while the history is read, and nothing at all while there is not yet
 * enough listening to deal them — Settings still opens Replay either way.
 */
@Composable
fun LibraryReplayEntry(
    cards: List<ReplayHeroCard>,
    loading: Boolean,
    holder: String,
    memberSince: String?,
    onOpenReplay: (ReplayStoryPage) -> Unit,
) {
    if (loading) {
        ReplayCardRowSkeleton()
    } else if (cards.isNotEmpty()) {
        ReplayCardRow(
            cards = cards,
            holder = holder,
            memberSince = memberSince,
            onCardClick = onOpenReplay,
            modifier = Modifier.padding(vertical = 6.dp),
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            isZoomOrigin = true,
        )
    }
}
