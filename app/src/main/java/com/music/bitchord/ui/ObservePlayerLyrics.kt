package com.music.bitchord.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.deviceAudioUri
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.settings.AppSettings

/** Keep the phone and TV player on the same lookup, including paused and local tracks. */
@Composable
internal fun ObservePlayerLyrics(viewModel: MainViewModel, song: Song?, durationMs: Long) {
    val enabled by AppSettings.syncedLyrics.collectAsStateWithLifecycle()
    val sources by AppSettings.lyricsSources.collectAsStateWithLifecycle()
    val order by AppSettings.lyricsSourceOrder.collectAsStateWithLifecycle()
    val syllables by AppSettings.prioritizeSyllableSync.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel, song, durationMs, enabled, sources, order, syllables) {
        if (song == null || !enabled) {
            viewModel.loadLyrics(null, 0L)
        } else {
            val key = LyricsLookupKey(
                song.videoId, sources, order, syllables, song.title, song.artist, song.albumName, song.deviceAudioUri,
                song.localPath,
            )
            // A skip while paused may supply only the catalogue's duration.
            viewModel.loadLyrics(key, durationMs.takeIf { it > 0L } ?: song.durationMillis())
        }
    }
}
