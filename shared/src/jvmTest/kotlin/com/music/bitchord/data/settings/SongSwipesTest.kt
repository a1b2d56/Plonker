package com.music.bitchord.data.settings

import kotlin.test.Test
import kotlin.test.assertEquals

class SongSwipesTest {
    @Test
    fun previousSinglePreferenceStillAppliesToBothDirections() {
        assertEquals(SongSwipes(), SongSwipes.restore(null, null, false))
        val next = SongSwipeAction.PLAY_NEXT
        assertEquals(SongSwipes(next, next), SongSwipes.restore(null, null, true))
    }

    @Test
    fun eachDirectionCanBeChangedOrDisabledIndependently() {
        val saved = SongSwipes.restore("OFF", "ADD_TO_PLAYLIST", true)
        assertEquals(SongSwipeAction.OFF, saved.left)
        assertEquals(SongSwipeAction.ADD_TO_PLAYLIST, saved.right)
        assertEquals(SongSwipes(SongSwipeAction.MORE, SongSwipeAction.QUEUE), SongSwipes.restore("MORE", "unknown", false))
    }

    @Test
    fun physicalSwipeDirectionsStayTheSameInRtl() {
        val swipes = SongSwipes(SongSwipeAction.PLAY_NEXT, SongSwipeAction.MORE)
        assertEquals(swipes.right, swipes.startToEnd(rtl = false))
        assertEquals(swipes.right, swipes.endToStart(rtl = true))
        assertEquals(swipes.left, swipes.startToEnd(rtl = true))
        assertEquals(swipes.left, swipes.endToStart(rtl = false))
    }
}
