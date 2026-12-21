package com.triple.browser.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
fun FloatingTopControls(
    onOpenDrawer: () -> Unit,
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    val dragModifier = Modifier
        .offset { IntOffset(dragOffset.x.roundToInt(), dragOffset.y.roundToInt()) }
        .pointerInput(Unit) {
            detectDragGesturesAfterLongPress(
                onDrag = { change, dragAmount ->
                    change.consume()
                    dragOffset += dragAmount
                }
            )
        }

    val containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.62f)
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val iconTint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)

    val transition = rememberInfiniteTransition(label = "menuLoadingRotation")
    val rotation = if (isLoading) {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "menuLoadingRotation"
        ).value
    } else {
        0f
    }

    Surface(
        modifier = modifier.then(dragModifier),
        shape = CircleShape,
        color = containerColor,
        contentColor = iconTint,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 2.dp
    ) {
        IconButton(
            onClick = onOpenDrawer,
            modifier = Modifier.testTag("open_drawer_button")
        ) {
            Canvas(modifier = Modifier.size(23.dp)) {
                val strokeWidth = 2.4.dp.toPx()
                val diameter = size.minDimension - strokeWidth
                val topLeft = Offset(
                    (size.width - diameter) / 2f,
                    (size.height - diameter) / 2f
                )
                for (index in 0..2) {
                    drawArc(
                        color = iconTint,
                        startAngle = rotation + index * 120f + 4f,
                        sweepAngle = 68f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = androidx.compose.ui.geometry.Size(diameter, diameter),
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}
