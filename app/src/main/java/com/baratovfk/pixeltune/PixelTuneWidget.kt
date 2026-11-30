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
import androidx.glance.action.actionStartService
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.layout.shape.CircleShape
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider

class PixelTuneWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Читаем данные напрямую из вашего ExoPlayer
        val player = PlaybackService.sharedPlayer
        val isPlaying = player?.isPlaying ?: false
        val metadata = player?.currentMediaItem?.mediaMetadata
        
        val trackTitle = metadata?.title?.toString() ?: "Main Theme"
        val artistName = metadata?.artist?.toString() ?: "MD Studio"
        
        // TODO: Заглушка для избранного. В будущем брать из Room
        val isFavorite = false 

        provideContent {
            val textColor = Color.White
            val subTextColor = Color(0xFFAAAAAA)
            val activeDotColor = Color(0xFF4CAF50) // Зеленая точка
            val inactiveDotColor = Color(0xFF555555) // Серая точка

            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(ImageProvider(R.drawable.widget_background)) // Темный фон из XML
                    .padding(20.dp)
            ) {
                // Текст
                Text(
                    text = trackTitle,
                    style = TextStyle(
                        color = ColorProvider(textColor),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = artistName,
                    style = TextStyle(
                        color = ColorProvider(subTextColor),
                        fontSize = 14.sp
                    )
                )

                Spacer(modifier = GlanceModifier.height(16.dp))

                // Ряд кнопок
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    // 1. Prev
                    WidgetButton(
                        iconRes = R.drawable.ic_widget_prev,
                        indicatorColor = null,
                        onClickAction = actionStartService(
                            Intent(context, PlaybackService::class.java).apply { action = "ACTION_PREVIOUS" }
                        )
                    )
                    Spacer(modifier = GlanceModifier.width(16.dp))

                    // 2. Play/Pause
                    WidgetButton(
                        iconRes = if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                        indicatorColor = if (isPlaying) activeDotColor else inactiveDotColor,
                        onClickAction = actionStartService(
                            Intent(context, PlaybackService::class.java).apply { action = "ACTION_PLAY_PAUSE" }
                        )
                    )
                    Spacer(modifier = GlanceModifier.width(16.dp))

                    // 3. Next
                    WidgetButton(
                        iconRes = R.drawable.ic_widget_next,
                        indicatorColor = null,
                        onClickAction = actionStartService(
                            Intent(context, PlaybackService::class.java).apply { action = "ACTION_NEXT" }
                        )
                    )
                    Spacer(modifier = GlanceModifier.width(16.dp))

                    // 4. Favorite
                    WidgetButton(
                        iconRes = R.drawable.ic_widget_favorite,
                        indicatorColor = if (isFavorite) Color(0xFFFF5252) else inactiveDotColor,
                        onClickAction = actionStartService(
                            Intent(context, PlaybackService::class.java).apply { action = "ACTION_FAVORITE" }
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun WidgetButton(
    iconRes: Int,
    indicatorColor: Color?,
    onClickAction: Action
) {
    Column(horizontalAlignment = Alignment.Horizontal.CenterHorizontally) {
        // Точка-индикатор
        Box(
            modifier = GlanceModifier
                .size(8.dp)
                .background(
                    color = ColorProvider(indicatorColor ?: Color.Transparent),
                    shape = CircleShape
                )
        ) {}
        
        Spacer(modifier = GlanceModifier.height(6.dp))

        // Круглая кнопка
        Box(
            modifier = GlanceModifier
                .size(52.dp)
                .background(ImageProvider(R.drawable.widget_button_background), shape = CircleShape)
                .clickable(onClickAction),
            contentAlignment = Alignment.Center
        ) {
            Image(
                provider = ImageProvider(iconRes),
                contentDescription = "Button",
                modifier = GlanceModifier.size(24.dp)
            )
        }
    }
}

class PixelTuneWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PixelTuneWidget()
}