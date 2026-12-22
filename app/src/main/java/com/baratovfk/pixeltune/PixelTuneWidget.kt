package com.baratovfk.pixeltune

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.media3.common.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Minimalist warm-ivory matte hardware widget inspired by Braun / Teenage Engineering:
 * - Track title & artist at top-left (tap to open PixelTune)
 * - 4 recessed circular wells with raised matte-black tactile caps
 * - Glowing LED indicator dots above Play (green) and Favorite (red)
 * - Silk-screened dark micro icons below each button
 *
 * Uses [PreferencesGlanceStateDefinition] so active Glance sessions always recompose
 * immediately whenever the track, playback state, or favorite flag changes.
 */
class PixelTuneWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val fallback = readCurrentState(context)

        provideContent {
            val prefs = currentState<Preferences>()
            val title = prefs[KEY_TITLE]?.takeIf { it.isNotBlank() } ?: fallback.title
            val artist = prefs[KEY_ARTIST]?.takeIf { it.isNotBlank() } ?: fallback.artist
            val isPlaying = prefs[KEY_IS_PLAYING] ?: fallback.isPlaying
            val isFavorite = prefs[KEY_IS_FAVORITE] ?: fallback.isFavorite

            val titleColor = Color(0xFF18181A)
            val artistColor = Color(0xFF86837D)

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(ImageProvider(R.drawable.widget_background))
                    .padding(horizontal = 22.dp, vertical = 18.dp),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                // Header: tap track info to launch the turntable player
                Column(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .clickable(actionStartActivity<MainActivity>())
                ) {
                    Text(
                        text = title,
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(titleColor),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    Text(
                        text = artist,
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(artistColor),
                            fontSize = 14.sp
                        )
                    )
                }

                Spacer(modifier = GlanceModifier.height(14.dp))

                // Tactile 4-button hardware deck
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
                    verticalAlignment = Alignment.Vertical.Bottom
                ) {
                    WidgetHardwareButton(
                        iconRes = R.drawable.ic_widget_prev,
                        contentDescription = "Предыдущий трек",
                        ledRes = null,
                        onClickAction = actionRunCallback<PrevTrackAction>(),
                        modifier = GlanceModifier.defaultWeight()
                    )
                    WidgetHardwareButton(
                        iconRes = if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                        contentDescription = if (isPlaying) "Пауза" else "Воспроизвести",
                        ledRes = if (isPlaying) R.drawable.widget_led_green else R.drawable.widget_led_off,
                        onClickAction = actionRunCallback<TogglePlayPauseAction>(),
                        modifier = GlanceModifier.defaultWeight()
                    )
                    WidgetHardwareButton(
                        iconRes = R.drawable.ic_widget_next,
                        contentDescription = "Следующий трек",
                        ledRes = null,
                        onClickAction = actionRunCallback<NextTrackAction>(),
                        modifier = GlanceModifier.defaultWeight()
                    )
                    WidgetHardwareButton(
                        iconRes = R.drawable.ic_widget_favorite,
                        contentDescription = "Избранное",
                        ledRes = if (isFavorite) R.drawable.widget_led_red else R.drawable.widget_led_off,
                        onClickAction = actionRunCallback<ToggleFavoriteAction>(),
                        modifier = GlanceModifier.defaultWeight()
                    )
                }
            }
        }
    }

    companion object {
        private val KEY_TRACK_ID = longPreferencesKey("widget_track_id")
        private val KEY_TITLE = stringPreferencesKey("widget_title")
        private val KEY_ARTIST = stringPreferencesKey("widget_artist")
        private val KEY_IS_PLAYING = booleanPreferencesKey("widget_is_playing")
        private val KEY_IS_FAVORITE = booleanPreferencesKey("widget_is_favorite")
        private val KEY_UPDATED_AT = longPreferencesKey("widget_updated_at")
        private val syncMutex = Mutex()

        /**
         * Builds a [WidgetState] from a [MediaItem] (when provided) or from the
         * persisted last track in [FavoritesStore].
         */
        fun buildState(
            context: Context,
            mediaItem: MediaItem?,
            isPlaying: Boolean
        ): WidgetState {
            val lastTrack = FavoritesStore.getLastTrack(context)
            val meta = mediaItem?.mediaMetadata
            val trackId = mediaItem?.mediaId?.toLongOrNull() ?: lastTrack.id
            val title = meta?.title?.toString()?.takeIf { it.isNotBlank() } ?: lastTrack.title
            val artist = meta?.artist?.toString()?.takeIf { it.isNotBlank() } ?: lastTrack.artist
            val isFavorite = trackId != null && FavoritesStore.isFavorite(context, trackId)
            return WidgetState(
                trackId = trackId,
                title = title,
                artist = artist,
                isPlaying = isPlaying,
                isFavorite = isFavorite
            )
        }

        suspend fun readCurrentState(context: Context): WidgetState =
            withContext(Dispatchers.Main) {
                val player = PlaybackService.sharedPlayer
                buildState(
                    context = context,
                    mediaItem = player?.currentMediaItem,
                    isPlaying = player?.isPlaying ?: false
                )
            }

        /**
         * Writes the latest track state into every widget's Glance DataStore and forces
         * an immediate recomposition — fixing stale titles on active Glance sessions.
         */
        suspend fun syncAll(context: Context, state: WidgetState? = null) {
            val appContext = context.applicationContext
            val targetState = state ?: readCurrentState(appContext)
            syncMutex.withLock {
                val manager = GlanceAppWidgetManager(appContext)
                val widget = PixelTuneWidget()
                val glanceIds = manager.getGlanceIds(PixelTuneWidget::class.java)
                val now = System.currentTimeMillis()
                for (glanceId in glanceIds) {
                    updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                        prefs.toMutablePreferences().apply {
                            if (targetState.trackId != null) {
                                this[KEY_TRACK_ID] = targetState.trackId
                            } else {
                                remove(KEY_TRACK_ID)
                            }
                            this[KEY_TITLE] = targetState.title
                            this[KEY_ARTIST] = targetState.artist
                            this[KEY_IS_PLAYING] = targetState.isPlaying
                            this[KEY_IS_FAVORITE] = targetState.isFavorite
                            this[KEY_UPDATED_AT] = now
                        }
                    }
                    widget.update(appContext, glanceId)
                }
            }
        }
    }
}

