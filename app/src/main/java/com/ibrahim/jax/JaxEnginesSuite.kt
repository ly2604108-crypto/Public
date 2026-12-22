package com.ibrahim.jax

import kotlin.math.pow

data class SpatialMemoryNode(
    val id: String,
    val label: String,
    val lat: Double,
    val lon: Double,
    val radiusMeters: Double = 150.0
)

data class BlackBoxReport(
    val batteryPct: Int,
    val lat: Double,
    val lon: Double,
    val lastCommands: List<String>,
    val smsDraft: String
)

data class ClimateFingerprint(
    val sessionId: String,
    val tempC: Double,
    val humidityPct: Double,
    val windKmh: Double,
    val altitudeM: Double
)

object JaxEnginesSuite {
    private val spatialNodes = mutableListOf<SpatialMemoryNode>()
    private val climateLog = mutableListOf<ClimateFingerprint>()

    fun addSpatialNode(node: SpatialMemoryNode) {
        spatialNodes.removeAll { it.id == node.id }
        spatialNodes += node
    }

    fun nearbyMemories(lat: Double, lon: Double): List<SpatialMemoryNode> =
        spatialNodes.filter { haversineMeters(lat, lon, it.lat, it.lon) <= it.radiusMeters }

    fun createBlackBox(batteryPct: Int, lat: Double, lon: Double, lastCommands: List<String>): BlackBoxReport {
        val cmds = lastCommands.takeLast(5)
        val sms = "JAX SOS | BAT:${batteryPct}% | LOC:${"%.4f".format(lat)},${"%.4f".format(lon)} | LAST:${cmds.lastOrNull() ?: "none"}"
        return BlackBoxReport(batteryPct, lat, lon, cmds, sms)
    }

    fun fieldSandboxMetrics(
        altitudeM: Double,
        tempC: Double,
        humidityPct: Double,
        windKmh: Double
    ): Map<String, Double> {
        val dew = localDewPointC(tempC, humidityPct)
        val visibilityKm = (20.0 * (1.0 - (humidityPct / 140.0))).coerceIn(0.5, 30.0)
        val evaporationIndex = ((tempC + 10.0) * (1.0 - humidityPct / 120.0) * (1.0 + windKmh / 40.0)).coerceAtLeast(0.0)
        val batteryEff = localBatteryEfficiencyPct(tempC).toDouble()
        val pressureRatio = (1.0 - 2.25577e-5 * altitudeM).pow(5.25588).coerceIn(0.4, 1.05)
        return mapOf(
            "dewPointC" to dew,
            "visibilityKm" to visibilityKm,
            "evaporationIndex" to evaporationIndex,
            "batteryEfficiencyPct" to batteryEff,
            "airPressureRatio" to pressureRatio
        )
    }

    fun focusLoadRecommendation(rapidCommandCount: Int, avgComplexity: Int): String =
        if (rapidCommandCount >= 12 && avgComplexity >= 3) {
            "اقتراح الموجة الصامتة: جدولة المهام غير العاجلة للراحة"
        } else {
            "حمل التركيز ضمن الحدود الطبيعية"
        }

    fun recordClimate(fp: ClimateFingerprint) {
        climateLog += fp
    }

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = kotlin.math.sin(dLat / 2).pow(2) +
            kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
            kotlin.math.sin(dLon / 2).pow(2)
        return 2 * r * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
    }
}


private fun localDewPointC(tempC: Double, humidityPct: Double): Double {
    val rh = humidityPct.coerceIn(1.0, 100.0)
    val a = 17.27
    val b = 237.7
    val alpha = ((a * tempC) / (b + tempC)) + kotlin.math.ln(rh / 100.0)
    return (b * alpha) / (a - alpha)
}

private fun localBatteryEfficiencyPct(tempC: Double): Int {
    val factor = when {
        tempC < 0.0 -> 0.72 + (tempC + 20.0).coerceAtLeast(0.0) * 0.01
        tempC > 35.0 -> 1.0 - ((tempC - 35.0) * 0.015)
        else -> 1.0
    }
    return (factor.coerceIn(0.5, 1.0) * 100.0).toInt()
}
