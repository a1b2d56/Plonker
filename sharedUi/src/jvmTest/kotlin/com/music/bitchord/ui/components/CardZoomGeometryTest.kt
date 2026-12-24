package com.music.bitchord.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CardZoomGeometryTest {

    @Test
    fun openingAndClosingFadeThresholdsFollowMornyeAlphaCurves() {
        val source = CardZoomBounds(
            boundsInWindow = Rect(100f, 300f, 400f, 600f),
            cornerRadiusPx = 24f,
            isCircular = false,
            viewportWidthPx = 1080,
            viewportHeightPx = 2400,
        )
        val openStart = computeCardZoomPose(
            progress = 0f,
            source = source,
            hostWidthPx = 1080f,
            hostHeightPx = 2400f,
            isClosing = false,
        )
        assertEquals(0f, openStart.contentAlpha, 0.0001f)
        assertTrue(openStart.scale in 0.16f..0.96f)

        val openSolid = computeCardZoomPose(
            progress = CARD_ZOOM_SOLID_AT,
            source = source,
            hostWidthPx = 1080f,
            hostHeightPx = 2400f,
            isClosing = false,
        )
        assertEquals(1f, openSolid.contentAlpha, 0.0001f)

        val closeGone = computeCardZoomPose(
            progress = CARD_ZOOM_GONE_AT,
            source = source,
            hostWidthPx = 1080f,
            hostHeightPx = 2400f,
            isClosing = true,
        )
        assertEquals(0f, closeGone.contentAlpha, 0.0001f)

        val closeBelowGone = computeCardZoomPose(
            progress = 0.02f,
            source = source,
            hostWidthPx = 1080f,
            hostHeightPx = 2400f,
            isClosing = true,
        )
        assertEquals(0f, closeBelowGone.contentAlpha, 0.0001f)

        val closeMid = computeCardZoomPose(
            progress = 0.225f,
            source = source,
            hostWidthPx = 1080f,
            hostHeightPx = 2400f,
            isClosing = true,
        )
        assertEquals(0.5f, closeMid.contentAlpha, 0.01f)
    }

    @Test
    fun circularCardBoundsComputeFullCircleRadiusAndTopCenterTranslation() {
        val source = CardZoomBounds(
            boundsInWindow = Rect(200f, 400f, 500f, 700f),
            cornerRadiusPx = 12f,
            isCircular = true,
        )
        val pose = computeCardZoomPose(
            progress = 0f,
            source = source,
            hostWidthPx = 1000f,
            hostHeightPx = 2000f,
            hostTopLeftInWindow = Offset.Zero,
        )
        assertEquals(0.3f, pose.scale, 0.001f)
        assertEquals(-150f, pose.translationX, 0.5f)
        assertEquals(400f, pose.translationY, 0.5f)
        assertEquals(500f, pose.clipCornerRadiusPx, 0.5f)
    }

    @Test
    fun predictiveBackPoseAndLerpInterpolateSmoothly() {
        val backPose = computePredictiveCardZoomBackPose(
            progress = 1f,
            swipeEdgeLeft = true,
            touchYFraction = 0.5f,
            hostWidthPx = 1000f,
            hostHeightPx = 2000f,
            maxCornerRadiusPx = 60f,
        )
        assertEquals(CARD_ZOOM_SWIPE_SCALE_MIN, backPose.scale, 0.001f)
        assertTrue(backPose.translationX > 0f)
        assertTrue(backPose.translationY > 0f)

        val mid = lerpCardZoomPose(
            start = backPose,
            stop = computeCardZoomPose(0f, CardZoomBounds(Rect(50f, 100f, 350f, 400f), 20f), 1000f, 2000f),
            fraction = 0.5f,
        )
        assertTrue(mid.scale < backPose.scale)
    }

    @Test
    fun clipShapeCreatesRoundedAndRectangleOutlinesProportionally() {
        val density = Density(1f)
        val rounded = CardZoomClipShape(heightFraction = 0.5f, cornerRadiusPx = 24f)
            .createOutline(Size(1000f, 2000f), LayoutDirection.Ltr, density)
        assertTrue(rounded is Outline.Rounded)
        assertEquals(Rect(0f, 0f, 1000f, 1000f), rounded.roundRect.run { Rect(left, top, right, bottom) })

        val rect = CardZoomClipShape(heightFraction = 1f, cornerRadiusPx = 0f)
            .createOutline(Size(1000f, 2000f), LayoutDirection.Ltr, density)
        assertTrue(rect is Outline.Rectangle)
        assertEquals(Rect(0f, 0f, 1000f, 2000f), rect.rect)
    }

    @Test
    fun registryMatchesPendingTtlViewportAndPinchGridColumns() {
        var nowNs = 1_000_000_000L
        val registry = CardZoomRegistry(nanoTimeProvider = { nowNs })
        val token = Any()
        val bounds = CardZoomBounds(Rect(10f, 20f, 210f, 220f), 16f, viewportWidthPx = 1080, viewportHeightPx = 2400)
        registry.register(cardZoomFlowKey(), token, bounds)

        assertTrue(bounds.matchesViewport(1080, 2400))
        assertFalse(bounds.matchesViewport(2400, 1080))
        assertNotNull(registry.peek(cardZoomFlowKey(), 1080, 2400))
        assertNull(registry.peek(cardZoomFlowKey(), 2400, 1080))

        registry.markPending(cardZoomFlowKey(), token)
        val consumed = registry.consumePending(listOf(cardZoomFlowKey()), 1080, 2400)
        assertNotNull(consumed)
        assertEquals(bounds, consumed.second)

        // Expired pending tap should not trigger a stale zoom later
        registry.markPending(cardZoomFlowKey(), token)
        nowNs += 2_000_000_000L
        assertNull(registry.consumePending(listOf(cardZoomFlowKey()), 1080, 2400))

        registry.unregister(cardZoomFlowKey(), token, scrolledOffscreen = true)
        assertNull(registry.peek(cardZoomFlowKey(), 1080, 2400))

        assertEquals(2, resolvePinchedColumns(currentColumns = 3, zoomAccumulated = 1.25f))
        assertEquals(2, resolvePinchedColumns(currentColumns = 2, zoomAccumulated = 1.50f))
        assertEquals(4, resolvePinchedColumns(currentColumns = 3, zoomAccumulated = 0.78f))
        assertEquals(5, resolvePinchedColumns(currentColumns = 5, zoomAccumulated = 0.70f))
    }

    @Test
    fun markedTokenSurvivesSiblingSlotUpdatesAndPremountDetectionMatchesHostOffsets() {
        val registry = CardZoomRegistry()
        val key = cardZoomReplayKey("MINUTES")
        val primaryToken = Any()
        val siblingToken = Any()
        val primaryBounds = CardZoomBounds(Rect(48f, 320f, 948f, 980f), 40f, viewportWidthPx = 1080, viewportHeightPx = 2400)
        val siblingBounds = CardZoomBounds(Rect(1080f, 320f, 1980f, 980f), 40f, viewportWidthPx = 1080, viewportHeightPx = 2400)

        registry.register(key, primaryToken, primaryBounds)
        registry.register(key, siblingToken, siblingBounds)
        registry.markPending(key, primaryToken)

        assertEquals(primaryBounds, registry.peek(key, 1080, 2400))

        // Scrolled sibling card unregistering or disposing must keep primary bounds intact.
        registry.unregister(key, siblingToken, scrolledOffscreen = true)
        assertEquals(primaryBounds, registry.peek(key, 1080, 2400))

        registry.unregister(key, primaryToken, scrolledOffscreen = false)
        assertEquals(primaryBounds, registry.peek(key, 1080, 2400))

        assertTrue(isPreMountOffsetPx(101_080f, 1080f))
        assertTrue(isPreMountOffsetPx(-99_000f, 1080f))
        assertFalse(isPreMountOffsetPx(1_400f, 1080f))
        assertFalse(isPreMountOffsetPx(-420f, 1080f))
    }
}
