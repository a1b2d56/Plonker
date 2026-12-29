package com.music.bitchord.download

import com.music.bitchord.download.DownloadStore.Access
import java.io.FileNotFoundException
import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.NoSuchFileException
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadIndexTest {
    @Test
    fun newTracksSkipFileNameLookupsAndCollisionsDoNotHideTheRightFormat() {
        val formats = listOf("flac", "wav")
        val saved = mapOf("song" to "file:///a.wav")
        val lookups = mutableListOf<String>()
        fun find(id: String) = findOwnedDownload(id, saved, formats) {
            lookups += it
            "file:///a.$it"
        }

        assertEquals(null, find("new"))
        assertEquals(emptyList<String>(), lookups)
        assertEquals("file:///a.wav", find("song"))
        assertEquals(formats, lookups)
    }

    @Test
    fun reusingAFileKeepsItsCoverAndFormatOnlyForTheMatchingRecording() {
        val original = SavedSongMetadata(
            "song", "Title", "Artist", thumbnailUrl = "file:///cover.jpg",
            uri = "file:///a.flac", downloadFormat = "FLAC",
        )
        val records = mapOf("song" to original)
        assertEquals(original, records.forFile("song", original.uri))
        assertEquals(null, records.forFile("other", original.uri))
        assertEquals(null, records.forFile("song", "file:///new.flac"))
    }

    @Test
    fun removingOneFileClearsBothIdsAndTheirMetadata() {
        val saved = mapOf("video" to "file:///a", "audio" to "file:///a", "other" to "file:///b")
        val meta = saved.mapValues { (id, uri) -> SavedSongMetadata(id, id, "Artist", uri = uri) }
        val missing = setOf("file:///a")

        assertEquals(mapOf("other" to "file:///b"), saved.withoutFiles(missing) { it })
        assertEquals(setOf("other"), meta.withoutFiles(missing) { it.uri }.keys)
    }

    @Test
    fun lateScanKeepsAReplacementUnderTheSameId() {
        val before = mapOf("video" to "old", "audio" to "old", "third" to "missing")
        val missing = before.values.toSet()
        val current = before + ("video" to "new")

        assertEquals(mapOf("video" to "new"), current.withoutFiles(missing) { it })
    }

    @Test
    fun providerOutageOrPermissionFailureIsNotAMissingFile() {
        assertEquals(Access.AVAILABLE, DownloadStore.probe { true })
        assertEquals(Access.UNAVAILABLE, DownloadStore.probe { false })
        assertEquals(Access.UNAVAILABLE, DownloadStore.probe { throw SecurityException() })
        assertEquals(Access.UNAVAILABLE, DownloadStore.probe { throw AccessDeniedException("file") })
        assertEquals(Access.UNAVAILABLE, DownloadStore.probe { throw IOException() })
        assertEquals(Access.MISSING, DownloadStore.probe { throw FileNotFoundException() })
        assertEquals(Access.MISSING, DownloadStore.probe { throw NoSuchFileException("file") })
    }
}
