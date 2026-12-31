package com.music.bitchord.ui.navigation

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.music.bitchord.R
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.data.spotify.PlaylistFile
import com.music.bitchord.data.spotify.PlaylistFormat
import com.music.bitchord.data.spotify.parsePlaylistFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

internal val PLAYLIST_MIME_TYPES = arrayOf(
    "audio/x-mpegurl", "audio/mpegurl", "application/x-mpegurl", "application/vnd.apple.mpegurl",
    "text/csv", "application/csv", "text/comma-separated-values", "text/tab-separated-values",
    "application/vnd.ms-excel", "text/plain", "application/octet-stream",
)

private const val MAX_PLAYLIST_BYTES = 4 * 1024 * 1024

// Document providers can disappear, deny access or fail partway through a transfer.
internal inline fun <T> playlistFileOperation(block: () -> T): T? = try {
    block()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

internal suspend fun readPlaylistFile(context: Context, uri: Uri): PlaylistFile? = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val name = playlistFileOperation {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }
    playlistFileOperation {
        val text = resolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = input.read(buffer)
                if (read < 0) break
                if (read == 0 || out.size() + read > MAX_PLAYLIST_BYTES) return@withContext null
                out.write(buffer, 0, read)
            }
            out.toString("UTF-8")
        } ?: return@withContext null
        parsePlaylistFile(text, name, context.getString(R.string.m3u_import_default_title))
    }
}

internal fun LocalPlaylist.fileName(format: PlaylistFormat): String {
    val stem = title.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").trim().take(80).ifEmpty { "playlist" }
    return "$stem.${format.extension}"
}

internal suspend fun savePlaylistFile(context: Context, uri: Uri, playlist: LocalPlaylist, format: PlaylistFormat) =
    withContext(Dispatchers.IO) {
        playlistFileOperation {
            val text = format.encode(playlist)
            context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use { it.write(text) }
        } != null
    }

internal suspend fun sharePlaylistFile(context: Context, playlist: LocalPlaylist, format: PlaylistFormat): Boolean {
    val uri = withContext(Dispatchers.IO) {
        playlistFileOperation {
            // A second export must never change a file already shared with another app.
            val folder = File(context.cacheDir, "shared/playlists").apply { mkdirs() }
            val file = File.createTempFile("playlist-", ".${format.extension}", folder)
            file.writeText(format.encode(playlist))
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file, playlist.fileName(format))
        }
    } ?: return false
    val send = Intent(Intent.ACTION_SEND).apply {
        type = format.mime
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TITLE, playlist.title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return playlistFileOperation { context.startActivity(Intent.createChooser(send, playlist.title)) } != null
}
