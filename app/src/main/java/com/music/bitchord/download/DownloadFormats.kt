package com.music.bitchord.download

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.StreamFormat

internal enum class DownloadFormatFilter { LOSSLESS, ATMOS, AAC, OPUS }

private fun String.canonicalCodec(): String = when (val codec = trim().lowercase()) {
    "x-flac" -> "flac"
    "x-wav", "wave" -> "wav"
    else -> codec
}

/** The saved codec is independent of the quality originally requested. */
internal fun StreamFormat.downloadBadge(): String? {
    if (isDolbyAtmos) return "DOLBY"
    val name = codec?.canonicalCodec() ?: return null
    return when {
        StreamFormat(name).isLossless == true || name == "aac" || name == "opus" -> name.uppercase()
        else -> null
    }
}

private fun Song.savedFormat(): DownloadFormatFilter? {
    // Older private files may have no badge. An M4A container alone can't
    // distinguish ALAC, AAC and Dolby audio.
    val name = downloadFormat?.takeIf { it.isNotBlank() }?.substringBefore('·')
        ?: localUri?.substringBefore('?')?.substringBefore('#')?.substringAfterLast('/')?.substringAfterLast('.', "")
        ?: return null
    return when (val codec = name.canonicalCodec()) {
        "dolby", "dolby atmos" -> DownloadFormatFilter.ATMOS
        "aac" -> DownloadFormatFilter.AAC
        "opus" -> DownloadFormatFilter.OPUS
        else -> if (StreamFormat(codec).isLossless == true) DownloadFormatFilter.LOSSLESS else null
    }
}

/** Group the already sorted songs once. Unknown formats stay in the full list. */
internal class DownloadFormats(private val songs: List<Song>) {
    private val byFormat = songs.groupBy { it.savedFormat() }
    val options = DownloadFormatFilter.entries.filter { byFormat.size > 1 && it in byFormat }

    fun songsFor(filter: DownloadFormatFilter?): List<Song> =
        if (filter == null) songs else byFormat[filter].orEmpty()
}
