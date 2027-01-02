package com.music.bitchord.ui.navigation

import com.music.bitchord.ui.screens.LibraryCollection
import com.music.bitchord.ui.components.floatingtabbar.computeEarlyTabLabelFadeOut
import com.music.bitchord.ui.screens.settings.ICON_GAP
import com.music.bitchord.ui.screens.settings.ROW_INSET
import com.music.bitchord.ui.screens.settings.TEXT_INSET
import com.music.bitchord.ui.screens.settings.resolveSettingsRowLeadingGapDp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSheetHostTest {

    @Test
    fun `settings modal routes are cleanly separated from main stack routes`() {
        assertTrue(AppRoute.Settings.isSettingsSheetContentRoute())
        assertTrue(AppRoute.Equalizer.isSettingsSheetContentRoute())
        assertTrue(AppRoute.SoundFx.isSettingsSheetContentRoute())
        assertTrue(AppRoute.JamesDsp.isSettingsSheetContentRoute())
        assertTrue(AppRoute.Sources.isSettingsSheetContentRoute())
        assertTrue(AppRoute.ListenTogether.isSettingsSheetContentRoute())
        assertTrue(AppRoute.DriveBackup.isSettingsSheetContentRoute())

        assertFalse(AppRoute.Replay.isSettingsSheetContentRoute())
        assertFalse(AppRoute.Moods.isSettingsSheetContentRoute())
        assertFalse(AppRoute.History.isSettingsSheetContentRoute())
        assertFalse(AppRoute.Downloads.isSettingsSheetContentRoute())
        assertFalse(AppRoute.Spotify.isSettingsSheetContentRoute())
        assertFalse(AppRoute.Tidal.isSettingsSheetContentRoute())
        assertFalse(AppRoute.Flow.isSettingsSheetContentRoute())
        assertFalse(AppRoute.LibraryShowAll(LibraryCollection("Playlists"), "").isSettingsSheetContentRoute())
    }

    @Test
    fun `effective open combines openProgress dragOffset and 25pct predictive back drop`() {
        assertEquals(
            1f,
            computeSettingsSheetEffectiveOpen(1f, dragOffsetPx = 0f, sheetHeightPx = 2000f, predictiveBackProgress = 0f),
            0.0001f,
        )
        assertEquals(
            0.75f,
            computeSettingsSheetEffectiveOpen(1f, dragOffsetPx = 0f, sheetHeightPx = 2000f, predictiveBackProgress = 1f),
            0.0001f,
        )
        assertEquals(
            0.5f,
            computeSettingsSheetEffectiveOpen(1f, dragOffsetPx = 1000f, sheetHeightPx = 2000f, predictiveBackProgress = 0f),
            0.0001f,
        )
    }

    @Test
    fun `dismiss initial velocity converts upward and downward drag speed safely`() {
        assertEquals(0f, computeDismissInitialVelocity(0f, 2000f), 0.0001f)
        assertEquals(-0.5f, computeDismissInitialVelocity(1000f, 2000f), 0.0001f)
    }

    @Test
    fun `settings back action resolves subpage, root dismiss, blocking, and animating-out safely`() {
        assertEquals(
            SettingsSheetBackAction.POP_SUBPAGE,
            resolveSettingsSheetBackAction(entryCount = 2, hasBlockingOverlay = false),
        )
        assertEquals(
            SettingsSheetBackAction.DISMISS_SHEET,
            resolveSettingsSheetBackAction(entryCount = 1, hasBlockingOverlay = false),
        )
        assertEquals(
            SettingsSheetBackAction.CONSUME_ANIMATING_OUT,
            resolveSettingsSheetBackAction(entryCount = 0, hasBlockingOverlay = false),
        )
        assertEquals(
            SettingsSheetBackAction.IGNORE_BLOCKING,
            resolveSettingsSheetBackAction(entryCount = 2, hasBlockingOverlay = true),
        )
    }

    @Test
    fun `tab labels fade out early within first 35pct of collapse`() {
        assertEquals(1f, computeEarlyTabLabelFadeOut(0f), 0.0001f)
        assertEquals(0.5f, computeEarlyTabLabelFadeOut(0.175f), 0.001f)
        assertEquals(0f, computeEarlyTabLabelFadeOut(0.35f), 0.0001f)
        assertEquals(0f, computeEarlyTabLabelFadeOut(0.8f), 0.0001f)
    }

    @Test
    fun `settings row leading gap aligns iconed and iconless cards without phantom offset`() {
        assertEquals(
            ICON_GAP.value,
            resolveSettingsRowLeadingGapDp(hasLeadingIcon = true, textInsetDp = TEXT_INSET.value),
            0.0001f,
        )
        assertEquals(
            TEXT_INSET.value - ROW_INSET.value,
            resolveSettingsRowLeadingGapDp(hasLeadingIcon = false, textInsetDp = TEXT_INSET.value),
            0.0001f,
        )
        assertEquals(
            0f,
            resolveSettingsRowLeadingGapDp(hasLeadingIcon = false, textInsetDp = ROW_INSET.value),
            0.0001f,
        )
    }
}
