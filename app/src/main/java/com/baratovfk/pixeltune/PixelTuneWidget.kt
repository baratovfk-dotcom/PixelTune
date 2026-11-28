package com.baratovfk.pixeltune

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import java.util.concurrent.ExecutionException

class PixelTuneWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refresh(context, manager, ids)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_PREVIOUS || intent.action == ACTION_PLAY_PAUSE || intent.action == ACTION_NEXT) {
            controlPlayback(context, intent.action!!)
        }
    }

    companion object {
        const val ACTION_PREVIOUS = "com.baratovfk.pixeltune.widget.PREVIOUS"
        const val ACTION_PLAY_PAUSE = "com.baratovfk.pixeltune.widget.PLAY_PAUSE"
        const val ACTION_NEXT = "com.baratovfk.pixeltune.widget.NEXT"

        private fun pending(context: Context, action: String, request: Int): PendingIntent {
            val intent = Intent(context, PixelTuneWidget::class.java).setAction(action)
            return PendingIntent.getBroadcast(
                context, request, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun views(context: Context): RemoteViews =
            RemoteViews(context.packageName, R.layout.widget_pixeltune).apply {
                setOnClickPendingIntent(R.id.widget_previous, pending(context, ACTION_PREVIOUS, 1))
                setOnClickPendingIntent(R.id.widget_play, pending(context, ACTION_PLAY_PAUSE, 2))
                setOnClickPendingIntent(R.id.widget_next, pending(context, ACTION_NEXT, 3))
                val open = PendingIntent.getActivity(
                    context, 4, Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                setOnClickPendingIntent(R.id.widget_root, open)
            }

        fun refresh(context: Context, manager: AppWidgetManager, ids: IntArray? = null) {
            val widgetIds = ids ?: manager.getAppWidgetIds(ComponentName(context, PixelTuneWidget::class.java))
            if (widgetIds.isEmpty()) return
            val remote = views(context)
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val future = MediaController.Builder(context, token).buildAsync()
            future.addListener({
                try {
                    val controller = future.get()
                    val item = controller.currentMediaItem
                    val metadata = item?.mediaMetadata
                    remote.setTextViewText(R.id.widget_title, metadata?.title?.toString() ?: "PixelTune")
                    remote.setTextViewText(R.id.widget_artist, metadata?.artist?.toString() ?: "Твоя музыка")
                    val duration = controller.duration
                    val progress = if (duration > 0L) ((controller.currentPosition.toDouble() / duration) * 1000).toInt() else 0
                    remote.setProgressBar(R.id.widget_progress, 1000, progress.coerceIn(0, 1000), false)
                    remote.setImageViewResource(
                        R.id.widget_play,
                        if (controller.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
                    )
                    widgetIds.forEach { manager.updateAppWidget(it, remote) }
                    MediaController.releaseFuture(future)
                } catch (_: Exception) {
                    widgetIds.forEach { manager.updateAppWidget(it, remote) }
                }
            }, ContextCompat.getMainExecutor(context))
        }

        private fun controlPlayback(context: Context, action: String) {
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val future = MediaController.Builder(context, token).buildAsync()
            future.addListener({
                try {
                    val controller = future.get()
                    when (action) {
                        ACTION_PREVIOUS -> controller.seekToPreviousMediaItem()
                        ACTION_PLAY_PAUSE -> if (controller.isPlaying) controller.pause() else controller.play()
                        ACTION_NEXT -> controller.seekToNextMediaItem()
                    }
                    refresh(context, AppWidgetManager.getInstance(context))
                    MediaController.releaseFuture(future)
                } catch (_: Exception) {
                    // The widget remains responsive even if the playback service is not available.
                }
            }, ContextCompat.getMainExecutor(context))
        }
    }
}