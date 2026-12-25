package com.music.bitchord.widget

import android.content.Context
import com.music.bitchord.R

enum class WidgetStyle(val id: String, val labelRes: Int) {
    CLASSIC("classic", R.string.widget_style_classic),
    TURNTABLE("turntable", R.string.widget_style_turntable),
    CONTROLS("controls", R.string.widget_style_controls),
    UP_NEXT("up_next", R.string.widget_style_up_next),
    ;

    companion object {
        fun fromId(raw: String?): WidgetStyle =
            entries.firstOrNull { it.id == raw } ?: CLASSIC
    }
}

internal object WidgetStyleStore {
    private const val PREFS_NAME = "bitchord_widget_styles"
    private const val KEY_PREFIX = "style_"

    fun get(context: Context, appWidgetId: Int): WidgetStyle {
        val raw = prefs(context).getString("$KEY_PREFIX$appWidgetId", null)
        return WidgetStyle.fromId(raw)
    }

    fun set(context: Context, appWidgetId: Int, style: WidgetStyle) {
        prefs(context).edit().putString("$KEY_PREFIX$appWidgetId", style.id).apply()
    }

    fun remove(context: Context, appWidgetId: Int) {
        prefs(context).edit().remove("$KEY_PREFIX$appWidgetId").apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
