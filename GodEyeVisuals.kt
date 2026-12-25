package com.godeye.jarvis.ui.components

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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.godeye.jarvis.ui.theme.ElectricBlue
import com.godeye.jarvis.ui.theme.NeonCyan
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun JarvisCoreAnimation(
    isListening: Boolean,
    modifier: Modifier = Modifier.size(210.dp)
) {
    val infinite = rememberInfiniteTransition(label = "jarvis_core")
    val angleOuter by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (isListening) 3500 else 10000, easing = LinearEasing)),
        label = "outer"
    )
    val angleInner by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(if (isListening) 2200 else 7000, easing = LinearEasing)),
        label = "inner"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            tween(if (isListening) 650 else 1600, easing = LinearEasing),
            RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Canvas(modifier = modifier) {
        val c = center
        val r = size.minDimension / 2f

        // Radial Glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    NeonCyan.copy(alpha = if (isListening) 0.35f else 0.18f),
                    ElectricBlue.copy(alpha = 0.08f),
                    Color.Transparent
                ),
                center = c,
                radius = r * pulse
            ),
            radius = r * pulse,
            center = c
        )

        // Outer segmented ring
        rotate(angleOuter, c) {
            for (i in 0 until 6) {
                drawArc(
                    color = NeonCyan.copy(alpha = 0.8f),
                    startAngle = i * 60f,
                    sweepAngle = 36f,
                    useCenter = false,
                    topLeft = Offset(c.x - r * 0.90f, c.y - r * 0.90f),
                    size = Size(r * 1.80f, r * 1.80f),
                    style = Stroke(width = 4f, cap = StrokeCap.Round)
                )
            }
        }

        // Rotating wire globe meridians
        rotate(angleInner, c) {
            val gr = r * 0.68f
            drawCircle(
                color = ElectricBlue.copy(alpha = 0.45f),
                radius = gr,
                center = c,
                style = Stroke(width = 2f)
            )
            drawOval(
                color = NeonCyan.copy(alpha = 0.35f),
                topLeft = Offset(c.x - gr * 0.45f, c.y - gr),
                size = Size(gr * 0.90f, gr * 2f),
                style = Stroke(width = 1.5f)
            )
            drawOval(
                color = NeonCyan.copy(alpha = 0.35f),
                topLeft = Offset(c.x - gr, c.y - gr * 0.42f),
                size = Size(gr * 2f, gr * 0.84f),
                style = Stroke(width = 1.5f)
            )
        }

        // Core eye
        drawCircle(
            color = if (isListening) NeonCyan else ElectricBlue,
            radius = r * 0.22f * pulse,
            center = c
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.85f),
            radius = r * 0.08f,
            center = c
        )
    }
}

@Composable
fun MiniRadar(modifier: Modifier = Modifier.size(64.dp)) {
    val infinite = rememberInfiniteTransition(label = "radar")
    val sweep by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
        label = "sweep"
    )
    Canvas(modifier = modifier) {
        val r = size.minDimension / 2f
        drawCircle(color = NeonCyan.copy(alpha = 0.25f), radius = r, style = Stroke(2f))
        drawCircle(color = NeonCyan.copy(alpha = 0.2f), radius = r * 0.6f, style = Stroke(1.5f))
        drawLine(NeonCyan.copy(alpha = 0.2f), Offset(0f, center.y), Offset(size.width, center.y), 1f)
        drawLine(NeonCyan.copy(alpha = 0.2f), Offset(center.x, 0f), Offset(center.x, size.height), 1f)
        val rad = sweep * PI / 180.0
        drawLine(
            color = NeonCyan,
            start = center,
            end = Offset(
                center.x + (cos(rad) * r).toFloat(),
                center.y + (sin(rad) * r).toFloat()
            ),
            strokeWidth = 3f
        )
    }
}

@Composable
fun VoiceWaveform(active: Boolean, modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "wave")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)),
        label = "phase"
    )
    Canvas(modifier = modifier) {
        val bars = 24
        val barWidth = size.width / (bars * 1.8f)
        val gap = size.width / bars
        for (i in 0 until bars) {
            val amp = if (active) (0.3f + 0.65f * kotlin.math.abs(sin(phase + i * 0.45f))) else 0.12f
            val h = size.height * amp
            val x = i * gap + barWidth / 2f
            drawLine(
                color = if (active) NeonCyan else ElectricBlue.copy(alpha = 0.5f),
                start = Offset(x, (size.height - h) / 2f),
                end = Offset(x, (size.height + h) / 2f),
                strokeWidth = barWidth,
                cap = StrokeCap.Round
            )
        }
    }
}
