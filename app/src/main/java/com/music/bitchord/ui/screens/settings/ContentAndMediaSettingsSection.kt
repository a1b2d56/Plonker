package com.music.bitchord.ui.screens.settings

import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.music.bitchord.ui.components.AlertAction
import com.music.bitchord.ui.components.AlertRule
import com.music.bitchord.ui.components.AlertScaffold
import com.music.bitchord.ui.components.IosMotion
import com.music.bitchord.ui.components.MornyeDialogOverlay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.AiChannelFilter
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.icons.SfIcons
import java.text.NumberFormat

@Composable
internal fun ContentPreferencesSettingsGroup(
    search: SettingsSearch,
) {
    val preferMusicOnly by AppSettings.preferMusicOnly.collectAsStateWithLifecycle()
    val hideRecents by AppSettings.hideRecents.collectAsStateWithLifecycle()
    val hideHomeVideos by AppSettings.hideHomeVideos.collectAsStateWithLifecycle()
    val hideTopPicks by AppSettings.hideTopPicks.collectAsStateWithLifecycle()
    val hideHomeMoods by AppSettings.hideHomeMoods.collectAsStateWithLifecycle()
    val squareVideoThumbnails by AppSettings.squareVideoThumbnails.collectAsStateWithLifecycle()
    val hideExplicit by AppSettings.hideExplicit.collectAsStateWithLifecycle()
    val hideAiMusic by AppSettings.hideAiMusic.collectAsStateWithLifecycle()
    val hideLikelyAiMusic by AppSettings.hideLikelyAiMusic.collectAsStateWithLifecycle()
    val aiListsStatus by AiChannelFilter.status.collectAsStateWithLifecycle()
    val blockedArtists by com.music.bitchord.data.RecommendationFilter.blockedArtists.collectAsStateWithLifecycle()
    val hiddenSongs by com.music.bitchord.data.RecommendationFilter.hiddenSongs.collectAsStateWithLifecycle()
    var showBlockedArtists by remember { mutableStateOf(false) }
    val context = LocalContext.current

    SearchableSettingsGroup(search, header = stringResource(R.string.content_preferences)) {
        val preferMusicOnlyTitle = stringResource(R.string.prefer_music_only)
        row(preferMusicOnlyTitle, "video", "audio", "music video", "convert", "song", "replace", "track", "addon") {
            SettingsRow(
                icon = SfIcons.Video,
                title = preferMusicOnlyTitle,
                trailing = {
                    IosSwitch(
                        checked = preferMusicOnly,
                        onCheckedChange = AppSettings::setPreferMusicOnly,
                    )
                },
                onClick = { AppSettings.setPreferMusicOnly(!preferMusicOnly) },
            )
        }
        val hideExplicitTitle = stringResource(R.string.hide_explicit)
        row(hideExplicitTitle, "explicit", "clean", "parental", "profanity", "family", "kids") {
            SettingsRow(
                icon = SfIcons.FilterAlt,
                title = hideExplicitTitle,
                subtitle = stringResource(R.string.hide_explicit_subtitle),
                trailing = {
                    IosSwitch(
                        checked = hideExplicit,
                        onCheckedChange = AppSettings::setHideExplicit,
                    )
                },
                onClick = { AppSettings.setHideExplicit(!hideExplicit) },
            )
        }
        // Hide AI-generated music, and under it, while it is on, what it hides
        // by: the likely channels too or not, the lists themselves, and the
        // community that keeps them.
        val hideAiMusicTitle = stringResource(R.string.hide_ai_music)
        row(hideAiMusicTitle, "ai", "artificial", "generated", "slop", "aislist", "channel", "filter") {
            SettingsRow(
                icon = SfIcons.AutoAwesome,
                title = hideAiMusicTitle,
                subtitle = stringResource(R.string.hide_ai_music_subtitle),
                trailing = {
                    IosSwitch(
                        checked = hideAiMusic,
                        onCheckedChange = AppSettings::setHideAiMusic,
                    )
                },
                onClick = { AppSettings.setHideAiMusic(!hideAiMusic) },
            )
        }
        val hideLikelyAiMusicTitle = stringResource(R.string.hide_likely_ai_music)
        row(hideLikelyAiMusicTitle, "ai", "generated", "likely", "aislist", "channel", "update", divided = false) {
            AnimatedVisibility(
                visible = hideAiMusic,
                enter = expandVertically(IosMotion.cardSpring()) + fadeIn(),
                exit = shrinkVertically(IosMotion.cardSpring()) + fadeOut(),
            ) {
                Column {
                    SettingsSubRow(
                        title = hideLikelyAiMusicTitle,
                        checked = hideLikelyAiMusic,
                        onCheckedChange = AppSettings::setHideLikelyAiMusic,
                    )
                    RowDivider()
                    SettingsRow(
                        icon = SfIcons.Cached,
                        title = stringResource(R.string.ai_channel_lists),
                        subtitle = aiChannelListsSubtitle(aiListsStatus),
                        enabled = !aiListsStatus.updating,
                        onClick = AiChannelFilter::updateNow,
                    )
                    RowDivider()
                    SettingsRow(
                        icon = SfIcons.Info,
                        title = stringResource(R.string.about_aislist),
                        subtitle = AiChannelFilter.ABOUT_URL.removePrefix("https://"),
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AiChannelFilter.ABOUT_URL)))
                            }
                        },
                    )
                }
            }
        }
        val blockedArtistsTitle = stringResource(R.string.blocked_artists)
        row(blockedArtistsTitle, "block", "artist", "hide", "filter", "recommend") {
            SettingsRow(
                icon = androidx.compose.material.icons.Icons.Rounded.Block,
                title = blockedArtistsTitle,
                value = if (blockedArtists.isEmpty()) {
                    stringResource(R.string.blocked_artists_empty)
                } else {
                    blockedArtists.size.toString()
                },
                onClick = { showBlockedArtists = true },
            )
        }
        if (hiddenSongs.isNotEmpty()) {
            val hiddenSongsTitle = stringResource(R.string.hidden_songs)
            row(hiddenSongsTitle, "hide", "recommend", "reset", "clear", "song") {
                SettingsRow(
                    icon = SfIcons.VisibilityOff,
                    title = hiddenSongsTitle,
                    subtitle = stringResource(R.string.hidden_songs_clear_subtitle, hiddenSongs.size),
                    onClick = com.music.bitchord.data.RecommendationFilter::clearHiddenSongs,
                )
            }
        }
        val hideRecentsTitle = stringResource(R.string.hide_recents)
        row(hideRecentsTitle, "recents", "recent", "history", "feed", "home") {
            SettingsRow(
                icon = SfIcons.VisibilityOff,
                title = hideRecentsTitle,
                trailing = {
                    IosSwitch(
                        checked = hideRecents,
                        onCheckedChange = AppSettings::setHideRecents,
                    )
                },
                onClick = { AppSettings.setHideRecents(!hideRecents) },
            )
        }
        val hideHomeVideosTitle = stringResource(R.string.hide_home_videos)
        row(hideHomeVideosTitle, "video", "music video", "feed", "home") {
            SettingsRow(
                icon = SfIcons.VisibilityOff,
                title = hideHomeVideosTitle,
                trailing = {
                    IosSwitch(
                        checked = hideHomeVideos,
                        onCheckedChange = AppSettings::setHideHomeVideos,
                    )
                },
                onClick = { AppSettings.setHideHomeVideos(!hideHomeVideos) },
            )
        }
        val hideTopPicksTitle = stringResource(R.string.hide_top_picks)
        row(hideTopPicksTitle, "top picks", "recommendations", "feed", "home") {
            SettingsRow(
                icon = SfIcons.AutoAwesome,
                title = hideTopPicksTitle,
                trailing = {
                    IosSwitch(
                        checked = hideTopPicks,
                        onCheckedChange = AppSettings::setHideTopPicks,
                    )
                },
                onClick = { AppSettings.setHideTopPicks(!hideTopPicks) },
            )
        }
        val hideHomeMoodsTitle = stringResource(R.string.hide_home_moods)
        row(hideHomeMoodsTitle, "mood", "moods", "find your mood", "feed", "home") {
            SettingsRow(
                icon = SfIcons.Star,
                title = hideHomeMoodsTitle,
                trailing = {
                    IosSwitch(
                        checked = hideHomeMoods,
                        onCheckedChange = AppSettings::setHideHomeMoods,
                    )
                },
                onClick = { AppSettings.setHideHomeMoods(!hideHomeMoods) },
            )
        }
        val squareVideoThumbnailsTitle = stringResource(R.string.square_video_thumbnails)
        row(squareVideoThumbnailsTitle, "video", "thumbnail", "cover", "artwork", "player") {
            SettingsRow(
                icon = SfIcons.Apps,
                title = squareVideoThumbnailsTitle,
                trailing = {
                    IosSwitch(
                        checked = squareVideoThumbnails,
                        onCheckedChange = AppSettings::setSquareVideoThumbnails,
                    )
                },
                onClick = { AppSettings.setSquareVideoThumbnails(!squareVideoThumbnails) },
            )
        }
    }
    MornyeDialogOverlay(
        visible = showBlockedArtists,
        onDismiss = { showBlockedArtists = false },
    ) {
        AlertScaffold(onDismiss = { showBlockedArtists = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 19.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.blocked_artists),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.W600,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                if (blockedArtists.isEmpty()) {
                    Text(
                        text = stringResource(R.string.blocked_artists_empty),
                        modifier = Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(top = 10.dp),
                    ) {
                        blockedArtists.forEach { artist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = artist.name,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = { com.music.bitchord.data.RecommendationFilter.unblockArtist(artist) },
                                ) {
                                    Text(stringResource(R.string.unblock))
                                }
                            }
                        }
                    }
                }
            }
            AlertRule()
            AlertAction(
                label = stringResource(android.R.string.ok),
                emphasised = true,
                onClick = { showBlockedArtists = false },
            )
        }
    }
}

