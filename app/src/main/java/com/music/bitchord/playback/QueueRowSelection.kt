package com.music.bitchord.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.music.bitchord.data.model.QueueTier

/** Validate entry identities against the live timeline, including repeated songs. */
internal fun Player.matchingQueueRows(
    indices: List<Int>,
    mediaIds: List<String>,
    entryIds: List<String>?,
): List<Int> {
    if (indices.size != mediaIds.size || (entryIds != null && indices.size != entryIds.size)) return emptyList()
    val count = mediaItemCount
    val current = currentMediaItemIndex
    return indices.indices.mapNotNull { i ->
        val index = indices[i]
        if (index !in 0 until count || index == current) return@mapNotNull null
        val item = getMediaItemAt(index)
        val entryId = entryIds?.get(i)
        index.takeIf { item.mediaId == mediaIds[i] && (entryId.isNullOrEmpty() || item.queueEntryId == entryId) }
    }.distinct().sorted()
}

/**
 * Move upcoming rows as a single edit. Keep the playing item, history, and the tail
 * after the last selected row in place. A stale pick cancels the entire move.
 */
internal fun Player.playQueueRowsNext(
    indices: List<Int>,
    mediaIds: List<String>,
    entryIds: List<String>,
    onPromoted: (List<MediaItem>) -> Unit,
): Boolean {
    val current = currentMediaItemIndex
    if (current !in 0 until mediaItemCount || indices.isEmpty()) return false
    val rows = matchingQueueRows(indices, mediaIds, entryIds)
    if (rows.size != indices.size || rows.first() <= current) return false
    val from = current + 1
    val end = rows.last() + 1
    val moved = ArrayList<MediaItem>()
    val target = ArrayList<MediaItem>(end - from)
    for (index in rows) {
        val item = getMediaItemAt(index)
        if (item.queueTier == QueueTier.CONTEXT) moved.add(item)
        target += if (item.queueTier == QueueTier.USER_QUEUE) item
        else QueueShuffle.withQueueMetadata(item, newTier = QueueTier.USER_QUEUE)
    }
    val selected = rows.toHashSet()
    for (index in from until end) if (index !in selected) target += getMediaItemAt(index)
    QueueShuffle.replaceChanged(this, from, end, target)
    // A session can refuse edits. Never suppress a context row until it actually moved.
    if (currentMediaItemIndex != current || mediaItemCount < end) return false
    for (i in rows.indices) {
        val actual = getMediaItemAt(from + i)
        if (actual.queueTier != QueueTier.USER_QUEUE || actual.mediaId != target[i].mediaId ||
            actual.queueEntryId != target[i].queueEntryId
        ) return false
    }
    if (moved.isNotEmpty()) onPromoted(moved)
    return true
}
