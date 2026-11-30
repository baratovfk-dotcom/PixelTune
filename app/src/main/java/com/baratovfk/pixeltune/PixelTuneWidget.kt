package com.baratovfk.pixeltune

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class PixelTuneWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        // A BroadcastReceiver is not allowed to bind to MediaSessionService.
        // Render a safe idle state here; PlaybackService pushes live state itself.
        val remote = createViews(context)
        ids.forEach { manager.updateAppWidget(it, remote) }
    }

    companion object {
        const val ACTION_PREVIOUS = "com.baratovfk.pixeltune.widget.PREVIOUS"
        const val ACTION_PLAY_PAUSE = "com.baratovfk.pixeltune.widget.PLAY_PAUSE"
        const val ACTION_NEXT = "com.baratovfk.pixeltune.widget.NEXT"

        private fun servicePendingIntent(context: Context, action: String, request: Int): PendingIntent {
            val intent = Intent(context, PlaybackService::class.java).setAction(action)
            return PendingIntent.getService(
                context, request, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun createViews(context: Context): RemoteViews =
            RemoteViews(context.packageName, R.layout.widget_pixeltune).apply {
                setOnClickPendingIntent(R.id.widget_previous, servicePendingIntent(context, ACTION_PREVIOUS, 1))
                setOnClickPendingIntent(R.id.widget_play, servicePendingIntent(context, ACTION_PLAY_PAUSE, 2))
                setOnClickPendingIntent(R.id.widget_next, servicePendingIntent(context, ACTION_NEXT, 3))
                val favorite = PendingIntent.getActivity(context, 5, Intent(context, MainActivity::class.java).putExtra("open_favorites", true), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                setOnClickPendingIntent(R.id.widget_favorite, favorite)
                val open = PendingIntent.getActivity(
                    context, 4, Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                setOnClickPendingIntent(R.id.widget_root, open)
            }

        fun render(context: Context, title: String?, artist: String?, isPlaying: Boolean, position: Long, duration: Long) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PixelTuneWidget::class.java))
            if (ids.isEmpty()) return
            val remote = createViews(context)
            remote.setTextViewText(R.id.widget_title, title?.takeIf { it.isNotBlank() } ?: "PixelTune")
            remote.setTextViewText(R.id.widget_artist, artist?.takeIf { it.isNotBlank() } ?: "Твоя музыка")
            val progress = if (duration > 0L) ((position.toDouble() / duration) * 1000).toInt() else 0
            remote.setProgressBar(R.id.widget_progress, 1000, progress.coerceIn(0, 1000), false)
            remote.setImageViewResource(
                R.id.widget_play,
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            )
            ids.forEach { manager.updateAppWidget(it, remote) }
        }
    }
}
