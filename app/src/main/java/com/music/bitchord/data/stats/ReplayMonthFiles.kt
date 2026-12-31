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

    private val staging = File(directory.parentFile, directory.name + ".import")
    private val previous = File(directory.parentFile, directory.name + ".previous")

    /** A process death between the two directory renames leaves the old library here. */
    @Synchronized
    private fun recoverIfNeeded() {
        if (!directory.exists() && previous.exists() && !previous.renameTo(directory)) {
            throw IOException("Cannot recover the previous Replay history")
        }
    }

    /** The writer holds its mutex from staging through cleanup, including for Drive restores. */
    fun stage(buckets: List<StoredBucket>) {
        recoverIfNeeded()
        val seen = HashSet<String>()
        for (bucket in buckets) {
            val key = YearMonth.parse(bucket.month).toString()
            require(key == bucket.month && seen.add(key)) { "Invalid or repeated Replay month" }
        }
        if (!previous.deleteRecursively() || !staging.deleteRecursively() || !staging.mkdir()) {
            throw IOException("Cannot prepare the Replay import")
        }
        for (bucket in buckets) {
            File(staging, "${bucket.month}.json").writeText(json.encodeToString(StoredBucket.serializer(), bucket))
        }
    }

    /** Only these renames need to block the playback sampler. */
    @Synchronized
    fun installStaged() {
        if (directory.exists() && !directory.renameTo(previous)) {
            throw IOException("Cannot set aside the current Replay history")
        }
        if (!staging.renameTo(directory)) {
            recoverIfNeeded()
            throw IOException("Cannot install the new Replay history")
        }
    }

    fun cleanUpImport() {
        staging.deleteRecursively()
        // A failed rollback may still need the old folder on the next launch.
        if (directory.isDirectory) previous.deleteRecursively()
    }

    fun months(strict: Boolean = false): Map<YearMonth, List<File>> {
        if (!directory.exists()) recoverIfNeeded()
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
        if (!directory.exists()) recoverIfNeeded()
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

    fun read(month: YearMonth, parts: List<File> = months()[month].orEmpty()): StoredBucket? =
        parts.mapNotNull { decode(it, month.toString()) }.reduceOrNull(BucketMath::plus)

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
