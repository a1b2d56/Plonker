package com.music.bitchord

import com.music.bitchord.data.LocalMediaRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalMediaFilterTest {
    @Test
    fun sidecarDocumentKeepsTheGrantedFolderAndExactNestedFilename() {
        assertEquals(
            "primary:Music/Björk/CD 1/01.Track.LRC",
            LocalMediaRepository.childDocumentId("primary:Music", "/storage/emulated/0/Music/Björk/CD 1/01.Track.LRC"),
        )
        assertEquals(
            "ABCD-1234:Music/Artist/Track.lrc",
            LocalMediaRepository.childDocumentId("ABCD-1234:Music", "/storage/ABCD-1234/Music/Artist/Track.lrc"),
        )
    }

    @Test
    fun sidecarDocumentCannotEscapeTheSelectedMusicFolder() {
        val root = "/storage/emulated/0"
        for (path in listOf("Other/a.lrc", "Music 2/a.lrc", "Music/../Other/a.lrc", "Music/./a.lrc", "Music//a.lrc")) {
            assertNull(LocalMediaRepository.childDocumentId("primary:Music", "$root/$path"))
        }
        assertNull(LocalMediaRepository.childDocumentId("primary:Music", "/storage/SD/Music/Track.lrc"))
        assertNull(LocalMediaRepository.childDocumentId("raw:$root/Music", "$root/Music/Track.lrc"))
    }


    @Test
    fun rejectsShortAudio() {
        assertFalse(
            LocalMediaRepository.isEligibleLocalMusic(
                durationMs = 29_999,
                displayName = "effect.mp3",
                path = "/storage/emulated/0/Music/effect.mp3",
            ),
        )
    }

    @Test
    fun rejectsWaveAndRecorderFiles() {
        assertFalse(
            LocalMediaRepository.isEligibleLocalMusic(
                durationMs = 180_000,
                displayName = "recording.wav",
                path = "/storage/emulated/0/Recordings/recording.wav",
            ),
        )
        assertFalse(
            LocalMediaRepository.isEligibleLocalMusic(
                durationMs = 180_000,
                displayName = "voice-note.mp3",
                path = "/storage/emulated/0/Voice Recorder/voice-note.mp3",
            ),
        )
    }

    @Test
    fun keepsSupportedMusicFiles() {
        assertTrue(
            LocalMediaRepository.isEligibleLocalMusic(
                durationMs = 50_000,
                displayName = "Song.flac",
                path = "/storage/emulated/0/Music/Artist/Song.flac",
            ),
        )
    }

    @Test
    fun keepsAudioOnlyMp4AndDsd() {
        for (name in listOf("Song.mp4", "Song.dsf", "Song.dff")) {
            assertTrue(
                name,
                LocalMediaRepository.isEligibleLocalMusic(
                    durationMs = 180_000,
                    displayName = name,
                    path = "/storage/emulated/0/Music/$name",
                ),
            )
        }
    }

    @Test
    fun keepsTracksTheScannerCouldNotTime() {
        // Fragmented-MP4 ALAC scans with duration 0, high-rate DSD with NULL
        // (read back as 0): an unknown length, not a short clip.
        assertTrue(
            LocalMediaRepository.isEligibleLocalMusic(
                durationMs = 0,
                displayName = "Starboy.m4a",
                path = "/storage/emulated/0/Music/Starboy.m4a",
            ),
        )
    }
}
