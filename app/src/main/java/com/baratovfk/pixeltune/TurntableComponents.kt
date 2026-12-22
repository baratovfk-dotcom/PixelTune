package com.baratovfk.pixeltune

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.random.Random

/** Matte graphite hardware palette matching the turntable reference. */
object PtColors {
    val BackgroundTop = Color(0xFF343538)
    val BackgroundMid = Color(0xFF26272A)
    val BackgroundBottom = Color(0xFF1A1B1D)
    val Surface = Color(0xFF2B2C2F)
    val SurfaceElevated = Color(0xFF333438)
    val SurfaceRecessed = Color(0xFF1D1E20)
    val BorderLight = Color(0xFF47494E)
    val BorderDark = Color(0xFF121315)
    val Divider = Color(0xFF3A3C40)

    val TextPrimary = Color(0xFFF3F3F1)
    val TextSecondary = Color(0xFF9C9EA3)
    val TextMuted = Color(0xFF707278)

    val LedGreen = Color(0xFF4ED869)
    val LedOff = Color(0xFF3F4146)
    val FavoriteRed = Color(0xFFFF5E5E)

    val VinylBase = Color(0xFF070709)
    val VinylGroove = Color(0xFF2A2B30)
}

@Composable
fun MatteGraphiteBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val grainBitmap = remember { createGrainPattern(96) }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        PtColors.BackgroundTop,
                        PtColors.BackgroundMid,
                        PtColors.BackgroundBottom
                    )
                )
            )
            .drawBehind {
                // Soft overhead studio spotlight behind the turntable
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.055f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.42f, size.height * 0.28f),
                        radius = size.width * 0.9f
                    ),
                    center = Offset(size.width * 0.42f, size.height * 0.28f),
                    radius = size.width * 0.9f
                )
                // Ultra-subtle tiled matte grain
                val tileSize = grainBitmap.width
                var y = 0
                while (y < size.height.toInt()) {
                    var x = 0
                    while (x < size.width.toInt()) {
                        drawImage(
                            image = grainBitmap,
                            topLeft = Offset(x.toFloat(), y.toFloat()),
                            alpha = 0.032f
                        )
                        x += tileSize
                    }
                    y += tileSize
                }
            },
        content = content
    )
}

private fun createGrainPattern(size: Int): ImageBitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val rng = Random(42)
    val pixels = IntArray(size * size)
    for (i in pixels.indices) {
        val v = rng.nextInt(120, 240)
        pixels[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }
    bmp.setPixels(pixels, 0, size, 0, 0, size, size)
    return bmp.asImageBitmap()
}

/**
 * Hero vinyl turntable matching the minimalist graphite hardware reference:
 * cropped vinyl disc on the left with spinning artwork label + pivoting tonearm on the right.
 */
