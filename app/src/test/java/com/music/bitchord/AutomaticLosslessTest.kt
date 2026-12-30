package com.music.bitchord

import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.data.sources.SourceConfig
import com.music.bitchord.data.sources.SourceKind
import com.music.bitchord.data.sources.SourceRegistry
import com.music.bitchord.ui.screens.fixedSourceRows
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutomaticLosslessTest {
    private fun init(stored: List<SourceConfig> = emptyList()) =
        SourceRegistry.sourcesForInit(stored, forceJioSaavnOff = false)

    private fun List<SourceConfig>.activeGroup() = SourceRegistry.enabledConfigs(this)
        .filter { it.isAutomaticLossless }.map { it.kind }.toSet()

    private val defaults = setOf(SourceKind.TIDAL, SourceKind.HIRES, SourceKind.QOBUZ, SourceKind.NETEASE)

    @Test
    fun freshInstallAndUnmodifiedUpgradeHaveTheSameAutomaticGroup() {
        val fresh = init()
        assertEquals(defaults, fresh.activeGroup())
        assertEquals(fresh, init(fresh))
        val old = fresh.filterNot { it.kind == SourceKind.QOBUZ || it.kind == SourceKind.NETEASE }
        val upgraded = init(old)
        assertTrue(upgraded.containsAll(old))
        assertEquals(defaults, upgraded.activeGroup())
        assertTrue(upgraded.single { it.kind == SourceKind.YOUTUBE }.enabled)
        assertFalse(upgraded.single { it.kind == SourceKind.JIOSAAVN }.enabled)
    }

    @Test
    fun oneNumberedRowTracksAllProvidersAndKeepsOtherCataloguesSeparate() {
        val custom = SourceConfig(kind = SourceKind.ADDON, baseUrl = "https://addon.example")
        val all = init(listOf(custom))
        val paused = SourceRegistry.withLosslessSelection(all, false)
        val netease = all.single { it.kind == SourceKind.NETEASE }
        val onlyNetEase = SourceRegistry.withLosslessSelection(paused, true, netease.id)
        for (configs in listOf(all, paused, onlyNetEase)) {
            val rows = fixedSourceRows(configs)
            assertEquals(3, rows.size)
            assertTrue(rows.first().isAutomaticLossless)
            assertEquals(configs.activeGroup().isNotEmpty(), rows.first().enabled)
            assertEquals(listOf(SourceKind.JIOSAAVN, SourceKind.YOUTUBE), rows.drop(1).map { it.kind })
        }
    }

    @Test
    fun existingOptOutsStayInForceOnUpgrade() {
        val direct = SourceConfig(kind = SourceKind.HIRES, enabled = false)
        val tidal = SourceConfig(kind = SourceKind.TIDAL, baseUrl = "https://example.com")
        assertEquals(setOf(SourceKind.TIDAL), init(listOf(direct, tidal)).activeGroup())
        assertTrue(init(listOf(direct, tidal.copy(enabled = false))).activeGroup().isEmpty())
    }

    @Test
    fun oneToggleRestoresAPartialSelectionThroughPersistence() {
        val custom = listOf(
            SourceConfig(kind = SourceKind.ADDON, baseUrl = "https://addon.example", pickedQuality = "original"),
            SourceConfig(kind = SourceKind.CUSTOM_MODULE, baseUrl = "https://custom.example"),
            SourceConfig(kind = SourceKind.TIDAL, baseUrl = "https://tidal.example", label = "My Tidal"),
            SourceConfig(kind = SourceKind.JIOSAAVN, enabled = true),
        )
        val initial = init(custom)
        val id = initial.single { it.kind == SourceKind.QOBUZ }.id
        val narrowed = SourceRegistry.withLosslessSelection(initial, false, id)
        assertEquals(defaults - SourceKind.QOBUZ, narrowed.activeGroup())
        val paused = SourceRegistry.withLosslessSelection(narrowed, false)
        assertTrue(paused.activeGroup().isEmpty())
        assertTrue(SourceRegistry.enabledConfigs(paused).containsAll(custom))
        val restored = init(Json.decodeFromString<List<SourceConfig>>(Json.encodeToString(paused)))
        assertEquals(narrowed, SourceRegistry.withLosslessSelection(restored, true))
    }

    @Test
    fun pausedProvidersCannotWinLateUpgradesEvenAtLosslessQuality() {
        val before = SourceRegistry.configs.value
        try {
            val custom = SourceConfig(kind = SourceKind.TIDAL, label = "My Tidal", baseUrl = "https://custom.example")
            val all = init(listOf(custom))
            SourceRegistry.configs.value = all
            val permitted = SourceRegistry.playbackProviders(all, AudioQuality.LOSSLESS)
            val paused = SourceRegistry.withLosslessSelection(all, false)
            SourceRegistry.configs.value = paused
            val after = SourceRegistry.playbackProviders(paused, AudioQuality.LOSSLESS)
            assertEquals(defaults, (permitted - after.keys).values.toSet())
            assertTrue(SourceRegistry.permitsForPlayback(custom.id, AudioQuality.LOSSLESS))
            assertFalse(SourceRegistry.permitsForPlayback(custom.id, AudioQuality.HIGH))
            for (source in paused.filter { it.isAutomaticLossless }) {
                assertFalse(SourceRegistry.permitsForPlayback(source.id, AudioQuality.LOSSLESS))
            }
            assertFalse(SourceRegistry.permitsForPlayback("removed", AudioQuality.LOSSLESS))
            assertTrue(SourceRegistry.permitsForPlayback(null, AudioQuality.LOW))
        } finally {
            SourceRegistry.configs.value = before
        }
    }

    @Test
    fun anExplicitSelectionWhilePausedReplacesTheSavedSet() {
        val paused = SourceRegistry.withLosslessSelection(init(), false)
        val id = paused.single { it.kind == SourceKind.NETEASE }.id
        val enabled = SourceRegistry.withLosslessSelection(paused, true, id)
        assertEquals(setOf(SourceKind.NETEASE), enabled.activeGroup())
        assertTrue(enabled.none { it.pausedByGroup })
        val allOff = SourceRegistry.withLosslessSelection(enabled, false, id)
        assertEquals(defaults, SourceRegistry.withLosslessSelection(allOff, true).activeGroup())
    }
}
