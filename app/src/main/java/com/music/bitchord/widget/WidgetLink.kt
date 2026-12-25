package com.music.bitchord.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.music.bitchord.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class WidgetPage { DOWNLOADS }

/** A single-use destination for both cold launches and MainActivity.onNewIntent. */
internal object WidgetLink {
    private const val EXTRA_PAGE = "com.music.bitchord.widget.PAGE"
    private val request = MutableStateFlow<WidgetPage?>(null)
    val pending = request.asStateFlow()

    fun open(context: Context, page: WidgetPage): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_PAGE, page.name)
        return PendingIntent.getActivity(
            context, 3100 + page.ordinal, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun consume(intent: Intent?) {
        val page = intent?.getStringExtra(EXTRA_PAGE) ?: return
        intent.removeExtra(EXTRA_PAGE)
        request.value = WidgetPage.entries.firstOrNull { it.name == page }
    }

    fun handled(page: WidgetPage) {
        request.compareAndSet(page, null)
    }
}
