package com.music.bitchord.data.model

import kotlin.test.Test
import kotlin.test.assertEquals

class ModelsTest {
    @Test
    fun durationIsSharedAcrossTargets() {
        assertEquals(225_000L, "3:45".durationMillis())
        assertEquals(3_723_000L, "1:02:03".durationMillis())
        assertEquals(0L, "not-a-duration".durationMillis())
        assertEquals(0L, null.durationMillis())
    }

    @Test
    fun durationSupportsLongMixesButRejectsInvalidFieldsAndOverflow() {
        assertEquals(4_500_000L, "75:00".durationMillis())
        assertEquals(4_500_000L, " 1 : 15 : 00 ".durationMillis())
        for (invalid in listOf("1:-10", "1:60", "1:60:00", "1::20", "2:10:10:3",
            "9223372036854775807:00", "2562047788016:00:00")) {
            assertEquals(0L, invalid.durationMillis(), invalid)
        }
        assertEquals(3_723, durationSecondsOrNull("1:02:03".durationMillis()))
        assertEquals(null, durationSecondsOrNull(999))
        assertEquals(Int.MAX_VALUE, durationSecondsOrNull(Int.MAX_VALUE * 1000L))
        assertEquals(null, durationSecondsOrNull((Int.MAX_VALUE + 1L) * 1000L))
    }

    @Test
    fun artworkSizeHintIsSharedAcrossTargets() {
        assertEquals(
            "https://example.test/w720-h720.jpg",
            "https://example.test/w120-h120.jpg".artworkAt(720),
        )
        assertEquals("https://example.test/cover.jpg", "https://example.test/cover.jpg".artworkAt(720))
        assertEquals(
            "https://yt3.ggpht.com/ytc/AIdro_x123=s512-c-k-c0x00ffffff-no-rj",
            "https://yt3.ggpht.com/ytc/AIdro_x123=s88-c-k-c0x00ffffff-no-rj".artworkAt(512),
        )
        assertEquals(
            "https://lh3.googleusercontent.com/a/ACg8oc=s512-c",
            "https://lh3.googleusercontent.com/a/ACg8oc=s96-c".artworkAt(512),
        )
        assertEquals(
            "https://example.test/cover=s88.jpg",
            "https://example.test/cover=s88.jpg".artworkAt(512),
        )
        assertEquals(
            "https://notggpht.com/avatar=s88.jpg",
            "https://notggpht.com/avatar=s88.jpg".artworkAt(512),
        )
    }

    @Test
    fun playerArtworkIsTheSizeOfTheWindowItIsDrawnIn() {
        // A 360dp phone at 3x: the cover is asked for at the width of the
        // screen, not at the largest rung on the ladder.
        assertEquals(1080, playerArtPx(360f, 3f))
        // The same phone at 2x: less of the cover, and less to decode.
        assertEquals(720, playerArtPx(360f, 2f))
    }

    @Test
    fun playerArtworkIsNeverBiggerThanTheLargestRung() {
        // A 1440px-wide phone: the ladder's ceiling holds, so nothing is asked
        // for that the ladder does not serve.
        assertEquals(PLAYER_ART_PX, playerArtPx(411f, 3.5f))
        assertEquals(PLAYER_ART_PX, playerArtPx(2000f, 2f))
    }

    @Test
    fun playerArtworkIsNeverSmallerThanTheFloor() {
        // A window too small to show even the floor: the floor holds rather
        // than the cover arriving as a handful of pixels.
        assertEquals(MIN_PLAYER_ART_PX, playerArtPx(200f, 1f))
        assertEquals(MIN_PLAYER_ART_PX, playerArtPx(0f, 3f))
    }

    private fun album(id: String) = ShelfItem(id, "", null, null, id)
    private fun song(id: String) = ShelfItem(id, "", null, id, null)

    @Test
    fun aReorderedReleaseShelfUnderAnotherTitleIsARepeat() {
        val albums = HomeShelf("Albums & singles", (1..10).map { album("a$it") })
        val reordered = HomeShelf("New albums & singles", (10 downTo 2).map { album("a$it") } + album("b"))
        val other = HomeShelf("Charts", (1..10).map { album("c$it") } + album("a1"))
        assertEquals(listOf(other), listOf(reordered, other).withoutRepeatsOf(listOf(albums)))
        assertEquals(listOf(albums), listOf(albums, reordered).withoutRepeatsOf(emptyList()))
    }

    @Test
    fun songShelvesAndAFewSharedAlbumsAreKept() {
        val recents = HomeShelf("Recents", (1..10).map { song("s$it") })
        val listenAgain = HomeShelf("Listen again", (1..10).map { song("s$it") } + album("a1") + album("a2"))
        val albums = HomeShelf("Albums & singles", (1..10).map { album("a$it") })
        assertEquals(listOf(listenAgain), listOf(listenAgain).withoutRepeatsOf(listOf(recents, albums)))
    }
}
