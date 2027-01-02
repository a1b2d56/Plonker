package com.music.bitchord.playback

import android.net.TestUri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test

class MusicLinkTest {

    @Before
    fun setUp() {
        MusicLink.handled()
    }

    @Test
    fun `LinkRequest LocalFiles holds list of URIs`() {
        val uri1 = TestUri("content://media/1")
        val uri2 = TestUri("content://media/2")
        val request = LinkRequest.LocalFiles(listOf(uri1, uri2))

        assertEquals(2, request.uris.size)
        assertSame(uri1, request.uris[0])
        assertSame(uri2, request.uris[1])
    }

    @Test
    fun `LinkRequest LocalFile holds single URI`() {
        val uri = TestUri("content://media/42")
        val request = LinkRequest.LocalFile(uri)

        assertSame(uri, request.uri)
    }

    @Test
    fun `handled resets pending request to null`() {
        MusicLink.handled()
        assertNull(MusicLink.pending.value)
    }

    @Test
    fun `sharing and opening the same link use the same catalogue id`() {
        val url = "https://music.youtube.com/watch?v=abc_DEF-123"
        val expected = LinkRequest.Track("abc_DEF-123")
        assertEquals(expected, MusicLink.parse(TestUri(url)))
        assertEquals(expected, MusicLink.fromText("More at https://example.org\nSong: ($url)."))
        assertNull(MusicLink.fromText("No links here at all"))
    }

    @Test
    fun `shared searches never imply a request to play`() {
        assertEquals(LinkRequest.Search("a b", play = false), MusicLink.fromText("https://youtube.com/results?search_query=a+b"))
        assertEquals(LinkRequest.Page("VLPL1"), MusicLink.fromText("https://music.youtube.com/playlist?list=PL1"))
        assertNull(MusicLink.fromText("https://music.youtube.com/browse/local:downloads"))
    }
}
