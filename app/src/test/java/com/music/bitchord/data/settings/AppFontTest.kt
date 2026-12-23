package com.music.bitchord.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class AppFontTest {

    @Test
    fun `defaults to SF Pro Display and resolves known ids`() {
        assertEquals(AppFont.SF_PRO_DISPLAY, AppFont.fromId(null))
        assertEquals(AppFont.SF_PRO_DISPLAY, AppFont.fromId(""))
        assertEquals(AppFont.SF_PRO_DISPLAY, AppFont.fromId("unknown"))
        assertEquals(AppFont.INTER, AppFont.fromId("inter"))
        assertEquals(AppFont.SYSTEM, AppFont.fromId("system"))
        assertEquals(AppFont.entries.size, AppFont.entries.map { it.id }.toSet().size)
    }
}
