package com.music.bitchord.widget

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import com.music.bitchord.R
import com.music.bitchord.download.DownloadProgress
import com.music.bitchord.download.DownloadSession

class DownloadsWidget : LiveWidget() {
    internal override val updates get() = feed

    companion object {
        internal val feed = WidgetFeed(
            DownloadsWidget::class.java, DownloadSession.state, intervalMs = 1_000L,
        ) { context, queue ->
            val active = queue.items.firstOrNull { it.progress is DownloadProgress.Running }
                ?: queue.items.firstOrNull { it.progress is DownloadProgress.Queued }
            val song = (active ?: queue.items.lastOrNull { it.progress is DownloadProgress.Failed }
                ?: queue.items.lastOrNull())?.song
            val failed = queue.failed
            val busy = active != null
            val percent = if (busy) (queue.fraction * 100).toInt().coerceIn(0, 99) else 100
            val heading = when {
                busy -> context.getString(R.string.downloads_progress, percent)
                queue.items.isEmpty() -> context.getString(R.string.downloads)
                failed > 0 -> context.resources.getQuantityString(R.plurals.downloads_failed_count, failed, failed)
                else -> context.getString(R.string.downloads_finished)
            }
            val counts = if (busy) context.counts(queue) else ""
            RemoteViews(context.packageName, R.layout.widget_downloads).apply {
                setTextViewText(R.id.queue_heading, heading)
                setTextViewText(R.id.queue_title, song?.title ?: context.getString(R.string.nothing_downloading))
                setTextViewText(R.id.queue_artist, song?.artist)
                setViewVisibility(R.id.queue_artist, if (song?.artist.isNullOrBlank()) View.GONE else View.VISIBLE)
                setTextViewText(R.id.queue_counts, counts)
                setViewVisibility(R.id.queue_counts, if (counts.isEmpty()) View.GONE else View.VISIBLE)
                setViewVisibility(R.id.queue_progress, if (busy) View.VISIBLE else View.GONE)
                setProgressBar(R.id.queue_progress, 100, percent, false)
                setOnClickPendingIntent(R.id.widget_root, WidgetLink.open(context, WidgetPage.DOWNLOADS))
            }
        }

        private fun Context.counts(queue: DownloadSession.State): String {
            fun count(id: Int, n: Int) = if (n > 0) resources.getQuantityString(id, n, n) else null
            return listOfNotNull(
                count(R.plurals.download_waiting_count, queue.items.count { it.progress is DownloadProgress.Queued }),
                count(R.plurals.download_done_count, queue.finished),
                count(R.plurals.download_failed_count, queue.failed),
            ).joinToString(" · ")
        }
    }
}
