package com.music.bitchord.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.media3.common.Player
import com.music.bitchord.MainActivity
import com.music.bitchord.R
import com.music.bitchord.playback.PlayerDeepLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/** Launcher dimensions in dp. Only Classic moves its transport in response to height. */
internal data class MediaWidgetLayout(val width: Int, val height: Int) {
    val wide = width >= MediaWidget.WIDE_LAYOUT_MIN_DP
    // Three rows give the artwork room for a second line above the transport.
    val stackedArtist = height >= 180 && height >= width
    val classicWide = wide && !stackedArtist
    val bandHeightRes: Int
        get() = when {
            classicWide -> R.dimen.widget_band_wide
            stackedArtist -> R.dimen.widget_band_tall
            else -> R.dimen.widget_band_compact
        }
}

/**
 * The home-screen widget: the cover of what's playing, with a transport across
 * the foot of it.
 *
 * Two providers, [MediaWidgetSquare] and [MediaWidgetWide], so the picker offers
 * a square one and a full-width one — but they are the same widget, and both can
 * be resized across the whole range. What they differ in is the size they arrive
 * at. [MediaWidgetLayout] uses both measured dimensions to place the title
 * beside the transport on wide widgets and above it on square or tall ones.
 *
 * Everything visual except the transport itself is one bitmap, drawn by
 * [MediaWidgetArt] — see there for why the blur has to work that way.
 */
abstract class MediaWidget : AppWidgetProvider() {

