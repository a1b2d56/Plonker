package com.music.bitchord.ui.screens.settings

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.playback.AudioCache
import com.music.bitchord.playback.MusicVideoCache
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.AlertAction
import com.music.bitchord.ui.components.AlertRule
import com.music.bitchord.ui.components.AlertScaffold
import com.music.bitchord.ui.components.ChoiceAlert
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.DriveBackupSettingsRow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun StorageSettingsGroup(
    search: SettingsSearch,
    onClearSongCache: () -> Unit,
) {
    val context = LocalContext.current
    val showCacheFolder by AppSettings.showCacheFolder.collectAsStateWithLifecycle()
    val cacheLimitBytes by AppSettings.audioCacheLimitBytes.collectAsStateWithLifecycle()
    val videoLimit by AppSettings.videoCacheLimitMb.collectAsStateWithLifecycle()
    val videoLimitTitle = stringResource(R.string.video_cache_limit)
    val off = stringResource(R.string.off)
    fun videoLimitLabel(mb: Int) = if (mb == 0) off else formatCacheSize(mb)
    var choosingVideoLimit by remember { mutableStateOf(false) }

    val cacheUnlimited = cacheLimitBytes == AppSettings.UNLIMITED_CACHE_LIMIT_BYTES
    val cacheLimitMb = if (cacheUnlimited) CACHE_UNLIMITED_STOP_MB else (cacheLimitBytes / (1024 * 1024)).toInt()
    val unlimitedLabel = stringResource(R.string.song_cache_unlimited)
    val cacheLimitLabel = if (cacheUnlimited) unlimitedLabel else formatCacheSize(cacheLimitMb)

    SearchableSettingsGroup(search, header = stringResource(R.string.storage)) {
        val showCacheFolderTitle = stringResource(R.string.show_cache_folder)
        row(showCacheFolderTitle, "cache", "cached songs", "library", "folder") {
            SettingsRow(
                icon = SfIcons.Cached,
                title = showCacheFolderTitle,
                subtitle = stringResource(R.string.show_cache_folder_subtitle),
                trailing = {
                    IosSwitch(
                        checked = showCacheFolder,
                        onCheckedChange = AppSettings::setShowCacheFolder,
                    )
                },
                onClick = { AppSettings.setShowCacheFolder(!showCacheFolder) },
            )
        }
        val songCacheLimitTitle = stringResource(R.string.song_cache_limit)
        row(songCacheLimitTitle, "cache", "space", "unlimited") {
            SliderRow(
                icon = SfIcons.Storage,
                title = songCacheLimitTitle,
                subtitle = when {
                    cacheUnlimited -> stringResource(R.string.song_cache_unlimited_subtitle)
                    cacheLimitMb > CACHE_WARNING_MB ->
                        stringResource(R.string.song_cache_large_subtitle, cacheLimitLabel)
                    else -> stringResource(R.string.song_cache_limit_subtitle)
                },
                subtitleMinLines = 2,
                value = cacheLimitLabel,
                sliderValue = cacheLimitMb.toFloat(),
                onSliderValue = {
                    AppSettings.setAudioCacheLimitBytes(it.roundToInt().toLong() * 1024 * 1024)
                },
                valueRange = (AppSettings.DEFAULT_CACHE_LIMIT_BYTES / (1024 * 1024)).toFloat()..
                    CACHE_UNLIMITED_STOP_MB.toFloat(),
                steps = 19,
            )
        }
        row(videoLimitTitle, "cache", "music video", "storage") {
            SettingsRow(
                icon = SfIcons.Video,
                title = videoLimitTitle,
                value = videoLimitLabel(videoLimit),
                onClick = { choosingVideoLimit = true },
            )
        }
        val clearSongCacheTitle = stringResource(R.string.clear_song_cache)
        row(clearSongCacheTitle, "cache", "free space") {
            SettingsRow(
                icon = SfIcons.DeleteSweep,
                title = clearSongCacheTitle,
                onClick = onClearSongCache,
            )
        }
        val clearVideoTitle = stringResource(R.string.clear_video_cache)
        row(clearVideoTitle, "cache", "music video", "free space") {
            val used by MusicVideoCache.usedBytes.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()
            SettingsRow(
                icon = SfIcons.DeleteSweep,
                title = clearVideoTitle,
                value = android.text.format.Formatter.formatShortFileSize(context, used),
                enabled = used > 0,
                onClick = {
                    scope.launch {
                        val message = if (MusicVideoCache.clear()) R.string.video_cache_cleared else R.string.something_went_wrong
                        Toast.makeText(context, context.getString(message), Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }
        val clearImageCacheTitle = stringResource(R.string.clear_image_cache)
        row(clearImageCacheTitle, "cache", "artwork", "free space") {
            val scope = rememberCoroutineScope()
            SettingsRow(
                icon = SfIcons.DeleteSweep,
                title = clearImageCacheTitle,
                onClick = {
                    val loader = SingletonImageLoader.get(context)
                    loader.memoryCache?.clear()
                    // The disk cache is a walk over every file in it, up to
                    // its 100 MB: off the main thread, as at app start (C12).
                    scope.launch {
                        withContext(Dispatchers.IO) { loader.diskCache?.clear() }
                        Toast.makeText(context, context.getString(R.string.image_cache_cleared), Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }
    }
    if (choosingVideoLimit) {
        ChoiceAlert(
            title = videoLimitTitle,
            message = null,
            options = AppSettings.videoCacheSizesMb,
            selected = videoLimit,
            label = ::videoLimitLabel,
            onSelect = AppSettings::setVideoCacheLimitMb,
            onDismiss = { choosingVideoLimit = false },
        )
    }
}

@Composable
internal fun YourDataSettingsGroup(
    search: SettingsSearch,
    exportStatus: String?,
    importStatus: String?,
    onOpenReplay: () -> Unit,
    onExportData: () -> Unit,
    onImportData: () -> Unit,
    /** Opens [com.music.bitchord.ui.screens.DriveBackupScreen]. */
    onDriveBackup: () -> Unit,
) {
    val replayGenres by AppSettings.replayGenres.collectAsStateWithLifecycle()

    SearchableSettingsGroup(search, header = stringResource(R.string.your_data)) {
        val replayTitle = stringResource(R.string.replay)
        row(replayTitle, "stats", "history", "wrapped") {
            SettingsRow(
                icon = SfIcons.BarChart,
                title = replayTitle,
                subtitle = stringResource(R.string.replay_subtitle),
                onClick = onOpenReplay,
            )
        }
        val workOutGenresTitle = stringResource(R.string.work_out_genres)
        row(workOutGenresTitle, "genre", "replay") {
            SettingsRow(
                icon = SfIcons.LocalOffer,
                title = workOutGenresTitle,
                subtitle = if (replayGenres) {
                    stringResource(R.string.replay_genres_enabled_subtitle)
                } else {
                    stringResource(R.string.replay_genres_disabled_subtitle)
                },
                trailing = {
                    IosSwitch(
                        checked = replayGenres,
                        onCheckedChange = AppSettings::setReplayGenres,
                    )
                },
                onClick = { AppSettings.setReplayGenres(!replayGenres) },
            )
        }
        val exportDataTitle = stringResource(R.string.export_data)
        row(exportDataTitle, "backup") {
            SettingsRow(
                icon = SfIcons.FileUpload,
                title = exportDataTitle,
                subtitle = exportStatus ?: stringResource(R.string.export_data_subtitle),
                onClick = onExportData,
            )
        }
        val importDataTitle = stringResource(R.string.import_data)
        row(importDataTitle, "backup", "restore") {
            SettingsRow(
                icon = SfIcons.FileDownload,
                title = importDataTitle,
                subtitle = importStatus ?: stringResource(R.string.import_data_subtitle),
                onClick = onImportData,
            )
        }
        val driveBackupTitle = stringResource(R.string.drive_backup_title)
        row(driveBackupTitle, "backup", "restore", "google", "drive", "cloud", "sync") {
            DriveBackupSettingsRow(title = driveBackupTitle, onClick = onDriveBackup)
        }
    }
}

/**
 * What the app keeps a record of, and what it lets out of the screen. Pausing
 * a history stops it being added to; nothing already in it is removed.
 */
@Composable
internal fun PrivacySettingsGroup(search: SettingsSearch) {
    val pauseListening by AppSettings.pauseListeningHistory.collectAsStateWithLifecycle()
    val pauseSearch by AppSettings.pauseSearchHistory.collectAsStateWithLifecycle()
    val blockScreenshots by AppSettings.blockScreenshots.collectAsStateWithLifecycle()

    SearchableSettingsGroup(
        search,
        header = stringResource(R.string.privacy),
        footer = stringResource(R.string.privacy_footer),
    ) {
        val pauseListeningTitle = stringResource(R.string.pause_listening_history)
        row(pauseListeningTitle, "history", "privacy", "incognito", "scrobble", "replay", "last.fm", "listenbrainz") {
            SettingsRow(
                icon = SfIcons.History,
                title = pauseListeningTitle,
                subtitle = stringResource(R.string.pause_listening_history_subtitle),
                trailing = {
                    IosSwitch(
                        checked = pauseListening,
                        onCheckedChange = AppSettings::setPauseListeningHistory,
                    )
                },
                onClick = { AppSettings.setPauseListeningHistory(!pauseListening) },
            )
        }
        val pauseSearchTitle = stringResource(R.string.pause_search_history)
        row(pauseSearchTitle, "history", "privacy", "incognito", "search", "recent") {
            SettingsRow(
                icon = SfIcons.Search,
                title = pauseSearchTitle,
                trailing = {
                    IosSwitch(
                        checked = pauseSearch,
                        onCheckedChange = AppSettings::setPauseSearchHistory,
                    )
                },
                onClick = { AppSettings.setPauseSearchHistory(!pauseSearch) },
            )
        }
        val blockScreenshotsTitle = stringResource(R.string.block_screenshots)
        row(blockScreenshotsTitle, "privacy", "screenshot", "screen recording", "secure", "recents") {
            SettingsRow(
                icon = SfIcons.Lock,
                title = blockScreenshotsTitle,
                subtitle = stringResource(R.string.block_screenshots_subtitle),
                trailing = {
                    IosSwitch(
                        checked = blockScreenshots,
                        onCheckedChange = AppSettings::setBlockScreenshots,
                    )
                },
                onClick = { AppSettings.setBlockScreenshots(!blockScreenshots) },
            )
        }
    }
}

@Composable
internal fun ClearSongCacheDialog(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AlertScaffold(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 19.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.clear_song_cache_title),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.clear_song_cache_warning),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
        AlertRule()
        AlertAction(
            label = stringResource(R.string.clear),
            destructive = true,
            onClick = {
                onDismiss()
                AudioCache.clear {
                    Toast.makeText(context, context.getString(R.string.song_cache_cleared), Toast.LENGTH_SHORT).show()
                }
            },
        )
        AlertRule()
        AlertAction(
            label = stringResource(R.string.cancel),
            emphasised = false,
            onClick = onDismiss,
        )
    }
}

@Composable
internal fun ImportBackupDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertScaffold(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 19.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.import_backup_title),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.import_backup_warning),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
        AlertRule()
        AlertAction(
            label = stringResource(R.string.choose_file),
            emphasised = true,
            onClick = {
                onDismiss()
                onConfirm()
            },
        )
        AlertRule()
        AlertAction(
            label = stringResource(R.string.cancel),
            emphasised = false,
            onClick = onDismiss,
        )
    }
}
