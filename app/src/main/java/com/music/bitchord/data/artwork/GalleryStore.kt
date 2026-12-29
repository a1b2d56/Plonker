package com.music.bitchord.data.artwork

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import com.music.bitchord.download.DownloadStore
import java.io.OutputStream
import java.util.Locale

/** Gallery entries stay pending until the complete file has been written and closed. */
internal object GalleryStore {
    fun shareName(prefix: String, label: String, extension: String): String {
        val stem = DownloadStore.sanitise("$prefix-$label").lowercase(Locale.ROOT).replace(' ', '-')
        return DownloadStore.limitBytes(stem, 200).trim('-', '.').ifEmpty { "plonker" } + ".$extension"
    }

    fun save(context: Context, name: String, mime: String, write: (OutputStream) -> Boolean) {
        val video = mime.startsWith("video/")
        val collection = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val directory = if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$directory/Plonker")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(collection, values) ?: error("Could not create gallery item")
        writeAndPublish(
            open = { resolver.openOutputStream(uri) },
            write = write,
            publish = {
                val ready = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, ready, null, null) == 1
            },
            discard = { resolver.delete(uri, null, null) },
        )
    }

    internal fun writeAndPublish(
        open: () -> OutputStream?,
        write: (OutputStream) -> Boolean,
        publish: () -> Boolean,
        discard: () -> Unit,
    ) {
        var published = false
        try {
            check(open()?.use(write) == true) { "Incomplete gallery write" }
            published = publish()
            check(published) { "Could not publish gallery item" }
        } finally {
            if (!published) runCatching(discard)
        }
    }
}
