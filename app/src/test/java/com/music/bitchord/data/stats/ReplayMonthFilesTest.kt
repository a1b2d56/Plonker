package com.music.bitchord.data.stats

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.YearMonth

class ReplayMonthFilesTest {
    @get:Rule val temp = TemporaryFolder()
    private val month = YearMonth.of(2026, 12)
    private val key = month.toString()
    private val files get() = ReplayMonthFiles(temp.root, Json)
    private fun entry(ms: Long) = StoredBucket(month = key, days = mapOf(1 to ms))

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
