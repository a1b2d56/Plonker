package com.music.bitchord.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.music.bitchord.data.model.MusicSearchIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Index each ordered list once. A blank search can show the original rows immediately. */
@Composable
fun <T> rememberMusicMatches(
    rows: List<T>,
    enabled: Boolean,
    query: String,
    text: (T) -> String,
): List<T>? {
    if (!enabled || rows.isEmpty()) return rows
    var index by remember(rows) { mutableStateOf<MusicSearchIndex<T>?>(null) }
    LaunchedEffect(rows) {
        index = withContext(Dispatchers.Default) {
            MusicSearchIndex(rows) { row ->
                ensureActive()
                text(row)
            }
        }
    }
    val ready = index ?: return if (query.isBlank()) rows else null

    // Keep the last results on screen between keystrokes. Replacing the index
    // invalidates all old positions, especially after a queue reorder.
    var matches by remember(ready) {
        mutableStateOf(if (query.isBlank()) rows else null, referentialEqualityPolicy())
    }
    LaunchedEffect(ready, query) {
        matches = if (query.isBlank()) rows else ready.matchingInBackground(query)
    }
    return if (query.isBlank()) rows else matches
}
