package com.music.bitchord.ui.navigation

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.music.bitchord.ui.components.MenuPlacement
import com.music.bitchord.ui.components.computeMornyeMenuMorphPose
import com.music.bitchord.ui.components.computeMornyeWidthPourProgress
import com.music.bitchord.ui.components.floatingtabbar.computeFoldAmount
import com.music.bitchord.ui.components.floatingtabbar.computeFoldCapsuleStretch
import com.music.bitchord.ui.components.floatingtabbar.computeFoldTabContentOpacity
import com.music.bitchord.ui.components.floatingtabbar.computeFoldTargets
import com.music.bitchord.ui.components.miniPlayerSkipReveal
import com.music.bitchord.ui.components.smoothStepFraction
import com.music.bitchord.ui.utils.rubberBand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MornyePillAndMenuMorphTest {
    @Test
    fun menuUsesAvailableRoomAndStaysAttachedThroughSubmenuResizing() {
        val room = Rect(40f, 30f, 660f, 520f)
        val anchor = Rect(600f, 300f, 648f, 348f)
        val placement = MenuPlacement()
        assertEquals(Offset(380f, 58f), placement.position(anchor, room, Size(280f, 290f)))
        assertEquals(Offset(380f, 248f), placement.position(anchor, room, Size(280f, 100f)))
        assertEquals(Offset(380f, 300f), MenuPlacement().position(anchor, room, Size(280f, 100f)))
    }

    @Test
    fun menuCentersWithoutAnAnchorAndRespectsLandscapeInsets() {
        val room = Rect(70f, 20f, 650f, 420f)
        val size = Size(280f, 200f)
        assertEquals(Offset(220f, 120f), MenuPlacement().position(null, room, size))
        assertEquals(Offset(70f, 20f), MenuPlacement().position(Rect(0f, 0f, 44f, 44f), room, size))
        assertEquals(Offset(220f, 40f), MenuPlacement().position(Rect(340f, 40f, 380f, 80f), room, size))
    }


    @Test
    fun compactCirclesCloseTheGapThroughoutDismissalWithoutMovingVertically() {
        var previous = 68f
        for (frame in 0..100) {
            val remaining = 1f - frame / 100f
            val targets = computeFoldTargets(1000f, 168f, 136f, 20f, remaining, true, true)
            val left = targets.leadingTargetCenterX
            val right = targets.trailingTargetCenterX
            assertEquals(1000f, left + right, 0.001f)
            assertEquals(84f, targets.compactCenterFromBottom, 0f)
            assertEquals(20f + 708f * remaining, right - left - 136f, 0.001f)
            if (frame > 0) assertTrue(left > previous && left - previous < 4f)
            previous = left
        }
        assertEquals(422f, previous, 0.001f)
    }

    @Test
    fun skipSlotFollowsTheBarAndFinishesBeforeTheCompactLayout() {
        assertEquals(1f, miniPlayerSkipReveal(-0.1f), 0f)
        assertEquals(0.5f, miniPlayerSkipReveal(0.28f), 0.001f)
        assertEquals(0f, miniPlayerSkipReveal(0.56f), 0f)
        assertEquals(0f, miniPlayerSkipReveal(1f), 0f)
        val widths = (0..100).map { miniPlayerSkipReveal(it / 100f) }
        assertTrue(widths.zipWithNext().all { (a, b) -> b <= a && a - b < 0.03f })
    }

    @Test
    fun `list edge resistance is symmetric and capped relative to the viewport`() {
        assertEquals(0f, rubberBand(0f, 1000f), 0f)
        var previous = 0f
        for (distance in listOf(1f, 40f, 250f, 1000f, 10000f)) {
            val offset = rubberBand(distance, 1000f)
            assertTrue(offset > previous && offset < 140f)
            assertEquals(-offset, rubberBand(-distance, 1000f), 0.001f)
            previous = offset
        }
    }

    @Test
    fun `menu morph starts as circular drop at anchor and expands into rounded card`() {
        val start = computeMornyeMenuMorphPose(
            widthProgress = 0f,
            heightProgress = 0f,
            contentAlpha = 0f,
            panelWidthPx = 768f,
            panelHeightPx = 1000f,
            dropSizePx = 132f,
            dropOffsetX = 600f,
            dropOffsetY = 20f,
            restingCornerPx = 90f,
            reduceMotion = false,
        )
        assertEquals(132f, start.widthPx, 0.01f)
        assertEquals(132f, start.heightPx, 0.01f)
        assertEquals(600f, start.offsetX, 0.01f)
        assertEquals(20f, start.offsetY, 0.01f)
        assertEquals(66f, start.cornerRadiusPx, 0.01f)

        val end = computeMornyeMenuMorphPose(
            widthProgress = 1f,
            heightProgress = 1f,
            contentAlpha = 1f,
            panelWidthPx = 768f,
            panelHeightPx = 1000f,
            dropSizePx = 132f,
            dropOffsetX = 600f,
            dropOffsetY = 20f,
            restingCornerPx = 90f,
            reduceMotion = false,
        )
        assertEquals(768f, end.widthPx, 0.01f)
        assertEquals(1000f, end.heightPx, 0.01f)
        assertEquals(0f, end.offsetX, 0.01f)
        assertEquals(0f, end.offsetY, 0.01f)
        assertEquals(90f, end.cornerRadiusPx, 0.01f)
        assertEquals(1f, end.contentAlpha, 0.01f)
    }

    @Test
    fun `menu content reveal waits until glass has expanded and width opens proportionally`() {
        assertEquals(0f, computeMornyeWidthPourProgress(0f), 0.001f)
        val wMid = computeMornyeWidthPourProgress(0.5f)
        assertTrue(wMid > 0.42f && wMid < 0.5f)
        assertEquals(1f, computeMornyeWidthPourProgress(1f), 0.001f)
        assertEquals(0f, smoothStepFraction(0.84f, 1f, 0.5f), 0.001f)
        assertTrue(smoothStepFraction(0.84f, 1f, 0.92f) in 0.45f..0.55f)
        assertEquals(1f, smoothStepFraction(0.84f, 1f, 1f), 0.001f)
    }

    @Test
    fun `player morph expands from music pill bounds to fullscreen and shrinks back cleanly`() {
        val pill = Rect(left = 200f, top = 2170f, right = 840f, bottom = 2296f)
        val openStart = computePlayerMorphPose(
            openFraction = 0f,
            isClosing = false,
            closingStartTopPx = 0f,
            sheetWidthPx = 1080f,
            sheetHeightPx = 2400f,
            pillRect = pill,
            pillCornerPx = 72f,
        )
        assertEquals(200f, openStart.offsetX, 0.01f)
        assertEquals(2170f, openStart.offsetY, 0.01f)
        assertEquals(640f / 1080f, openStart.scaleX, 0.001f)
        assertEquals(0f, openStart.surfaceAlpha, 0.001f)

        val openMid = computePlayerMorphPose(
            openFraction = 0.5f,
            isClosing = false,
            closingStartTopPx = 0f,
            sheetWidthPx = 1080f,
            sheetHeightPx = 2400f,
            pillRect = pill,
            pillCornerPx = 72f,
        )
        assertEquals(1f, openMid.surfaceAlpha, 0.001f)
        assertTrue(openMid.scaleX > 0.7f && openMid.scaleX < 0.9f)

        val closeEnd = computePlayerMorphPose(
            openFraction = 0f,
            isClosing = true,
            closingStartTopPx = 0f,
            sheetWidthPx = 1080f,
            sheetHeightPx = 2400f,
            pillRect = pill,
            pillCornerPx = 72f,
        )
        assertEquals(200f, closeEnd.offsetX, 0.01f)
        assertEquals(2170f, closeEnd.offsetY, 0.01f)
        assertEquals(0f, closeEnd.surfaceAlpha, 0.001f)
    }

    @Test
    fun `player drag-down warp matches closing curve cleanly without handoff jump`() {
        val pill = Rect(left = 180f, top = 2180f, right = 900f, bottom = 2316f)
        val dragMid = computePlayerMorphPose(
            openFraction = 0.6f,
            isClosing = false,
            closingStartTopPx = 0f,
            sheetWidthPx = 1080f,
            sheetHeightPx = 2400f,
            pillRect = pill,
            pillCornerPx = 72f,
            isDismissing = true,
        )
        val releaseMid = computePlayerMorphPose(
            openFraction = 0.6f,
            isClosing = true,
            closingStartTopPx = 960f,
            sheetWidthPx = 1080f,
            sheetHeightPx = 2400f,
            pillRect = pill,
            pillCornerPx = 72f,
            isDismissing = true,
        )
        assertEquals(dragMid, releaseMid)
        assertEquals(1f, dragMid.surfaceAlpha, 0.001f)
        assertTrue(dragMid.scaleX in 0.8f..0.95f)
        assertTrue(dragMid.unscaledCornerPx > 0.5f)

        val dragInitial = computePlayerMorphPose(
            openFraction = 0.75f,
            isClosing = false,
            closingStartTopPx = 0f,
            sheetWidthPx = 1080f,
            sheetHeightPx = 2400f,
            pillRect = pill,
            pillCornerPx = 72f,
            isDismissing = true,
        )
        assertEquals(1f, dragInitial.surfaceAlpha, 0.001f)

        val closeNearPill = computePlayerMorphPose(
            openFraction = 0.11f,
            isClosing = true,
            closingStartTopPx = 960f,
            sheetWidthPx = 1080f,
            sheetHeightPx = 2400f,
            pillRect = pill,
            pillCornerPx = 72f,
            isDismissing = true,
        )
        assertEquals(0.5f, closeNearPill.surfaceAlpha, 0.01f)
    }

    @Test
    fun `mornye continuous navbar fold fades tabs early and places side circles continuously`() {
        assertEquals(0f, computeFoldAmount(-0.04f), 0f)
        assertEquals(0f, computeFoldAmount(0.004f), 0f)
        assertEquals(1f, computeFoldAmount(0.996f), 0f)
        assertEquals(1f, computeFoldAmount(1.03f), 0f)
        assertEquals(0.5f, computeFoldAmount(0.5f), 0.001f)

        assertEquals(1f, computeFoldTabContentOpacity(0f), 0.001f)
        assertEquals(0f, computeFoldTabContentOpacity(0.45f), 0.001f)
        assertEquals(0f, computeFoldTabContentOpacity(0.9f), 0.001f)

        val stretched = computeFoldCapsuleStretch(rawFold = 0.8f, velocity = 4f)
        assertTrue(stretched.scaleX > stretched.scaleY)
        for (i in 0..105) {
            val fastFold = computeFoldCapsuleStretch(i / 100f, velocity = 20f)
            assertTrue(fastFold.scaleX in 0f..1f)
            assertTrue(fastFold.scaleY in 0f..1f)
        }
        val settled = computeFoldCapsuleStretch(rawFold = 1f, velocity = 0f)
        assertEquals(1f, settled.scaleX, 0.001f)
        assertEquals(1f, settled.scaleY, 0.001f)

        val withPlayer = computeFoldTargets(
            barWidthPx = 1000f,
            expandedBarHeightPx = 168f,
            compactSizePx = 136f,
            compactGapPx = 20f,
            accessoryFraction = 1f,
            hasLeading = true,
            hasTrailing = true,
        )
        assertEquals(68f, withPlayer.leadingTargetCenterX, 0.01f)
        assertEquals(932f, withPlayer.trailingTargetCenterX, 0.01f)
        assertEquals(16f, withPlayer.inlineBottomLiftPx, 0.01f)
        assertEquals(84f, withPlayer.compactCenterFromBottom, 0.01f)

        val withoutPlayer = computeFoldTargets(
            barWidthPx = 1000f,
            expandedBarHeightPx = 168f,
            compactSizePx = 136f,
            compactGapPx = 20f,
            accessoryFraction = 0f,
            hasLeading = true,
            hasTrailing = true,
        )
        assertEquals(20f, (withoutPlayer.trailingTargetCenterX - withoutPlayer.leadingTargetCenterX) - 136f, 0.01f)
    }
}
