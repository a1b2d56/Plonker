package com.music.bitchord.ui.navigation

import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.data.spotify.PlaylistFormat
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

class PlaylistFileTransferTest {
    @Test
    fun exportedNamesUseTheSelectedFormatAndStayInsideTheShareFolder() {
        val mix = LocalPlaylist("id", "  Road / Mix: 01\nA\\B  ", emptyList())
        assertEquals("Road _ Mix_ 01_A_B.csv", mix.fileName(PlaylistFormat.CSV))
        assertEquals("Road _ Mix_ 01_A_B.m3u", mix.fileName(PlaylistFormat.M3U))
        assertEquals("playlist.csv", mix.copy(title = "  ").fileName(PlaylistFormat.CSV))
    }

    @Test
    fun unavailableProvidersAreRecoverable() {
        assertNull(playlistFileOperation<Unit> { throw IOException("drive disconnected") })
        assertNull(playlistFileOperation<Unit> { throw SecurityException("access revoked") })
    }

    @Test(expected = CancellationException::class)
    fun cancellationIsNotReportedAsAProviderFailure() {
        playlistFileOperation<Unit> { throw CancellationException("left the screen") }
    }
}
