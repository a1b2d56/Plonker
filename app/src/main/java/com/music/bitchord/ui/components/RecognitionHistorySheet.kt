package com.music.bitchord.ui.components

import android.icu.text.RelativeDateTimeFormatter
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.recognition.RecognitionHistory
import com.music.bitchord.recognition.RecognitionHistoryEntry
import com.music.bitchord.recognition.byRecognitionDay
import com.music.bitchord.recognition.musicSearchText
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import java.util.Locale

/**
 * Search stays on this device. Only playing or queueing an unlinked song requests a lookup.
 */
@Composable
fun RecognitionHistorySheet(
    onDismiss: () -> Unit,
    onPlay: (RecognitionHistoryEntry) -> Unit,
    onQueue: (RecognitionHistoryEntry) -> Unit,
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val flow = remember(context) { RecognitionHistory.entries(context) }
    val entries by flow.collectAsStateWithLifecycle(initialValue = null)
    var query by rememberSaveable { mutableStateOf("") }
    var pending by remember { mutableStateOf<HistoryRemoval?>(null) }
    var picked by remember { mutableStateOf(false) }
    val filter = query.trim()
    val rows = entries.orEmpty()
    val result = rememberMusicSearchResult(rows, filter, RecognitionHistoryEntry::musicSearchText)
    val ready = result?.rowsFor(filter) != null
    val zone = remember { ZoneId.systemDefault() }
    val grouped = remember(result, zone) { result?.rows.orEmpty().byRecognitionDay(zone) }
    val locale = LocalConfiguration.current.locales[0]
    val today = LocalDate.now(zone)
    val timeFormat = remember(context, locale) { DateFormat.getTimeFormat(context) }
    val fullList = rememberLazyListState()
    val scroll = if (filter.isBlank()) fullList else key(filter) { rememberLazyListState() }

    fun pick(entry: RecognitionHistoryEntry, action: (RecognitionHistoryEntry) -> Unit) {
        if (picked || !ready || pending != null) return
        picked = true
        focus.clearFocus()
        action(entry)
        onDismiss()
    }

    AlertScaffold(
        onDismiss = onDismiss,
        width = 412.dp,
        modifier = Modifier.imePadding().padding(horizontal = 12.dp, vertical = 20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.recognition_history),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (rows.isNotEmpty() && filter.isEmpty()) {
                TextButton(onClick = {
                    focus.clearFocus()
                    pending = HistoryRemoval.All
                }) {
                    Text(stringResource(R.string.clear), color = MaterialTheme.colorScheme.error)
                }
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
            }
        }
        if (rows.isNotEmpty()) {
            SearchField(
                query = query,
                onQueryChange = { query = it },
                onSubmit = {},
                placeholder = stringResource(R.string.search_this_list),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 440.dp),
            state = scroll,
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            if (entries != null && ready && grouped.isEmpty()) {
                item(key = "empty") {
                    MessageState(
                        message = if (rows.isEmpty()) stringResource(R.string.recognition_history_empty)
                            else stringResource(R.string.nothing_matches, filter),
                    )
                }
            }
            grouped.forEach { (day, matches) ->
                if (day != null) {
                    item(key = "date:$day") {
                        Text(
                            text = remember(day, today, locale) { dayLabel(day, today, locale) },
                            modifier = Modifier.padding(start = 18.dp, top = 12.dp, bottom = 4.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                items(matches, key = { it.id }) { entry ->
                    HistoryRow(
                        entry = entry,
                        time = remember(timeFormat, entry.recognizedAt) {
                            if (day == null) null else timeFormat.format(Date(entry.recognizedAt))
                        },
                        onClick = { pick(entry, onPlay) },
                        onQueue = { pick(entry, onQueue) },
                        onRemove = {
                            focus.clearFocus()
                            pending = HistoryRemoval.One(entry)
                        },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    // Keep the confirmation above the list in the same overlay, including on Back.
    CompositionLocalProvider(LocalMornyeDialogPortal provides null) {
        MornyeDialogOverlay(item = pending, onDismiss = { pending = null }) { target ->
            val single = (target as? HistoryRemoval.One)?.entry
            ConfirmationAlert(
                title = stringResource(if (single == null) R.string.recognition_history_clear_prompt else R.string.remove_from_history),
                description = single?.let { listOf(it.title, it.artist).filter(String::isNotBlank).joinToString(" — ") },
                confirmLabel = stringResource(if (single == null) R.string.clear else R.string.remove),
                destructive = true,
                onDismiss = { pending = null },
                onConfirm = {
                    if (pending == target) {
                        pending = null
                        if (single == null) RecognitionHistory.clear(context)
                        else RecognitionHistory.remove(context, single.id)
                    }
                },
            )
        }
    }
}

private sealed interface HistoryRemoval {
    data object All : HistoryRemoval
    data class One(val entry: RecognitionHistoryEntry) : HistoryRemoval
}

private fun dayLabel(day: LocalDate, today: LocalDate, locale: Locale): String {
    val direction = when (day) {
        today -> RelativeDateTimeFormatter.Direction.THIS
        today.minusDays(1) -> RelativeDateTimeFormatter.Direction.LAST
        else -> return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(day)
    }
    return RelativeDateTimeFormatter.getInstance(locale)
        .format(direction, RelativeDateTimeFormatter.AbsoluteUnit.DAY)
        .replaceFirstChar { it.titlecase(locale) }
}

@Composable
private fun HistoryRow(
    entry: RecognitionHistoryEntry,
    time: String?,
    onClick: () -> Unit,
    onQueue: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (entry.artworkUrl != null) {
                AsyncImage(
                    model = entry.artworkUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(52.dp),
                )
            } else {
                Icon(
                    Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entry.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (time != null) Text(
                text = time,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        IconButton(onClick = onQueue) {
            Icon(
                Icons.AutoMirrored.Rounded.QueueMusic,
                contentDescription = stringResource(R.string.add_to_queue),
                modifier = Modifier.size(21.dp),
            )
        }
        IconButton(onClick = onRemove) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = stringResource(R.string.recognition_history_remove),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
