package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight vector-drawn Studio emblem matching the adaptive launcher icon.
 * Renders cleanly at any density with zero bitmap decoding overhead.
 */
@Composable
fun StudioEmblem(
    size: Dp = 28.dp,
    starColor: Color = MaterialTheme.colorScheme.primary,
    sparkColor: Color = MaterialTheme.colorScheme.onBackground,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val outerR = minOf(w, h) * 0.48f
        val innerR = outerR * 0.24f

        val diamond = Path().apply {
            moveTo(cx, cy - outerR)
            lineTo(cx + innerR, cy - innerR)
            lineTo(cx + outerR, cy)
            lineTo(cx + innerR, cy + innerR)
            lineTo(cx, cy + outerR)
            lineTo(cx - innerR, cy + innerR)
            lineTo(cx - outerR, cy)
            lineTo(cx - innerR, cy - innerR)
            close()
        }
        drawPath(diamond, color = starColor)

        val rayLength = outerR * 0.46f
        val strokeWidth = minOf(w, h) * 0.085f
        for (i in 0 until 8) {
            val angleRad = Math.toRadians(i * 45.0)
            val dx = (cos(angleRad) * rayLength).toFloat()
            val dy = (sin(angleRad) * rayLength).toFloat()
            drawLine(
                color = sparkColor,
                start = Offset(cx, cy),
                end = Offset(cx + dx, cy + dy),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
    }
}