    /**
     * The width to assume when the host hasn't said. Launchers are supposed to
     * put a size in the options bundle before the first update and most do, but
     * not all, and a widget that guessed wrong renders its artwork at the wrong
     * aspect ratio until something moves it. This provider's own target size is
     * the best available guess.
     */
    protected abstract val fallbackWidthDp: Int

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        renderAsync(context, ids)
    }

    /** Fires on every resize, which is a re-render: the bitmap is size-specific. */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        newOptions: Bundle?,
    ) {
        renderAsync(context, intArrayOf(id))
    }

    /** A widget that has been dragged off the home screen has no last cover or style. */
    override fun onDeleted(context: Context, ids: IntArray) {
        for (id in ids) {
            lastArt.remove(id)
            lastDisc.remove(id)
            progressWidgets.remove(id)
            WidgetStyleStore.remove(context, id)
        }
    }

    override fun onDisabled(context: Context) {
        MediaWidgetArt.clear()
        lastArt.clear()
        lastDisc.clear()
    }

    /**
     * Renders off the broadcast thread, holding the broadcast open while it runs.
     *
     * [goAsync] is what makes that legal — artwork may have to come off disk or
     * out of the network, and returning from `onUpdate` first would let the
     * process be killed mid-render. The deadline is well inside the window a
     * broadcast gets; past it the widget keeps whatever it last drew, which is
     * a better outcome than an ANR.
     */
    private fun renderAsync(context: Context, ids: IntArray) {
        val pending = goAsync()
        val app = context.applicationContext
        val fallback = fallbackWidthDp
        scope.launch {
            try {
                render(app, ids, fallback, SystemClock.elapsedRealtime() + BROADCAST_BUDGET_MS)
            } finally {
                runCatching { pending.finish() }
            }
        }
    }

    companion object {

        /**
         * The measured width at which the track is worth setting beside the
         * transport rather than above it.
         *
         * The wide layout spends 158dp on chrome — 14dp of leading padding, three
         * 44dp buttons, 4dp trailing, 8dp between text and buttons — so below
         * roughly 230dp the title is a stub, and the compact layout, which gives
         * that width back to the title by putting it on its own line, reads
         * better.
         *
         * Set at the midpoint between a three-cell span (180dp) and a four-cell
         * one (250dp) rather than at either end. Cells are not really 70dp on
         * every launcher, and the midpoint is the value that tolerates the most
         * variance in both directions before a four-cell widget falls to compact
         * or a three-cell one is promoted to a layout it has no room for.
         */
        const val WIDE_LAYOUT_MIN_DP = 215

        private val progressWidgets = ConcurrentHashMap.newKeySet<Int>()

        /** Reuse the service's playback sample. No new timer, disk write or bitmap parcel. */
        internal fun updateProgress(context: Context, player: Player) {
            if (progressWidgets.isEmpty()) return
            val mediaId = player.currentMediaItem?.mediaId ?: return
            val snapshot = MediaWidgetSnapshot.advance(mediaId, player.currentPosition, player.duration) ?: return
            val app = context.applicationContext
            scope.launch {
                if (app.getSystemService(PowerManager::class.java)?.isInteractive == false) return@launch
                val ids = progressWidgets.toTypedArray().toIntArray()
                if (ids.isEmpty() || MediaWidgetSnapshot.load(app) !== snapshot) return@launch
                val delta = RemoteViews(app.packageName, R.layout.widget_media_up_next)
                delta.bindProgress(snapshot.progress)
                runCatching { AppWidgetManager.getInstance(app).partiallyUpdateAppWidget(ids, delta) }
            }
        }

        private fun RemoteViews.bindProgress(progress: Int?) {
            setViewVisibility(R.id.widget_progress, if (progress == null) View.INVISIBLE else View.VISIBLE)
            setProgressBar(R.id.widget_progress, MediaWidgetSnapshot.PROGRESS_MAX, progress ?: 0, false)
        }

        /**
         * Redraws every placed widget of any kind, the 4×1 included.
         *
         * Called by
         * [PlaybackService][com.music.bitchord.playback.PlaybackService] whenever
         * what the widget shows has changed — which is on every play, pause and
         * track change, so it does nothing on the calling thread beyond handing
         * off. Even asking the system which widgets exist is a binder round trip,
         * and that thread is the one ExoPlayer runs on.
         */
        fun refresh(context: Context) {
            val app = context.applicationContext
            MediaWidgetPill.refresh(app)
            scope.launch {
                val manager = runCatching { AppWidgetManager.getInstance(app) }.getOrNull() ?: return@launch
                for ((provider, fallbackWidthDp) in PROVIDERS) {
                    val ids = runCatching {
                        manager.getAppWidgetIds(ComponentName(app, provider))
                    }.getOrNull()
                    if (ids == null || ids.isEmpty()) continue
                    // No deadline: nothing is being held open here. This is the
                    // hot path — it runs on every track change, play and pause —
                    // so it is also the one where starving the second widget of
                    // its render would be noticed most.
                    render(app, ids, fallbackWidthDp, deadline = null)
                }
            }
        }

        /**
         * Redraws [ids], each within its own [RENDER_TIMEOUT_MS].
         *
         * Per widget rather than across all of them, because these renders are
         * mostly network waits and one slow cover used to spend the whole budget
         * — leaving every widget after it in the list unrendered. [deadline], for
         * the [goAsync] path only, caps the total: the broadcast has a window it
         * must finish inside, and a per-widget timeout can outrun it.
         */
        private suspend fun render(
            context: Context,
            ids: IntArray,
            fallbackWidthDp: Int,
            deadline: Long?,
        ) {
            val manager = runCatching { AppWidgetManager.getInstance(context) }.getOrNull() ?: return
            for (id in ids) {
                val budget = when (deadline) {
                    null -> RENDER_TIMEOUT_MS
                    else -> minOf(RENDER_TIMEOUT_MS, deadline - SystemClock.elapsedRealtime())
                }
                // Out of time. The widgets left keep what they are already
                // showing, which is the same thing they would keep if their
                // render had timed out.
                if (budget <= 0L) return
                // Another widget's artwork may have taken several seconds.
                val snapshot = MediaWidgetSnapshot.load(context)
                val key = snapshot.artworkUrl ?: KEY_NO_ARTWORK
                withTimeoutOrNull(budget) { render(context, manager, id, snapshot, key, fallbackWidthDp) }
            }
        }

        private suspend fun render(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
            snapshot: MediaWidgetSnapshot,
            key: String,
            fallbackWidthDp: Int,
        ) {
            val size = measure(context, manager, id, fallbackWidthDp)
            val style = WidgetStyleStore.get(context, id)
            if (style == WidgetStyle.UP_NEXT) progressWidgets.add(id) else progressWidgets.remove(id)
            // A newer song, button press or style change may have finished rendering first.
            fun currentSnapshot(): MediaWidgetSnapshot? = MediaWidgetSnapshot.load(context).takeIf {
                it.artworkUrl == snapshot.artworkUrl && WidgetStyleStore.get(context, id) == style &&
                    dimensionsDp(context, manager, id, fallbackWidthDp) == size.dimensions
            }
            if (style == WidgetStyle.CLASSIC) {
                val cached = MediaWidgetArt.peek(key, size.widthPx, size.heightPx, size.bandPx)
                if (cached == null) {
                    manager.push(id, buildViews(context, snapshot, size.dimensions, style, lastArt[id], null))
                }
                val art = cached ?: MediaWidgetArt.render(
                    context = context,
                    artworkUrl = snapshot.artworkUrl,
                    widthPx = size.widthPx,
                    heightPx = size.heightPx,
                    bandPx = size.bandPx,
                    key = key,
                    cornerRadiusPx = size.cornerRadiusPx,
                )
                val current = currentSnapshot() ?: return
                lastArt[id] = art
                manager.push(id, buildViews(context, current, size.dimensions, style, art, null))
            } else {
                val discPx = (minOf(size.widthPx, size.heightPx) * 0.52f).roundToInt().coerceAtLeast(1)
                val showDisc = style != WidgetStyle.UP_NEXT || size.dimensions.wide
                val cachedBg = MediaWidgetArt.peekPill(key, size.widthPx, size.heightPx, size.cornerRadiusPx)
                val cachedDisc = if (showDisc) MediaWidgetArt.peekCircle(key, discPx) else null
                if (cachedBg == null || (showDisc && cachedDisc == null)) {
                    manager.push(id, buildViews(context, snapshot, size.dimensions, style, lastArt[id], lastDisc[id]))
                }
                val art = cachedBg ?: MediaWidgetArt.pill(
                    context = context,
                    artworkUrl = snapshot.artworkUrl,
                    widthPx = size.widthPx,
                    heightPx = size.heightPx,
                    key = key,
                    cornerRadiusPx = size.cornerRadiusPx,
                )
                val disc = if (!showDisc) null else cachedDisc ?: MediaWidgetArt.circle(
                    context = context,
                    artworkUrl = snapshot.artworkUrl,
                    sizePx = discPx,
                    key = key,
                )
                val current = currentSnapshot() ?: return
                lastArt[id] = art
                if (disc == null) lastDisc.remove(id) else lastDisc[id] = disc
                manager.push(id, buildViews(context, current, size.dimensions, style, art, disc))
            }
        }

        // ---- views ----

        internal fun buildViews(
            context: Context,
            snapshot: MediaWidgetSnapshot,
            dimensions: MediaWidgetLayout,
            style: WidgetStyle,
            art: Bitmap?,
            disc: Bitmap?,
            preview: Boolean = false,
        ): RemoteViews {
            val wide = dimensions.wide
            val layout = when (style) {
                WidgetStyle.CLASSIC -> if (dimensions.classicWide) R.layout.widget_media_wide else R.layout.widget_media_compact
                WidgetStyle.TURNTABLE -> R.layout.widget_media_turntable
                WidgetStyle.CONTROLS -> R.layout.widget_media_controls
                WidgetStyle.UP_NEXT -> R.layout.widget_media_up_next
            }
            val upNext = style == WidgetStyle.UP_NEXT
            val extraControls = style == WidgetStyle.CONTROLS || (upNext && wide)
            val views = RemoteViews(context.packageName, layout)
            art?.let { views.setImageViewBitmap(R.id.widget_art, it) }
            if (style != WidgetStyle.CLASSIC && (!upNext || wide)) {
                if (disc != null) {
                    views.setImageViewBitmap(R.id.widget_disc, disc)
                } else {
                    views.setImageViewResource(R.id.widget_disc, R.drawable.widget_preview_art)
                }
            }

            views.setTextViewText(
                R.id.widget_title,
                if (snapshot.hasTrack) {
                    snapshot.title
                } else {
                    context.getString(R.string.widget_nothing_played)
                },
            )
            if (style == WidgetStyle.CLASSIC || style == WidgetStyle.CONTROLS || upNext) {
                val showArtist = style != WidgetStyle.CLASSIC || wide || dimensions.stackedArtist
                views.setTextViewText(R.id.widget_artist, snapshot.artist)
                views.setViewVisibility(
                    R.id.widget_artist,
                    if (showArtist && snapshot.artist.isNotBlank()) View.VISIBLE else View.GONE,
                )
            }

            views.setImageViewResource(
                R.id.widget_toggle,
                if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
            )
            views.setContentDescription(
                R.id.widget_toggle,
                context.getString(
                    if (snapshot.isPlaying) R.string.widget_pause else R.string.widget_play,
                ),
            )

            if (upNext) {
                views.bindUpNext(context, snapshot, wide)
            }
            if (extraControls) {
                views.setViewVisibility(R.id.widget_like, if (snapshot.canLike) View.VISIBLE else View.GONE)
                views.setImageViewResource(
                    R.id.widget_like,
                    if (snapshot.isLiked) R.drawable.ic_heart_filled else R.drawable.ic_heart,
                )
                views.setContentDescription(
                    R.id.widget_like,
                    context.getString(if (snapshot.isLiked) R.string.remove_from_liked else R.string.like),
                )
                views.setInt(
                    R.id.widget_shuffle,
                    "setBackgroundResource",
                    if (snapshot.shuffleEnabled) R.drawable.widget_toggle_on else R.drawable.widget_transport_button,
                )
                views.setContentDescription(
                    R.id.widget_shuffle,
                    context.getString(if (snapshot.shuffleEnabled) R.string.shuffle_on else R.string.shuffle_off),
                )
            }

            // The entire preview card selects a style. Its buttons must never control playback.
            if (preview) return views
            val open = openPlayer(context)
            views.setOnClickPendingIntent(R.id.widget_root, open)
            if (upNext && snapshot.hasTrack) {
                views.setOnClickPendingIntent(
                    R.id.widget_repeat,
                    MediaWidgetActions.pendingIntent(context, MediaWidgetActions.ACTION_REPEAT),
                )
            }

            if (snapshot.hasTrack) {
                views.setImageAlpha(R.id.widget_toggle, ALPHA_ENABLED)
                views.setImageAlpha(
                    R.id.widget_previous,
                    if (snapshot.hasPrevious) ALPHA_ENABLED else ALPHA_DISABLED,
                )
                views.setImageAlpha(
                    R.id.widget_next,
                    if (snapshot.hasNext) ALPHA_ENABLED else ALPHA_DISABLED,
                )
                views.setOnClickPendingIntent(
                    R.id.widget_toggle,
                    MediaWidgetActions.pendingIntent(context, MediaWidgetActions.ACTION_TOGGLE),
                )
                views.setOnClickPendingIntent(
                    R.id.widget_previous,
                    MediaWidgetActions.pendingIntent(context, MediaWidgetActions.ACTION_PREVIOUS),
                )
                views.setOnClickPendingIntent(
                    R.id.widget_next,
                    MediaWidgetActions.pendingIntent(context, MediaWidgetActions.ACTION_NEXT),
                )
                if (extraControls) {
                    views.setImageAlpha(R.id.widget_like, ALPHA_ENABLED)
                    views.setImageAlpha(R.id.widget_shuffle, ALPHA_ENABLED)
                    views.setOnClickPendingIntent(
                        R.id.widget_like,
                        MediaWidgetActions.pendingIntent(context, MediaWidgetActions.ACTION_LIKE),
                    )
                    views.setOnClickPendingIntent(
                        R.id.widget_shuffle,
                        MediaWidgetActions.pendingIntent(context, MediaWidgetActions.ACTION_SHUFFLE),
                    )
                }
            } else {
                for (button in TRANSPORT) {
                    views.setImageAlpha(button, ALPHA_DISABLED)
                    views.setOnClickPendingIntent(button, open)
                }
                if (extraControls) {
                    views.setImageAlpha(R.id.widget_like, ALPHA_DISABLED)
                    views.setImageAlpha(R.id.widget_shuffle, ALPHA_DISABLED)
                    views.setOnClickPendingIntent(R.id.widget_like, open)
                    views.setOnClickPendingIntent(R.id.widget_shuffle, open)
                }
            }
            return views
        }

        private fun RemoteViews.bindUpNext(context: Context, snapshot: MediaWidgetSnapshot, wide: Boolean) {
            // On the smallest launcher grid give the title and transport the full width.
            setViewVisibility(R.id.widget_disc, if (wide) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.widget_shuffle, if (wide) View.VISIBLE else View.GONE)
            if (!wide) setViewVisibility(R.id.widget_like, View.GONE)
            setViewVisibility(R.id.widget_repeat, if (snapshot.hasTrack) View.VISIBLE else View.GONE)
            val mode = snapshot.repeatMode
            setImageViewResource(
                R.id.widget_repeat,
                if (mode == Player.REPEAT_MODE_ONE) R.drawable.ic_widget_repeat_one else R.drawable.ic_widget_repeat,
            )
            setInt(
                R.id.widget_repeat, "setBackgroundResource",
                if (mode == Player.REPEAT_MODE_OFF) R.drawable.widget_transport_button else R.drawable.widget_toggle_on,
            )
            val description = when (mode) {
                Player.REPEAT_MODE_ONE -> R.string.widget_repeat_one
                Player.REPEAT_MODE_ALL -> R.string.widget_repeat_all
                else -> R.string.widget_repeat_off
            }
            setContentDescription(R.id.widget_repeat, context.getString(description))
            bindProgress(snapshot.progress)
            val title = snapshot.nextTitle
            val label = when {
                !snapshot.hasTrack -> null
                title.isNullOrBlank() -> context.getString(R.string.widget_queue_end)
                wide && !snapshot.nextArtist.isNullOrBlank() -> context.getString(
                    R.string.widget_up_next_artist, title, snapshot.nextArtist,
                )
                else -> context.getString(R.string.widget_up_next, title)
            }
            setViewVisibility(R.id.widget_up_next, if (label == null) View.GONE else View.VISIBLE)
            setTextViewText(R.id.widget_up_next, label)
        }

        /**
         * `setImageAlpha` has no dedicated `RemoteViews` helper, but `ImageView`
         * marks it remotable, so it can be reached by name.
         */
        private fun RemoteViews.setImageAlpha(viewId: Int, alpha: Int) =
            setInt(viewId, "setImageAlpha", alpha)

        /**
         * Opens the app on the full player.
         *
         * No action and no launcher category on purpose. `MainActivity` is
         * `singleTask`, and an `ACTION_MAIN`/`CATEGORY_LAUNCHER` intent aimed at
         * the root of an existing task can be treated as a launcher tap and
         * satisfied by bringing the task forward — without `onNewIntent`, which
         * is the half of the relay that runs whenever the app was already alive.
         * An explicit component with no action always delivers.
         */
        internal fun openPlayer(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(PlayerDeepLink.EXTRA_OPEN_PLAYER, true)
            return PendingIntent.getActivity(
                context,
                REQUEST_OPEN_PLAYER,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        /**
         * A host that has gone away, or one that rejects the bitmap, is not worth
         * taking the process down for — and this runs from a broadcast, where an
         * escaping exception is a crash.
         */
        private fun AppWidgetManager.push(id: Int, views: RemoteViews) {
            runCatching { updateAppWidget(id, views) }
        }

        // ---- measuring ----

        private class WidgetSize(
            val dimensions: MediaWidgetLayout,
            val widthPx: Int,
            val heightPx: Int,
            val bandPx: Int,
            val cornerRadiusPx: Float,
        )

        /**
         * Launcher size in dp, shared by the picker and the bitmap renderer.
         *
         * The options bundle reports a range, not a size: the smallest the host
         * will make the widget in one orientation and the largest in the other.
         * Portrait wants min-width and max-height, landscape the reverse. Read
         * for the orientation in force now, so what is drawn matches what is on
         * screen — a widget rendered for the wrong orientation is stretched by
         * `fitXY`, and a vertical stretch is the one that shows, because it slides
         * the baked blur out of line with the band drawn over it.
         */
        internal fun dimensionsDp(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
            fallbackWidthDp: Int,
        ): MediaWidgetLayout {
            val options = runCatching { manager.getAppWidgetOptions(id) }.getOrNull()
            val landscape =
                context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val widthDp = options?.getInt(
                if (landscape) {
                    AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
                } else {
                    AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH
                },
            )?.takeIf { it > 0 } ?: fallbackWidthDp
            val heightDp = options?.getInt(
                if (landscape) {
                    AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
                } else {
                    AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT
                },
            )?.takeIf { it > 0 } ?: FALLBACK_HEIGHT_DP
            return MediaWidgetLayout(widthDp, heightDp)
        }

        private fun measure(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
            fallbackWidthDp: Int,
        ): WidgetSize {
            val dimensions = dimensionsDp(context, manager, id, fallbackWidthDp)
            val widthDp = dimensions.width
            val heightDp = dimensions.height
            val resources = context.resources
            val density = resources.displayMetrics.density
            val rawWidth = widthDp * density
            val rawHeight = heightDp * density
            // Every widget update parcels this bitmap to the host, which keeps it
            // for as long as the widget is on screen. Bounded so a tablet-sized
            // instance can't hand over something absurd; at phone sizes it never
            // binds.
            val longest = maxOf(rawWidth, rawHeight)
            val scale = if (longest > MAX_BITMAP_PX) MAX_BITMAP_PX / longest else 1f
            val band = resources.getDimensionPixelSize(dimensions.bandHeightRes)
            return WidgetSize(
                dimensions = dimensions,
                widthPx = (rawWidth * scale).roundToInt().coerceAtLeast(1),
                heightPx = (rawHeight * scale).roundToInt().coerceAtLeast(1),
                // Scaled by the same factor as the bitmap, or the blurred region
                // would stop lining up with the band laid over it.
                bandPx = (band * scale).roundToInt().coerceAtLeast(1),
                cornerRadiusPx = resources.getDimension(R.dimen.widget_corner_radius) * scale,
            )
        }

        // ---- constants ----

        private val PROVIDERS = listOf(
            MediaWidgetSquare::class.java to SQUARE_WIDTH_DP,
            MediaWidgetWide::class.java to WIDE_WIDTH_DP,
        )

        private val TRANSPORT =
            intArrayOf(R.id.widget_previous, R.id.widget_toggle, R.id.widget_next)

        /**
         * Renders run on a process-wide scope rather than one tied to a receiver:
         * a provider instance lives only for the duration of one `onReceive`, and
         * [refresh] is not called from a receiver at all.
         */
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        /** How long any one widget's artwork may take before it is given up on. */
        private const val RENDER_TIMEOUT_MS = 8_000L

        /**
         * How long all of a broadcast's widgets together may take. Comfortably
         * inside the window a broadcast is allowed to stay open, which
         * [RENDER_TIMEOUT_MS] on its own no longer promises now that it is spent
         * per widget rather than across them.
         */
        private const val BROADCAST_BUDGET_MS = 8_000L

        /**
         * The cover each widget is currently showing.
         *
         * Kept so a render that fails has something truthful to fall back on —
         * see the push in [render]. Held strongly, which is the same thing the
         * launcher is already doing with these bitmaps for as long as the widget
         * is on screen, and dropped when the widget is.
         */
        private val lastArt = ConcurrentHashMap<Int, Bitmap>()
        private val lastDisc = ConcurrentHashMap<Int, Bitmap>()

        private const val MAX_BITMAP_PX = 1_200f

        private const val ALPHA_ENABLED = 255
        private const val ALPHA_DISABLED = 90

        /** What the placeholder composite is remembered under. */
        private const val KEY_NO_ARTWORK = "no-artwork"

        private const val REQUEST_OPEN_PLAYER = 0
    }
}

/** Grid spans, by the launcher's own arithmetic: a span of n cells is 70n − 30 dp. */
private const val SQUARE_WIDTH_DP = 110

private const val WIDE_WIDTH_DP = 250

private const val FALLBACK_HEIGHT_DP = 110

/** The 2×2 entry in the picker. See `res/xml/widget_media_square.xml`. */
class MediaWidgetSquare : MediaWidget() {
    override val fallbackWidthDp = SQUARE_WIDTH_DP
}

/** The 4×2 entry in the picker. See `res/xml/widget_media_wide.xml`. */
class MediaWidgetWide : MediaWidget() {
    override val fallbackWidthDp = WIDE_WIDTH_DP
}
