package com.billa.ai.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.billa.ai.data.model.OrbState
import com.billa.ai.ui.theme.CyanGlow
import com.billa.ai.ui.theme.CyanSoft

@Composable
fun BillaOrb(
    state: OrbState,
    audioLevel: Float = 0f,
    size: Dp = 176.dp,
    onClick: () -> Unit = {}
) {
    val transition = rememberInfiniteTransition(label = "jarvis_orb")

    val rotationFast by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    OrbState.THINKING -> 1900
                    OrbState.LISTENING -> 3200
                    OrbState.SPEAKING -> 2600
                    OrbState.IDLE -> 9000
                },
                easing = LinearEasing
            )
        ),
        label = "rot_fast"
    )

    val rotationCounter by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (state == OrbState.IDLE) 14000 else 4200,
                easing = LinearEasing
            )
        ),
        label = "rot_counter"
    )

    val pulse by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    OrbState.LISTENING -> 650
                    OrbState.SPEAKING -> 480
                    OrbState.THINKING -> 750
                    OrbState.IDLE -> 2400
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val coreColor = when (state) {
        OrbState.IDLE -> CyanGlow
        OrbState.LISTENING -> Color(0xFF22D3EE)
        OrbState.THINKING -> Color(0xFF818CF8)
        OrbState.SPEAKING -> Color(0xFF34D399)
    }

    val audioBoost = if (state == OrbState.LISTENING) audioLevel * 0.24f else 0f
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .size(size)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseRadius = this.size.minDimension / 2f

            // Ambient outer halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        coreColor.copy(alpha = 0.34f + audioBoost * 0.3f),
                        coreColor.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseRadius * (pulse + audioBoost)
                ),
                radius = baseRadius * (pulse + audioBoost),
                center = center
            )

            // Outer rotating segmented arc ring
            rotate(degrees = rotationFast, pivot = center) {
                val r = baseRadius * 0.82f
                val stroke = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                val topLeft = Offset(center.x - r, center.y - r)
                val arcSize = Size(r * 2f, r * 2f)
                drawArc(
                    color = coreColor.copy(alpha = 0.9f),
                    startAngle = 0f,
                    sweepAngle = 72f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke
                )
                drawArc(
                    color = CyanSoft.copy(alpha = 0.55f),
                    startAngle = 120f,
                    sweepAngle = 95f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke
                )
                drawArc(
                    color = coreColor.copy(alpha = 0.7f),
                    startAngle = 250f,
                    sweepAngle = 55f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke
                )
            }

            // Inner counter-rotating subtle ring
            rotate(degrees = rotationCounter, pivot = center) {
                val r = baseRadius * 0.67f
                val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                val topLeft = Offset(center.x - r, center.y - r)
                val arcSize = Size(r * 2f, r * 2f)
                for (i in 0 until 6) {
                    drawArc(
                        color = coreColor.copy(alpha = if (i % 2 == 0) 0.6f else 0.25f),
                        startAngle = i * 60f,
                        sweepAngle = 32f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = stroke
                    )
                }
            }

            // Dynamic voice energy ring
            val coreRadius = baseRadius * (0.44f + audioBoost * 0.4f) * (0.94f + (pulse - 0.88f) * 0.35f)
            drawCircle(
                color = coreColor.copy(alpha = 0.22f),
                radius = coreRadius * 1.18f,
                center = center
            )

            // Glowing inner AI sphere
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.95f),
                        coreColor.copy(alpha = 0.9f),
                        coreColor.copy(alpha = 0.35f),
                        Color.Transparent
                    ),
                    center = Offset(center.x - coreRadius * 0.16f, center.y - coreRadius * 0.16f),
                    radius = coreRadius * 1.15f
                ),
                radius = coreRadius,
                center = center
            )
        }
    }
}
