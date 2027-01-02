package com.music.bitchord.ui

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsSource
import kotlinx.coroutines.flow.StateFlow

/** What the current track's provider picker already knows without another request. */
enum class LyricsProviderState {
    NOT_FETCHED,
    FETCHING,
    FOUND,
    NOT_FOUND,
}

/** Only the open provider picker needs to observe the individual lookup results. */
interface LyricsProviderPicker {
    val states: StateFlow<Map<LyricsSource, LyricsProviderState>>
    val preview: StateFlow<LyricsPreview?>
    fun showPreview(source: LyricsSource?)
    fun select(source: LyricsSource)
}

data class LyricsPreview(val source: LyricsSource, val lines: List<LyricLine>)
