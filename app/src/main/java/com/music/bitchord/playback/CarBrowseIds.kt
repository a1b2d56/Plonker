package com.music.bitchord.playback

/** A car row from a list this run no longer holds, or holds for another account. */
internal class ExpiredBrowseContextException :
    IllegalArgumentException("Browse context expired; reopen the folder")

/** A play request that found nothing to play, e.g. a voice search with no match. */
internal class NothingToPlayException : IllegalStateException("Nothing to play")

/** A locked party listener asked for something only the host can do. */
internal class PartyLockedException : IllegalStateException("Party controls are locked")

/** "Play music" answered by playing the queue already loaded; nothing to replace. */
internal class PlayedInPlaceException : IllegalStateException("Already queued; playing in place")

private const val MOOD_PREFIX = "mood:"

/**
 * [value] when it was cached for the account signed in now ([current]; null is signed out),
 * else null: after an account switch the car never shows the previous account's lists.
 */
internal fun <T> ofAccount(value: T?, cachedFor: String?, current: String?): T? = value.takeIf { cachedFor == current }

/**
 * A car list row: [token] and [index] point into the in-memory list it was browsed from;
 * [videoId] and [parentId] are what finds it again once that list is gone. The Google app's
 * "For you" card keeps rows across Plonker restarts, and a row that only pointed into a list
 * from an earlier run played nothing. Null for ids made before they were carried.
 */
internal data class AutoBrowseRowId(val token: String, val index: Int, val videoId: String?, val parentId: String?)

private fun String.idPart() = java.net.URLEncoder.encode(this, "UTF-8")
private fun String.fromIdPart() = takeIf { it.isNotEmpty() }?.let { java.net.URLDecoder.decode(it, "UTF-8") }

internal fun autoBrowseRowId(token: String, index: Int, videoId: String, parentId: String?): String =
    "auto-browse:$token:$index:${videoId.idPart()}:${parentId.orEmpty().idPart()}"

internal fun parseAutoBrowseRowId(id: String): AutoBrowseRowId? {
    if (!id.startsWith("auto-browse:")) return null
    val parts = id.split(':', limit = 6)
    if ((parts.size != 3 && parts.size != 5) || parts[1].isBlank()) return null
    val index = parts[2].toIntOrNull()?.takeIf { it >= 0 } ?: return null
    return try {
        AutoBrowseRowId(parts[1], index, parts.getOrNull(3)?.fromIdPart(), parts.getOrNull(4)?.fromIdPart())
    } catch (_: IllegalArgumentException) {
        null // A persisted row may have been truncated in the middle of a percent escape.
    }
}

/** Prefer the same occurrence, then the same track if the list has changed. */
internal inline fun <T> AutoBrowseRowId.findIn(rows: List<T>, id: (T) -> String): T? {
    val wanted = videoId ?: return null
    var first: T? = null
    for (item in rows) {
        val row = parseAutoBrowseRowId(id(item)) ?: continue
        if (row.videoId != wanted) continue
        if (row.index == index) return item
        if (first == null) first = item
    }
    return first
}

/** Older car shortcuts kept the original YouTube browse id instead of the car folder id. */
internal fun carFolderId(id: String): String = when {
    id == "VLLM" -> LibraryBrowser.MEDIA_LIKED_ID
    id.startsWith("VL") && id.length > 2 -> "playlist:" + id.removePrefix("VL")
    id.startsWith("MPRE") || id.startsWith("UC") -> "browse:$id"
    else -> id
}

/** A Shuffle row: the list it shuffles, and that list's browse id to load it again by. */
internal fun autoShuffleId(token: String, parentId: String?): String =
    "auto-shuffle:$token:${parentId.orEmpty().idPart()}"

internal fun parseAutoShuffleId(id: String): Pair<String, String?>? {
    if (!id.startsWith("auto-shuffle:")) return null
    val parts = id.split(':', limit = 4)
    if (parts.size !in 2..3 || parts[1].isBlank()) return null
    return try {
        parts[1] to parts.getOrNull(2)?.fromIdPart()
    } catch (_: IllegalArgumentException) {
        null
    }
}

/** A mood or genre category's car id; its params token is base64, which never holds '|'. */
internal fun moodMediaId(browseId: String, params: String?): String = "$MOOD_PREFIX$browseId|${params.orEmpty()}"

/** [moodMediaId]'s browse id and params (null when it had none); null for any other id. */
internal fun parseMoodMediaId(id: String): Pair<String, String?>? {
    if (!id.startsWith(MOOD_PREFIX)) return null
    val browseId = id.removePrefix(MOOD_PREFIX).substringBefore('|', missingDelimiterValue = "")
    if (browseId.isEmpty()) return null
    return browseId to id.substringAfter('|').ifEmpty { null }
}
