package com.baratovfk.pixeltune

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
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
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Minimalist warm-ivory matte hardware widget inspired by Braun / Teenage Engineering:
 * - Track title & artist at top-left (tap to open PixelTune)
 * - 4 recessed circular wells with raised matte-black tactile caps
 * - Glowing LED indicator dots above Play (green) and Favorite (red)
 * - Silk-screened dark micro icons below each button
 */
class PixelTuneWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = withContext(Dispatchers.Main) {
            val player = PlaybackService.sharedPlayer
            val metadata = player?.currentMediaItem?.mediaMetadata
            val currentId = player?.currentMediaItem?.mediaId?.toLongOrNull()
            val lastTrack = FavoritesStore.getLastTrack(context)

            val trackId = currentId ?: lastTrack.id
            val title = metadata?.title?.toString()?.takeIf { it.isNotBlank() } ?: lastTrack.title
            val artist = metadata?.artist?.toString()?.takeIf { it.isNotBlank() } ?: lastTrack.artist
            val isPlaying = player?.isPlaying ?: false
            val isFavorite = trackId != null && FavoritesStore.isFavorite(context, trackId)

            WidgetState(
                title = title,
                artist = artist,
                isPlaying = isPlaying,
                isFavorite = isFavorite
            )
        }

        provideContent {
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
                        text = snapshot.title,
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(titleColor),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    Text(
                        text = snapshot.artist,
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
                        iconRes = if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                        contentDescription = if (snapshot.isPlaying) "Пауза" else "Воспроизвести",
                        ledRes = if (snapshot.isPlaying) R.drawable.widget_led_green else R.drawable.widget_led_off,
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
                        ledRes = if (snapshot.isFavorite) R.drawable.widget_led_red else R.drawable.widget_led_off,
                        onClickAction = actionRunCallback<ToggleFavoriteAction>(),
                        modifier = GlanceModifier.defaultWeight()
                    )
                }
            }
        }
    }
}

private data class WidgetState(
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
        val handled = withContext(Dispatchers.Main) {
            val player = PlaybackService.sharedPlayer
            if (player != null && player.mediaItemCount > 0) {
                if (player.isPlaying) player.pause() else player.play()
                true
            } else {
                false
            }
        }
        if (!handled) openApp(context)
        PixelTuneWidget().updateAll(context)
    }
}

class PrevTrackAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val handled = withContext(Dispatchers.Main) {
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
                true
            } else {
                false
            }
        }
        if (!handled) openApp(context)
        PixelTuneWidget().updateAll(context)
    }
}

class NextTrackAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val handled = withContext(Dispatchers.Main) {
            val player = PlaybackService.sharedPlayer
            if (player != null && player.mediaItemCount > 0) {
                if (player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                } else {
                    player.seekTo(0, 0)
                }
                if (!player.isPlaying) player.play()
                true
            } else {
                false
            }
        }
        if (!handled) openApp(context)
        PixelTuneWidget().updateAll(context)
    }
}

class ToggleFavoriteAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val trackId = withContext(Dispatchers.Main) {
            PlaybackService.sharedPlayer?.currentMediaItem?.mediaId?.toLongOrNull()
        } ?: FavoritesStore.getLastTrack(context).id

        if (trackId != null) {
            FavoritesStore.toggleFavorite(context, trackId)
        }
        PixelTuneWidget().updateAll(context)
    }
}

class PixelTuneWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PixelTuneWidget()
}