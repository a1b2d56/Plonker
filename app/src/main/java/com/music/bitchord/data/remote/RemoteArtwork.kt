package com.music.bitchord.data.remote

import java.net.URI
import java.net.URLDecoder
import java.util.Locale

/** A mixed folder can contain one image per song alongside a shared album cover. */
object RemoteArtwork {
    private val preferred = listOf("cover", "folder", "front", "albumart", "album", "artwork")

    private data class Image(val path: String, val stem: String) {
        val rank = preferred.indexOfFirst { stem.startsWith(it) }.takeIf { it >= 0 } ?: Int.MAX_VALUE
    }

    private val order = compareBy<Image>({ it.rank }, { it.stem }, { it.path })

    /** Index one listing. SMB paths are literal filenames, while WebDAV URLs encode path segments. */
    internal fun byTrack(tracks: List<String>, images: List<String>): Map<String, String> {
        if (tracks.isEmpty() || images.isEmpty()) return emptyMap()
        val byFolder = images.groupBy(::folder)
        return buildMap {
            for ((dir, songs) in tracks.groupBy(::folder)) {
                val pictures = byFolder[dir] ?: continue
                val names = songs.associateWith(::stem)
                val stems = names.values.toHashSet()
                val candidates = pictures.map { Image(it, stem(it)) }
                val exact = mutableMapOf<String, String>()
                for (image in candidates) {
                    if (image.stem in stems) {
                        exact.merge(image.stem, image.path, ::minOf)
                    }
                }
                // An image named for one recording must not become the cover of unrelated tracks.
                val fallback = candidates.asSequence().filter {
                    it.stem in preferred || (it.stem !in stems && (exact.isEmpty() || it.rank != Int.MAX_VALUE))
                }.minWithOrNull(order)?.path
                for ((song, name) in names) {
                    val cover = exact[name] ?: fallback ?: continue
                    put(song, cover)
                }
            }
        }
    }

    fun pick(siblingUrls: List<String>): String? =
        siblingUrls.map { Image(it, stem(it)) }.minWithOrNull(order)?.path

    private fun folder(path: String): String {
        if (!path.isWebUrl()) return path.substringBeforeLast('/', "").lowercase(Locale.ROOT)
        val uri = runCatching { URI(path) }.getOrNull()
            ?: return path.substringBefore('?').substringBefore('#').substringBeforeLast('/')
        val parent = uri.rawPath.orEmpty().substringBeforeLast('/', "")
        return "${uri.scheme}://${uri.rawAuthority}" + parent.split('/').joinToString("/") {
            decodeSegment(it).replace("%", "%25").replace("/", "%2F")
        }
    }

    private fun stem(path: String): String {
        val name = if (path.isWebUrl()) webFileName(path) else path.substringAfterLast('/')
        return name.substringBeforeLast('.').lowercase(Locale.ROOT)
    }

    private fun String.isWebUrl() = startsWith("https://", true) || startsWith("http://", true)

    internal fun webFileName(url: String): String =
        decodeSegment(url.substringBefore('?').substringBefore('#').substringAfterLast('/'))

    // A literal + is a plus in a path. Form decoding would silently turn it into a space.
    internal fun decodeSegment(value: String): String =
        runCatching { URLDecoder.decode(value.replace("+", "%2B"), "UTF-8") }.getOrDefault(value)
}
