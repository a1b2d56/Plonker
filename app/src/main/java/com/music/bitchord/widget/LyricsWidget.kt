package com.music.bitchord.widget

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.LyricLine
import kotlinx.coroutines.flow.MutableStateFlow

internal data class WidgetLyricFrame(
    val title: String,
    val artist: String,
    val current: String? = null,
    val next: String? = null,
    val status: Int? = null,
    val lineIndex: Int = -1,
)

/** Keep a gap between verses, and never mistake an untimed document for its last line. */
internal fun widgetLyricFrame(
    title: String, artist: String, lines: List<LyricLine>?, positionMs: Long, enabled: Boolean, loading: Boolean,
): WidgetLyricFrame {
    val fallback = WidgetLyricFrame(title, artist)
    if (!enabled) return fallback.copy(status = R.string.widget_lyrics_off)
    if (lines.isNullOrEmpty() || lines.none { it.isTimed && !it.isGap }) {
        return fallback.copy(
            status = if (loading) R.string.widget_lyrics_loading else R.string.widget_lyrics_none,
        )
    }
    val index = lines.indexOfLast { it.timeMs <= positionMs }
    val current = lines.getOrNull(index)?.text?.takeIf { it.isNotBlank() }
    val next = (index + 1 until lines.size).firstNotNullOfOrNull { lines[it].text.takeIf(String::isNotBlank) }
    return fallback.copy(current = current ?: "♪", next = next, lineIndex = index)
}

internal fun lyricsViews(
    context: Context,
    frame: WidgetLyricFrame?,
    current: CharSequence? = frame?.current,
    next: String? = frame?.next,
) = RemoteViews(context.packageName, R.layout.widget_lyrics).apply {
    val heading = when {
        frame == null -> context.getString(R.string.lyrics)
        frame.artist.isBlank() -> frame.title
        else -> context.getString(R.string.widget_track_credit, frame.title, frame.artist)
    }
    setTextViewText(R.id.lyric_heading, heading)
    setTextViewText(R.id.lyric_current, current ?: context.getString(frame?.status ?: R.string.widget_nothing_played))
    setTextViewText(R.id.lyric_next, next)
    setViewVisibility(R.id.lyric_next, if (next == null) View.GONE else View.VISIBLE)
    setOnClickPendingIntent(R.id.widget_root, MediaWidget.openPlayer(context))
}

class LyricsWidget : LiveWidget() {
    internal override val updates get() = feed

    companion object {
        private val state = MutableStateFlow<WidgetLyricFrame?>(null)
        internal fun show(
            frame: WidgetLyricFrame?,
            lines: List<LyricLine>? = null,
            positionMs: Long = 0,
            durationMs: Long = 0,
        ) {
            state.value = frame
            KaraokeWidget.show(frame, lines, positionMs, durationMs)
        }

        internal val feed = WidgetFeed(LyricsWidget::class.java, state) { context, frame ->
            lyricsViews(context, frame)
        }
    }
}