/** What the AI channel lists' row says under its title: how many, and when last checked. */
@Composable
private fun aiChannelListsSubtitle(status: AiChannelFilter.Status): String = when {
    status.updating -> stringResource(R.string.ai_channel_lists_updating)
    status.confirmed == 0 && !status.failed -> stringResource(R.string.ai_channel_lists_none)
    // Never checked whole: one list came and the other didn't, last time.
    status.failed || status.checkedAt == 0L -> stringResource(R.string.ai_channel_lists_failed)
    else -> {
        val count = NumberFormat.getIntegerInstance()
        val checked = DateUtils.getRelativeTimeSpanString(
            status.checkedAt,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
        )
        stringResource(
            R.string.ai_channel_lists_status,
            count.format(status.confirmed),
            count.format(status.likely),
            checked,
        )
    }
}

@Composable
internal fun LocalMusicSettingsGroup(
    search: SettingsSearch,
    localMusicFolderUri: String,
    onPickLocalFolder: () -> Unit,
) {
    val filterNonMusicAudio by AppSettings.filterNonMusicAudio.collectAsStateWithLifecycle()

    SearchableSettingsGroup(search, header = stringResource(R.string.local_music)) {
        val localMusicFolderTitle = stringResource(R.string.local_music_folder)
        row(localMusicFolderTitle, "folder", "offline", "files") {
            SettingsRow(
                icon = SfIcons.Folder,
                title = localMusicFolderTitle,
                subtitle = LocalMediaRepository.selectedFolderLabel(localMusicFolderUri)
                    ?: stringResource(R.string.all_audio_folders),
                onClick = onPickLocalFolder,
            )
        }
        val useAllAudioFoldersTitle = stringResource(R.string.use_all_audio_folders)
        row(useAllAudioFoldersTitle, "folder", divided = false) {
            AnimatedVisibility(
                visible = localMusicFolderUri.isNotBlank(),
                enter = expandVertically(IosMotion.cardSpring()) + fadeIn(),
                exit = shrinkVertically(IosMotion.cardSpring()) + fadeOut(),
            ) {
                Column {
                    RowDivider()
                    SettingsRow(
                        icon = SfIcons.LibraryMusic,
                        title = useAllAudioFoldersTitle,
                        subtitle = stringResource(R.string.use_all_audio_folders_subtitle),
                        onClick = { AppSettings.setLocalMusicFolderUri("") },
                    )
                }
            }
        }
        val filterNonMusicAudioTitle = stringResource(R.string.filter_non_music_audio)
        row(filterNonMusicAudioTitle, "podcast", "recording") {
            SettingsRow(
                icon = SfIcons.FilterAlt,
                title = filterNonMusicAudioTitle,
                subtitle = stringResource(R.string.filter_non_music_audio_subtitle),
                trailing = {
                    IosSwitch(
                        checked = filterNonMusicAudio,
                        onCheckedChange = AppSettings::setFilterNonMusicAudio,
                    )
                },
                onClick = { AppSettings.setFilterNonMusicAudio(!filterNonMusicAudio) },
            )
        }
    }
}
