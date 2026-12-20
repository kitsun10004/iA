package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.SparkleBlue
import com.example.ui.theme.SparkleCyan
import com.example.ui.theme.SparkleViolet

/**
 * Crisp cubic-bezier 4-point Gemini sparkle rendered directly on Canvas
 * with zero bitmap allocations — sharp at every density and silky smooth on armeabi-v7a.
 */
@Composable
fun StudioEmblem(
    size: Dp = 28.dp,
    animated: Boolean = false,
    modifier: Modifier = Modifier
) {
    val rotation: Float
    val scale: Float
    if (animated) {
        val transition = rememberInfiniteTransition(label = "sparkle_motion")
        val rot by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "sparkle_rot"
        )
        val sc by transition.animateFloat(
            initialValue = 0.88f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "sparkle_scale"
        )
        rotation = rot
        scale = sc
    } else {
        rotation = 0f
        scale = 1f
    }

    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                rotationZ = rotation
                scaleX = scale
                scaleY = scale
            }
    ) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) * 0.48f
        val c = r * 0.22f

        val sparkle = Path().apply {
            moveTo(cx, cy - r)
            cubicTo(cx + c * 0.3f, cy - c, cx + c, cy - c * 0.3f, cx + r, cy)
            cubicTo(cx + c, cy + c * 0.3f, cx + c * 0.3f, cy + c, cx, cy + r)
            cubicTo(cx - c * 0.3f, cy + c, cx - c, cy + c * 0.3f, cx - r, cy)
            cubicTo(cx - c, cy - c * 0.3f, cx - c * 0.3f, cy - c, cx, cy - r)
            close()
        }

        val brush = Brush.linearGradient(
            colors = listOf(SparkleBlue, SparkleViolet, SparkleCyan),
            start = Offset(0f, 0f),
            end = Offset(w, h)
        )
        drawPath(sparkle, brush = brush)
    }
}

/**
 * Subtle, GPU-friendly radial aura wash inspired by Gemini & Google AI Studio.
 * Uses pure drawBehind gradients with zero bitmaps or blur passes so it runs smoothly on 32-bit ARM.
 */
@Composable
fun Modifier.geminiAuraBackground(): Modifier {
    val dark = LocalIsDarkTheme.current
    val blueAlpha = if (dark) 0.16f else 0.11f
    val violetAlpha = if (dark) 0.12f else 0.08f
    val cyanAlpha = if (dark) 0.10f else 0.07f

    return this.drawBehind {
        val w = size.width
        val h = size.height
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(SparkleBlue.copy(alpha = blueAlpha), Color.Transparent),
                center = Offset(w * 0.18f, h * 0.12f),
                radius = maxOf(w, h) * 0.65f
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(SparkleViolet.copy(alpha = violetAlpha), Color.Transparent),
                center = Offset(w * 0.85f, h * 0.28f),
                radius = maxOf(w, h) * 0.55f
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(SparkleCyan.copy(alpha = cyanAlpha), Color.Transparent),
                center = Offset(w * 0.5f, h * 0.92f),
                radius = maxOf(w, h) * 0.5f
            )
        )
    }
}
