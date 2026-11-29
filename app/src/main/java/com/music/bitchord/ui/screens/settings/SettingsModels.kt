package com.music.bitchord.ui.screens.settings

import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import android.media.audiofx.AudioEffect
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.music.bitchord.R
import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.data.settings.AutomixPerformanceMode
import com.music.bitchord.data.settings.BitPerfectMode
import com.music.bitchord.data.settings.DownloadQuality
import com.music.bitchord.data.settings.PlayerTheme
import com.music.bitchord.data.settings.ThemeMode
import com.music.bitchord.playback.audio.bitperfect.BitPerfectOutput
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.icons.SfIcons
import java.util.Locale

/**
 * The groups of Settings that are pages of their own, in the order the main
 * page lists them. Account, Listen Together and Audio quality aren't here:
 * they stay on the main page, where they always were.
 */
enum class SettingsCategory(@param:StringRes val title: Int) {
    DOWNLOADS(R.string.downloads),
    PLAYBACK(R.string.playback),
    LYRICS(R.string.lyrics),
    CONTENT_PREFERENCES(R.string.content_preferences),
    APPEARANCE(R.string.appearance),
    PERFORMANCE(R.string.performance),
    LOCAL_MUSIC(R.string.local_music),
    STORAGE(R.string.storage),
    YOUR_DATA(R.string.your_data),
    MISCELLANEOUS(R.string.miscellaneous),
    LANGUAGE(R.string.language),
    SOFTWARE_UPDATE(R.string.software_update),
    ;

    val icon: ImageVector
        get() = when (this) {
            DOWNLOADS -> SfIcons.Download
            PLAYBACK -> SfIcons.PlayCircle
            LYRICS -> BitChordIcons.SongLyrics
            CONTENT_PREFERENCES -> SfIcons.Video
            APPEARANCE -> SfIcons.Appearance
            PERFORMANCE -> SfIcons.Performance
            LOCAL_MUSIC -> SfIcons.LibraryMusic
            STORAGE -> SfIcons.Storage
            YOUR_DATA -> SfIcons.YourData
            MISCELLANEOUS -> SfIcons.Miscellaneous
            LANGUAGE -> SfIcons.Language
            SOFTWARE_UPDATE -> SfIcons.Upload
        }
}

/** The settings whose options are a page of their own — see [SettingsChoicePage]. */
enum class SettingsChoiceKind(@param:StringRes val title: Int) {
    AUDIO_QUALITY_WIFI(R.string.on_wifi),
    AUDIO_QUALITY_CELLULAR(R.string.on_mobile_data),
    DOWNLOAD_QUALITY(R.string.download_quality),
    AUTOMIX_PERFORMANCE(R.string.automix_performance),
    BIT_PERFECT(R.string.bit_perfect_output),
}

/** "3 months of listening" — the unit a backup is actually measured in. */
internal const val CACHE_WARNING_MB = 2048
internal const val CACHE_UNLIMITED_STOP_MB = 10 * 1024 + 512

internal fun Context.countOfMonths(months: Int): String = if (months == 0) {
    getString(R.string.no_listening_history)
} else {
    resources.getQuantityString(R.plurals.listening_month_count, months, months)
}

@Composable
internal fun AudioQuality.localizedLabel(): String = stringResource(
    when (this) {
        AudioQuality.LOW -> R.string.low
        AudioQuality.MEDIUM -> R.string.medium
        AudioQuality.HIGH -> R.string.high
        AudioQuality.LOSSLESS -> R.string.lossless
    },
)

@Composable
internal fun DownloadQuality.localizedLabel(): String = stringResource(
    when (this) {
        DownloadQuality.STANDARD -> R.string.standard
        DownloadQuality.HIGH -> R.string.high
        DownloadQuality.LOSSLESS -> R.string.lossless
    },
)

@Composable
internal fun ThemeMode.localizedLabel(): String = stringResource(
    when (this) {
        ThemeMode.SYSTEM -> R.string.system
        ThemeMode.LIGHT -> R.string.light
        ThemeMode.DARK -> R.string.dark
    },
)

