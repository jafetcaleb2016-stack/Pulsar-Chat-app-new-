package com.example.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MAX_STICKER_DURATION_MS
import com.example.data.model.StickerMotion
import kotlin.math.sin

fun parseHexColor(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}

@Composable
fun AnimatedSoundStickerView(
    stickerId: String,
    title: String,
    emoji: String,
    imageBase64: String,
    bgHex: String,
    motion: StickerMotion,
    durationMs: Long,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 152.dp,
    alwaysAnimatePreview: Boolean = true
) {
    val cappedMs = durationMs.coerceIn(500L, MAX_STICKER_DURATION_MS)
    val durationSec = (cappedMs / 1000.0)
    val accentColor = parseHexColor(bgHex, MaterialTheme.colorScheme.primary)
    val shouldAnimate = isPlaying || alwaysAnimatePreview

    val transition = rememberInfiniteTransition(label = "sticker_motion_$stickerId")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    val bitmap = remember(imageBase64) {
        if (imageBase64.isNotBlank()) {
            try {
                val bytes = Base64.decode(imageBase64, Base64.NO_WRAP)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            } catch (_: Exception) {
                null
            }
        } else null
    }

    val angle = phase * 2f * Math.PI.toFloat()
    val scaleMod = when {
        !shouldAnimate -> 1f
        motion == StickerMotion.PULSE -> 1f + 0.11f * sin(angle)
        motion == StickerMotion.NEON_WAVE -> 1f + 0.06f * sin(angle)
        else -> 1f
    }
    val offsetY = when {
        !shouldAnimate -> 0f
        motion == StickerMotion.BOUNCE -> -kotlin.math.abs(sin(angle)) * 12f
        motion == StickerMotion.FLOAT -> sin(angle) * 7f
        else -> 0f
    }
    val offsetX = when {
        !shouldAnimate -> 0f
        motion == StickerMotion.SHAKE -> sin(angle * 3f) * 6f
        else -> 0f
    }
    val rotation = when {
        !shouldAnimate -> 0f
        motion == StickerMotion.SPIN -> phase * 360f
        else -> 0f
    }

    Column(
        modifier = modifier
            .width(sizeDp)
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        accentColor.copy(alpha = 0.24f),
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.88f)
                    )
                )
            )
            .border(
                width = if (isPlaying) 2.dp else 1.dp,
                color = if (isPlaying) accentColor else accentColor.copy(alpha = 0.45f),
                shape = RoundedCornerShape(22.dp)
            )
            .clickable { onTogglePlay() }
            .padding(10.dp)
            .testTag("sound_sticker_$stickerId"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(sizeDp - 44.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(accentColor.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            if (motion == StickerMotion.NEON_WAVE && shouldAnimate) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val r1 = (size.minDimension * 0.35f) + (phase * size.minDimension * 0.18f)
                    drawCircle(
                        color = accentColor.copy(alpha = (1f - phase) * 0.45f),
                        radius = r1,
                        center = Offset(size.width / 2f, size.height / 2f)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .offset(x = offsetX.dp, y = offsetY.dp)
                    .scale(scaleMod)
                    .rotate(rotation),
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(sizeDp - 54.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                } else {
                    Text(
                        text = emoji.ifBlank { "🎵" },
                        fontSize = 48.sp
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = if (isPlaying) accentColor else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .size(28.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Detener sonido" else "Reproducir sticker",
                        tint = if (isPlaying) Color.Black else accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(2.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = String.format("%.1fs • %s", durationSec, motion.labelEs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
