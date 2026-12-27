package com.music.bitchord.playback

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.media3.common.Player
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Whole-second positions, scoped to the same stable media id as the player queue. */
internal class TrackBookmarks private constructor(
    private val prefs: SharedPreferences,
    private val key: String,
) {
    val initial = decode(prefs.getString(key, null))

    fun save(positions: List<Long>) {
        val edit = prefs.edit()
        if (positions.isEmpty()) edit.remove(key)
        else edit.putString(key, positions.joinToString(","))
        edit.apply()
    }

    companion object {
        suspend fun open(context: Context, mediaId: String): TrackBookmarks = withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences("plonker_track_bookmarks", Context.MODE_PRIVATE)
            TrackBookmarks(prefs, Uri.encode(mediaId))
        }

        internal fun decode(raw: String?): List<Long> = raw.orEmpty().split(',')
            .mapNotNull { it.toLongOrNull() }
            .filter { it >= 0 && it % 1000L == 0L }
            .distinct()
            .sorted()
    }
}

/** Check again on every action. The queue can advance while the menu is open. */
internal fun Player.canMarkTrack(mediaId: String): Boolean =
    mediaId.isNotBlank() && currentMediaItem?.mediaId == mediaId &&
        isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM) &&
        isCurrentMediaItemSeekable && !isCurrentMediaItemLive && duration > 1_000L

internal fun bookmarkPosition(positionMs: Long, durationMs: Long): Long? {
    if (durationMs <= 1_000L || positionMs !in 0 until durationMs) return null
    // Leave the same one second guard as the scrubber so a jump cannot end the track.
    return positionMs.coerceAtMost(durationMs - 1_000L) / 1_000L * 1_000L
}
