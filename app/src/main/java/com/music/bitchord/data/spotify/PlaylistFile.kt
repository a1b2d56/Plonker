package com.music.bitchord.data.spotify

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationSecondsOrNull
import com.music.bitchord.data.sources.TrackMatcher
import com.music.bitchord.data.sources.TrackMatcher.Target

internal enum class PlaylistFormat(val extension: String, val mime: String) {
    M3U("m3u", "audio/x-mpegurl"),
    CSV("csv", "text/csv");

    fun encode(playlist: LocalPlaylist): String = when (this) {
        M3U -> LocalPlaylistStore.encodeM3u(playlist)
        CSV -> encodeCsv(playlist.songs)
    }
}

internal sealed interface PlaylistRow {
    data class Linked(val song: Song) : PlaylistRow
    data class Search(val target: Target) : PlaylistRow
}

/** Preserve input positions when only some rows need an online metadata search. */
internal class PlaylistFile(val title: String, private val rows: List<PlaylistRow>, skipped: Int = 0) {
    val total = rows.size + skipped
    val searches = rows.mapNotNull { (it as? PlaylistRow.Search)?.target }
    val linkedCount = rows.size - searches.size

    fun songs(matches: List<Song?> = emptyList()): List<Song> {
        var index = 0
        return rows.mapNotNull {
            when (it) {
                is PlaylistRow.Linked -> it.song
                is PlaylistRow.Search -> matches.getOrNull(index++)
            }
        }
    }
}

