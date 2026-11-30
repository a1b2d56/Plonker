package com.music.bitchord.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerScrubTest {

    @Test
    fun aReleasedDragSeeksAndHoldsTheDropPoint() {
        val scrub = PlayerScrub()
        var asked: Float? = null
        scrub.drag(0.75f)
        assertTrue(scrub.scrubbing)
        scrub.release { asked = it }
        assertEquals(0.75f, asked)
        assertFalse(scrub.scrubbing)
        // Held where it was dropped until the playhead catches up with it.
        assertEquals(0.75f, scrub.pendingSeek)
        assertEquals(0.75f, scrub.shown(positionMs = 50_000L, durationMs = 200_000L))
    }

    @Test
    fun aCancelledDragGoesBackToThePlayheadWithoutSeeking() {
        // The party's host has the controls: the drag must not land anywhere.
        val scrub = PlayerScrub()
        scrub.drag(0.75f)
        scrub.cancel()
        assertFalse(scrub.scrubbing)
        assertNull(scrub.pendingSeek)
        assertEquals(0.25f, scrub.shown(positionMs = 50_000L, durationMs = 200_000L))
    }

    @Test
    fun cancellingAlsoLetsGoOfAHeldDropPoint() {
        val scrub = PlayerScrub()
        scrub.drag(0.5f)
        scrub.release { }
        scrub.cancel()
        assertNull(scrub.pendingSeek)
        assertEquals(0.25f, scrub.shown(positionMs = 50_000L, durationMs = 200_000L))
    }
}
