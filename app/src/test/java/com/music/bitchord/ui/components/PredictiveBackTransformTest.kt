package com.music.bitchord.ui.components

import androidx.activity.BackEventCompat
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class PredictiveBackTransformTest {

    @Test
    fun `left edge swipe shifts right leaving opposite margin`() {
        val transform = computePredictiveBackTransform(
            progress = 1f,
            swipeEdge = BackEventCompat.EDGE_LEFT,
            touchYFraction = 0.5f,
            widthPx = 1080f,
            heightPx = 2400f,
            edgeMarginPx = 24f,
        )
        assertEquals(0.92f, transform.scale, 0.001f)
        assertEquals(148.8f, transform.translationX, 0.01f)
        assertEquals(0f, transform.translationY, 0.01f)
        assertEquals(28.dp, transform.cornerRadius)
    }

    @Test
    fun `right edge swipe shifts left leaving opposite margin`() {
        val transform = computePredictiveBackTransform(
            progress = 1f,
            swipeEdge = BackEventCompat.EDGE_RIGHT,
            touchYFraction = 0.5f,
            widthPx = 1080f,
            heightPx = 2400f,
            edgeMarginPx = 24f,
        )
        assertEquals(0.92f, transform.scale, 0.001f)
        assertEquals(-148.8f, transform.translationX, 0.01f)
        assertEquals(0f, transform.translationY, 0.01f)
        assertEquals(28.dp, transform.cornerRadius)
    }

    @Test
    fun `zero progress returns identity transform`() {
        val transform = computePredictiveBackTransform(
            progress = 0f,
            swipeEdge = BackEventCompat.EDGE_LEFT,
            touchYFraction = 0.2f,
            widthPx = 1080f,
            heightPx = 2400f,
            edgeMarginPx = 24f,
        )
        assertEquals(1f, transform.scale, 0.0001f)
        assertEquals(0f, transform.translationX, 0.0001f)
        assertEquals(0f, transform.translationY, 0.0001f)
        assertEquals(0.dp, transform.cornerRadius)
    }
}
