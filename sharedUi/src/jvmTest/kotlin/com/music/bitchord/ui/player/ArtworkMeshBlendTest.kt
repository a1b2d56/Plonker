package com.music.bitchord.ui.player

import kotlin.test.Test
import kotlin.test.assertContentEquals

class ArtworkMeshBlendTest {

    @Test
    fun blendArgbPixelsClampsEndpointsAndInterpolatesMidpoint() {
        val black = intArrayOf(0xFF000000.toInt(), 0xFF102030.toInt())
        val white = intArrayOf(0xFFFFFFFF.toInt(), 0xFF506070.toInt())

        assertContentEquals(black, blendArgbPixels(black, white, -0.5f))
        assertContentEquals(white, blendArgbPixels(black, white, 1.5f))
        assertContentEquals(
            intArrayOf(0xFF808080.toInt(), 0xFF304050.toInt()),
            blendArgbPixels(black, white, 0.5f),
        )
    }
}
