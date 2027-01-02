package com.music.bitchord.data.model

import java.net.URI
import java.net.URISyntaxException
import java.net.URLDecoder

/** Catalogue targets only. A shared URL is never itself a playback or network destination. */
sealed interface YouTubeLink {
    sealed interface Target : YouTubeLink
    data class Track(val videoId: String) : Target
    data class Page(val browseId: String) : Target {
        val type: BrowseType get() = when {
            browseId.startsWith("UC") -> BrowseType.ARTIST
            browseId.startsWith("MPRE") || browseId.startsWith("VLOLAK") -> BrowseType.ALBUM
            else -> BrowseType.PLAYLIST
        }
    }
    data class Search(val query: String) : YouTubeLink

    companion object {
        private val webUrl = Regex("""https?://[^\s<>"“”]+""", RegexOption.IGNORE_CASE)
        private val id = Regex("[A-Za-z0-9_-]{1,256}")
        private val videoId = Regex("[A-Za-z0-9_-]{11}")
        private val hosts = setOf("youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be")

        fun containsUrl(text: String): Boolean = webUrl.containsMatchIn(text)

        private fun urls(text: String): Sequence<String> = webUrl.findAll(text).map {
            it.value.trimEnd('.', ',', ';', '!', ')', ']', '}', '\'', '’', '。', '，')
        }

        fun fromText(text: String): YouTubeLink? = urls(text).firstNotNullOfOrNull(::parse)

        /** A bare id is ambiguous. Leave ordinary words, including capitalized names, to search. */
        fun possibleId(text: String): String? = text.trim().takeIf { value ->
            videoId.matches(value) && (value.any { !it.isLetter() } ||
                (value.drop(1).any { it.isUpperCase() } && value.any { it.isLowerCase() }))
        }

        fun parse(url: String): YouTubeLink? {
            val uri = uri(url) ?: return null
            if (uri.site !in hosts || uri.rawUserInfo != null || uri.port != -1) return null
            val path = uri.rawPath.trim('/')
            val track = uri.trackId()
            if (track != null) return track.takeIf(videoId::matches)?.let(::Track)
            if (uri.site == "youtu.be") return null
            return when (path.substringBefore('/')) {
                "watch", "playlist" -> {
                    if ('/' in path) return null
                    val list = uri.parameter("list")?.takeIf(id::matches) ?: return null
                    val bare = list.removePrefix("VL")
                    if (bare.isEmpty()) null else Page("VL$bare")
                }
                "channel", "browse" -> {
                    val target = path.substringAfter('/', "").takeIf(id::matches) ?: return null
                    when {
                        target.startsWith("UC") && target.length > 2 -> Page(target)
                        !path.startsWith("browse/") -> null
                        target.startsWith("MPRE") && target.length > 4 -> Page(target)
                        target.startsWith("VL") && target.length > 2 -> Page(target)
                        target.startsWith("PL") || target.startsWith("OLAK") -> Page("VL$target")
                        else -> null
                    }
                }
                "search", "results" -> (uri.parameter("q") ?: uri.parameter("search_query"))
                    ?.trim()?.takeIf { it.isNotBlank() && !containsUrl(it) }?.let(::Search)
                else -> null
            }
        }

        /** Old M3U files wrap shorter ids. Preserve non-YouTube entries, including local paths. */
        fun playlistEntry(location: String): String? {
            val uri = uri(location) ?: return location
            if (uri.site !in hosts) return location
            if (uri.rawUserInfo != null || uri.port != -1) return null
            return uri.trackId()?.takeIf(id::matches)
        }

        private fun uri(value: String): URI? {
            if (!value.startsWith("https://", true) && !value.startsWith("http://", true)) return null
            return try {
                URI(value)
            } catch (_: URISyntaxException) {
                null
            }
        }

        private val URI.site: String? get() = host?.lowercase()?.removePrefix("www.")

        private fun URI.trackId(): String? {
            val path = rawPath.trim('/')
            if (site == "youtu.be") return path
            return when {
                path == "watch" -> parameter("v")
                path.substringBefore('/') in setOf("shorts", "embed", "v", "live") -> path.substringAfter('/', "")
                else -> null
            }
        }

        private fun URI.parameter(name: String): String? = rawQuery?.splitToSequence('&')
            ?.firstOrNull { it.startsWith("$name=") }
            ?.let { URLDecoder.decode(it.substringAfter('='), "UTF-8") }
    }
}
