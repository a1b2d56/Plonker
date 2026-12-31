package com.music.bitchord.ui.navigation

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.R
import com.music.bitchord.data.PlaylistMatcher
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.data.spotify.PlaylistFile
import com.music.bitchord.data.spotify.PlaylistFormat
import com.music.bitchord.ui.components.AlertAction
import com.music.bitchord.ui.components.AlertRule
import com.music.bitchord.ui.components.AlertScaffold
import com.music.bitchord.ui.components.IosModalContainer
import com.music.bitchord.ui.components.LocalAlertDismiss
import com.music.bitchord.ui.components.PillSegmentedControl
import kotlinx.coroutines.launch

@Composable
internal fun PlaylistImportHost(
    uri: Uri?,
    offline: Boolean,
    onDismiss: () -> Unit,
    onNotice: (String) -> Unit,
    onImported: (LocalPlaylist) -> Unit,
) {
    val context = LocalContext.current
    var pending by remember(uri) { mutableStateOf<PlaylistFile?>(null) }
    var matching by remember(uri) { mutableStateOf(false) }
    var completed by remember(uri) { mutableIntStateOf(0) }

    fun finish(file: PlaylistFile, matches: List<Song?> = emptyList()) {
        val songs = file.songs(matches)
        onDismiss()
        if (songs.isEmpty()) {
            onNotice(context.getString(R.string.spotify_import_none))
            return
        }
        val playlist = LocalPlaylistStore.savePlaylist(file.title, songs)
        onNotice(
            if (songs.size < file.total) context.getString(R.string.playlist_import_count, songs.size, file.total)
            else context.getString(R.string.m3u_import_done, playlist.title, songs.size),
        )
        onImported(playlist)
    }

    LaunchedEffect(uri) {
        if (uri == null) return@LaunchedEffect
        val file = readPlaylistFile(context, uri)
        when {
            file == null -> {
                onDismiss()
                onNotice(context.getString(R.string.m3u_import_failed))
            }
            file.searches.isEmpty() -> finish(file)
            else -> pending = file
        }
    }

    // Closing the dialog or switching to offline mode cancels the whole lookup before saving.
    LaunchedEffect(uri, matching, offline) {
        val file = pending ?: return@LaunchedEffect
        if (offline) matching = false
        if (!matching) return@LaunchedEffect
        completed = 0
        val matches = PlaylistMatcher.matchAll(file.searches) { done, _ -> completed = done }
        finish(file, matches)
    }

    IosModalContainer(item = pending, onDismiss = onDismiss) { file ->
        AlertScaffold(onDismiss = onDismiss) {
            val dismiss = LocalAlertDismiss.current ?: onDismiss
            PlaylistDialogTitle(
                if (matching) stringResource(R.string.spotify_import_matching, completed, file.searches.size)
                else file.title,
            )
            if (!matching) {
                AlertRule()
                AlertAction(
                    label = stringResource(if (offline) R.string.offline_mode else R.string.playlist_match_youtube),
                    enabled = !offline,
                    emphasised = !offline,
                    onClick = { matching = true },
                )
                if (file.linkedCount > 0) {
                    AlertRule()
                    AlertAction(
                        label = stringResource(R.string.playlist_import_linked, file.linkedCount),
                        onClick = { finish(file) },
                    )
                }
            }
            AlertRule()
            AlertAction(label = stringResource(R.string.cancel), onClick = dismiss)
        }
    }
}

@Composable
internal fun PlaylistExportHost(playlist: LocalPlaylist?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // The document picker may recreate the activity. Keep only the id and format in saved state.
    var savingId by rememberSaveable { mutableStateOf<String?>(null) }
    var savingFormat by rememberSaveable { mutableStateOf(PlaylistFormat.M3U) }
    fun notifyResult(success: Boolean) {
        Toast.makeText(context, if (success) R.string.saved else R.string.m3u_export_failed, Toast.LENGTH_SHORT).show()
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val current = savingId?.let(LocalPlaylistStore::getPlaylist)
        val format = savingFormat
        savingId = null
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val uri = result.data?.data
        scope.launch {
            notifyResult(current != null && uri != null && savePlaylistFile(context, uri, current, format))
        }
    }

    IosModalContainer(item = playlist, onDismiss = onDismiss) { local ->
        var format by remember(local.id) { mutableStateOf(PlaylistFormat.M3U) }
        AlertScaffold(onDismiss = onDismiss) {
            val dismiss = LocalAlertDismiss.current ?: onDismiss
            PlaylistDialogTitle(stringResource(R.string.export_playlist))
            PillSegmentedControl(
                options = PlaylistFormat.entries.map { it.name },
                selectedIndex = format.ordinal,
                onSelect = { format = PlaylistFormat.entries[it] },
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            )
            AlertRule()
            AlertAction(label = stringResource(R.string.save), emphasised = true, onClick = {
                val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = format.mime
                    putExtra(Intent.EXTRA_TITLE, local.fileName(format))
                }
                savingId = local.id
                savingFormat = format
                if (playlistFileOperation { save.launch(intent) } == null) {
                    savingId = null
                    notifyResult(false)
                }
                dismiss()
            })
            AlertRule()
            AlertAction(label = stringResource(R.string.share), onClick = {
                val selected = format
                scope.launch {
                    if (!sharePlaylistFile(context, local, selected)) notifyResult(false)
                }
                dismiss()
            })
            AlertRule()
            AlertAction(label = stringResource(R.string.cancel), onClick = dismiss)
        }
    }
}

@Composable
private fun PlaylistDialogTitle(text: String) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 19.dp),
        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
    )
}
