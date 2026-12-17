package com.music.bitchord.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.backdrop.BackdropEffectScope
import com.music.bitchord.ui.components.backdrop.DrawBackdropElement
import com.music.bitchord.ui.components.backdrop.backdrops.emptyBackdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.shouldRecordBackdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawBackdropFreezeTest {

    private val shape = { RoundedCornerShape(12.dp) }
    private val effects: BackdropEffectScope.() -> Unit = {}

    private fun extractElement(frozen: () -> Boolean): DrawBackdropElement {
        val modifier = Modifier.drawBackdrop(
            backdrop = emptyBackdrop(),
            shape = shape,
            effects = effects,
            highlight = null,
            shadow = null,
            frozen = frozen,
        )
        return modifier.foldOut<DrawBackdropElement?>(null) { elem, acc ->
            (elem as? DrawBackdropElement) ?: acc
        } ?: error("DrawBackdropElement missing")
    }

    @Test
    fun `element forwards frozen lambda on create and update`() {
        var frozenFlag = true
        val initialFrozen: () -> Boolean = { frozenFlag }
        val updatedFrozen: () -> Boolean = { false }

        val first = extractElement(initialFrozen)
        val second = extractElement(updatedFrozen)

        assertNotEquals(first, second)
        assertNotEquals(first.hashCode(), second.hashCode())
        assertEquals(extractElement(initialFrozen), first)

        val node = first.create()
        assertSame(initialFrozen, node.frozen)
        assertTrue(node.frozen())
        frozenFlag = false
        assertFalse(node.frozen())

        second.update(node)
        assertSame(updatedFrozen, node.frozen)
        assertFalse(node.frozen())
    }

    @Test
    fun `shouldRecordBackdrop pauses only while frozen at recorded size`() {
        val recorded = IntSize(120, 60)

        assertTrue(shouldRecordBackdrop(frozen = true, recordedSize = IntSize.Zero, targetSize = recorded))
        assertFalse(shouldRecordBackdrop(frozen = true, recordedSize = recorded, targetSize = recorded))
        assertTrue(shouldRecordBackdrop(frozen = false, recordedSize = recorded, targetSize = recorded))
        assertTrue(shouldRecordBackdrop(frozen = true, recordedSize = recorded, targetSize = IntSize(160, 60)))
    }
}
