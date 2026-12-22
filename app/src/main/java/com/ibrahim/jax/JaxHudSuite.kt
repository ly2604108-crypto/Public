package com.ibrahim.jax

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

data class JaxHudState(
    val voiceStressScore: Float = 0f,
    val stealthGhostMode: Boolean = false,
    val arLat: Double = 15.47,
    val arLon: Double = 43.54,
    val arPitchDeg: Float = 0f,
    val compassHeadingDeg: Float = 0f,
    val solarElevationDeg: Float = 12f,
    val lunarPhaseLabel: String = "هلال",
    val nearbySignalsCount: Int = 0,
    val envCondition: String = "steady"
)

object JaxHudEngine {
    fun bioSonarColor(stress: Float): Color = when {
        stress >= 0.75f -> Color(0xFFFF3B30)
        stress >= 0.4f -> Color(0xFFFF9F0A)
        else -> Color(0xFF30D158)
    }

    fun shouldUseUltraBrief(stress: Float): Boolean = stress >= 0.65f

    fun environmentThemeColors(condition: String, stealth: Boolean): Pair<Color, Color> {
        if (stealth) return Color(0xFF190404) to Color(0xFFFF5252)
        return when (condition.lowercase()) {
            "rain", "night" -> Color(0xFF0E2233) to Color(0xFF64D2FF)
            "sun", "hot" -> Color(0xFF2B210B) to Color(0xFFFFD60A)
            else -> Color(0xFF0F241D) to Color(0xFF64DFB0)
        }
    }

    fun adaptiveTelemetryText(hourOfDay: Int, speedKmh: Float, batteryPct: Int): String = when {
        batteryPct <= 15 -> "تحذير طاقة: إغلاق متوقع خلال ${batteryPct * 2} د"
        speedKmh > 12f -> "وضع الحركة: سرعة ${speedKmh.toInt()} كم/س"
        hourOfDay in 5..11 -> "ملخص الصباح: جاهزية عالية ومتابعة الطقس"
        else -> "النبض العصبي: مستقر"
    }

    fun solarAzimuthEstimate(hourDecimal: Double): Double =
        ((hourDecimal - 6.0) / 12.0) * 180.0

    fun radarPointOffset(distanceNorm: Float, angleDeg: Float): Pair<Float, Float> {
        val rad = Math.toRadians(angleDeg.toDouble())
        val r = distanceNorm.coerceIn(0f, 1f)
        return (cos(rad) * r).toFloat() to (sin(rad) * r).toFloat()
    }
}

@Composable
fun JaxHudSuitePanel(
    state: JaxHudState,
    hourOfDay: Int,
    speedKmh: Float,
    batteryPct: Int,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = JaxHudEngine.environmentThemeColors(state.envCondition, state.stealthGhostMode)
    val sonar = JaxHudEngine.bioSonarColor(state.voiceStressScore)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(bg, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = if (state.stealthGhostMode) "STEALTH HUD" else "JAX HUD",
                color = fg,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "● SONAR ${(state.voiceStressScore * 100).toInt()}%",
                color = sonar,
                fontSize = 12.sp
            )
        }
        Text(
            text = JaxHudEngine.adaptiveTelemetryText(hourOfDay, speedKmh, batteryPct),
            color = fg,
            fontSize = 11.sp
        )
        Text(
            text = "AR ${"%.2f".format(state.arLat)},${"%.2f".format(state.arLon)} | اتجاه ${state.compassHeadingDeg.toInt()}° | قمر: ${state.lunarPhaseLabel} | إشارات: ${state.nearbySignalsCount}",
            color = fg.copy(alpha = 0.85f),
            fontSize = 10.sp
        )
    }
}

@Composable
fun JaxMiniHudPill(
    label: String,
    stealthMode: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = if (stealthMode) Color(0xFF330606) else Color(0xFF162733)
    val fg = if (stealthMode) Color(0xFFFF7A7A) else Color(0xFF9BE7FF)
    Box(
        modifier = modifier
            .background(bg, RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(text = label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}