@Composable
fun VinylTurntable(
    artwork: Bitmap?,
    songTitle: String,
    isPlaying: Boolean,
    progress: Float,
    modifier: Modifier = Modifier
) {
    // Preserve exact disc angle across pause/resume instead of snapping to 0.
    val rotationAnim = remember { Animatable(0f) }
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            val start = rotationAnim.value % 360f
            rotationAnim.snapTo(start)
            rotationAnim.animateTo(
                targetValue = start + 360f,
                animationSpec = tween(durationMillis = 12_000, easing = LinearEasing)
            )
        }
    }

    // Tonearm rests straight down (0°) when paused and tracks across grooves (22° → 31°) while playing.
    val targetArmAngle = if (isPlaying) 22f + progress.coerceIn(0f, 1f) * 9f else 0f
    val armAngle by animateFloatAsState(
        targetValue = targetArmAngle,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessLow
        ),
        label = "tonearmAngle"
    )

    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
    ) {
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val discRadiusPx = minOf(wPx * 0.485f, hPx * 0.485f)
        val labelRadiusPx = discRadiusPx * 0.49f
        val discCenterX = wPx * 0.34f
        val discCenterY = hPx * 0.50f
        val discDiameterDp = with(density) { (discRadiusPx * 2f).toDp() }
        val labelDiameterDp = with(density) { (labelRadiusPx * 2f).toDp() }
        val discLeftDp = with(density) { (discCenterX - discRadiusPx).toDp() }
        val discTopDp = with(density) { (discCenterY - discRadiusPx).toDp() }
        val labelLeftDp = with(density) { (discCenterX - labelRadiusPx).toDp() }
        val labelTopDp = with(density) { (discCenterY - labelRadiusPx).toDp() }

        // Soft drop shadow + vinyl grooves + anisotropic sheen
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(discCenterX, discCenterY)

            // Deep ambient drop shadow beneath the vinyl disc
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.62f),
                        Color.Black.copy(alpha = 0.28f),
                        Color.Transparent
                    ),
                    center = Offset(center.x + discRadiusPx * 0.03f, center.y + discRadiusPx * 0.06f),
                    radius = discRadiusPx * 1.12f
                ),
                center = Offset(center.x + discRadiusPx * 0.03f, center.y + discRadiusPx * 0.06f),
                radius = discRadiusPx * 1.12f
            )

            // Main black vinyl body
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF16171A),
                        Color(0xFF0A0A0C),
                        Color(0xFF050506)
                    ),
                    center = center,
                    radius = discRadiusPx
                ),
                center = center,
                radius = discRadiusPx
            )

            // Fine concentric vinyl grooves
            val grooveStart = labelRadiusPx * 1.07f
            val grooveEnd = discRadiusPx * 0.965f
            val grooveCount = 46
            for (i in 0 until grooveCount) {
                val frac = i.toFloat() / grooveCount
                val r = grooveStart + (grooveEnd - grooveStart) * frac
                val alpha = when {
                    i % 11 == 0 -> 0.22f
                    i % 4 == 0 -> 0.14f
                    else -> 0.07f
                }
                drawCircle(
                    color = PtColors.VinylGroove.copy(alpha = alpha),
                    radius = r,
                    center = center,
                    style = Stroke(width = if (i % 11 == 0) 1.dp.toPx() else 0.6.dp.toPx())
                )
            }

            // Static anisotropic light sheen across the vinyl grooves (gives realistic gloss)
            drawCircle(
                brush = Brush.sweepGradient(
                    0.00f to Color.Transparent,
                    0.10f to Color.White.copy(alpha = 0.09f),
                    0.18f to Color.Transparent,
                    0.40f to Color.Transparent,
                    0.56f to Color.White.copy(alpha = 0.11f),
                    0.66f to Color.Transparent,
                    0.85f to Color.White.copy(alpha = 0.05f),
                    1.00f to Color.Transparent,
                    center = center
                ),
                radius = discRadiusPx * 0.97f,
                center = center
            )

            // Mask inner deadwax sheen right around the label
            drawCircle(
                color = Color(0xFF08080A),
                radius = labelRadiusPx * 1.06f,
                center = center
            )

            // Subtle outer bevel highlight on disc rim
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.18f),
                        Color.Transparent,
                        Color.White.copy(alpha = 0.08f)
                    ),
                    start = Offset(center.x - discRadiusPx, center.y - discRadiusPx),
                    end = Offset(center.x + discRadiusPx, center.y + discRadiusPx)
                ),
                radius = discRadiusPx - 0.5.dp.toPx(),
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        // Spinning center artwork label with crisp thin white ring
        Box(
            modifier = Modifier
                .offset(x = labelLeftDp, y = labelTopDp)
                .size(labelDiameterDp)
                .graphicsLayer { rotationZ = rotationAnim.value }
                .clip(CircleShape)
                .background(Color(0xFF1A1B1E))
                .border(1.75.dp, Color(0xFFEAEAE6), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (artwork != null) {
                Image(
                    bitmap = artwork.asImageBitmap(),
                    contentDescription = songTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                FallbackVinylLabel(songTitle = songTitle, isPlaying = isPlaying)
            }
            // Subtle glossy rim inside the label ring
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(
                        width = 0.75.dp,
                        color = Color.Black.copy(alpha = 0.35f),
                        shape = CircleShape
                    )
            )
        }

        // Static inner ring accent keeps the edge razor sharp while artwork rotates
        Box(
            modifier = Modifier
                .offset(x = discLeftDp, y = discTopDp)
                .size(discDiameterDp)
        )

        // Realistic pivoting tonearm on the right side
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pivotX = wPx * 0.875f
            val pivotY = hPx * 0.155f
            val plinthWidth = wPx * 0.21f
            val plinthHeight = hPx * 0.29f
            val armLength = hPx * 0.62f
            val armThickness = wPx * 0.026f

            // Recessed vertical pill plinth base (fixed to deck)
            val plinthLeft = pivotX - plinthWidth / 2f
            val plinthTop = pivotY - plinthHeight * 0.32f
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.40f),
                topLeft = Offset(plinthLeft + 1.5.dp.toPx(), plinthTop + 2.dp.toPx()),
                size = Size(plinthWidth, plinthHeight),
                cornerRadius = CornerRadius(plinthWidth / 2f, plinthWidth / 2f)
            )
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF2B2C2F), Color(0xFF1F2023))
                ),
                topLeft = Offset(plinthLeft, plinthTop),
                size = Size(plinthWidth, plinthHeight),
                cornerRadius = CornerRadius(plinthWidth / 2f, plinthWidth / 2f)
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.09f),
                topLeft = Offset(plinthLeft, plinthTop),
                size = Size(plinthWidth, plinthHeight),
                cornerRadius = CornerRadius(plinthWidth / 2f, plinthWidth / 2f),
                style = Stroke(width = 1.dp.toPx())
            )

            // Rotating tonearm shadow
            rotate(degrees = armAngle, pivot = Offset(pivotX + 6.dp.toPx(), pivotY + 10.dp.toPx())) {
                drawLine(
                    color = Color.Black.copy(alpha = 0.32f),
                    start = Offset(pivotX + 6.dp.toPx(), pivotY + 10.dp.toPx()),
                    end = Offset(pivotX + 6.dp.toPx(), pivotY + armLength * 0.86f + 10.dp.toPx()),
                    strokeWidth = armThickness * 1.35f
                )
            }

            // Rotating brushed metallic silver arm + black pivot + angled headshell
            rotate(degrees = armAngle, pivot = Offset(pivotX, pivotY)) {
                // Brushed aluminum cylindrical arm shaft
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xFF47494D),
                            Color(0xFFC5C8CE),
                            Color(0xFFF3F4F6),
                            Color(0xFFA2A5AC),
                            Color(0xFF393B3F)
                        ),
                        startX = pivotX - armThickness / 2f,
                        endX = pivotX + armThickness / 2f
                    ),
                    topLeft = Offset(pivotX - armThickness / 2f, pivotY + armLength * 0.08f),
                    size = Size(armThickness, armLength * 0.72f),
                    cornerRadius = CornerRadius(armThickness / 2f, armThickness / 2f)
                )

                // Dark collar connecting tube to headshell
                val collarTop = pivotY + armLength * 0.74f
                val collarH = armLength * 0.11f
                drawRoundRect(
                    color = Color(0xFF191A1C),
                    topLeft = Offset(pivotX - armThickness * 0.82f, collarTop),
                    size = Size(armThickness * 1.64f, collarH),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )

                // Angled matte-black headshell + cartridge pointing slightly inward toward spindle
                val headPivot = Offset(pivotX, collarTop + collarH * 0.9f)
                rotate(degrees = 20f, pivot = headPivot) {
                    val hw = armThickness * 2.15f
                    val hh = armLength * 0.15f
                    val shellPath = Path().apply {
                        moveTo(headPivot.x - hw * 0.52f, headPivot.y - 2.dp.toPx())
                        lineTo(headPivot.x + hw * 0.52f, headPivot.y - 2.dp.toPx())
                        lineTo(headPivot.x + hw * 0.44f, headPivot.y + hh)
                        lineTo(headPivot.x - hw * 0.44f, headPivot.y + hh)
                        close()
                    }
                    drawPath(shellPath, color = Color(0xFF151618))
                    drawPath(
                        shellPath,
                        color = Color.White.copy(alpha = 0.08f),
                        style = Stroke(width = 0.8.dp.toPx())
                    )
                    // Finger lift lever extending to the right
                    drawLine(
                        color = Color(0xFF1E1F22),
                        start = Offset(headPivot.x + hw * 0.42f, headPivot.y + hh * 0.65f),
                        end = Offset(headPivot.x + hw * 0.92f, headPivot.y + hh * 0.80f),
                        strokeWidth = 2.dp.toPx()
                    )
                    // Stylus tip
                    drawCircle(
                        color = Color(0xFFD0D3D8),
                        radius = 1.6.dp.toPx(),
                        center = Offset(headPivot.x - hw * 0.05f, headPivot.y + hh * 0.86f)
                    )
                }

                // Matte black counterweight / pivot block at the top
                val blockW = plinthWidth * 0.72f
                val blockH = plinthWidth * 0.56f
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF28292D), Color(0xFF121315))
                    ),
                    topLeft = Offset(pivotX - blockW * 0.58f, pivotY - blockH * 0.45f),
                    size = Size(blockW, blockH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.10f),
                    topLeft = Offset(pivotX - blockW * 0.58f, pivotY - blockH * 0.45f),
                    size = Size(blockW, blockH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = Stroke(width = 0.8.dp.toPx())
                )
                // Cylindrical pivot cap
                drawCircle(
                    color = Color(0xFF1B1C1F),
                    radius = blockH * 0.30f,
                    center = Offset(pivotX - blockW * 0.12f, pivotY - blockH * 0.08f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.14f),
                    radius = blockH * 0.30f,
                    center = Offset(pivotX - blockW * 0.12f, pivotY - blockH * 0.08f),
                    style = Stroke(width = 0.9.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun FallbackVinylLabel(songTitle: String, isPlaying: Boolean) {
    val initials = songTitle
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifEmpty { "PT" }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF3E4046),
                        Color(0xFF25262A),
                        Color(0xFF18191C)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = r * 0.82f,
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.05f),
                radius = r * 0.62f,
                style = Stroke(width = 0.75.dp.toPx())
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "PIXELTUNE",
                color = PtColors.TextMuted,
                fontSize = 7.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = initials,
                color = PtColors.TextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(if (isPlaying) PtColors.LedGreen else PtColors.LedOff)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "33⅓ RPM",
                    color = PtColors.TextMuted,
                    fontSize = 7.sp,
                    letterSpacing = 1.sp
                )
            }
        }
    }
}

