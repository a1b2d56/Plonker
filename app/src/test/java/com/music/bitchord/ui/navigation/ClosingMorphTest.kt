package com.music.bitchord.ui.navigation

import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.music.bitchord.ui.components.CardZoomBounds
import com.music.bitchord.ui.components.CardZoomRegistry
import com.music.bitchord.ui.components.computeCardZoomPose
import com.music.bitchord.ui.components.computeMornyeMenuMorphPose
import com.music.bitchord.ui.components.computeMornyeWidthPourProgress
import com.music.bitchord.ui.components.computePredictiveCardZoomBackPose
import com.music.bitchord.ui.motion.MornyeMotion
import com.music.bitchord.ui.player.playerSlideVelocity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClosingMorphTest {
    private val artist = CardZoomBounds(Rect(40f, 60f, 340f, 360f), 150f, true, 1080, 2400)
    private val album = CardZoomBounds(Rect(480f, 850f, 800f, 1170f), 32f, false, 1080, 2400)

    @Test
    fun nestedReturnsKeepTheirOwnTargetsAfterSourceDisposal() {
        val history = CardZoomHistory()
        history.record(1, "home", "artist", artist)
        val registry = CardZoomRegistry()
        val token = Any()
        registry.register("album", token, album)
        registry.markPending("album", token)
        history.record(2, "artist", "album", registry.consumePending(listOf("album"))!!.second)
        registry.unregister("album", token, scrolledOffscreen = true)
        assertNull(registry.peek("album"))
        assertEquals(album, history.returningTo(2, "album", "artist", 1080, 2400))
        assertNull(history.returningTo(2, "album", "home", 1080, 2400))
        assertNull(history.returningTo(2, "album", "artist", 2400, 1080))
        history.popTo(1)
        assertNull(history.returningTo(2, "album", "artist", 1080, 2400))
        assertEquals(artist, history.returningTo(1, "artist", "home", 1080, 2400))
    }

    @Test
    fun committedSwipeShrinksContinuouslyFromFingerToOriginalCard() {
        val swipe = computePredictiveCardZoomBackPose(0.48f, false, 0.3f, 1080f, 2400f, 96f)
        fun returningAt(p: Float) = resolveActiveZoomPose(p, album, 1080f, 2400f, Offset.Zero, true, swipe)
        assertEquals(swipe, returningAt(1f))
        val middle = returningAt(0.5f)
        assertTrue(middle.scale < swipe.scale && middle.scale > returningAt(0f).scale)
        assertEquals(1f, middle.contentAlpha, 0.001f)
        assertEquals(computeCardZoomPose(0f, album, 1080f, 2400f, isClosing = true), returningAt(0f))
    }

    @Test
    fun menuGlassRemainsVisibleThroughTheReturnToTheButton() {
        fun pose(p: Float, reduced: Boolean = false) = computeMornyeMenuMorphPose(
            computeMornyeWidthPourProgress(p), p, 0f, 680f, 1200f, 120f, 560f, 800f, 70f, reduced,
        )
        val half = pose(0.5f)
        assertEquals(1f, half.glassAlpha, 0.001f)
        assertTrue(half.widthPx in 121f..679f && half.heightPx in 121f..1199f)
        assertEquals(1f, pose(0.1f).glassAlpha, 0.001f)
        val end = pose(0f)
        assertEquals(120f, end.widthPx, 0.001f)
        assertEquals(120f, end.heightPx, 0.001f)
        assertEquals(560f, end.offsetX, 0.001f)
        assertEquals(800f, end.offsetY, 0.001f)
        assertEquals(0f, end.glassAlpha, 0.001f)
        val reduced = pose(0.5f, reduced = true)
        assertEquals(680f, reduced.widthPx, 0.001f)
        assertEquals(0.5f, reduced.glassAlpha, 0.001f)
    }

    @Test
    fun coverTravelsToTheThumbnailInSheetCoordinates() {
        val origin = Offset(32f, 80f)
        val thumb = Rect(92f, 2100f, 192f, 2200f)
        val full = Rect(100f, 300f, 900f, 1100f)
        assertEquals(full, playerCoverBounds(thumb, origin, full, 1.1f))
        assertEquals(Rect(80f, 1160f, 530f, 1610f), playerCoverBounds(thumb, origin, full, 0.5f))
        assertEquals(thumb.translate(-origin), playerCoverBounds(thumb, origin, full, -0.1f))
        val moved = thumb.translate(Offset(28f, -120f))
        assertEquals(moved.translate(-origin), playerCoverBounds(moved, origin, full, 0f))
    }

    @Test
    fun coverRemainsCenteredAndUndistortedAsItsAspectRatioChanges() {
        val slot = Rect(60f, 2000f, 150f, 2090f)
        assertEquals(Rect(25f, 2000f, 185f, 2090f), playerCoverCrop(Size(160f, 90f), slot))
        assertEquals(Rect(60f, 1965f, 150f, 2125f), playerCoverCrop(Size(90f, 160f), slot))
        assertEquals(slot, playerCoverCrop(Size.Unspecified, slot))
    }

    @Test
    fun fastFlingSlowsAsThePlayerApproachesTheDock() {
        val speed = playerSlideVelocity(10f, 8000f, 1f)
        assertTrue(speed in 125f..126f)
        assertEquals(speed * 2f, playerSlideVelocity(20f, 8000f, 1f), 0.001f)
        assertEquals(speed / 2f, playerSlideVelocity(10f, 8000f, 0.5f), 0.001f)
        assertEquals(-speed, playerSlideVelocity(-10f, -8000f, 1f), 0.001f)
    }

    @Test
    fun playerStaysRecognizableAndRetracesTheOpeningBounds() {
        val pill = Rect(60f, 2020f, 1020f, 2160f)
        fun pose(p: Float, closing: Boolean) =
            computePlayerMorphPose(p, closing, 0f, 1080f, 2400f, pill, 70f)
        for (p in listOf(0.8f, 0.5f, 0.25f)) {
            assertEquals(pose(p, false), pose(p, true))
            assertEquals(1f, playerMorphContentAlpha(p), 0.001f)
        }
        assertEquals(0f, playerMorphContentAlpha(0f), 0.001f)
        val end = pose(0f, true)
        assertEquals(pill.height, end.unscaledClipHeightPx * end.scaleX, 0.001f)
    }

    @Test
    fun returnMotionIsStillVisibleHalfwayThroughAtEveryPace() {
        for (pace in listOf(0.5f, 1f, 1.5f, 2f)) {
            val animation = TargetBasedAnimation(
                MornyeMotion.morphReturnSpec(pace), Float.VectorConverter, 1f, 0f,
            )
            val duration = animation.durationNanos
            assertEquals(350f / pace, duration / 1_000_000f, 0.51f)
            assertTrue(animation.getValueFromNanos(duration / 2) in 0.30f..0.55f)
            assertEquals(0f, animation.getValueFromNanos(duration), 0.001f)
        }
    }
}
