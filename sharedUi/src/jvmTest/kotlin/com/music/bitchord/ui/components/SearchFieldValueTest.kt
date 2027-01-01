package com.music.bitchord.ui.components

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.music.bitchord.ui.screens.addonCompletions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchFieldValueTest {
    @Test
    fun insertingHistoryMovesTheCursorAfterTheWholeQuery() {
        val old = TextFieldValue("a", TextRange.Zero, TextRange(0, 1))
        val term = "歌手 🎧"
        assertEquals(TextFieldValue(term, TextRange(term.length)), old.withSearchQuery(term))
        assertEquals(TextFieldValue(), old.withSearchQuery(""))
    }

    @Test
    fun typingInTheMiddleKeepsTheImeCompositionAndSelection() {
        val value = TextFieldValue("search", TextRange(2), TextRange(0, 3))
        assertSame(value, value.withSearchQuery("search"))
    }

    @Test
    fun completionKeepsRecencyAndMatchesAllWordsInEitherOrder() {
        val recent = listOf("my band live", "Live at home", "BAND LIVE", "Live Band 2024", "My Band Live")
        assertEquals(listOf("my band live", "Live Band 2024"), addonCompletions(" band LIVE ", recent))
        assertTrue(addonCompletions("  ", recent).isEmpty())
        assertEquals(5, addonCompletions("band", List(20) { "Band $it" }).size)
    }
}
