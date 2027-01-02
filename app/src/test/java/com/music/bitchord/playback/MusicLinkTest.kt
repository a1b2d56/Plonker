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
        MusicLink.pending.value?.let { MusicLink.handled(it) }
    }

    @Test
    fun `multiple streams keep both URIs in order`() {
        val uri1 = TestUri("content://media/1")
        val uri2 = TestUri("content://media/2")
        val request = MusicLink.files(listOf(uri1, uri2))!!

        assertEquals(2, request.uris.size)
        assertSame(uri1, request.uris[0])
        assertSame(uri2, request.uris[1])
    }

    @Test
    fun `a single stream creates a one track queue`() {
        val uri = TestUri("content://media/42")
        val request = MusicLink.files(listOf(uri))!!

        assertSame(uri, request.uris.single())
    }

    @Test
    fun `an earlier lookup cannot consume a newer delivery even of the same song`() {
        val request = LinkRequest.Track("abc_DEF-123")
        MusicLink.deliver(request)
        val first = MusicLink.pending.value!!
        MusicLink.deliver(request.copy())
        val second = MusicLink.pending.value!!
        assertEquals(false, MusicLink.handled(first))
        assertSame(second, MusicLink.pending.value)
        assertEquals(true, MusicLink.handled(second))
        assertNull(MusicLink.pending.value)
    }

    @Test
    fun `only readable file schemes reach the local player in their original order`() {
        val a = TestUri("file:///music/a.flac")
        val b = TestUri("content://provider/b")
        val remote = TestUri("https://example.org/file")
        assertNull(MusicLink.files(listOf(remote)))
        assertSame(a, MusicLink.files(listOf(remote, a))?.uris?.single())
        val batch = MusicLink.files(listOf(b, null, remote, "invalid", a))!!
        assertSame(b, batch.uris[0])
        assertSame(a, batch.uris[1])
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