@Composable
internal fun PlayerTheme.localizedLabel(): String = stringResource(
    when (this) {
        PlayerTheme.DEFAULT -> R.string.player_theme_default
        PlayerTheme.LEGACY -> R.string.player_theme_legacy
        PlayerTheme.SIMPLE -> R.string.player_theme_simple
    },
)

@Composable
internal fun PlayerTheme.description(): String = stringResource(
    when (this) {
        PlayerTheme.DEFAULT -> R.string.player_theme_default_subtitle
        PlayerTheme.LEGACY -> R.string.player_theme_legacy_subtitle
        PlayerTheme.SIMPLE -> R.string.player_theme_simple_subtitle
    },
)

@Composable
internal fun AutomixPerformanceMode.localizedLabel(): String = stringResource(
    when (this) {
        AutomixPerformanceMode.EFFICIENT -> R.string.automix_mode_efficient
        AutomixPerformanceMode.BALANCED -> R.string.automix_mode_balanced
        AutomixPerformanceMode.PERFORMANCE -> R.string.automix_mode_performance
    },
)

private const val MUSICFX_PACKAGE = "com.android.musicfx"

/**
 * Hands the device's own effect panel this app's audio session.
 *
 * Resolves standard Android AudioEffect panels (MusicFX), vendor Dolby Atmos panels
 * (OnePlus, Oppo, Realme, Samsung, Xiaomi), or falls back to system sound settings.
 *
 * The standard panel normally goes first, because it is the only one handed the
 * session and so the only one that can attach to this app's audio alone. The
 * exception is a ROM that ships AOSP MusicFX *and* its own Dolby or sound-effects
 * panel — ColorOS and OxygenOS do — where MusicFX answers the standard action at top
 * priority. Following it there lands the listener in a plain equaliser that has
 * nothing to do with the Dolby processing actually shaping the phone's sound, while
 * the panel that does is one intent further down. So when the standard action
 * resolves to MusicFX and a vendor panel is present, the vendor panel leads.
 * Anywhere else — an OEM panel answering the standard action, or MusicFX being all
 * there is — the order is unchanged.
 */
fun openEqualizer(context: Context, sessionId: Int) {
    val pm = context.packageManager
    // Standard Android AudioEffect panel
    val standardPanel = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
        if (sessionId != 0) {
            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
        }
        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
        putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
    }
    val vendorPanels = listOf(
        // OnePlus / Oppo / Realme (ColorOS / OxygenOS) Dolby Atmos panels
        Intent("oplus.intent.action.settings.DOLBY_MAIN"),
        Intent().setComponent(ComponentName("com.android.settings", "com.android.settings.DolbyMainActivity")),
        Intent("oplus.intent.action.settings.SOUND_EFFECTS_MAIN"),
        Intent().setComponent(ComponentName("com.android.settings", "com.android.settings.DolbyToSoundEffectsActivity")),
        // Samsung SoundAlive / Dolby Atmos
        Intent().setComponent(ComponentName("com.sec.android.app.soundalive", "com.sec.android.app.soundalive.activity.SoundAliveMainActivity")),
        // Xiaomi / MIUI / HyperOS Audio Effects
        Intent("com.miui.audioeffect.action.EFFECT_PANEL"),
        Intent().setComponent(ComponentName("com.miui.audioeffect", "com.miui.audioeffect.AudioEffectTabActivity")),
        // Generic Dolby Audio Effect
        Intent("android.media.action.DOLBY_AUDIO_EFFECT"),
    )
    // System Sound Settings fallback
    val soundSettings = Intent(Settings.ACTION_SOUND_SETTINGS)

    val standardIsMusicFx = runCatching {
        standardPanel.resolveActivity(pm)?.packageName == MUSICFX_PACKAGE
    }.getOrDefault(false)
    val vendorPanelPresent = vendorPanels.any { panel ->
        runCatching { panel.resolveActivity(pm) != null }.getOrDefault(false)
    }
    val candidates = if (standardIsMusicFx && vendorPanelPresent) {
        vendorPanels + standardPanel + soundSettings
    } else {
        listOf(standardPanel) + vendorPanels + soundSettings
    }

    for (candidate in candidates) {
        candidate.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            if (candidate.resolveActivity(pm) != null) {
                context.startActivity(candidate)
                return
            }
        } catch (_: Exception) {
            // Try next candidate
        }
    }

    // Direct launch fallback if resolveActivity was blocked by OEM privacy gates
    for (candidate in candidates) {
        try {
            context.startActivity(candidate)
            return
        } catch (_: Exception) {
            // Try next candidate
        }
    }

    Toast.makeText(context, R.string.dolby_atmos_open_failed, Toast.LENGTH_SHORT).show()
}

