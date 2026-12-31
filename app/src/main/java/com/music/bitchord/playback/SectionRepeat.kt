package com.music.bitchord.playback

import androidx.media3.exoplayer.ExoPlayer
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.settings.TransitionWindow
import com.music.bitchord.playback.cast.CastController
import com.music.bitchord.wear.WearBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** A single, session-only selection. A pending start stays put while the listener seeks to B. */
internal object SectionRepeat {
    data class Selection(
        val mediaId: String,
        val startMs: Long,
        val durationMs: Long,
        val endMs: Long? = null,
    ) {
        val window = endMs?.let { TransitionWindow(startMs.toFloat() / durationMs, it.toFloat() / durationMs) }
    }

    private val current = MutableStateFlow<Selection?>(null)
    val state = current.asStateFlow()

    fun activeFor(mediaId: String?): Boolean {
        val selection = current.value ?: return false
        return selection.mediaId == mediaId && selection.endMs != null
    }

    /** Leave enough audio after B for the main-thread seek before a natural track change. */
    fun canMark(mediaId: String, position: Long, duration: Long): Boolean {
        if (SleepTimer.state.value is SleepTimer.Songs) return false
        if (mediaId.isBlank() || duration < 2_000L || position !in 0..(duration - 1_000L)) return false
        val selection = current.value ?: return position <= duration - 2_000L
        return selection.mediaId == mediaId && selection.endMs == null && position - selection.startMs >= 1_000L
    }

    fun mark(mediaId: String, position: Long, duration: Long) {
        if (!canMark(mediaId, position, duration)) return
        current.value = current.value?.copy(endMs = position, durationMs = duration)
            ?: Selection(mediaId, position, duration)
    }

    fun onSeek(position: Long) {
        val selection = current.value ?: return
        val end = selection.endMs ?: return
        if (position !in selection.startMs until end) clear()
    }

    fun clear() {
        current.value = null
    }

    /**
     * Media3 delivers this message on each pass through B, even in the background.
     * Keeping it on the player's timeline handles pauses, buffering and speed changes
     * without a second playback clock. All seeks run on the player's application looper.
     */
    suspend fun observe(player: () -> ExoPlayer?, canLoop: () -> Boolean) {
        state.collectLatest { selection ->
            if (selection == null) return@collectLatest
            val deck = player()
            val end = selection.endMs
            if (deck == null || !deck.canMarkTrack(selection.mediaId) || !canLoop() ||
                end != null && end > deck.duration - 1_000L
            ) {
                clear()
                return@collectLatest
            }
            val message = end?.let {
                deck.seekTo(selection.startMs)
                deck.createMessage { _, _ ->
                    // The callback can already be queued when the selection is cleared.
                    if (state.value === selection) {
                        if (player() === deck && canLoop() && deck.canMarkTrack(selection.mediaId)) {
                            deck.seekTo(selection.startMs)
                        } else clear()
                    }
                }.setLooper(deck.applicationLooper)
                    .setPosition(end)
                    .setDeleteAfterDelivery(false)
                    .send()
            }
            try {
                combine(ListenTogether.state, CastController.state, WearBridge.watchOutput) { party, cast, watch ->
                    party.inParty || cast.casting || watch.active
                }.first { it }
                clear()
            } finally {
                message?.cancel()
            }
        }
    }
}
