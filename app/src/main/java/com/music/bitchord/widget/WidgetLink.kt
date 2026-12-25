package com.music.bitchord.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.music.bitchord.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class WidgetPage { DOWNLOADS, LIBRARY, LIKED, HISTORY, PLAYLIST, SAVED, LOCAL }

internal data class WidgetRequest(val page: WidgetPage, val playlistId: String?)

/** A single-use destination for both cold launches and MainActivity.onNewIntent. */
internal object WidgetLink {
    private const val EXTRA_PAGE = "com.music.bitchord.widget.PAGE"
    private const val EXTRA_PLAYLIST = "com.music.bitchord.widget.PLAYLIST"
    private val request = MutableStateFlow<WidgetRequest?>(null)
    val pending = request.asStateFlow()

    fun open(context: Context, page: WidgetPage, playlistId: String? = null, slot: Int = 0): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_PAGE, page.name)
            .putExtra(EXTRA_PLAYLIST, playlistId)
        // Each playlist tile needs a distinct identity even though they all open the same activity.
        val code = if (page == WidgetPage.PLAYLIST) 3200 + slot else 3100 + page.ordinal
        return PendingIntent.getActivity(
            context, code, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun consume(intent: Intent?) {
        val page = intent?.getStringExtra(EXTRA_PAGE) ?: return
        val playlistId = intent.getStringExtra(EXTRA_PLAYLIST)
        intent.removeExtra(EXTRA_PAGE)
        intent.removeExtra(EXTRA_PLAYLIST)
        val destination = WidgetPage.entries.firstOrNull { it.name == page } ?: return
        request.value = WidgetRequest(destination, playlistId)
    }

    fun handled(target: WidgetRequest) {
        request.compareAndSet(target, null)
    }
}
