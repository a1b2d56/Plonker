package com.music.bitchord.data

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.data.stats.Backup
import com.music.bitchord.recognition.RecognitionHistoryEntry
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** What a backup file carries beyond settings and listening, and how an older one reads. */
class BackupContentsTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun `an identified song survives the trip, apart from its row id`() {
        val entry = RecognitionHistoryEntry(
            id = 42,
            trackKey = "shazam:5551234",
            title = "Paranoid Android",
            artist = "Radiohead",
            album = "OK Computer",
            artworkUrl = "https://img/high.jpg",
            videoId = "fHiGbolFFGw",
            browseId = null,
            recognizedAt = 1_700_000_000_000L,
        )
        assertEquals(entry.copy(id = 0), Backup.Recognised.of(entry).entry())
    }

    @Test
    fun `playlists and identified songs come back out of the file as they went in`() {
        val playlists = listOf(
            LocalPlaylist(
                "sp_local_1",
                "Road trip",
                listOf(Song(videoId = "a", title = "A", artist = "B", thumbnailUrl = null)),
            ),
        )
        val offline = listOf(
            OfflinePlaylist(
                OfflinePlaylists.LIKED_ID,
                "Liked",
                listOf(
                    Song(
                        videoId = "content://media/1",
                        title = "T",
                        artist = "U",
                        thumbnailUrl = null,
                        localUri = "content://media/1",
                    ),
                ),
            ),
        )
        val file = Backup.BackupFile(
            localPlaylists = LocalPlaylistStore.encode(playlists),
            offlinePlaylists = OfflinePlaylists.encode(offline),
            recognised = listOf(Backup.Recognised(trackKey = "name:t|u", title = "T", artist = "U", recognizedAt = 5)),
        )
        val read = Backup.decode(json.encodeToString(Backup.BackupFile.serializer(), file))
        assertEquals(playlists, LocalPlaylistStore.parse(read.localPlaylists!!, restoring = true))
        assertEquals(offline, OfflinePlaylists.parse(read.offlinePlaylists!!, restoring = true))
        assertEquals(file.recognised, read.recognised)
    }

    @Test
    fun `a backup from before playlists were carried has nothing to say about them`() {
        val old = """{"app":"bitchord","version":1,"versionName":"1.9.0","settings":{},"listening":[]}"""
        val read = Backup.decode(old)
        // Null, not empty: an import leaves this device's playlists alone.
        assertNull(read.localPlaylists)
        assertNull(read.offlinePlaylists)
        assertNull(read.recognised)
    }

    @Test
    fun unrelatedOrIncompleteFilesCannotResetSettingsOrHistory() {
        val fields = json.encodeToJsonElement(Backup.BackupFile.serializer(), Backup.BackupFile()).jsonObject
        for (missing in listOf("app", "version", "settings", "listening")) {
            val text = JsonObject(fields - missing).toString()
            assertThrows(IllegalArgumentException::class.java) { Backup.decode(text) }
        }
        assertThrows(IllegalArgumentException::class.java) { Backup.decode("{}") }
        assertThrows(IllegalArgumentException::class.java) { Backup.decode("""{"other":"document"}""") }
    }

    @Test
    fun backupIdentityAndSchemaAreCheckedBeforeRestore() {
        for (invalid in listOf(
            Backup.BackupFile(app = "another app"),
            Backup.BackupFile(version = 0),
            Backup.BackupFile(version = 2),
        )) {
            val text = json.encodeToString(Backup.BackupFile.serializer(), invalid)
            assertThrows(IllegalArgumentException::class.java) { Backup.decode(text) }
        }
        // Even an encoder omitting optional defaults must write the core fields.
        val empty = Backup.BackupFile()
        assertEquals(empty, Backup.decode(Json.encodeToString(Backup.BackupFile.serializer(), empty)))
    }
}
