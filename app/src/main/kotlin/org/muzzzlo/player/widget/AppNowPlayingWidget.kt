package org.muzzzlo.player.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.widget.RemoteViews
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import org.muzzzlo.player.core.model.DispatcherProvider
import org.muzzzlo.player.core.model.NowPlayingWidget
import org.muzzzlo.player.core.model.WidgetState
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Draws [WidgetState] on every placed widget (task 2.8.6). The last state is kept in memory, so a widget placed or
 * resized later shows it; after a restart of the phone the widget says "Nothing playing" until something plays.
 */
@Singleton
internal class AppNowPlayingWidget
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val dispatchers: DispatcherProvider,
    ) : NowPlayingWidget {
        @Volatile private var current: WidgetState = WidgetState.NothingPlaying

        override suspend fun show(state: WidgetState) {
            current = state
            redraw(null)
        }

        /** Draws the last state on [ids], or on every placed widget when null. */
        suspend fun redraw(ids: IntArray?) =
            withContext(dispatchers.io) {
                val manager = AppWidgetManager.getInstance(context)
                val provider = ComponentName(context, NowPlayingWidgetProvider::class.java)
                val targets = ids ?: manager.getAppWidgetIds(provider)
                if (targets.isNotEmpty()) {
                    val state = current
                    val cover = state.track?.coverPath?.let(::decodeCover)
                    val views = WidgetViews(context)
                    targets.forEach { id -> manager.updateAppWidget(id, viewsFor(manager, id, views, state, cover)) }
                }
            }

        private fun viewsFor(
            manager: AppWidgetManager,
            id: Int,
            views: WidgetViews,
            state: WidgetState,
            cover: Bitmap?,
        ): RemoteViews =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                views.responsive(state, cover)
            } else {
                val height = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
                views.forHeight(height, state, cover)
            }

        /**
         * The cached cover cut to at most [MAX_COVER_SIDE] px: `RemoteViews` keep bitmaps in memory of the launcher,
         * which has a limit for all widgets together.
         */
        private fun decodeCover(path: String): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (longest / (sample * 2) >= MAX_COVER_SIDE) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            return BitmapFactory.decodeFile(path, options)?.let(::fitted)
        }

        private fun fitted(bitmap: Bitmap): Bitmap {
            val side = maxOf(bitmap.width, bitmap.height)
            if (side <= MAX_COVER_SIDE) return bitmap
            val scale = MAX_COVER_SIDE.toFloat() / side
            val width = (bitmap.width * scale).toInt()
            val height = (bitmap.height * scale).toInt()
            return Bitmap.createScaledBitmap(bitmap, width, height, true)
        }

        private companion object {
            const val MAX_COVER_SIDE = 512
        }
    }
