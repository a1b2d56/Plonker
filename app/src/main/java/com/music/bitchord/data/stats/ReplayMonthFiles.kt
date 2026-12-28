package com.music.bitchord.data.stats

import android.util.Log
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.time.YearMonth
import java.util.UUID

/**
 * A normal month has one file. If it cannot be decoded, leave it untouched
 * and record new plays separately. Readable parts are combined only on read,
 * so recovering an old file never counts a play twice, even after a restart.
 */
internal class ReplayMonthFiles(private val directory: File, private val json: Json) {
    data class Snapshot(val complete: List<StoredBucket>, val unreadable: Set<String>)

    fun months(strict: Boolean = false): Map<YearMonth, List<File>> {
        if (!directory.exists()) return emptyMap()
        val files = directory.listFiles() ?: run {
            if (strict) throw IOException("Cannot list Replay months")
            return emptyMap()
        }
        return files.asSequence().filter { it.name.endsWith(".json") }
            .mapNotNull { file ->
                val key = file.nameWithoutExtension.substringBefore(".part-")
                runCatching { YearMonth.parse(key) }.getOrNull()?.let { it to file }
            }
            .sortedBy { it.second.name }
            .groupBy({ it.first }, { it.second })
            .toSortedMap()
    }

    fun open(month: YearMonth): Pair<File, StoredBucket> {
        val key = month.toString()
        val parts = months()[month].orEmpty()
        for (part in parts) {
            decode(part, key)?.let { return part to it }
        }
        val name = if (parts.isEmpty() && !File(directory, "$key.json").exists()) "$key.json"
            else "$key.part-${UUID.randomUUID()}.json"
        return File(directory, name) to StoredBucket(month = key)
    }

    fun save(file: File, bucket: StoredBucket) {
        directory.mkdirs()
        val temporary = File(directory, file.name + ".tmp")
        try {
            temporary.writeText(json.encodeToString(StoredBucket.serializer(), bucket))
            try {
                Files.move(temporary.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary.toPath(), file.toPath(), REPLACE_EXISTING)
            }
        } finally {
            temporary.delete()
        }
    }

    private fun decode(file: File, key: String): StoredBucket? = try {
        json.decodeFromString(StoredBucket.serializer(), file.readText()).also {
            require(it.month == key) { "Month mismatch" }
        }
    } catch (e: Exception) {
        Log.w("PlonkerReplay", "Unreadable month $key", e)
        null
    }

    fun read(month: YearMonth): StoredBucket? = months()[month].orEmpty()
        .mapNotNull { decode(it, month.toString()) }.reduceOrNull(BucketMath::plus)

    /** A partial month is useful on screen but must never replace a complete backup. */
    fun snapshot(): Snapshot {
        val complete = mutableListOf<StoredBucket>()
        val unreadable = mutableSetOf<String>()
        for ((month, files) in months(strict = true)) {
            val parts = files.mapNotNull { decode(it, month.toString()) }
            if (parts.size == files.size) complete += parts.reduce(BucketMath::plus)
            else unreadable += month.toString()
        }
        return Snapshot(complete, unreadable)
    }
}
