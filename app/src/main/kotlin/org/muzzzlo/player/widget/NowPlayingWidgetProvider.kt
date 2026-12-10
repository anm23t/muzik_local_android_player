package org.muzzzlo.player.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The home screen widget (task 2.8.6). It has no updates of its own (`updatePeriodMillis` 0): the playback service
 * redraws it when the track, the pause state or the accent changes. Here it is only drawn when placed or resized.
 */
@AndroidEntryPoint
class NowPlayingWidgetProvider : AppWidgetProvider() {
    @Inject internal lateinit var widget: AppNowPlayingWidget

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) = redraw(appWidgetIds)

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) = redraw(intArrayOf(appWidgetId))

    private fun redraw(ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                widget.redraw(ids)
            } finally {
                pending.finish()
            }
        }
    }
}
