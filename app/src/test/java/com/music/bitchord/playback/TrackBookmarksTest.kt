package com.music.bitchord.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class TrackBookmarksTest {
    @Test
    fun onlyTheSameSeekableNonLiveTrackAcceptsMarksAndJumps() {
        var item = MediaItem.Builder().setMediaId("current").build()
        var live = false
        var canSeek = true
        var allowed = true
        val player = Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java),
        ) { _, method, args ->
            when (method.name) {
                "getCurrentMediaItem" -> item
                "isCommandAvailable" -> allowed && args[0] == Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM
                "isCurrentMediaItemSeekable" -> canSeek
                "isCurrentMediaItemLive" -> live
                "getDuration" -> 30_000L
                else -> null
            }
        } as Player
        assertTrue(player.canMarkTrack("current"))
        live = true
        assertFalse(player.canMarkTrack("current"))
        live = false
        canSeek = false
        assertFalse(player.canMarkTrack("current"))
        canSeek = true
        allowed = false
        assertFalse(player.canMarkTrack("current"))
        allowed = true
        item = MediaItem.Builder().setMediaId("next").build()
        assertFalse(player.canMarkTrack("current"))
        assertTrue(player.canMarkTrack("next"))
    }

    @Test
    fun storedPositionsAreUniqueOrderedAndIgnoreInvalidEntries() {
        assertEquals(listOf(0L, 8000L, 126000L), TrackBookmarks.decode("8000,bad,0,-1000,1,126000,8000"))
        assertEquals(emptyList<Long>(), TrackBookmarks.decode(null))
    }

    @Test
    fun timestampsMatchTheDisplayedSecondAndKeepAwayFromTheEnd() {
        assertEquals(0L, bookmarkPosition(0, 30_000))
        assertEquals(13_000L, bookmarkPosition(13_999, 30_000))
        assertEquals(29_000L, bookmarkPosition(30_249, 30_250))
        assertEquals(7_200_000L, bookmarkPosition(7_200_987, 9_000_000))
    }

    @Test
    fun invalidOrStalePositionsCannotSkipToTheNextTrack() {
        assertNull(bookmarkPosition(1_000, -1))
        assertNull(bookmarkPosition(-1, 30_000))
        assertNull(bookmarkPosition(0, 999))
        assertNull(bookmarkPosition(30_000, 30_000))
        assertNull(bookmarkPosition(80_000, 30_000))
    }
}
