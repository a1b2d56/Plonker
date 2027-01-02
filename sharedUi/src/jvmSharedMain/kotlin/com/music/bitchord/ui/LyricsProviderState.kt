package com.music.bitchord.ui

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.lyrics.LyricsSource
import kotlinx.coroutines.flow.StateFlow

/** What the current track's provider picker already knows without another request. */
sealed interface LyricsProviderState {
    data object NotFetched : LyricsProviderState
    data object Fetching : LyricsProviderState
    data object NotFound : LyricsProviderState
    data class Found(val timing: LyricsRepository.Timing) : LyricsProviderState
}

/** Only the open provider picker needs to observe the individual lookup results. */
interface LyricsProviderPicker {
    val states: StateFlow<Map<LyricsSource, LyricsProviderState>>
    val preview: StateFlow<LyricsPreview?>
    fun showPreview(source: LyricsSource?)
    fun select(source: LyricsSource)
}

data class LyricsPreview(val source: LyricsSource, val lines: List<LyricLine>)
