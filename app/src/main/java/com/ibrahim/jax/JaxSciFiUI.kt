package com.ibrahim.jax

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun JaxSciFiHudHeader(
    locationLabel: String,
    isLiveLocation: Boolean,
    isListening: Boolean,
    isThinking: Boolean,
    statusText: String,
    timerText: String,
    onOrbClick: () -> Unit,
    onLocationClick: () -> Unit
) {
    val inf = rememberInfiniteTransition(label = "hud")
    val angle by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (isThinking) 1800 else 5500, easing = LinearEasing)),
        label = "rot"
    )
    val pulse by inf.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(if (isListening) 600 else 1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )

    val coreColor = when {
        isListening -> Color(0xFFFF4081)
        isThinking -> Color(0xFF00E5FF)
        timerText.isNotEmpty() -> Color(0xFFFFC107)
        else -> Color(0xFF00E676)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF0D1B2A), Color(0xFF081018))))
            .border(1.dp, coreColor.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isLiveLocation) "🛰️ $locationLabel" else "📍 $locationLabel",
                color = if (isLiveLocation) Color(0xFF00E5FF) else Color(0xFFB0BEC5),
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x2200E5FF))
                    .clickable { onLocationClick() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
            Text(text = statusText, color = coreColor, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }

        Spacer(Modifier.height(6.dp))

        Box(modifier = Modifier.size(86.dp).clickable { onOrbClick() }, contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                drawArc(
                    color = coreColor.copy(alpha = 0.65f),
                    startAngle = angle,
                    sweepAngle = 220f,
                    useCenter = false,
                    topLeft = Offset(4f, 4f),
                    size = Size(size.width - 8f, size.height - 8f),
                    style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = Color(0xFF00E5FF).copy(alpha = 0.45f),
                    startAngle = -angle * 1.4f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(14f, 14f),
                    size = Size(size.width - 28f, size.height - 28f),
                    style = Stroke(width = 2.5f, cap = StrokeCap.Round)
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(coreColor.copy(alpha = 0.9f), coreColor.copy(alpha = 0.15f), Color.Transparent)),
                    radius = r * 0.62f * pulse
                )
                drawCircle(color = coreColor, radius = r * 0.24f * pulse)
            }
            if (timerText.isNotEmpty()) {
                Text(timerText, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
