package com.music.bitchord.data.model

/** Temporary row ids stay distinct from playable ids while connected playlists load. */
const val SPOTIFY_PENDING_PREFIX = "sp:"
const val SPOTIFY_MISSING_PREFIX = "sp-miss:"
const val TIDAL_PENDING_PREFIX = "tidal_pending:"
const val TIDAL_MISSING_PREFIX = "tidal_missing:"

val Song.isMatchPending: Boolean
    get() = videoId.startsWith(SPOTIFY_PENDING_PREFIX) || videoId.startsWith(TIDAL_PENDING_PREFIX)

val Song.isMatchMissing: Boolean
    get() = videoId.startsWith(SPOTIFY_MISSING_PREFIX) || videoId.startsWith(TIDAL_MISSING_PREFIX)

val Song.isUnresolvedMatch: Boolean get() = isMatchPending || isMatchMissing
