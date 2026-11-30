import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.glance.layout.shape.CircleShape
import androidx.glance.layout.shape.RoundedCornerShape
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey

class PixelTuneWidget : GlanceAppWidget() {
    
    override val stateDefinition = PixelTuneWidgetStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Читаем состояние из DataStore (в реальности сюда нужно пробросить данные из Media3)
        val prefs = currentState<Preferences>()
        val trackTitle = prefs[stringPreferencesKey("title")] ?: "Main Theme"
        val artistName = prefs[stringPreferencesKey("artist")] ?: "MD Studio"
        val isPlaying = prefs[booleanPreferencesKey("isPlaying")] ?: false
        val isFavorite = prefs[booleanPreferencesKey("isFavorite")] ?: false

        provideContent {
            val bgColor = Color(0xFF1E1E1E)
            val textColor = Color.White
            val subTextColor = Color(0xFFAAAAAA)
            
            // Главный контейнер карточки
            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(ImageProvider(R.drawable.widget_background)) // Используем наш XML фон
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

                Spacer(modifier = GlanceModifier.height(20.dp))

                // Ряд кнопок
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    // 1. Prev
                    WidgetButton(
                        iconRes = android.R.drawable.ic_media_previous,
                        indicatorColor = null,
                        onClickAction = actionRunCallback<PreviousAction>()
                    )
                    Spacer(modifier = GlanceModifier.width(16.dp))

                    // 2. Play/Pause (с зеленой точкой если играет)
                    WidgetButton(
                        iconRes = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                        indicatorColor = if (isPlaying) Color(0xFF4CAF50) else null,
                        onClickAction = actionRunCallback<PlayPauseAction>()
                    )
                    Spacer(modifier = GlanceModifier.width(16.dp))

                    // 3. Next
                    WidgetButton(
                        iconRes = android.R.drawable.ic_media_next,
                        indicatorColor = null,
                        onClickAction = actionRunCallback<NextAction>()
                    )
                    Spacer(modifier = GlanceModifier.width(16.dp))

                    // 4. Favorite (с серой/красной точкой)
                    WidgetButton(
                        iconRes = if (isFavorite) android.R.drawable.btn_star_big_on else android.R.drawable.btn_star_big_off,
                        indicatorColor = if (isFavorite) Color(0xFFFF5252) else Color(0xFF555555),
                        onClickAction = actionRunCallback<FavoriteAction>()
                    )
                }
            }
        }
    }
}

// Компонент одной кнопки с точкой-индикатором
@Composable
fun WidgetButton(
    iconRes: Int,
    indicatorColor: Color?,
    onClickAction: Action
) {
    Column(horizontalAlignment = Alignment.Horizontal.CenterHorizontally) {
        // Точка-индикатор над кнопкой
        Box(
            modifier = GlanceModifier
                .size(6.dp)
                .background(
                    color = ColorProvider(indicatorColor ?: Color.Transparent),
                    shape = CircleShape
                )
        ) {}
        
        Spacer(modifier = GlanceModifier.height(6.dp))

        // Сама кнопка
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
                modifier = GlanceModifier.size(24.dp),
                // Красим стандартные иконки Android в белый
                colorFilter = androidx.glance.appwidget.color.GlanceColorFilter(ColorProvider(Color.White))
            )
        }
    }
}

// Ресивер (нужен для регистрации в манифесте)
class PixelTuneWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PixelTuneWidget()
}