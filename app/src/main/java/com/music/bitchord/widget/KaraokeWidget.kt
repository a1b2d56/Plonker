package com.music.bitchord.widget

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.LyricLine
import java.text.BreakIterator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.roundToInt

/** Use the provider's syllables when present, otherwise interpolate over the timestamped line. */
internal fun karaokeProgress(line: LyricLine, positionMs: Long, nextMs: Long): Int {
    val end = line.sungUntilMs ?: nextMs
    val length = line.text.length
    return when {
        line.isWordSynced -> line.revealedChars(positionMs).toInt().coerceIn(0, length)
        end <= line.timeMs -> length
        else -> (((positionMs - line.timeMs).toDouble() / (end - line.timeMs)).coerceIn(0.0, 1.0) * length).toInt()
    }
}

internal data class KaraokePage(val current: String, val lit: Int, val following: String?)

/** Page starts are offsets in the original string. Seeks work in both directions. */
internal fun karaokePage(text: String, sung: Int, starts: IntArray): KaraokePage {
    val cursor = sung.coerceIn(0, text.length)
    val index = starts.indexOfLast { it <= cursor }.coerceAtLeast(0)
    val start = starts[index]
    val end = starts.getOrNull(index + 1) ?: text.length
    val current = text.substring(start, end).trimEnd()
    val lit = (cursor - start).coerceIn(0, current.length)
    val boundary = if (lit == 0 || lit == current.length) lit else {
        val breaks = BreakIterator.getCharacterInstance()
        breaks.setText(current)
        if (breaks.isBoundary(lit)) lit else breaks.preceding(lit).coerceAtLeast(0)
    }
    val following = if (end < text.length) {
        text.substring(end, starts.getOrNull(index + 2) ?: text.length).trim()
    } else null
    return KaraokePage(current, boundary, following)
}

private data class KaraokeFrame(val lyrics: WidgetLyricFrame, val sung: Int)

/** Measure with the same typeface and padding as widget_lyrics. Reuse line breaks across ticks. */
private class KaraokePages {
    private val widths = listOf(180, 250, 320, 400)
    private var lastText: String? = null
    private var lastSize = 0f
    private var lastDensity = 0f
    private var starts = emptyMap<SizeF, IntArray>()

    @Synchronized
    fun forLine(context: Context, text: String): Map<SizeF, IntArray> {
        val metrics = context.resources.displayMetrics
        val size = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 17f, metrics)
        if (text == lastText && size == lastSize && lastDensity == metrics.density) return starts
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            typeface = context.resources.getFont(R.font.sf_pro_display_semibold)
        }
        starts = widths.associate { width ->
            val px = ((width - 36) * metrics.density).roundToInt().coerceAtLeast(1)
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, px)
                .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
                .setIncludePad(false)
                .build()
            val offsets = (0 until layout.lineCount step 2).map { layout.getLineStart(it) }
            SizeF(width.toFloat(), 110f) to offsets.toIntArray()
        }
        lastText = text
        lastSize = size
        lastDensity = metrics.density
        return starts
    }
}

class KaraokeWidget : LiveWidget() {
    internal override val updates get() = feed

    companion object {
        private val state = MutableStateFlow<KaraokeFrame?>(null)
        private val pages = KaraokePages()
        internal val listening: Boolean get() = state.subscriptionCount.value > 0

        internal fun show(frame: WidgetLyricFrame?, lines: List<LyricLine>?, positionMs: Long, durationMs: Long) {
            state.value = frame?.let {
                val line = lines?.getOrNull(it.lineIndex)
                val sung = if (line == null || line.isGap) 0 else {
                    karaokeProgress(line, positionMs, lines.getOrNull(it.lineIndex + 1)?.timeMs ?: durationMs)
                }
                KaraokeFrame(it, sung)
            }
        }

        internal val feed: WidgetFeed<*> = WidgetFeed(KaraokeWidget::class.java, state, intervalMs = 200) { context, value ->
            val frame = value?.lyrics
            val text = frame?.current
            if (text == null || text == "♪") {
                lyricsViews(context, frame)
            } else {
                // The launcher selects the closest fitting width on resize or rotation.
                RemoteViews(pages.forLine(context, text).mapValues { (_, offsets) ->
                    val page = karaokePage(text, value.sung, offsets)
                    val current = SpannableString(page.current)
                    if (page.lit > 0) {
                        current.setSpan(ForegroundColorSpan(Color.WHITE), 0, page.lit, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    lyricsViews(context, frame, current, page.following ?: frame.next).apply {
                        setTextColor(R.id.lyric_current, 0x88FFFFFF.toInt())
                    }
                })
            }
        }
    }
}
