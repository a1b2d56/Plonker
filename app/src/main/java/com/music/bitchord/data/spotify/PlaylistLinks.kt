package com.music.bitchord.data.spotify

import com.music.bitchord.data.model.YouTubeLink

internal fun playlistTrackId(location: String): String? = YouTubeLink.playlistEntry(location)

internal val playlistIdPattern = Regex("[A-Za-z0-9_-]+")
internal val videoIdPattern = Regex("[a-zA-Z0-9_-]{11}")

/** A real YouTube id or a supported track link, never an arbitrary stream URL. */
internal fun youtubeTrackId(value: String?): String? =
    value?.trim()?.let(::playlistTrackId)?.takeIf(videoIdPattern::matches)
