package com.music.bitchord.data.spotify

import java.net.URI
import java.net.URISyntaxException

/** Keep other players' paths and stream URLs intact. A broken YouTube link isn't a playable row. */
internal fun playlistTrackId(location: String): String? {
    if (!location.startsWith("https://", true) && !location.startsWith("http://", true)) return location
    val uri = try {
        URI(location)
    } catch (_: URISyntaxException) {
        return location
    }
    val path = uri.rawPath.trim('/')
    val id = when (uri.host?.lowercase()?.removePrefix("www.")) {
        "youtu.be" -> path
        "youtube.com", "music.youtube.com", "m.youtube.com" -> when (path.substringBefore('/')) {
            "watch" -> uri.rawQuery?.splitToSequence('&')?.firstOrNull { it.startsWith("v=") }?.drop(2)
            "shorts", "embed", "v" -> path.substringAfter('/', "")
            else -> null
        }
        else -> return location
    }
    // Older M3U exports also wrap short, non-standard track identifiers as watch URLs.
    return id?.takeIf(playlistIdPattern::matches)
}

internal val playlistIdPattern = Regex("[A-Za-z0-9_-]+")
internal val videoIdPattern = Regex("[a-zA-Z0-9_-]{11}")

/** A real YouTube id or a supported track link, never an arbitrary stream URL. */
internal fun youtubeTrackId(value: String?): String? =
    value?.trim()?.let(::playlistTrackId)?.takeIf(videoIdPattern::matches)
