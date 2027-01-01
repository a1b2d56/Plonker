package com.music.bitchord.download

import com.music.bitchord.data.model.MusicSearchIndex
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.musicSearchText
import com.music.bitchord.data.sources.StreamFormat
import com.music.bitchord.playback.PlayFromRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadFormatsTest {
    private fun song(id: String, format: String? = null, uri: String? = null) =
        Song(id, id, "Artist", null, downloadFormat = format, localUri = uri)

    @Test fun savedBadgesRecognizeCodecAliasesAndLeaveAmbiguousContainersAlone() {
        assertEquals("FLAC", StreamFormat("x-flac").downloadBadge())
        assertEquals("WAV", StreamFormat("x-wav").downloadBadge())
        assertEquals("ALAC", StreamFormat("ALAC").downloadBadge())
        assertEquals("DOLBY", StreamFormat("eac3-joc").downloadBadge())
        assertEquals("AAC", StreamFormat("aac").downloadBadge())
        assertEquals("OPUS", StreamFormat("opus").downloadBadge())
        assertNull(StreamFormat("m4a").downloadBadge())
        assertNull(StreamFormat().downloadBadge())
    }

    @Test fun filtersFollowTheSavedBadgeEvenWhenSourceQualityOrFilenameDisagrees() {
        val aac = song("a", "AAC · 128 kbps").copy(sourceQuality = "LOSSLESS")
        val opus = song("b", "OPUS · 160 kbps")
        val dolby = song("c", "DOLBY")
        val flac = song("d", uri = "file:///private/track.FLAC?x=1#fragment")
        val songs = listOf(aac, opus, dolby, flac, song("e", "HLS", "file:///e.flac"), song("f", uri = "file:///f.m4a"))
        val formats = DownloadFormats(songs)
        assertSame(songs, formats.songsFor(null))
        assertEquals(DownloadFormatFilter.entries, formats.options)
        assertEquals(listOf(flac), formats.songsFor(DownloadFormatFilter.LOSSLESS))
        assertEquals(listOf(dolby), formats.songsFor(DownloadFormatFilter.ATMOS))
        assertEquals(listOf(aac), formats.songsFor(DownloadFormatFilter.AAC))
        assertEquals(listOf(opus), formats.songsFor(DownloadFormatFilter.OPUS))
    }

    @Test fun onlyShowChoicesThatCanNarrowTheList() {
        assertTrue(DownloadFormats(emptyList()).options.isEmpty())
        assertTrue(DownloadFormats(listOf(song("a"), song("b", "HLS"))).options.isEmpty())
        val flac = song("a", "FLAC")
        assertTrue(DownloadFormats(listOf(flac, song("b", "WAV"))).options.isEmpty())
        assertEquals(listOf(DownloadFormatFilter.LOSSLESS), DownloadFormats(listOf(flac, song("b"))).options)
    }

    @Test fun searchAndPlaybackKeepTheFilteredOrderAndTappedPosition() {
        val last = song("Finale", "ALAC")
        val first = song("First", "FLAC")
        val songs = listOf(last, song("Fin", "AAC"), song("Opening", "WAV"), first)
        val lossless = DownloadFormats(songs).songsFor(DownloadFormatFilter.LOSSLESS)
        val matches = MusicSearchIndex(lossless, Song::musicSearchText).matching("fi")
        assertEquals(listOf(last, first) to 1, PlayFromRules.playable(matches, 1))
    }
}
