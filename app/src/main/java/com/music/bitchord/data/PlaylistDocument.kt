package com.music.bitchord.data

import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Subscribe before init returns, so drop(1) always skips the loaded snapshot.
 * Later values resume on the store's IO dispatcher. StateFlow keeps only the
 * latest pending revision while the previous document is being encoded.
 */
internal fun <T> CoroutineScope.persistPlaylistChanges(
    playlists: StateFlow<List<T>>,
    persist: (List<T>) -> Unit,
) = launch(start = CoroutineStart.UNDISPATCHED) {
    playlists.drop(1).collect { persist(it) }
}

/**
 * At startup salvage readable rows from the device's own file. A restore
 * replaces the entire collection, so refuse it if any rows would be lost.
 */
internal fun <P> parsePlaylistDocument(
    raw: String,
    restoring: Boolean,
    songFrom: (JSONObject) -> Song?,
    playlist: (String, String, List<Song>) -> P,
): List<P>? {
    val array = try {
        val input = JSONTokener(raw)
        val value = input.nextValue() as? JSONArray ?: return null
        if (restoring && input.nextClean() != '\u0000') return null
        value
    } catch (_: JSONException) {
        return null
    }
    val result = ArrayList<P>(array.length())
    val ids = HashSet<String>()
    for (i in 0 until array.length()) {
        val row = array.optJSONObject(i)
        val id = row?.opt("id") as? String
        if (row == null || id.isNullOrBlank()) {
            if (restoring) return null
            continue
        }
        val title = row.opt("title") as? String
        val tracks = row.optJSONArray("songs")
        if (restoring && (title == null || tracks == null || !ids.add(id))) return null
        val songs = ArrayList<Song>(tracks?.length() ?: 0)
        if (tracks != null) {
            for (j in 0 until tracks.length()) {
                val song = tracks.optJSONObject(j)?.let(songFrom)
                if (song != null) songs.add(song) else if (restoring) return null
            }
        }
        result.add(playlist(id, title.orEmpty(), songs))
    }
    return result
}
