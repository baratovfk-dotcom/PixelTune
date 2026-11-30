package com.baratovfk.pixeltune

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var widgetListener: Player.Listener? = null

    // ИЗМЕНЕНО: Теперь мы просим Glance перерисовать виджет
    private fun notifyWidget() {
        CoroutineScope(Dispatchers.IO).launch {
            PixelTuneWidget().updateAll(this@PlaybackService)
        }
    }

    override fun onCreate() {
        super.onCreate()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId("pixeltune_media_playback")
            .build()
            .apply { setSmallIcon(R.drawable.ic_notification_music) }
        setMediaNotificationProvider(notificationProvider)

        val activityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this, 0, activityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val player = getOrCreatePlayer(this).apply {
            setHandleAudioBecomingNoisy(true)
        }
        
        widgetListener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) { notifyWidget() }
            override fun onIsPlayingChanged(isPlaying: Boolean) { notifyWidget() }
            override fun onPlaybackStateChanged(playbackState: Int) { notifyWidget() }
        }
        player.addListener(widgetListener!!)

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Обработка кнопок из виджета
        when (intent?.action) {
            "ACTION_PREVIOUS" -> getOrCreatePlayer(this).seekToPreviousMediaItem()
            "ACTION_PLAY_PAUSE" -> {
                val player = getOrCreatePlayer(this)
                if (player.isPlaying) player.pause() else player.play()
            }
            "ACTION_NEXT" -> getOrCreatePlayer(this).seekToNextMediaItem()
            "ACTION_FAVORITE" -> {
                // TODO: Здесь логика добавления в избранное (Room / DataStore)
                // Например: toggleFavorite(currentMediaId)
                notifyWidget() // Обновляем виджет, чтобы точка загорелась
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        widgetListener?.let { listener -> mediaSession?.player?.removeListener(listener) }
        widgetListener = null
        mediaSession?.release()
        mediaSession = null
        synchronized(LOCK) {
            sharedPlayer?.release()
            sharedPlayer = null
        }
        super.onDestroy()
    }

    companion object {
        private val LOCK = Any()

        @Volatile
        var sharedPlayer: ExoPlayer? = null
            private set

        fun getOrCreatePlayer(context: Context): ExoPlayer = synchronized(LOCK) {
            sharedPlayer ?: ExoPlayer.Builder(context.applicationContext).build().also {
                sharedPlayer = it
            }
        }
    }
}