package com.music.bitchord.recognition

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal fun RecognitionHistoryEntry.musicSearchText(): String =
    listOfNotNull(title, artist, album).joinToString(" ")

/** Room supplies newest first. Older backups may have no identification time. */
internal fun List<RecognitionHistoryEntry>.byRecognitionDay(
    zone: ZoneId,
): Map<LocalDate?, List<RecognitionHistoryEntry>> = groupBy { entry ->
    entry.recognizedAt.takeIf { it > 0 }?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
}