internal fun parsePlaylistFile(content: String, filename: String?, fallbackTitle: String): PlaylistFile? {
    val text = content.removePrefix("\uFEFF").trimStart()
    if (text.isEmpty() || '\u0000' in text) return null
    val name = filename?.substringBeforeLast('.')?.trim()?.ifBlank { null } ?: fallbackTitle
    val first = text.lineSequence().first()
    val extension = filename?.substringAfterLast('.')?.lowercase()
    val delimiter = listOf(',', ';', '\t').maxBy { sep -> first.count { it == sep } }
    val csv = extension in listOf("csv", "tsv") ||
        (!first.startsWith('#') && (delimiter in first || headerKey(first) == "videoid") &&
            first.split(delimiter, limit = 129).any { headerKey(it) in titleKeys + linkKeys })
    if (csv) {
        return try {
            parseCsv(text, delimiter, name)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
    if (extension !in listOf("m3u", "m3u8") && !first.startsWith('#') &&
        !first.contains('/') && !first.contains('\\') && !first.contains('.')) return null
    val songs = LocalPlaylistStore.parseM3uSongs(text)
    if (songs.isEmpty()) return null
    val title = text.lineSequence().map(String::trim).firstOrNull { it.startsWith("#PLAYLIST:") }
        ?.substringAfter(':')?.trim()?.ifBlank { null } ?: name
    return PlaylistFile(title, songs.map { PlaylistRow.Linked(it) })
}

private val titleKeys = setOf("title", "track", "trackname", "tracktitle", "song", "songname")
private val linkKeys = setOf("youtubeurl", "youtubemusicurl", "youtubelink", "videoid", "youtubeid", "url", "link", "trackurl")
private fun headerKey(value: String) = value.lowercase().filter { it in 'a'..'z' }
private val videoIdPattern = Regex("[a-zA-Z0-9_-]{11}")
private const val CSV_HEADER = "Track,Artist,Album,Duration,YouTube URL,Explicit"

private fun parseCsv(text: String, delimiter: Char, name: String): PlaylistFile? {
    val records = csvRecords(text, delimiter).iterator()
    if (!records.hasNext()) return null
    val header = records.next()
    val fields = header.map(::headerKey)
    val ownFormat = header.joinToString(",") == CSV_HEADER
    val titleIndex = fields.indexOfFirst { it in titleKeys }
    val artistIndex = fields.indexOfFirst { it in setOf("artist", "artists", "artistname", "artistnames", "trackartist") }
    val albumIndex = fields.indexOfFirst { it == "album" || it == "albumname" }
    val durationIndex = fields.indexOfFirst { it in setOf("duration", "durationms", "durationseconds", "length", "time") }
    val explicitIndex = fields.indexOf("explicit")
    val links = fields.indices.filter { fields[it] in linkKeys }
    if (links.isEmpty() && (titleIndex < 0 || artistIndex < 0)) return null

    val rows = mutableListOf<PlaylistRow>()
    var skipped = 0
    for (row in records) {
        if (row == header || row.all(String::isBlank)) continue
        require(rows.size + skipped < MAX_PLAYLIST_ROWS)
        fun cell(index: Int): String {
            val value = row.getOrNull(index).orEmpty().trim()
            return if (ownFormat && value.startsWith('\'') && needsEscape(value.drop(1))) value.drop(1) else value
        }
        val id = links.firstNotNullOfOrNull { index ->
            val value = cell(index)
            val candidate = if (fields[index].endsWith("id")) value
                else if (value.startsWith("http", true)) playlistTrackId(value)?.takeUnless { it == value }
                else null
            candidate?.takeIf(videoIdPattern::matches)
        }
        val title = cell(titleIndex)
        val artist = cell(artistIndex)
        val album = cell(albumIndex).ifBlank { null }
        val length = cell(durationIndex)
        val seconds = if (fields.getOrNull(durationIndex) == "durationms") {
            length.toLongOrNull()?.let(::durationSecondsOrNull)
        } else length.toIntOrNull()?.takeIf { it > 0 } ?: TrackMatcher.secondsOf(length)
        val explicit = cell(explicitIndex).lowercase().toBooleanStrictOrNull()
        when {
            id != null -> rows.add(PlaylistRow.Linked(Song(
                videoId = id, title = title.ifBlank { id }, artist = artist,
                thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                albumName = album, isExplicit = explicit,
                durationText = seconds?.let(::playlistDuration),
            )))
            title.isNotBlank() && artist.isNotBlank() ->
                rows.add(PlaylistRow.Search(Target(title, artist, seconds, album, explicit)))
            else -> skipped++
        }
    }
    return if (rows.isEmpty()) null else PlaylistFile(name, rows, skipped)
}

private fun needsEscape(value: String) =
    value.trimStart().firstOrNull() in listOf('=', '+', '-', '@', '\'') || value.startsWith('\t') || value.startsWith('\r')

private fun encodeCsv(songs: List<Song>): String = buildString {
    append(CSV_HEADER).append("\r\n")
    for (song in songs) {
        for (field in listOf(song.title, song.artist, song.albumName.orEmpty())) {
            append('"')
            if (needsEscape(field)) append('\'')
            append(field.replace("\"", "\"\"")).append("\",")
        }
        song.playlistSeconds()?.let { append(playlistDuration(it)) }
        append(',')
        // Never put local paths, content URIs or private stream URLs in a spreadsheet.
        if (videoIdPattern.matches(song.videoId)) append("https://music.youtube.com/watch?v=").append(song.videoId)
        append(',').append(song.isExplicit?.toString().orEmpty()).append("\r\n")
    }
}

/** Quoted fields can span physical lines. Bound individual cells and columns as well as file bytes. */
private fun csvRecords(text: String, delimiter: Char): Sequence<List<String>> = sequence {
    var pos = 0
    while (pos < text.length) {
        val row = mutableListOf<String>()
        do {
            require(row.size < 128)
            val cell = StringBuilder()
            if (text.getOrNull(pos) == '"') {
                pos++
                while (true) {
                    require(pos < text.length && cell.length < 4096)
                    val char = text[pos++]
                    if (char == '"') {
                        if (text.getOrNull(pos) != '"') break
                        pos++
                    }
                    cell.append(char)
                }
                while (text.getOrNull(pos) == ' ') pos++
            } else {
                while (pos < text.length && text[pos] != delimiter && text[pos] != '\n' && text[pos] != '\r') {
                    require(cell.length < 4096)
                    cell.append(text[pos++])
                }
            }
            row.add(cell.toString())
            val separator = text.getOrNull(pos++) ?: break
            if (separator == '\r' && text.getOrNull(pos) == '\n') pos++
            if (separator == '\n' || separator == '\r') break
            require(separator == delimiter)
        } while (true)
        yield(row)
    }
}
