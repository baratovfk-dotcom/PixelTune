package com.baratovfk.pixeltune

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var widgetListener: Player.Listener? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun notifyWidget(state: WidgetState) {
        serviceScope.launch {
            try {
                PixelTuneWidget.syncAll(this@PlaybackService, state)
            } catch (_: Exception) {
            }
        }
    }

    private fun persistAndNotify(player: Player, mediaItem: MediaItem? = player.currentMediaItem) {
        if (mediaItem != null) {
            val id = mediaItem.mediaId.toLongOrNull()
            val title = mediaItem.mediaMetadata.title?.toString().orEmpty()
            val artist = mediaItem.mediaMetadata.artist?.toString().orEmpty()
            if (title.isNotBlank()) {
                FavoritesStore.saveLastTrack(this, id, title, artist)
            }
        }
        notifyWidget(PixelTuneWidget.buildState(this, mediaItem, player.isPlaying))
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
            this,
            0,
            activityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val player = getOrCreatePlayer(this).apply {
            setHandleAudioBecomingNoisy(true)
        }

        widgetListener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                persistAndNotify(player, mediaItem)
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                persistAndNotify(player, player.currentMediaItem)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                notifyWidget(PixelTuneWidget.buildState(this@PlaybackService, player.currentMediaItem, isPlaying))
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                persistAndNotify(player, player.currentMediaItem)
            }
        }
        player.addListener(widgetListener!!)

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "ACTION_PREVIOUS" -> {
                val player = getOrCreatePlayer(this)
                if (player.mediaItemCount > 0) {
                    if (player.currentPosition > 3_000L) player.seekTo(0, 0)
                    else if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem()
                    else player.seekTo(player.mediaItemCount - 1, 0)
                    persistAndNotify(player)
                }
            }
            "ACTION_PLAY_PAUSE" -> {
                val player = getOrCreatePlayer(this)
                if (player.isPlaying) player.pause() else if (player.mediaItemCount > 0) player.play()
                notifyWidget(PixelTuneWidget.buildState(this, player.currentMediaItem, player.isPlaying))
            }
            "ACTION_NEXT" -> {
                val player = getOrCreatePlayer(this)
                if (player.mediaItemCount > 0) {
                    if (player.hasNextMediaItem()) player.seekToNextMediaItem()
                    else player.seekTo(0, 0)
                    persistAndNotify(player)
                }
            }
            "ACTION_FAVORITE" -> {
                val player = getOrCreatePlayer(this)
                val trackId = player.currentMediaItem?.mediaId?.toLongOrNull()
                    ?: FavoritesStore.getLastTrack(this).id
                if (trackId != null) {
                    FavoritesStore.toggleFavorite(this, trackId)
                }
                notifyWidget(PixelTuneWidget.buildState(this, player.currentMediaItem, player.isPlaying))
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
        serviceScope.cancel()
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