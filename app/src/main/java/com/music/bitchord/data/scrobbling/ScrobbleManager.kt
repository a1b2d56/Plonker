package com.music.bitchord.data.scrobbling

import android.os.SystemClock
import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.model.durationSecondsOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

internal fun Song.scrobbleDurationMs(measuredMs: Long?): Long =
    measuredMs?.takeIf { it > 0L } ?: durationMillis()

internal fun Song.scrobbleSeconds(measuredMs: Long?): Int? =
    durationSecondsOrNull(scrobbleDurationMs(measuredMs))

class ScrobbleManager(
    private val scope: CoroutineScope,
    var minSongDuration: Int = 30,
    var scrobbleDelayPercent: Float = 0.5f,
    var scrobbleDelaySeconds: Int = 180,
    private val elapsedMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val timestampSeconds: () -> Long = { System.currentTimeMillis() / 1_000L },
    private val submit: suspend (String, String, String?, Int?, Long) -> Unit = ScrobbleRetry::submitLastFm,
) {
    // Each transition gets its own clock, including repeat-one. The wall clock
    // timestamps the listen, while elapsed time controls when it qualifies.
    private class Listen(val song: Song, val timestamp: Long) {
        var durationSeconds: Int? = null
        var remainingMs = 0L
        var runningSince: Long? = null
    }

    private var current: Listen? = null
    private var timer: Job? = null
    private var nowPlaying: Job? = null
    var useNowPlaying = true
        set(value) {
            field = value
            if (!value) nowPlaying?.cancel()
        }
    var usePrimaryArtistOnly = false

    fun destroy() = onSongStop()

    fun onSongStart(song: Song?, durationMs: Long? = null) {
        onSongStop()
        if (song == null) return
        val listen = Listen(song, timestampSeconds())
        current = listen
        startOrResume(listen, durationMs)
        if (useNowPlaying) updateNowPlaying(song, listen.durationSeconds)
    }

    fun onSongStop() {
        timer?.cancel()
        timer = null
        nowPlaying?.cancel()
        nowPlaying = null
        current = null
    }

    fun onPlayerStateChanged(isPlaying: Boolean, song: Song?, durationMs: Long? = null) {
        val listen = current
        when {
            song == null -> onSongStop()
            !isPlaying -> pause()
            listen == null || listen.song.videoId != song.videoId ||
                listen.song.queueEntryId != song.queueEntryId -> onSongStart(song, durationMs)
            else -> startOrResume(listen, durationMs)
        }
    }

    private fun startOrResume(listen: Listen, durationMs: Long?) {
        // Player callbacks and settings changes can repeat while already playing.
        if (listen.runningSince != null) return
        if (listen.durationSeconds == null) {
            // The player may report the duration only after buffering.
            val seconds = listen.song.scrobbleSeconds(durationMs) ?: return
            listen.durationSeconds = seconds
            if (seconds <= minSongDuration) return
            listen.remainingMs = minOf(
                (seconds * 1_000.0 * scrobbleDelayPercent).roundToLong(),
                scrobbleDelaySeconds * 1_000L,
            )
            if (listen.remainingMs <= 0L) {
                finish(listen)
                return
            }
        }
        if (listen.remainingMs <= 0L) return
        listen.runningSince = elapsedMs()
        timer = scope.launch {
            delay(listen.remainingMs)
            if (current === listen && listen.runningSince != null) finish(listen)
        }
    }

    private fun pause() {
        val listen = current ?: return
        val start = listen.runningSince ?: return
        timer?.cancel()
        timer = null
        listen.runningSince = null
        listen.remainingMs -= (elapsedMs() - start).coerceAtLeast(0L)
        // A pause may be delivered before the scheduled callback at the same instant.
        if (listen.remainingMs <= 0L) finish(listen)
    }

    private fun finish(listen: Listen) {
        listen.runningSince = null
        listen.remainingMs = 0L
        timer = null
        val song = listen.song
        val artist = song.artist.forScrobble()
        // ScrobbleRetry persists the listen before delivery. A later track
        // transition cannot change this submission's timestamp or duration.
        scope.launch {
            runCatching {
                submit(artist, song.title, song.albumName, listen.durationSeconds, listen.timestamp)
            }.onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.e(TAG, "Failed to queue scrobble", throwable)
            }
        }
    }

    private fun updateNowPlaying(song: Song, durationSeconds: Int?) {
        val artist = song.artist.forScrobble()
        nowPlaying = scope.launch {
            LastFM.updateNowPlaying(
                artist = artist,
                track = song.title,
                album = song.albumName,
                duration = durationSeconds,
            ).onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.e(TAG, "Failed to update now playing", throwable)
            }
        }
    }

    private fun String.forScrobble(): String = if (usePrimaryArtistOnly) primaryArtist() else this

    companion object {
        private const val TAG = "ScrobbleManager"
    }
}