/**
 * Tactile pill-shaped hardware button matching the bottom control row in the reference photo.
 */
@Composable
fun HardwarePillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonWidth: Dp = 64.dp,
    buttonHeight: Dp = 28.dp,
    label: String? = null,
    icon: ImageVector? = null,
    showLed: Boolean = false,
    ledActive: Boolean = false,
    ledColor: Color = PtColors.LedGreen,
    contentDescription: String? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressOffset by animateDpAsState(
        targetValue = if (pressed) 1.5.dp else 0.dp,
        animationSpec = tween(durationMillis = 60),
        label = "pillPress"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Recessed shadow well + raised tactile cap
        Box(
            modifier = Modifier
                .width(buttonWidth + 2.dp)
                .height(buttonHeight + 3.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF141517).copy(alpha = 0.85f))
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                ),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier
                    .offset(y = pressOffset)
                    .width(buttonWidth)
                    .height(buttonHeight)
                    .shadow(
                        elevation = if (pressed) 1.dp else 5.dp,
                        shape = RoundedCornerShape(50),
                        ambientColor = Color.Black,
                        spotColor = Color.Black
                    )
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.verticalGradient(
                            colors = if (pressed) {
                                listOf(Color(0xFF1F2023), Color(0xFF27282B))
                            } else {
                                listOf(Color(0xFF343539), Color(0xFF222326))
                            }
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = if (pressed) {
                                listOf(Color(0xFF141517), Color(0xFF3A3C40))
                            } else {
                                listOf(Color(0xFF55575D), Color(0xFF111214))
                            }
                        ),
                        shape = RoundedCornerShape(50)
                    )
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (showLed) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (ledActive) ledColor else PtColors.LedOff)
                )
                Spacer(Modifier.width(5.dp))
            }
            if (label != null) {
                Text(
                    text = label,
                    color = PtColors.TextPrimary.copy(alpha = 0.88f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.6.sp,
                    maxLines = 1
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = PtColors.TextPrimary.copy(alpha = 0.90f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun ArtworkThumbnail(
    song: Song,
    context: android.content.Context,
    size: Dp = 48.dp,
    cornerRadius: Dp = 12.dp,
    isActive: Boolean = false
) {
    val artwork = rememberSongArtwork(context = context, song = song, sizePx = 192)
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF36373B), Color(0xFF212225))
                )
            )
            .border(
                width = if (isActive) 1.dp else 0.75.dp,
                color = if (isActive) PtColors.LedGreen.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(cornerRadius)
            ),
        contentAlignment = Alignment.Center
    ) {
        if (artwork != null) {
            Image(
                bitmap = artwork.asImageBitmap(),
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                tint = if (isActive) PtColors.LedGreen else PtColors.TextSecondary,
                modifier = Modifier.size(size * 0.44f)
            )
        }
    }
}
