package com.music.bitchord

import com.music.bitchord.data.remote.RemoteArtwork
import com.music.bitchord.data.webdav.WebDavConfig
import com.music.bitchord.data.webdav.WebDavRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteArtworkTest {
    @Test
    fun mixedFolderPrefersTrackArtThenTheAlbumWhileRespectingDirectoryBoundaries() {
        val dir = "https://cloud.example/Music/A%20Mix/"
        val song = dir + "A+B%20Live.flac?token=a/b"
        val cover = dir + "A%2BB%20live.jpg?key=123"
        val sibling = dir + "A%20B%20Live.mp3"
        val shared = dir + "cover.jpg"
        val elsewhere = "https://cloud.example:8443/Music/A%20Mix/A+B%20Live.flac"
        val art = RemoteArtwork.byTrack(listOf(song, sibling, elsewhere), listOf(shared, cover))
        assertEquals(cover, art[song])
        assertEquals(shared, art[sibling])
        assertNull(art[elsewhere])
    }

    @Test
    fun smbUsesLiteralNamesAndSkipsOtherTracksCovers() {
        val song = "Mix/01. Track%20+#.flac"
        val image = "MIX/01. Track%20+#.png"
        val second = "Mix/02.mp3"
        val art = RemoteArtwork.byTrack(listOf(song, second), listOf(image, "Mix/random.jpg"))
        assertEquals(image, art[song])
        assertNull(art[second])
    }

    @Test
    fun webDavDecodesOnlyOnceAndKeepsLiteralPluses() {
        val url = "https://example.test/Music/C++%20%2520/One+Two%20Live.flac?token=a/b"
        assertEquals("C++ %20", WebDavRepository.parentFolderName(url))
        assertEquals("One+Two Live", WebDavConfig.songFor(url).title)
    }

    @Test
    fun imageChoiceIsStableAcrossDirectoryListingOrders() {
        val songs = listOf("Disc/One.flac", "Disc/Two.flac")
        val images = listOf("Disc/One.png", "Disc/one.jpg", "Disc/front.jpg", "Disc/folder.jpg")
        val forward = RemoteArtwork.byTrack(songs, images)
        assertEquals("Disc/folder.jpg", forward[songs.last()])
        assertEquals(forward, RemoteArtwork.byTrack(songs.reversed(), images.reversed()))
    }
}
