package com.music.bitchord.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetStyleStoreTest {

    @Test
    fun `defaults to classic and resolves known style ids`() {
        assertEquals(WidgetStyle.CLASSIC, WidgetStyle.fromId(null))
        assertEquals(WidgetStyle.CLASSIC, WidgetStyle.fromId(""))
        assertEquals(WidgetStyle.CLASSIC, WidgetStyle.fromId("unknown"))
        assertEquals(WidgetStyle.TURNTABLE, WidgetStyle.fromId("turntable"))
        assertEquals(WidgetStyle.CONTROLS, WidgetStyle.fromId("controls"))
        assertEquals(WidgetStyle.UP_NEXT, WidgetStyle.fromId("up_next"))
        assertEquals(WidgetStyle.entries.size, WidgetStyle.entries.map { it.id }.toSet().size)
    }
}
