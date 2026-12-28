package com.music.bitchord.data.stats

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.YearMonth
import java.time.format.DateTimeParseException

class ReplayMonthFilesTest {
    @get:Rule val temp = TemporaryFolder()
    private val month = YearMonth.of(2026, 12)
    private val key = month.toString()
    private val files get() = ReplayMonthFiles(temp.root, Json)
    private fun entry(ms: Long) = StoredBucket(month = key, days = mapOf(1 to ms))

    @Test
    fun replacementAppearsAsOneLibraryAndCanRestoreAnEmptyLibrary() {
        val folder = temp.newFolder("history")
        val store = ReplayMonthFiles(folder, Json)
        store.save(File(folder, "$key.json"), entry(10))
        val replacement = listOf(StoredBucket(month = "2026-11"), entry(100))
        store.stage(replacement)
        assertEquals(listOf(entry(10)), store.snapshot().complete)
        store.installStaged()
        // Restart after the second rename, before the old copy is removed.
        assertEquals(replacement, ReplayMonthFiles(folder, Json).snapshot().complete)
        store.cleanUpImport()
        assertFalse(File(temp.root, "history.previous").exists())
        store.stage(emptyList())
        store.installStaged()
        store.cleanUpImport()
        assertTrue(store.months().isEmpty())
    }

    @Test
    fun restartBetweenRenamesRecoversPreviousMonthsBeforeRecordingMorePlays() {
        val folder = temp.newFolder("history")
        val store = ReplayMonthFiles(folder, Json)
        store.save(File(folder, "$key.json"), entry(50))
        store.stage(listOf(entry(200)))
        assertTrue(folder.renameTo(File(temp.root, "history.previous")))
        val restarted = ReplayMonthFiles(folder, Json)
        val (target, current) = restarted.open(month)
        assertEquals(entry(50), current)
        restarted.save(target, entry(75))
        assertEquals(listOf(entry(75)), restarted.snapshot().complete)
    }

    @Test
    fun failedInstallationRollsBackWithoutLosingTheOriginalFiles() {
        val folder = temp.newFolder("history")
        val store = ReplayMonthFiles(folder, Json)
        store.save(File(folder, "$key.json"), entry(50))
        store.stage(listOf(entry(200)))
        assertTrue(File(temp.root, "history.import").renameTo(File(temp.root, "missing")))
        assertThrows(IOException::class.java) { store.installStaged() }
        store.cleanUpImport()
        assertEquals(entry(50), store.read(month))
    }

    @Test
    fun invalidAndDuplicateMonthsCannotSilentlyDropHistory() {
        val folder = temp.newFolder("history")
        val store = ReplayMonthFiles(folder, Json)
        store.save(File(folder, "$key.json"), entry(50))
        assertThrows(DateTimeParseException::class.java) {
            store.stage(listOf(entry(200), StoredBucket(month = "2026-13")))
        }
        assertThrows(IllegalArgumentException::class.java) { store.stage(listOf(entry(100), entry(200))) }
        store.cleanUpImport()
        assertEquals(listOf(entry(50)), store.snapshot().complete)
    }

    @Test
    fun newPlaysDoNotOverwriteUnreadableHistoryEvenAfterRestart() {
        val source = temp.newFile("$key.json").apply { writeText("damaged") }
        val (target, empty) = files.open(month)
        assertNotEquals(source, target)
        assertTrue(empty.days.isEmpty())
        files.save(target, entry(100))
        assertEquals("damaged", source.readText())
        assertEquals(target to entry(100), files.open(month))
        assertEquals(entry(100), files.read(month))
        assertEquals(setOf(key), files.snapshot().unreadable)
        assertTrue(files.snapshot().complete.isEmpty())
    }

    @Test
    fun recoveredHistoryCombinesWithNewListensExactlyOnce() {
        val source = temp.newFile("$key.json").apply { writeText("damaged") }
        val part = files.open(month).first
        files.save(part, entry(100))
        files.save(source, entry(200))
        repeat(2) {
            assertEquals(300L, files.read(month)?.days?.get(1))
            val snapshot = files.snapshot()
            assertTrue(snapshot.unreadable.isEmpty())
            assertEquals(300L, snapshot.complete.single().days[1])
        }
        val (target, stored) = files.open(month)
        files.save(target, entry(stored.days.getValue(1) + 50))
        assertEquals(350L, files.read(month)?.days?.get(1))
    }

    @Test
    fun wrongMonthAndTemporaryFilesCannotBeImportedAsCurrent() {
        val primary = File(temp.root, "$key.json")
        files.save(primary, StoredBucket(month = "2026-11"))
        temp.newFile("$key.json.tmp")
        assertNotEquals(primary, files.open(month).first)
        assertEquals(setOf(key), files.snapshot().unreadable)
        assertEquals(listOf(primary), files.months().getValue(month))
    }
}
