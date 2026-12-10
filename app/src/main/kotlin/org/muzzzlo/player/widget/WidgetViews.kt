package org.muzzzlo.player.widget

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.os.Build
import android.util.SizeF
import android.view.KeyEvent
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.toArgb
import org.muzzzlo.player.MainActivity
import org.muzzzlo.player.R
import org.muzzzlo.player.core.designsystem.theme.DefaultAccent
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.model.WidgetLayout
import org.muzzzlo.player.core.model.WidgetLayouts
import org.muzzzlo.player.core.model.WidgetState
import org.muzzzlo.player.core.playback.PlaybackService
import org.muzzzlo.player.core.designsystem.R as DesignR

/**
 * Builds the `RemoteViews` of the widget (task 2.8.6) from a [WidgetState]. Colors come from the design system
 * tokens; the accent follows the cover as everywhere else, the default red when there is none.
 */
internal class WidgetViews(
    private val context: Context,
) {
    /** All layouts keyed by size, the launcher picks the one that fits (Android 12 and newer). */
    @RequiresApi(Build.VERSION_CODES.S)
    fun responsive(
        state: WidgetState,
        cover: Bitmap?,
    ): RemoteViews {
        return RemoteViews(
            mapOf(
                SizeF(COMPACT_MIN_WIDTH_DP, 0f) to build(WidgetLayout.COMPACT, state, cover),
                SizeF(COMPACT_MIN_WIDTH_DP, WidgetLayouts.LARGE_MIN_HEIGHT_DP.toFloat()) to
                    build(WidgetLayout.LARGE, state, cover),
                SizeF(COMPACT_MIN_WIDTH_DP, WidgetLayouts.TALL_MIN_HEIGHT_DP.toFloat()) to
                    build(WidgetLayout.TALL, state, cover),
            ),
        )
    }

    /** One layout, for Android 8 to 11, chosen by the height the launcher reported. */
    fun forHeight(
        heightDp: Int,
        state: WidgetState,
        cover: Bitmap?,
    ): RemoteViews = build(WidgetLayouts.forHeight(heightDp), state, cover)

    private fun build(
        layout: WidgetLayout,
        state: WidgetState,
        cover: Bitmap?,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, layoutRes(layout))
        val accent = state.accentArgb ?: DefaultAccent.toArgb()
        views.setTextColor(R.id.widget_title, MuzzzloColors.TextPrimary.toArgb())
        views.setTextColor(R.id.widget_artists, MuzzzloColors.TextSecondary.toArgb())
        val track = state.track
        if (track == null) {
            showNothingPlaying(views, layout)
        } else {
            views.setTextViewText(R.id.widget_title, track.title)
            views.setTextViewText(R.id.widget_artists, track.artists)
            views.setViewVisibility(R.id.widget_artists, if (track.artists.isEmpty()) View.GONE else View.VISIBLE)
            views.setViewVisibility(R.id.widget_buttons, View.VISIBLE)
            showCover(views, layout, cover)
            showButtons(views, state.isPlaying, accent)
            if (layout != WidgetLayout.COMPACT) showProgress(views, state.progress, accent)
            views.setOnClickPendingIntent(R.id.widget_cover, openApp(openPlayer = true))
            views.setOnClickPendingIntent(R.id.widget_texts, openApp(openPlayer = true))
        }
        return views
    }

    private fun showNothingPlaying(
        views: RemoteViews,
        layout: WidgetLayout,
    ) {
        views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_nothing_playing))
        views.setViewVisibility(R.id.widget_artists, View.GONE)
        views.setViewVisibility(R.id.widget_buttons, View.GONE)
        if (layout != WidgetLayout.COMPACT) views.setViewVisibility(R.id.widget_progress, View.GONE)
        showCover(views, layout, null)
        views.setOnClickPendingIntent(android.R.id.background, openApp(openPlayer = false))
    }

    private fun layoutRes(layout: WidgetLayout): Int =
        when (layout) {
            WidgetLayout.COMPACT -> R.layout.widget_compact
            WidgetLayout.LARGE -> R.layout.widget_large
            WidgetLayout.TALL -> R.layout.widget_tall
        }

    private fun showCover(
        views: RemoteViews,
        layout: WidgetLayout,
        cover: Bitmap?,
    ) {
        if (cover != null) {
            views.setImageViewBitmap(R.id.widget_cover, cover)
            views.setInt(R.id.widget_cover, "setColorFilter", 0)
        } else {
            views.setImageViewResource(R.id.widget_cover, DesignR.drawable.ic_disc)
            views.setInt(R.id.widget_cover, "setColorFilter", MuzzzloColors.TextSecondary.toArgb())
        }
        // Without padding the disc would fill the tall layout. Set in both cases: the launcher reuses the views it
        // has drawn, so what a state does not set stays from the one before.
        if (layout == WidgetLayout.TALL) {
            val density = context.resources.displayMetrics.density
            val padding = if (cover == null) (PLACEHOLDER_PADDING_DP * density).toInt() else 0
            views.setViewPadding(R.id.widget_cover, padding, padding, padding, padding)
        }
    }

    private fun showButtons(
        views: RemoteViews,
        isPlaying: Boolean,
        accent: Int,
    ) {
        views.setImageViewResource(
            R.id.widget_play,
            if (isPlaying) DesignR.drawable.ic_pause else DesignR.drawable.ic_play,
        )
        views.setContentDescription(
            R.id.widget_play,
            context.getString(if (isPlaying) R.string.widget_pause else R.string.widget_play),
        )
        views.setInt(R.id.widget_play, "setColorFilter", accent)
        views.setInt(R.id.widget_previous, "setColorFilter", MuzzzloColors.TextPrimary.toArgb())
        views.setInt(R.id.widget_next, "setColorFilter", MuzzzloColors.TextPrimary.toArgb())
        views.setOnClickPendingIntent(R.id.widget_previous, mediaButton(KeyEvent.KEYCODE_MEDIA_PREVIOUS))
        views.setOnClickPendingIntent(R.id.widget_play, mediaButton(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        views.setOnClickPendingIntent(R.id.widget_next, mediaButton(KeyEvent.KEYCODE_MEDIA_NEXT))
    }

    private fun showProgress(
        views: RemoteViews,
        progress: Int,
        accent: Int,
    ) {
        views.setViewVisibility(R.id.widget_progress, View.VISIBLE)
        views.setProgressBar(R.id.widget_progress, WidgetState.PROGRESS_MAX, progress, false)
        // Before Android 12 the color cannot be set from code; the layout gives the default red.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setColorStateList(R.id.widget_progress, "setProgressTintList", ColorStateList.valueOf(accent))
        }
    }

    /**
     * A media button for the playback service, as the buttons of the Media3 notification send them. With an empty
     * player (the process was killed) play resumes the saved queue (`PlaybackService.ResumingCallback`).
     */
    private fun mediaButton(keyCode: Int): PendingIntent {
        val intent =
            Intent(Intent.ACTION_MEDIA_BUTTON)
                .setComponent(ComponentName(context, PlaybackService::class.java))
                .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        return PendingIntent.getForegroundService(
            context,
            keyCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun openApp(openPlayer: Boolean): PendingIntent {
        val intent =
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_OPEN_PLAYER, openPlayer)
        return PendingIntent.getActivity(
            context,
            if (openPlayer) REQUEST_OPEN_PLAYER else REQUEST_OPEN_APP,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private companion object {
        const val COMPACT_MIN_WIDTH_DP = 180f
        const val PLACEHOLDER_PADDING_DP = 40
        const val REQUEST_OPEN_APP = 1
        const val REQUEST_OPEN_PLAYER = 2
    }
}
