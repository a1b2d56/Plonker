package com.music.bitchord.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** The launcher's initial request is synchronous, later changes come from the app's existing flows. */
abstract class LiveWidget : AppWidgetProvider() {
    internal abstract val updates: WidgetFeed<*>

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        updates.connect(context, force = true)
    }

    override fun onDisabled(context: Context) = updates.stop()
}

/** One observer per widget type, shared across all placed copies. Reconnect after process death. */
internal class WidgetFeed<T>(
    private val provider: Class<out LiveWidget>,
    private val state: StateFlow<T>,
    private val intervalMs: Long = 0,
    private val render: (Context, T) -> RemoteViews,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var observer: Job? = null

    @Synchronized
    fun connect(context: Context, force: Boolean = false) {
        val app = context.applicationContext
        val component = ComponentName(app, provider)
        if (force) {
            runCatching {
                AppWidgetManager.getInstance(app).updateAppWidget(component, render(app, state.value))
            }
        }
        if (!force && observer?.isActive == true) return
        observer?.cancel()
        observer = scope.launch {
            val manager = runCatching { AppWidgetManager.getInstance(app) }.getOrNull() ?: return@launch
            if (runCatching { manager.getAppWidgetIds(component).isEmpty() }.getOrDefault(true)) return@launch
            state.collect { value ->
                runCatching { manager.updateAppWidget(component, render(app, value)) }
                // StateFlow conflates intermediate download events, keeping the final update.
                if (intervalMs > 0) delay(intervalMs)
            }
        }
    }

    @Synchronized
    fun stop() {
        observer?.cancel()
        observer = null
    }
}
