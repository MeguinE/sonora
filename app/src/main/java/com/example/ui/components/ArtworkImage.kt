package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.TrackEntity
import com.example.player.MediaItemMapper
import java.io.File

@Composable
fun TrackArtwork(
    track: TrackEntity?,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    contentDescription: String? = null
) {
    val resId = MediaItemMapper.resolveArtworkDrawableRes(track?.artworkResName)
    val artworkModel: Any? = track?.artworkPath?.takeIf { it.isNotBlank() }?.let { path ->
        if (path.startsWith("content://") || path.startsWith("file://")) {
            android.net.Uri.parse(path)
        } else {
            File(path).takeIf { it.exists() }
        }
    }
    val accent = Color(track?.accentHex ?: 0xFFFF6D5AL)

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.30f),
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        when {
            resId != null -> {
                Image(
                    painter = painterResource(id = resId),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            artworkModel != null -> {
                val context = LocalContext.current
                val request = remember(artworkModel) {
                    ImageRequest.Builder(context)
                        .data(artworkModel)
                        .size(512)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Rounded.Album,
                    contentDescription = contentDescription,
                    tint = accent.copy(alpha = 0.9f),
                    modifier = Modifier.fillMaxSize(0.54f)
                )
            }
        }
    }
}

@Composable
fun VinylHeroArtwork(
    track: TrackEntity?,
    modifier: Modifier = Modifier,
    showCenterJewel: Boolean = true,
    showOuterAura: Boolean = true,
    contentDescription: String? = null
) {
    val accent = Color(track?.accentHex ?: 0xFFFF6D5AL)
    val rimHighlight = Color.White.copy(alpha = 0.28f)
    val vinylBase = Color(0xFF101219)

    Box(
        modifier = modifier.then(
            if (showOuterAura) {
                Modifier.drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.36f),
                                accent.copy(alpha = 0.12f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = size.minDimension * 0.58f
                        ),
                        radius = size.minDimension * 0.58f,
                        center = center
                    )
                }
            } else Modifier
        ),
        contentAlignment = Alignment.Center
    ) {
        // Outer grooved vinyl disc rim
        Box(
            modifier = Modifier
                .fillMaxSize(0.94f)
                .shadow(
                    elevation = 24.dp,
                    shape = CircleShape,
                    ambientColor = accent,
                    spotColor = accent
                )
                .clip(CircleShape)
                .background(
                    Brush.sweepGradient(
                        colors = listOf(
                            vinylBase,
                            Color(0xFF1C202C),
                            vinylBase,
                            Color(0xFF222736),
                            vinylBase
                        )
                    )
                )
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            rimHighlight,
                            accent.copy(alpha = 0.45f),
                            Color.White.copy(alpha = 0.08f)
                        )
                    ),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            // Static fine concentric vinyl grooves (no continuous animation overhead)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val outerR = size.minDimension / 2f
                val grooveRadii = listOf(0.96f, 0.92f, 0.88f)
                grooveRadii.forEachIndexed { idx, factor ->
                    drawCircle(
                        color = if (idx % 2 == 0) {
                            Color.White.copy(alpha = 0.07f)
                        } else {
                            Color.Black.copy(alpha = 0.35f)
                        },
                        radius = outerR * factor,
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
                // Subtle diagonal specular light sheen across the vinyl collar
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    ),
                    start = Offset(0f, size.height * 0.25f),
                    end = Offset(size.width, size.height * 0.75f),
                    strokeWidth = size.minDimension * 0.14f
                )
            }

            // Inner circular album cover framed by a glowing accent ring
            Box(
                modifier = Modifier
                    .fillMaxSize(0.82f)
                    .clip(CircleShape)
                    .border(
                        width = 2.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.85f),
                                Color.White.copy(alpha = 0.35f),
                                accent.copy(alpha = 0.45f)
                            )
                        ),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                TrackArtwork(
                    track = track,
                    shape = CircleShape,
                    contentDescription = contentDescription,
                    modifier = Modifier.fillMaxSize()
                )

                if (showCenterJewel) {
                    // Subtle frosted metallic spindle hub
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC12151E))
                            .border(1.2.dp, Color.White.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.background)
                                .border(0.8.dp, accent.copy(alpha = 0.7f), CircleShape)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PlayingEqualizerBars(
    isPlaying: Boolean,
    color: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    val heights: List<Float> = if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "eq")
        val bar1 by transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(360, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar1"
        )
        val bar2 by transition.animateFloat(
            initialValue = 0.9f,
            targetValue = 0.2f,
            animationSpec = infiniteRepeatable(
                animation = tween(480, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar2"
        )
        val bar3 by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.85f,
            animationSpec = infiniteRepeatable(
                animation = tween(410, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar3"
        )
        listOf(bar1, bar2, bar3)
    } else {
        listOf(0.4f, 0.7f, 0.35f)
    }

    Row(
        modifier = modifier.height(16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        heights.forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((16f * fraction).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

fun formatDuration(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%02d:%02d".format(minutes, seconds)
}