internal fun formatCacheSize(mb: Int): String {
    return if (mb >= 1024) {
        val gb = mb / 1024f
        if (gb == gb.toLong().toFloat()) "${gb.toLong()} GB" else String.format(Locale.US, "%.1f GB", gb)
    } else {
        "$mb MB"
    }
}

@Composable
internal fun BitPerfectMode.localizedLabel(): String = stringResource(
    when (this) {
        BitPerfectMode.OFF -> R.string.off
        BitPerfectMode.USB_ANDROID -> R.string.bit_perfect_mode_usb_android
        BitPerfectMode.DAP_EXCLUSIVE -> R.string.bit_perfect_mode_dap_exclusive
        BitPerfectMode.USB_DIRECT -> R.string.bit_perfect_mode_usb_direct
    },
)

/** Whether this phone can use [this] at all, independent of what is plugged in. */
internal val BitPerfectMode.isSupported: Boolean
    get() = when (this) {
        BitPerfectMode.OFF -> true
        BitPerfectMode.USB_ANDROID -> Build.VERSION.SDK_INT >= 34
        BitPerfectMode.DAP_EXCLUSIVE -> Build.VERSION.SDK_INT >= 27
        BitPerfectMode.USB_DIRECT -> true
    }

@Composable
internal fun BitPerfectMode.description(): String = stringResource(
    when {
        this == BitPerfectMode.USB_ANDROID && !isSupported -> R.string.bit_perfect_requires_android_14
        this == BitPerfectMode.DAP_EXCLUSIVE && !isSupported -> R.string.bit_perfect_requires_android_8_1
        this == BitPerfectMode.OFF -> R.string.bit_perfect_mode_off_subtitle
        this == BitPerfectMode.USB_ANDROID -> R.string.bit_perfect_mode_usb_android_subtitle
        this == BitPerfectMode.USB_DIRECT -> R.string.bit_perfect_mode_usb_direct_subtitle
        else -> R.string.bit_perfect_mode_dap_exclusive_subtitle
    },
)

/**
 * What the exclusive output is doing now, rather than what was asked of it:
 * a mode can be on while the playing track still goes through the mixer.
 */
@Composable
internal fun bitPerfectSubtitle(mode: BitPerfectMode, status: BitPerfectOutput.Status): String = when {
    mode == BitPerfectMode.OFF || !mode.isSupported -> mode.description()
    status.active && status.dacLimited -> stringResource(
        R.string.bit_perfect_status_dac_limited,
        status.deviceName.orEmpty(),
        "%.1f".format(status.sampleRateHz / 1000.0),
        status.outputBits,
    )
    status.active && !status.exact -> stringResource(
        R.string.bit_perfect_status_inexact,
        status.deviceName.orEmpty(),
    )
    status.active -> stringResource(
        R.string.bit_perfect_status_active,
        status.deviceName.orEmpty(),
        "%.1f".format(status.sampleRateHz / 1000.0),
        status.outputBits,
    )
    status.fallbackReason != null -> stringResource(R.string.bit_perfect_status_unavailable, status.fallbackReason)
    else -> stringResource(R.string.bit_perfect_status_waiting)
}
