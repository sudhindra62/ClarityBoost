package com.clarityboost.app.presentation.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

data class SparkleParticle(
    val angleRad: Float,
    val distanceFraction: Float,
    val size: Float,
    val color: Color,
    val rotationSpeed: Float
)

@Composable
fun CelebrationSparkles(
    modifier: Modifier = Modifier,
    message: String = "Enhancement Complete!"
) {
    val transition = rememberInfiniteTransition(label = "sparkles")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "progress"
    )

    val particles = remember {
        listOf(
            SparkleParticle(0.2f, 0.75f, 10f, Color(0xFFFFD700), 120f),
            SparkleParticle(0.9f, 0.85f, 7f, Color(0xFFA855F7), -180f),
            SparkleParticle(1.7f, 0.65f, 12f, Color(0xFF38BDF8), 90f),
            SparkleParticle(2.5f, 0.90f, 8f, Color(0xFFF43F5E), -150f),
            SparkleParticle(3.4f, 0.70f, 11f, Color(0xFFFFD700), 200f),
            SparkleParticle(4.2f, 0.80f, 9f, Color(0xFF4ADE80), -110f),
            SparkleParticle(5.0f, 0.60f, 8f, Color(0xFFA855F7), 160f),
            SparkleParticle(5.8f, 0.95f, 12f, Color(0xFF38BDF8), -90f)
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(80.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = minOf(size.width, size.height) * 0.45f

            particles.forEach { p ->
                val currentDist = maxRadius * p.distanceFraction * ((progress + 0.3f) % 1f)
                val alpha = (1f - (currentDist / maxRadius)).coerceIn(0f, 1f)
                val x = center.x + currentDist * cos(p.angleRad)
                val y = center.y + currentDist * sin(p.angleRad)
                val rotation = progress * p.rotationSpeed

                rotate(rotation, Offset(x, y)) {
                    drawStar(
                        center = Offset(x, y),
                        size = p.size,
                        color = p.color.copy(alpha = alpha)
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = Color(0xFFFFD700),
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = Color(0xFFFFD700),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

private fun DrawScope.drawStar(center: Offset, size: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - size)
        lineTo(center.x + size * 0.3f, center.y - size * 0.3f)
        lineTo(center.x + size, center.y)
        lineTo(center.x + size * 0.3f, center.y + size * 0.3f)
        lineTo(center.x, center.y + size)
        lineTo(center.x - size * 0.3f, center.y + size * 0.3f)
        lineTo(center.x - size, center.y)
        lineTo(center.x - size * 0.3f, center.y - size * 0.3f)
        close()
    }
    drawPath(path, color)
}
