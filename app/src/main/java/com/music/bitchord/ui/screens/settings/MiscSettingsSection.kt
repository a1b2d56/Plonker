package com.music.bitchord.ui.screens.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import com.music.bitchord.ui.components.IosMotion
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.unit.sp
import com.music.bitchord.ui.components.AlertAction
import com.music.bitchord.ui.components.AlertRule
import com.music.bitchord.ui.components.AlertScaffold
import com.music.bitchord.ui.components.ChoiceAlert
import com.music.bitchord.data.settings.SongSwipeAction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R

import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.components.languageDisplayNameRes
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.performance.resolvePerformanceRefreshRate
import com.music.bitchord.ui.performance.supportedPerformanceRefreshRates
import java.util.Locale

@Composable
internal fun PerformanceSettingsGroup(
    search: SettingsSearch,
    onRequestEnablePerformance: () -> Unit,
) {
    val highPerformanceMode by AppSettings.highPerformanceMode.collectAsStateWithLifecycle()
    val performanceRefreshRate by AppSettings.performanceRefreshRate.collectAsStateWithLifecycle()
    val currentDisplay = LocalView.current.display
    val supportedRefreshRates = remember(currentDisplay) {
        currentDisplay.supportedPerformanceRefreshRates()
    }
    val selectedPerformanceRefreshRate = remember(currentDisplay, performanceRefreshRate) {
        currentDisplay.resolvePerformanceRefreshRate(performanceRefreshRate)
    }

    LaunchedEffect(selectedPerformanceRefreshRate, performanceRefreshRate) {
        if (selectedPerformanceRefreshRate != performanceRefreshRate) {
            AppSettings.setPerformanceRefreshRate(selectedPerformanceRefreshRate)
        }
    }

    SearchableSettingsGroup(search, header = stringResource(R.string.performance)) {
        val highPerformanceModeTitle = stringResource(R.string.high_performance_mode)
        row(highPerformanceModeTitle, "frame rate", "refresh rate", "hz", "battery", "smooth") {
            SettingsRow(
                icon = SfIcons.Performance,
                title = highPerformanceModeTitle,
                subtitle = if (highPerformanceMode) {
                    stringResource(R.string.high_performance_active, selectedPerformanceRefreshRate)
                } else {
                    stringResource(R.string.high_performance_subtitle)
                },
                trailing = {
                    IosSwitch(
                        checked = highPerformanceMode,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                onRequestEnablePerformance()
                            } else {
                                AppSettings.setHighPerformanceMode(false)
                            }
                        },
                    )
                },
                onClick = {
                    if (highPerformanceMode) {
                        AppSettings.setHighPerformanceMode(false)
                    } else {
                        onRequestEnablePerformance()
                    }
                },
            )
        }
        val refreshRateTitle = stringResource(R.string.refresh_rate)
        row(refreshRateTitle, "hz", "frame rate", divided = false) {
            AnimatedVisibility(
                visible = highPerformanceMode,
                enter = expandVertically(IosMotion.cardSpring()) + fadeIn(),
                exit = shrinkVertically(IosMotion.cardSpring()) + fadeOut(),
            ) {
                Column {
                    RowDivider()
                    SettingsRow(
                        icon = SfIcons.FrameRate,
                        title = refreshRateTitle,
                    )
                    SegmentedControl(
                        options = supportedRefreshRates.map { "$it Hz" },
                        selectedIndex = supportedRefreshRates.indexOf(selectedPerformanceRefreshRate),
                        onSelect = { index ->
                            AppSettings.setPerformanceRefreshRate(supportedRefreshRates[index])
                        },
                        modifier = Modifier.padding(
                            start = TEXT_INSET,
                            end = ROW_INSET,
                            bottom = 14.dp,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
internal fun MiscellaneousSettingsGroup(
    search: SettingsSearch,
    onEditProxy: () -> Unit = {},
) {
    val context = LocalContext.current
    val swipes by AppSettings.songSwipes.collectAsStateWithLifecycle()
    var editingLeft by remember { mutableStateOf<Boolean?>(null) }
    val leftTitle = stringResource(R.string.song_swipe_left)
    val rightTitle = stringResource(R.string.song_swipe_right)
    val dontRepeatSuggestions by AppSettings.dontRepeatSuggestions.collectAsStateWithLifecycle()
    val stopOnTaskRemoved by AppSettings.stopOnTaskRemoved.collectAsStateWithLifecycle()
    val hideVolumeBar by AppSettings.hideVolumeBar.collectAsStateWithLifecycle()
    val listenTogetherButton by AppSettings.showListenTogetherButton.collectAsStateWithLifecycle()
    val hideStatusBarInPlayer by AppSettings.hideStatusBarInPlayer.collectAsStateWithLifecycle()
    val showQueueHistory by AppSettings.showQueueHistory.collectAsStateWithLifecycle()
    val hideSongStatus by AppSettings.hideSongStatus.collectAsStateWithLifecycle()
    val smartVersionAlignment by AppSettings.smartVersionAlignment.collectAsStateWithLifecycle()
    val nerdStats by AppSettings.showNerdStats.collectAsStateWithLifecycle()
    val bestPart by AppSettings.showBestPart.collectAsStateWithLifecycle()
    val keepScreenOn by AppSettings.keepScreenOnInPlayer.collectAsStateWithLifecycle()
    val networkProxy by AppSettings.networkProxy.collectAsStateWithLifecycle()

    SearchableSettingsGroup(search, header = stringResource(R.string.miscellaneous)) {
        row(leftTitle, "swipe", "queue", "play next", "playlist", "gesture") {
            SettingsRow(
                icon = SfIcons.ArrowBack,
                title = leftTitle,
                value = stringResource(swipes.left.labelRes),
                onClick = { editingLeft = true },
            )
        }
        row(rightTitle, "swipe", "queue", "play next", "playlist", "gesture") {
            SettingsRow(
                icon = SfIcons.ChevronRight,
                title = rightTitle,
                value = stringResource(swipes.right.labelRes),
                onClick = { editingLeft = false },
            )
        }
        val dontRepeatSongsTitle = stringResource(R.string.dont_repeat_songs)
        row(dontRepeatSongsTitle, "radio", "suggestions") {
            SettingsRow(
                icon = SfIcons.History,
                title = dontRepeatSongsTitle,
                subtitle = stringResource(R.string.dont_repeat_songs_subtitle),
                trailing = {
                    IosSwitch(
                        checked = dontRepeatSuggestions,
                        onCheckedChange = AppSettings::setDontRepeatSuggestions,
                    )
                },
                onClick = { AppSettings.setDontRepeatSuggestions(!dontRepeatSuggestions) },
            )
        }
        val stopMusicOnCloseTitle = stringResource(R.string.stop_music_on_close)
        row(stopMusicOnCloseTitle, "notification", "background") {
            SettingsRow(
                icon = SfIcons.MusicOff,
                title = stopMusicOnCloseTitle,
                trailing = {
                    IosSwitch(
                        checked = stopOnTaskRemoved,
                        onCheckedChange = AppSettings::setStopOnTaskRemoved,
                    )
                },
                onClick = { AppSettings.setStopOnTaskRemoved(!stopOnTaskRemoved) },
            )
        }
        val hideVolumeBarTitle = stringResource(R.string.hide_volume_bar)
        row(hideVolumeBarTitle, "volume", "player") {
            SettingsRow(
                icon = SfIcons.VolumeOff,
                title = hideVolumeBarTitle,
                trailing = {
                    IosSwitch(
                        checked = hideVolumeBar,
                        onCheckedChange = AppSettings::setHideVolumeBar,
                    )
                },
                onClick = { AppSettings.setHideVolumeBar(!hideVolumeBar) },
            )
        }
        val listenTogetherButtonTitle = stringResource(R.string.show_listen_together_button)
        row(listenTogetherButtonTitle, "party", "jam", "output", "headphones", "player") {
            SettingsRow(
                icon = SfIcons.Groups,
                title = listenTogetherButtonTitle,
                subtitle = stringResource(R.string.show_listen_together_button_subtitle),
                trailing = {
                    IosSwitch(
                        checked = listenTogetherButton,
                        onCheckedChange = AppSettings::setShowListenTogetherButton,
                    )
                },
                onClick = { AppSettings.setShowListenTogetherButton(!listenTogetherButton) },
            )
        }
        val hideStatusBarTitle = stringResource(R.string.hide_status_bar_in_player)
        row(hideStatusBarTitle, "status bar", "immersive", "fullscreen", "player") {
            SettingsRow(
                icon = SfIcons.WebAssetOff,
                title = hideStatusBarTitle,
                trailing = {
                    IosSwitch(
                        checked = hideStatusBarInPlayer,
                        onCheckedChange = AppSettings::setHideStatusBarInPlayer,
                    )
                },
                onClick = { AppSettings.setHideStatusBarInPlayer(!hideStatusBarInPlayer) },
            )
        }
        val keepScreenOnTitle = stringResource(R.string.keep_screen_on_in_player)
        row(keepScreenOnTitle, "screen", "awake", "timeout", "sleep", "display", "player") {
            SettingsRow(
                icon = SfIcons.Brightness,
                title = keepScreenOnTitle,
                trailing = {
                    IosSwitch(
                        checked = keepScreenOn,
                        onCheckedChange = AppSettings::setKeepScreenOnInPlayer,
                    )
                },
                onClick = { AppSettings.setKeepScreenOnInPlayer(!keepScreenOn) },
            )
        }
        val bedsideSaverTitle = stringResource(R.string.bedside_screen_saver)
        row(bedsideSaverTitle, "bedside", "screen saver", "daydream", "charging", "clock", "night") {
            SettingsRow(
                icon = SfIcons.Clock,
                title = bedsideSaverTitle,
                subtitle = stringResource(R.string.bedside_screen_saver_subtitle),
                onClick = { openScreenSaverSettings(context) },
            )
        }
        val showQueueHistoryTitle = stringResource(R.string.show_queue_history)
        row(showQueueHistoryTitle, "player", "queue", "history", "previously played") {
            SettingsRow(
                icon = SfIcons.History,
                title = showQueueHistoryTitle,
                subtitle = stringResource(R.string.show_queue_history_subtitle),
                trailing = {
                    IosSwitch(
                        checked = showQueueHistory,
                        onCheckedChange = AppSettings::setShowQueueHistory,
                    )
                },
                onClick = { AppSettings.setShowQueueHistory(!showQueueHistory) },
            )
        }
        val hideSongStatusTitle = stringResource(R.string.hide_song_status)
        row(hideSongStatusTitle, "player", "playing from", "played by") {
            SettingsRow(
                icon = SfIcons.VisibilityOff,
                title = hideSongStatusTitle,
                subtitle = stringResource(R.string.hide_song_status_subtitle),
                trailing = {
                    IosSwitch(
                        checked = hideSongStatus,
                        onCheckedChange = AppSettings::setHideSongStatus,
                    )
                },
                onClick = { AppSettings.setHideSongStatus(!hideSongStatus) },
            )
        }
        val smartAlignmentTitle = stringResource(R.string.smart_version_alignment)
        row(smartAlignmentTitle, "alignment", "sync", "waveform", "video", "audio", "skit", "intro") {
            SettingsRow(
                icon = SfIcons.GraphicEq,
                title = smartAlignmentTitle,
                subtitle = stringResource(R.string.smart_version_alignment_subtitle),
                trailing = {
                    IosSwitch(
                        checked = smartVersionAlignment,
                        onCheckedChange = AppSettings::setSmartVersionAlignment,
                    )
                },
                onClick = { AppSettings.setSmartVersionAlignment(!smartVersionAlignment) },
            )
        }
        val bestPartTitle = stringResource(R.string.show_best_part)
        row(bestPartTitle, "best part", "chorus", "skip", "replayed", "highlight") {
            SettingsRow(
                icon = SfIcons.MusicNote,
                title = bestPartTitle,
                subtitle = stringResource(R.string.show_best_part_subtitle),
                trailing = {
                    IosSwitch(
                        checked = bestPart,
                        onCheckedChange = AppSettings::setShowBestPart,
                    )
                },
                onClick = { AppSettings.setShowBestPart(!bestPart) },
            )
        }
        val showNerdStatsTitle = stringResource(R.string.show_nerd_stats)
        row(showNerdStatsTitle, "debug", "bitrate", "codec") {
            SettingsRow(
                icon = SfIcons.BarChart,
                title = showNerdStatsTitle,
                subtitle = stringResource(R.string.show_nerd_stats_subtitle),
                trailing = {
                    IosSwitch(
                        checked = nerdStats,
                        onCheckedChange = AppSettings::setShowNerdStats,
                    )
                },
                onClick = { AppSettings.setShowNerdStats(!nerdStats) },
            )
        }
        val proxyTitle = stringResource(R.string.network_proxy)
        row(proxyTitle, "proxy", "socks", "socks5", "http proxy", "network", "vpn", "tor", "orbot") {
            SettingsRow(
                icon = SfIcons.Dns,
                title = proxyTitle,
                subtitle = stringResource(R.string.network_proxy_subtitle),
                value = networkProxy.ifBlank { stringResource(R.string.off) },
                onClick = onEditProxy,
            )
        }
    }
    editingLeft?.let { left ->
        ChoiceAlert(
            title = if (left) leftTitle else rightTitle,
            message = null,
            options = SongSwipeAction.entries,
            selected = if (left) swipes.left else swipes.right,
            label = { context.getString(it.labelRes) },
            onSelect = { action ->
                AppSettings.setSongSwipes(if (left) swipes.copy(left = action) else swipes.copy(right = action))
            },
            onDismiss = { editingLeft = null },
        )
    }
}

private val SongSwipeAction.labelRes: Int
    get() = when (this) {
        SongSwipeAction.QUEUE -> R.string.add_to_queue
        SongSwipeAction.PLAY_NEXT -> R.string.play_next
        SongSwipeAction.ADD_TO_PLAYLIST -> R.string.add_to_playlist
        SongSwipeAction.MORE -> R.string.more
        SongSwipeAction.OFF -> R.string.off
    }

/**
 * The system's screen saver page, where Plonker's Bedside mode is picked and
 * told when to start. Display settings on a phone whose maker has moved it.
 */
private fun openScreenSaverSettings(context: Context) {
    for (action in listOf(Settings.ACTION_DREAM_SETTINGS, Settings.ACTION_DISPLAY_SETTINGS)) {
        if (runCatching { context.startActivity(Intent(action)) }.isSuccess) return
    }
}

@Composable
internal fun LanguageSettingsGroup(
    search: SettingsSearch,
    onAppLanguage: () -> Unit,
) {
    SearchableSettingsGroup(search, header = stringResource(R.string.language)) {
        val appLanguageTitle = stringResource(R.string.app_language)
        row(appLanguageTitle, "locale", "translate") {
            val selectedLanguage = AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag()
                ?: Locale.getDefault().toLanguageTag()
            SettingsRow(
                icon = SfIcons.Language,
                title = appLanguageTitle,
                value = stringResource(languageDisplayNameRes(selectedLanguage)),
                onClick = onAppLanguage,
            )
        }
    }
}

@Composable
internal fun PerformanceWarningDialog(
    onDismiss: () -> Unit,
    onOpenBatterySettings: () -> Unit,
) {
    AlertScaffold(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 19.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.high_performance_before_enabling),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.high_performance_battery_warning),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
        AlertRule()
        AlertAction(
            label = stringResource(R.string.open_battery_settings),
            emphasised = true,
            onClick = onOpenBatterySettings,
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
internal fun PerformanceConfirmationDialog(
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
                text = stringResource(R.string.enable_high_performance_title),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.enable_high_performance_confirmation),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
        AlertRule()
        AlertAction(
            label = stringResource(R.string.enable),
            emphasised = true,
            onClick = onConfirm,
        )
        AlertRule()
        AlertAction(
            label = stringResource(R.string.not_yet),
            emphasised = false,
            onClick = onDismiss,
        )
    }
}
