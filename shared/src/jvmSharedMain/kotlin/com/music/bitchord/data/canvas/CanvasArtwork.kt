package com.music.bitchord.data.canvas

import com.music.bitchord.data.model.maskKnownBands
import com.music.bitchord.data.model.unmaskKnownBands
import java.text.Normalizer
import java.util.Locale

/**
 * Which provider a clip came from — read by
 * [CanvasArtworkPlayer][com.music.bitchord.ui.player.CanvasArtworkPlayer]'s
 * caller, to decide whether the backdrop should keep re-tinting itself off
 * the clip as it loops rather than settling on its first frame (see that
 * call site for why Spotify's Canvas gets the periodic re-tint and the others
 * don't), and by the lyrics share, which offers Apple's and Spotify's clips
 * by name.
 */
enum class CanvasSource { SPOTIFY, APPLE, OTHER }

/**
 * A looping video that stands in for a track's cover art — what Spotify calls
 * a Canvas and Apple calls motion artwork.
 *
 * [url] is what the player mounts; [fallbackUrl] is tried once if that errors,
 * which is how the Apple provider hands over a second rendition of the same
 * clip when the preferred one won't decode. The three metadata fields are not
 * decoration: providers search by free text and will happily return the wrong
 * album's clip, so [matches] re-checks the answer against what's playing.
 */
data class CanvasArtwork(
    val url: String,
    val fallbackUrl: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val source: CanvasSource = CanvasSource.OTHER,
    /**
     * The same clip framed 3:4, when the provider has one. Only the phone
     * player takes it (it runs the clip under the whole screen); everywhere
     * else keeps the square [url].
     */
    val portraitUrl: String? = null,
) {
    /**
     * Whether this clip really belongs to the track we asked about.
     *
     * Title and artists must match exactly once punctuation, case and accents
     * are stripped — a near miss here is a different song by the same artist,
     * which is the one failure mode users notice. The album is only held to
     * that standard when both sides know it: BitChord resolves a track's album
     * asynchronously after the player opens, and a track queued from search
     * may never get one, so requiring it outright would mean no canvas at all
     * for most of a session.
     */
    fun matches(wantTitle: String, wantArtist: String, wantAlbum: String?): Boolean {
        val cleanedWantTitle = stripNoise(stripLeadingArtist(wantTitle, wantArtist))
        val titleOk = title == null || wantTitle.isBlank() ||
            sameRecordingTitle(title, cleanedWantTitle)

        val titleArtists = splitArtists(wantArtist)
        val ourArtists = splitArtists(artist.orEmpty())
        val artistOk = artist == null || wantArtist.isBlank() ||
            (titleArtists.isNotEmpty() && ourArtists.isNotEmpty() &&
                titleArtists.all { want -> ourArtists.any { it == want } })

        val albumOk = album.isNullOrBlank() || wantAlbum.isNullOrBlank() ||
            album.normalizeForMatch() == wantAlbum.normalizeForMatch()

        return titleOk && artistOk && albumOk
    }
}

/**
 * Case, accents and punctuation all differ between YouTube Music, Apple and
 * other catalogs for the same release — fold them away while keeping letters
 * and digits from non-Latin scripts intact.
 */
fun String.normalizeForMatch(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD)
        .replace(COMBINING_MARKS, "")
        .let { Normalizer.normalize(it, Normalizer.Form.NFC) }
        .lowercase(Locale.ROOT)
        .replace(NON_WORD_CHARS, " ")
        .replace(SPACE_RUN, " ")
        .trim()

/** Strips common YouTube video tags and trailing pipe suffixes before search or comparison. */
fun stripNoise(raw: String): String {
    val cleaned = raw
        .replace(TITLE_NOISE, " ")
        .substringBefore(" | ")
        .replace(SPACE_RUN, " ")
        .trim()
    return cleaned.ifEmpty { raw }
}

private fun stripLeadingArtist(title: String, artist: String): String {
    if (artist.isBlank()) return title
    val prefix = "$artist - "
    return if (title.startsWith(prefix, ignoreCase = true)) title.drop(prefix.length) else title
}

internal fun sameRecordingTitle(firstRaw: String, secondRaw: String): Boolean {
    val a = firstRaw.replace(FILM_CREDIT, "").normalizeForMatch()
    val b = secondRaw.replace(FILM_CREDIT, "").normalizeForMatch()
    if (a == b) return true
    if (a.isEmpty() || b.isEmpty()) return false

    val (shortForm, longForm) = if (a.length <= b.length) a to b else b to a
    if (!longForm.startsWith("$shortForm ")) return false

    val remainder = longForm.removePrefix(shortForm).trim().split(' ').filter { it.isNotEmpty() }
    if (remainder.isEmpty()) return true
    if (remainder[0] in CREDIT_TOKENS) return true
    if (remainder.size > 3) return false
    return remainder.all { token -> token in RELEASE_TAGS || token.all(Char::isDigit) }
}

/**
 * One credit string into its individual artists. Every service picks its own
 * separator — commas, ampersands, "feat.", a bare "x" between collaborators —
 * so comparing the joined strings would fail on formatting alone.
 */
fun splitArtists(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    val (masked, bands) = maskKnownBands(raw)
    return masked.split(ARTIST_SEPARATORS)
        .map { unmaskKnownBands(it, bands) }
        .map { it.normalizeForMatch() }
        .filter { it.isNotBlank() }
        .distinct()
}

private val COMBINING_MARKS = Regex("\\p{InCombiningDiacriticalMarks}+")
private val NON_WORD_CHARS = Regex("[^\\p{L}\\p{M}\\p{N}\\s]")
private val SPACE_RUN = Regex("\\s+")
private val FILM_CREDIT = Regex("""\s*[(\[]from\b[^)\]]*[)\]]?|\s+-\s+from\b.*$""", RegexOption.IGNORE_CASE)
private val TITLE_NOISE = Regex(
    """\((?:from|official|lyric|lyrical|video|audio|music video|visuali[sz]er|hd|4k)[^)]*\)|\[[^]]*]|""" +
        """\b(?:official (?:video|audio|music video)|lyrical|full song|4k video)\b""",
    RegexOption.IGNORE_CASE,
)
private val CREDIT_TOKENS = setOf("feat", "ft", "featuring", "with", "prod", "produced")
private val RELEASE_TAGS = setOf(
    "remaster", "remastered", "deluxe", "edition", "bonus", "track", "single",
    "version", "mix", "mono", "stereo", "expanded", "anniversary", "explicit",
    "clean", "radio", "edit", "album", "ost", "original", "motion", "picture",
    "soundtrack", "score", "from", "the", "of", "in", "by", "at",
)
private val ARTIST_SEPARATORS = Regex(
    "(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)",
    RegexOption.IGNORE_CASE,
)
