package com.music.bitchord.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.SongInfo
import com.music.bitchord.data.SongInfoRepository
import com.music.bitchord.data.compactCount
import com.music.bitchord.data.deviceAudioUri
import com.music.bitchord.data.hasRemoteSongInfo
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.remote.RemoteSong
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.sources.SourceRegistry
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.data.stats.TrackListening
import com.music.bitchord.ui.replay.formatListening
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date

/** The actions menu can live inside the player's own window, so use a separate dialog. */
@Composable
internal fun SongInfoDialog(song: Song, onDismiss: () -> Unit) = key(song.videoId) {
    val offline by AppSettings.effectiveOffline.collectAsStateWithLifecycle()
    val peerRevision by ListeningStats.peerRevision.collectAsStateWithLifecycle()
    val listening by produceState<TrackListening?>(null, song.title, song.artist, peerRevision) {
        value = ListeningStats.listeningFor(song)
    }
    var retry by remember { mutableIntStateOf(0) }
    val online = !offline && song.hasRemoteSongInfo
    val info = if (online) {
        key(song.albumId, song.albumName, retry) {
            produceState<SongInfo?>(null) { value = SongInfoRepository.load(song, offline) }.value
        }
    } else null
    val scroll = rememberScrollState()
    val onSurface = MaterialTheme.colorScheme.onSurface

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val cardAnimModifier = rememberStandaloneMornyeCardModifier()
        Column(
            Modifier
                .width(ALERT_WIDTH)
                .then(cardAnimModifier)
                .clip(RoundedCornerShape(ALERT_CORNER))
                .background(MaterialTheme.colorScheme.surface),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 19.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.song_info),
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
                    color = onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = song.title,
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                    color = onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (song.artist.isNotBlank()) {
                    Text(
                        text = song.artist,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                        color = onSurface.copy(alpha = 0.6f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            AlertRule()
            val surface = MaterialTheme.colorScheme.surface
            // Reserve space for the actions first. Measure the scrollable content only once.
            Box(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = ACTION_HEIGHT * 6)) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .drawWithContent {
                            drawContent()
                            if (scroll.canScrollForward) {
                                drawRect(Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    1f to surface,
                                    startY = size.height - 28.dp.toPx(),
                                    endY = size.height,
                                ))
                            }
                        }
                        .verticalScroll(scroll),
                ) {
                    SongInfoRows(song, info, listening)
                    if (online && info == null) {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.CenterHorizontally).padding(14.dp).size(16.dp),
                            color = onSurface.copy(alpha = 0.5f),
                            strokeWidth = 1.75.dp,
                        )
                    }
                    info?.credits?.forEach { credit ->
                        AlertRule(Modifier.padding(start = 16.dp))
                        SongInfoCreditRow(role = credit.role, names = credit.text)
                    }
                    if (info?.failed == true) {
                        Text(
                            text = stringResource(R.string.song_info_error),
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 15.sp),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                if (scroll.canScrollForward) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = onSurface.copy(alpha = 0.35f),
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp).size(16.dp),
                    )
                }
            }

            AlertRule()
            if (info?.failed == true) {
                AlertAction(label = stringResource(R.string.song_info_retry), emphasised = false, onClick = { retry++ })
                AlertRule()
            }
            AlertAction(label = stringResource(R.string.done), emphasised = true, onClick = onDismiss)
        }
    }
}

@Composable
private fun SongInfoRows(song: Song, info: SongInfo?, listening: TrackListening?) {
    val source = when {
        song.localPath != null || song.videoId.startsWith("content://") || song.videoId.startsWith("file://") ->
            stringResource(R.string.on_device)
        song.deviceAudioUri != null -> stringResource(R.string.downloads)
        song.hasRemoteSongInfo -> stringResource(R.string.search_source_youtube)
        else -> RemoteSong.sourceName(song.videoId) ?: SourceRegistry.parseTrackKey(song.videoId)?.let { (id, _) ->
            SourceRegistry.config(id)?.displayName ?: stringResource(R.string.search_source_addons)
        }
    }
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val personal = remember(listening, locale, context) {
        buildList {
            if (listening == null) return@buildList
            add(R.string.song_info_your_plays to NumberFormat.getIntegerInstance(locale).format(listening.plays))
            if (listening.ms > 0L) {
                val time = if (listening.ms < 60_000L) {
                    context.getString(R.string.seconds_short, (listening.ms / 1000).coerceAtLeast(1))
                } else formatListening(context, listening.ms)
                add(R.string.song_info_listened to time)
            }
            listening.lastPlayedAt?.let { last ->
                val date = DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(last))
                add(R.string.song_info_last_played to date)
            }
        }
    }
    val rows = personal + songInfoRows(song, info, source)
    if (rows.isEmpty()) {
        SongInfoRow(stringResource(R.string.song_info_album), stringResource(R.string.song_info_unavailable))
    }
    rows.forEachIndexed { index, (label, value) ->
        if (index > 0) AlertRule(Modifier.padding(start = 16.dp))
        SongInfoRow(stringResource(label), value)
    }
}

internal fun songInfoRows(song: Song, info: SongInfo?, source: String?): List<Pair<Int, String>> = buildList {
    fun row(label: Int, value: String?) {
        if (!value.isNullOrBlank()) add(label to value.trim())
    }
    row(R.string.song_info_album, info?.album?.takeIf { it.isNotBlank() } ?: song.albumName)
    row(R.string.song_info_release_date, info?.releaseDate ?: info?.releaseYear)
    row(R.string.song_info_track_number, song.trackNumber?.takeIf { it > 0 }?.toString())
    row(R.string.song_info_duration, song.durationText)
    row(R.string.pipeline_source, source)
    row(R.string.pipeline_format, song.downloadFormat)
    row(R.string.song_info_views, info?.views?.let(::compactCount))
    row(R.string.song_info_likes, info?.likes)
    row(R.string.song_info_comments, info?.comments)
}

@Composable
private fun SongInfoRow(label: String, value: String) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = ACTION_HEIGHT).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f, fill = false),
            style = style,
            color = onSurface.copy(alpha = 0.6f),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            modifier = Modifier.weight(1.25f, fill = false),
            style = style,
            color = onSurface,
            textAlign = TextAlign.End,
        )
    }
}

/**
 * One credit under the standard rows: the role small and dimmed, the names
 * below it at full size.
 */
@Composable
private fun SongInfoCreditRow(role: String, names: String) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(
            text = role,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
            color = onSurface.copy(alpha = 0.6f),
        )
        Text(
            text = names,
            modifier = Modifier.padding(top = 2.dp),
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
            color = onSurface,
        )
    }
}
