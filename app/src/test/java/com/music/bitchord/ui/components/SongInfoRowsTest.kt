package com.music.bitchord.ui.components

import com.music.bitchord.R
import com.music.bitchord.data.SongInfo
import com.music.bitchord.data.deviceAudioUri
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.remote.RemoteSong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongInfoRowsTest {
    private val song = Song(
        videoId = "content://media/42", title = "Song", artist = "Artist", thumbnailUrl = null,
        albumName = "Album", durationText = "3:20", trackNumber = 7,
    )

    @Test
    fun remoteLibrariesAreNotDownloadsEvenWhenTheyProvideAPlaybackUri() {
        for ((prefix, label) in mapOf(
            "jellyfin" to "Jellyfin", "subsonic" to "Subsonic", "webdav" to "WebDAV", "smb" to "SMB",
        )) {
            val uri = if (prefix == "smb") "smb://server/music/track" else "https://example.org/music/track"
            val remote = song.copy(videoId = "$prefix:track", localUri = uri, playbackSource = "Playlist")
            assertNull(remote.deviceAudioUri)
            assertEquals(label, RemoteSong.sourceName(remote.videoId))
        }
        assertNull(RemoteSong.sourceName(song.videoId))
        assertEquals(song.videoId, song.copy(localUri = song.videoId).deviceAudioUri)
        assertEquals("file:///track", song.copy(localUri = "file:///track").deviceAudioUri)
    }

    @Test
    fun localFilesOnlyShowKnownMetadata() {
        assertEquals(
            listOf(
                R.string.song_info_album to "Album",
                R.string.song_info_track_number to "7",
                R.string.song_info_duration to "3:20",
                R.string.pipeline_source to "On Device",
            ),
            songInfoRows(song, null, "On Device"),
        )
    }

    @Test
    fun partialOnlineResultsKeepSavedFieldsAndOmitMissingCounts() {
        val rows = songInfoRows(
            song.copy(trackNumber = 0, downloadFormat = "FLAC", durationText = " "),
            SongInfo(album = " ", releaseYear = "2021", views = "12000", likes = "", failed = true),
            "Downloads",
        )
        assertEquals(listOf("Album", "2021", "Downloads", "FLAC", "12K"), rows.map { it.second })
    }

    @Test
    fun blankFieldsAndInvalidTrackNumbersDoNotCreateEmptyRows() {
        val missing = song.copy(albumName = null, trackNumber = -1, durationText = "  ", downloadFormat = "")
        assertTrue(songInfoRows(missing, null, null).isEmpty())
    }
}
