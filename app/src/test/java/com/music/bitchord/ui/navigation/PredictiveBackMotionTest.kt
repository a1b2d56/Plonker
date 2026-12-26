package com.music.bitchord.ui.navigation

import androidx.activity.BackEventCompat
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.music.bitchord.ui.player.PlayerDock
import com.music.bitchord.ui.player.PlayerSheetMotion
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PredictiveBackMotionTest {
    private fun frame(progress: Float) = BackEventCompat(20f, 120f, progress, BackEventCompat.EDGE_LEFT)

    @Test
    fun firstHeldGesturePreviewsAsSoonAsEntrySettlesWithoutAnotherMove() = runBlocking {
        val ready = mutableStateOf(false)
        val events = MutableSharedFlow<BackEventCompat>()
        val previews = mutableListOf<Float>()
        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            events.collectBackPreview({ ready.value }) { previews.add(it.progress) }
        }
        events.emit(frame(0.12f))
        events.emit(frame(0.63f))
        assertTrue(previews.isEmpty())
        Snapshot.withMutableSnapshot { ready.value = true }
        yield()
        assertEquals(listOf(0.63f), previews)
        events.emit(frame(0.8f))
        assertEquals(listOf(0.63f, 0.8f), previews)
        collector.cancelAndJoin()
    }

    @Test
    fun heldBackBeforePlayerLayoutPreviewsOnFirstLayoutAndCancelsCleanly() = runBlocking(TestFrameClock()) {
        val motion = PlayerSheetMotion(this, PlayerDock(), { true }, { error("Unexpected dismissal") })
        val events = MutableSharedFlow<BackEventCompat>()
        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            events.collectBackPreview({ motion.readyForBackPreview }) { motion.previewBack(it.progress) }
        }
        events.emit(frame(0.6f))
        assertEquals(0f, motion.backProgress, 0f)
        Snapshot.withMutableSnapshot { motion.laidOut = true }
        yield()
        assertEquals(0.6f, motion.backProgress, 0f)
        collector.cancelAndJoin()
        motion.cancelBackPreview()
        coroutineContext.job.children.toList().joinAll()
        assertEquals(0f, motion.backProgress, 0f)
        assertTrue(motion.readyForBackPreview)
    }

    @Test
    fun cancellationOrEarlyCommitDoesNotReplayIntoTheNextGesture() = runBlocking {
        val ready = mutableStateOf(false)
        val events = MutableSharedFlow<BackEventCompat>()
        val previews = mutableListOf<Float>()
        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            events.collectBackPreview({ ready.value }) { previews.add(it.progress) }
        }
        events.emit(frame(0.45f))
        collector.cancelAndJoin()
        flowOf(frame(0.5f)).collectBackPreview({ ready.value }) { previews.add(it.progress) }
        emptyFlow<BackEventCompat>().collectBackPreview({ ready.value }) { error("Button Back") }
        Snapshot.withMutableSnapshot { ready.value = true }
        yield()
        flowOf(frame(0.24f)).collectBackPreview({ ready.value }) { previews.add(it.progress) }
        assertEquals(listOf(0.24f), previews)
    }

    @Test
    fun previewBoundsTheVerticalTravelAndSoftensTheScrim() {
        assertEquals(0f, playerBackDropPx(-1f, 1000f, 1f), 0f)
        assertEquals(140f, playerBackDropPx(0.5f, 1000f, 1f), 0.001f)
        assertEquals(280f, playerBackDropPx(2f, 1000f, 1f), 0.001f)
        assertEquals(0f, playerBackDropPx(1f, 0f, 1f), 0f)
        assertEquals(28f, playerBackCornerPx(0.4f, 28f), 0f)
        assertEquals(0.45f, playerBackScrim(1f, 1f), 0.001f)
        assertEquals(0f, playerBackScrim(0f, 1f), 0f)
    }

    @Test
    fun backDuringOpeningClosesOnceWithoutStartingASecondPreview() = runBlocking(TestFrameClock()) {
        val dock = PlayerDock().apply { sheetTravel = 1000f }
        val changes = mutableListOf<Boolean>()
        val motion = PlayerSheetMotion(this, dock, { changes.lastOrNull() == true }, changes::add)
        motion.laidOut = true
        motion.open()
        motion.previewBack(0.8f)
        assertEquals(0f, motion.backProgress, 0f)
        motion.close()
        motion.close()
        coroutineContext.job.children.toList().joinAll()
        assertEquals(listOf(true, false), changes)
        motion.onSheetGone()
        assertFalse(motion.holding)
        assertFalse(motion.closing)
    }

    @Test
    fun releaseStartsAtThePreviewAndLandsOnTheThumbnailWithoutExtraTranslation() {
        val pill = Rect(30f, 840f, 470f, 912f)
        val thumb = Rect(50f, 850f, 102f, 902f)
        val full = Rect(30f, 120f, 470f, 560f)
        for (gesture in listOf(0f, 0.12f, 0.6f, 1f)) {
            val corner = playerBackCornerPx(gesture, 28f)
            fun pose(open: Float, closing: Boolean) = computePlayerMorphPose(
                open, closing, 0f, 500f, 1000f, pill, 36f, expandedCornerPx = corner,
            )
            val preview = pose(1f, false)
            assertEquals(1f, preview.scaleX, 0f)
            assertEquals(corner, preview.unscaledCornerPx, 0.001f)
            assertEquals(preview, pose(1f, true))
            var previousY = -1f
            for (frame in 0..100) {
                val open = 1f - frame / 100f
                val drop = playerBackDropPx(gesture, 1000f, open)
                val top = pose(open, true).offsetY + drop
                assertTrue(top >= previousY)
                previousY = top
                val art = playerCoverBounds(thumb, Offset.Zero, full, open).translate(Offset(0f, drop))
                assertEquals(thumb.top + (full.top + 280f * gesture - thumb.top) * open, art.top, 0.001f)
                if (frame == 100) assertEquals(thumb, art)
            }
            assertEquals(pill.top, previousY, 0f)
        }
    }

    @Test
    fun horizontalPreviewRoundsEarlyAndKeepsItsRadiusOnCommit() {
        assertEquals(0f, horizontalBackCornerFraction(0f), 0f)
        assertEquals(0.5f, horizontalBackCornerFraction(CUPERTINO_HORIZONTAL_PREDICTIVE_MAX / 8f), 0f)
        assertEquals(1f, horizontalBackCornerFraction(CUPERTINO_HORIZONTAL_PREDICTIVE_MAX), 0f)
        assertEquals(1f, horizontalBackCornerFraction(1f), 0f)
    }

    @Test
    fun cancellationReturnsToRestAndCanBeInterruptedByAnotherGesture() = runBlocking(TestFrameClock()) {
        val motion = PlayerSheetMotion(this, PlayerDock(), { true }, { error("Cancelled back dismissed player") })
        motion.laidOut = true
        motion.previewBack(0.75f)
        assertEquals(0.75f, motion.backProgress, 0f)
        assertFalse(motion.holding)
        motion.cancelBackPreview()
        yield()
        motion.previewBack(0.4f)
        coroutineContext.job.children.toList().joinAll()
        assertEquals(0.4f, motion.backProgress, 0f)
        motion.cancelBackPreview()
        coroutineContext.job.children.toList().joinAll()
        assertEquals(0f, motion.backProgress, 0f)
        assertFalse(motion.closing)
        motion.reduceMotion = true
        motion.previewBack(1f)
        assertEquals(0f, motion.backProgress, 0f)
        motion.onSheetGone()
    }

    private class TestFrameClock : MonotonicFrameClock {
        private var now = 0L

        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            yield()
            now += 16_666_667L
            return onFrame(now)
        }
    }
}