data class WidgetState(
    val trackId: Long?,
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val isFavorite: Boolean
)

@Composable
private fun WidgetHardwareButton(
    iconRes: Int,
    contentDescription: String,
    ledRes: Int?,
    onClickAction: Action,
    modifier: GlanceModifier = GlanceModifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Horizontal.CenterHorizontally
    ) {
        // LED indicator dot above Play and Favorite buttons (empty spacer for Prev/Next to align wells)
        if (ledRes != null) {
            Image(
                provider = ImageProvider(ledRes),
                contentDescription = null,
                modifier = GlanceModifier.size(8.dp)
            )
        } else {
            Spacer(modifier = GlanceModifier.size(8.dp))
        }

        Spacer(modifier = GlanceModifier.height(8.dp))

        // Concave cream well containing raised matte-black tactile cap (no icon inside)
        Box(
            modifier = GlanceModifier
                .size(56.dp)
                .background(ImageProvider(R.drawable.widget_button_background))
                .clickable(onClickAction),
            contentAlignment = Alignment.Center
        ) {}

        Spacer(modifier = GlanceModifier.height(8.dp))

        // Silk-screened dark legend icon underneath the button
        Image(
            provider = ImageProvider(iconRes),
            contentDescription = contentDescription,
            modifier = GlanceModifier.size(16.dp)
        )
    }
}

private fun openApp(context: Context) {
    val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
    context.startActivity(intent)
}

class TogglePlayPauseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val state = withContext(Dispatchers.Main) {
            val player = PlaybackService.sharedPlayer
            if (player != null && player.mediaItemCount > 0) {
                if (player.isPlaying) player.pause() else player.play()
                PixelTuneWidget.buildState(context, player.currentMediaItem, player.isPlaying)
            } else {
                null
            }
        }
        if (state == null) openApp(context)
        PixelTuneWidget.syncAll(context, state)
    }
}

class PrevTrackAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val state = withContext(Dispatchers.Main) {
            val player = PlaybackService.sharedPlayer
            if (player != null && player.mediaItemCount > 0) {
                if (player.currentPosition > 3_000L) {
                    player.seekTo(0, 0)
                } else if (player.hasPreviousMediaItem()) {
                    player.seekToPreviousMediaItem()
                } else {
                    player.seekTo(player.mediaItemCount - 1, 0)
                }
                if (!player.isPlaying) player.play()
                val item = player.currentMediaItem
                val title = item?.mediaMetadata?.title?.toString().orEmpty()
                val artist = item?.mediaMetadata?.artist?.toString().orEmpty()
                if (title.isNotBlank()) {
                    FavoritesStore.saveLastTrack(context, item?.mediaId?.toLongOrNull(), title, artist)
                }
                PixelTuneWidget.buildState(context, item, player.isPlaying)
            } else {
                null
            }
        }
        if (state == null) openApp(context)
        PixelTuneWidget.syncAll(context, state)
    }
}

class NextTrackAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val state = withContext(Dispatchers.Main) {
            val player = PlaybackService.sharedPlayer
            if (player != null && player.mediaItemCount > 0) {
                if (player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                } else {
                    player.seekTo(0, 0)
                }
                if (!player.isPlaying) player.play()
                val item = player.currentMediaItem
                val title = item?.mediaMetadata?.title?.toString().orEmpty()
                val artist = item?.mediaMetadata?.artist?.toString().orEmpty()
                if (title.isNotBlank()) {
                    FavoritesStore.saveLastTrack(context, item?.mediaId?.toLongOrNull(), title, artist)
                }
                PixelTuneWidget.buildState(context, item, player.isPlaying)
            } else {
                null
            }
        }
        if (state == null) openApp(context)
        PixelTuneWidget.syncAll(context, state)
    }
}

class ToggleFavoriteAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val state = withContext(Dispatchers.Main) {
            val player = PlaybackService.sharedPlayer
            val trackId = player?.currentMediaItem?.mediaId?.toLongOrNull()
                ?: FavoritesStore.getLastTrack(context).id
            if (trackId != null) {
                FavoritesStore.toggleFavorite(context, trackId)
            }
            PixelTuneWidget.buildState(context, player?.currentMediaItem, player?.isPlaying ?: false)
        }
        PixelTuneWidget.syncAll(context, state)
    }
}

class PixelTuneWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PixelTuneWidget()
}