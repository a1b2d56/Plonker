package com.music.bitchord.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.ThemeMode
import com.music.bitchord.ui.theme.BitChordTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Live-preview style picker launched when placing or reconfiguring a 2x2 or 4x2 widget.
 */
class WidgetStyleConfigureActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val initialStyle = WidgetStyleStore.get(this, appWidgetId)
        val saved = MediaWidgetSnapshot.load(this)
        val snapshot = if (saved.hasTrack) saved else MediaWidgetSnapshot.EMPTY.copy(
            mediaId = "preview",
            title = getString(R.string.widget_preview_title),
            artist = getString(R.string.widget_preview_artist),
            canLike = true,
            hasPrevious = true,
            hasNext = true,
            nextTitle = getString(R.string.widget_preview_next),
            progress = 420,
        )
        val manager = AppWidgetManager.getInstance(this)
        val providerClass = runCatching {
            manager.getAppWidgetInfo(appWidgetId)?.provider?.className
        }.getOrNull()
        val dimensions = MediaWidget.dimensionsDp(
            this, manager, appWidgetId, if (providerClass == MediaWidgetWide::class.java.name) 280 else 156,
        )
        val wide = dimensions.width >= MediaWidget.WIDE_LAYOUT_MIN_DP
        val previewWidthDp = dimensions.width.coerceIn(110, 340)
        val previewHeightDp = dimensions.height.coerceIn(96, 180)

        setContent {
            val themeMode = AppSettings.themeMode.value
            val darkTheme = when (themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            var classicArt by remember { mutableStateOf<Bitmap?>(null) }
            var blurredArt by remember { mutableStateOf<Bitmap?>(null) }
            var discArt by remember { mutableStateOf<Bitmap?>(null) }

            LaunchedEffect(Unit) {
                val density = resources.displayMetrics.density
                val wPx = (previewWidthDp * density).roundToInt().coerceAtLeast(1)
                val hPx = (previewHeightDp * density).roundToInt().coerceAtLeast(1)
                val bandPx = resources.getDimensionPixelSize(
                    if (wide) R.dimen.widget_band_wide else R.dimen.widget_band_compact,
                )
                val cornerPx = resources.getDimension(R.dimen.widget_corner_radius)
                val key = snapshot.artworkUrl ?: "preview"
                withContext(Dispatchers.IO) {
                    classicArt = MediaWidgetArt.render(
                        context = this@WidgetStyleConfigureActivity,
                        artworkUrl = snapshot.artworkUrl,
                        widthPx = wPx,
                        heightPx = hPx,
                        bandPx = bandPx,
                        key = key,
                        cornerRadiusPx = cornerPx,
                    )
                    blurredArt = MediaWidgetArt.pill(
                        context = this@WidgetStyleConfigureActivity,
                        artworkUrl = snapshot.artworkUrl,
                        widthPx = wPx,
                        heightPx = hPx,
                        key = key,
                        cornerRadiusPx = cornerPx,
                    )
                    discArt = MediaWidgetArt.circle(
                        context = this@WidgetStyleConfigureActivity,
                        artworkUrl = snapshot.artworkUrl,
                        sizePx = (minOf(wPx, hPx) * 0.52f).roundToInt().coerceAtLeast(1),
                        key = key,
                    )
                }
            }

            BitChordTheme(darkTheme = darkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .safeDrawingPadding()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.widget_style_picker_title),
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        WidgetStyle.entries.forEach { style ->
                            val selected = style == initialStyle
                            val art = if (style == WidgetStyle.CLASSIC) classicArt else blurredArt
                            val disc = if (style == WidgetStyle.CLASSIC) null else discArt
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outline
                                        },
                                        shape = RoundedCornerShape(20.dp),
                                    )
                                    .clickable {
                                        WidgetStyleStore.set(this@WidgetStyleConfigureActivity, appWidgetId, style)
                                        MediaWidget.refresh(this@WidgetStyleConfigureActivity)
                                        setResult(
                                            RESULT_OK,
                                            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
                                        )
                                        finish()
                                    }
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = stringResource(style.labelRes),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (selected) FontWeight.W700 else FontWeight.W600,
                                )
                                AndroidView(
                                    factory = { ctx ->
                                        FrameLayout(ctx).apply {
                                            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                                        }
                                    },
                                    update = { frame ->
                                        frame.removeAllViews()
                                        val remote = MediaWidget.buildViews(
                                            context = frame.context,
                                            snapshot = snapshot,
                                            wide = wide,
                                            style = style,
                                            art = art,
                                            disc = disc,
                                            preview = true,
                                        )
                                        val view = remote.apply(frame.context, frame)
                                        frame.addView(view)
                                    },
                                    modifier = Modifier
                                        .align(Alignment.CenterHorizontally)
                                        .width(previewWidthDp.dp)
                                        .height(previewHeightDp.dp)
                                        .clip(RoundedCornerShape(16.dp)),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
