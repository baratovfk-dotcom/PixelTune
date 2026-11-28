package com.baratovfk.pixeltune

import android.app.PendingIntent
import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.appwidget.AppWidgetManager
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var widgetListener: Player.Listener? = null

    private fun notifyWidget() {
        val player = getOrCreatePlayer(this)
        val metadata = player.currentMediaItem?.mediaMetadata
        PixelTuneWidget.render(
            this,
            metadata?.title?.toString(),
            metadata?.artist?.toString(),
            player.isPlaying,
            player.currentPosition,
            player.duration
        )
    }

    override fun onCreate() {
        super.onCreate()

        // Use a dedicated channel so an old blocked notification channel cannot hide playback.
        // Media3 1.5.1 exposes setSmallIcon() on the provider, not on its Builder.
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId("pixeltune_media_playback")
            .build()
            .apply { setSmallIcon(R.drawable.ic_notification_music) }
        setMediaNotificationProvider(notificationProvider)

        val activityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            activityIntent,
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
        when (intent?.action) {
            PixelTuneWidget.ACTION_PREVIOUS -> getOrCreatePlayer(this).seekToPreviousMediaItem()
            PixelTuneWidget.ACTION_PLAY_PAUSE -> {
                val player = getOrCreatePlayer(this)
                if (player.isPlaying) player.pause() else player.play()
            }
            PixelTuneWidget.ACTION_NEXT -> getOrCreatePlayer(this).seekToNextMediaItem()
        }
        notifyWidget()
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
