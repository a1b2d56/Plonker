package com.music.bitchord.ui.screens.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.LyricsTranslation
import com.music.bitchord.data.lyrics.translationLanguageName
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.IosMotion
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.icons.SfIcons
import java.util.Locale

/**
 * Everything about lyrics, on a page of its own: whether they are looked up,
 * how they are drawn, where they come from, and what goes under each line.
 * These rows used to be split between Appearance and Playback.
 */
@Composable
internal fun LyricsSettingsGroup(
    search: SettingsSearch,
    onLyricsSources: () -> Unit,
    onTranslationLanguage: () -> Unit,
    onOpenChoice: (SettingsChoiceKind) -> Unit = {},
    onEditTranslatorKey: (LyricsTranslation.Provider) -> Unit = {},
) {
    val syncedLyrics by AppSettings.syncedLyrics.collectAsStateWithLifecycle()
    val hideLyricsPreview by AppSettings.hideLyricsPreview.collectAsStateWithLifecycle()
    val lyricsBlur by AppSettings.lyricsBlur.collectAsStateWithLifecycle()
    val lyricsSources by AppSettings.lyricsSources.collectAsStateWithLifecycle()
    val translationLanguage by AppSettings.translationLanguage.collectAsStateWithLifecycle()
    val romanizedLyrics by AppSettings.romanizedLyrics.collectAsStateWithLifecycle()
    val translator by AppSettings.lyricsTranslator.collectAsStateWithLifecycle()
    val translatorKeys by AppSettings.translatorKeys.collectAsStateWithLifecycle()

    SearchableSettingsGroup(search, header = stringResource(R.string.lyrics)) {
        val syncedLyricsTitle = stringResource(R.string.synced_lyrics)
        // The rows under this one are only here while it is on.
        row(syncedLyricsTitle, "lyrics", "translation", "lrclib", "musixmatch") {
            SettingsRow(
                icon = SfIcons.Notes,
                title = syncedLyricsTitle,
                subtitle = stringResource(R.string.synced_lyrics_subtitle),
                trailing = {
                    IosSwitch(
                        checked = syncedLyrics,
                        onCheckedChange = AppSettings::setSyncedLyrics,
                    )
                },
                onClick = { AppSettings.setSyncedLyrics(!syncedLyrics) },
            )
        }
        // Nothing to choose between while the feature is off, and the
        // sources are third-party services being reached on the user's
        // connection — which is the part worth being able to narrow.
        val hideLyricsPreviewTitle = stringResource(R.string.hide_lyrics_preview)
        val lyricsBlurTitle = stringResource(R.string.blur_unfocused_lyrics)
        val lyricsSourcesTitle = stringResource(R.string.lyrics_sources)
        val translationLanguageTitle = stringResource(R.string.translation_language)
        val romanizedLyricsTitle = stringResource(R.string.romanized_lyrics)
        val translatorTitle = stringResource(R.string.lyrics_translator)
        val apiKeyTitle = stringResource(R.string.translator_api_key)
        row(
            lyricsBlurTitle, "lyrics", "blur", "sources", "translation",
            hideLyricsPreviewTitle, "hide", "preview",
            "romanize", "romanise", "romaji", "pinyin", "latin", "pronunciation",
            translatorTitle, "translator", "deepl", "openai", "chatgpt", "claude", "gemini", "api key",
            divided = false,
        ) {
            AnimatedVisibility(
                visible = syncedLyrics,
                enter = expandVertically(IosMotion.cardSpring()) + fadeIn(),
                exit = shrinkVertically(IosMotion.cardSpring()) + fadeOut(),
            ) {
                Column {
                    RowDivider()
                    // The line on the player only: the lyrics are still looked up
                    // and still open from its lyrics button, which is why it lives
                    // under this switch rather than in place of it. (Ported from
                    // BitChord, github.com/kushagrasinghx/BitChord, GPL-3.0.)
                    SettingsRow(
                        icon = SfIcons.VisibilityOff,
                        title = hideLyricsPreviewTitle,
                        subtitle = stringResource(R.string.hide_lyrics_preview_subtitle),
                        trailing = {
                            IosSwitch(
                                checked = hideLyricsPreview,
                                onCheckedChange = AppSettings::setHideLyricsPreview,
                            )
                        },
                        onClick = { AppSettings.setHideLyricsPreview(!hideLyricsPreview) },
                    )
                    RowDivider()
                    SettingsRow(
                        icon = SfIcons.BlurOn,
                        title = lyricsBlurTitle,
                        subtitle = stringResource(R.string.blur_unfocused_lyrics_subtitle),
                        trailing = {
                            IosSwitch(
                                checked = lyricsBlur,
                                onCheckedChange = AppSettings::setLyricsBlur,
                            )
                        },
                        onClick = { AppSettings.setLyricsBlur(!lyricsBlur) },
                    )
                    RowDivider()
                    SettingsRow(
                        icon = SfIcons.Language,
                        title = lyricsSourcesTitle,
                        subtitle = lyricsSources
                            .sortedBy { it.ordinal }
                            .joinToString(", ") { it.label }
                            .ifEmpty { stringResource(R.string.no_lyrics_sources_enabled) },
                        trailing = { Chevron() },
                        onClick = onLyricsSources,
                    )
                    RowDivider()
                    SettingsRow(
                        icon = SfIcons.Translate,
                        title = translationLanguageTitle,
                        subtitle = if (translationLanguage.isBlank()) {
                            stringResource(R.string.translation_language_subtitle)
                        } else {
                            translationLanguageName(
                                translationLanguage,
                                AppCompatDelegate.getApplicationLocales().get(0) ?: Locale.getDefault(),
                            )
                        },
                        trailing = { Chevron() },
                        onClick = onTranslationLanguage,
                    )
                    RowDivider()
                    // Google's free translator unless the listener brings a key
                    // for one of the others.
                    SettingsRow(
                        icon = SfIcons.Translate,
                        title = translatorTitle,
                        value = translator.label(),
                        onClick = { onOpenChoice(SettingsChoiceKind.LYRICS_TRANSLATOR) },
                    )
                    AnimatedVisibility(
                        visible = translator.needsKey,
                        enter = expandVertically(IosMotion.cardSpring()) + fadeIn(),
                        exit = shrinkVertically(IosMotion.cardSpring()) + fadeOut(),
                    ) {
                        Column {
                            RowDivider()
                            SettingsRow(
                                icon = SfIcons.Key,
                                title = apiKeyTitle,
                                subtitle = if (translatorKeys[translator].isNullOrBlank()) {
                                    stringResource(R.string.translator_api_key_missing)
                                } else {
                                    stringResource(R.string.translator_api_key_saved, translator.label())
                                },
                                trailing = { Chevron() },
                                onClick = { onEditTranslatorKey(translator) },
                            )
                        }
                    }
                    RowDivider()
                    // The player's Romanize button is per song and forgets;
                    // this is the same thing left on.
                    SettingsRow(
                        icon = SfIcons.Font,
                        title = romanizedLyricsTitle,
                        subtitle = stringResource(R.string.romanized_lyrics_subtitle),
                        trailing = {
                            IosSwitch(
                                checked = romanizedLyrics,
                                onCheckedChange = AppSettings::setRomanizedLyrics,
                            )
                        },
                        onClick = { AppSettings.setRomanizedLyrics(!romanizedLyrics) },
                    )
                }
            }
        }
    }
}
