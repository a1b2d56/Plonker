package com.music.bitchord.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.LyricsTranslation
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.data.settings.AutomixPerformanceMode
import com.music.bitchord.data.settings.BitPerfectMode
import com.music.bitchord.data.settings.DownloadQuality
import com.music.bitchord.data.settings.SongSwipeAction
import com.music.bitchord.ui.components.ChoiceAlert
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics

@Composable
internal fun videoLimitLabel(mb: Int): String = if (mb == 0) stringResource(R.string.off) else formatCacheSize(mb)

@Composable
internal fun SettingsChoiceAlert(
    choice: SettingsChoiceKind,
    onDismiss: () -> Unit,
    onConfirmBitPerfect: (BitPerfectMode) -> Unit,
    onNeedsTranslatorKey: (LyricsTranslation.Provider) -> Unit,
) {
    val haptics = rememberHaptics()
    val title = stringResource(choice.title)

    @Composable
    fun <T> Picker(
        options: List<T>,
        selected: T,
        label: @Composable (T) -> String,
        message: String? = null,
        detail: @Composable (T) -> String? = { null },
        enabled: (T) -> Boolean = { true },
        onSelect: (T) -> Unit,
    ) {
        ChoiceAlert(
            title = title,
            message = message,
            options = options,
            selected = selected,
            label = label,
            detail = detail,
            enabled = enabled,
            onSelect = {
                haptics.play(Haptic.Select)
                onSelect(it)
            },
            onDismiss = onDismiss,
        )
    }

    when (choice) {
        SettingsChoiceKind.AUDIO_QUALITY_WIFI, SettingsChoiceKind.AUDIO_QUALITY_CELLULAR -> {
            val wifi = choice == SettingsChoiceKind.AUDIO_QUALITY_WIFI
            val wifiQuality by AppSettings.audioQualityWifi.collectAsStateWithLifecycle()
            val cellularQuality by AppSettings.audioQualityCellular.collectAsStateWithLifecycle()
            Picker(
                options = AudioQuality.entries.reversed(),
                selected = if (wifi) wifiQuality else cellularQuality,
                label = { it.localizedLabel() },
                detail = { stringResource(R.string.quality_hourly, it.detail, it.hourly) },
            ) { quality ->
                if (wifi) AppSettings.setAudioQualityWifi(quality) else AppSettings.setAudioQualityCellular(quality)
            }
        }

        SettingsChoiceKind.DOWNLOAD_QUALITY -> {
            val selected by AppSettings.downloadQuality.collectAsStateWithLifecycle()
            Picker(
                options = DownloadQuality.entries.reversed(),
                selected = selected,
                label = { it.localizedLabel() },
                detail = { stringResource(R.string.quality_per_track, it.detail, it.perTrack) },
            ) { quality ->
                AppSettings.setDownloadQuality(quality)
            }
        }

        SettingsChoiceKind.AUTOMIX_PERFORMANCE -> {
            val selected by AppSettings.automixPerformanceMode.collectAsStateWithLifecycle()
            Picker(
                options = AutomixPerformanceMode.entries,
                selected = selected,
                label = { mode ->
                    val threads = mode.inferenceThreads
                    val count = pluralStringResource(R.plurals.automix_thread_count, threads, threads)
                    "${mode.localizedLabel()} · $count"
                },
                message = stringResource(R.string.automix_performance_warning),
            ) { mode ->
                AppSettings.setAutomixPerformanceMode(mode)
            }
        }

        SettingsChoiceKind.BIT_PERFECT -> {
            val selected by AppSettings.bitPerfectMode.collectAsStateWithLifecycle()
            Picker(
                options = BitPerfectMode.entries,
                selected = selected,
                label = { it.localizedLabel() },
                detail = { it.description() },
                message = stringResource(R.string.bit_perfect_sheet_warning),
                enabled = { it.isSupported },
            ) { mode ->
                if (mode == BitPerfectMode.OFF) AppSettings.setBitPerfectMode(mode) else onConfirmBitPerfect(mode)
            }
        }

        SettingsChoiceKind.LYRICS_TRANSLATOR -> {
            val selected by AppSettings.lyricsTranslator.collectAsStateWithLifecycle()
            val keys by AppSettings.translatorKeys.collectAsStateWithLifecycle()
            Picker(
                options = LyricsTranslation.Provider.entries,
                selected = selected,
                label = { it.label() },
                message = stringResource(R.string.lyrics_translator_footer),
            ) { provider ->
                AppSettings.setLyricsTranslator(provider)
                if (provider.needsKey && keys[provider].isNullOrBlank()) onNeedsTranslatorKey(provider)
            }
        }

        SettingsChoiceKind.VIDEO_CACHE_LIMIT -> {
            val limit by AppSettings.videoCacheLimitMb.collectAsStateWithLifecycle()
            Picker(
                options = AppSettings.videoCacheSizesMb,
                selected = limit,
                label = { videoLimitLabel(it) },
                onSelect = AppSettings::setVideoCacheLimitMb,
            )
        }

        SettingsChoiceKind.SONG_SWIPE_LEFT, SettingsChoiceKind.SONG_SWIPE_RIGHT -> {
            val left = choice == SettingsChoiceKind.SONG_SWIPE_LEFT
            val swipes by AppSettings.songSwipes.collectAsStateWithLifecycle()
            Picker(
                options = SongSwipeAction.entries,
                selected = if (left) swipes.left else swipes.right,
                label = { stringResource(it.labelRes) },
            ) { action ->
                AppSettings.setSongSwipes(if (left) swipes.copy(left = action) else swipes.copy(right = action))
            }
        }
    }
}
