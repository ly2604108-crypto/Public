package com.ibrahim.jax

data class MacroSnapshot(
    val id: String,
    val timestampMs: Long,
    val note: String,
    val steps: List<String>
)

data class PulsePacket(
    val senderId: String,
    val payloadType: String,
    val encodedData: String,
    val createdAtMs: Long
)

object JaxMacroEngine {
    private val historyCounts = mutableMapOf<String, Int>()
    private val snapshots = ArrayDeque<MacroSnapshot>()

    fun evaluateConditionalMacro(
        expression: String,
        batteryPct: Int,
        isOnline: Boolean
    ): List<String> {
        // صيغة مبسطة: خطوة1 > إذا الطاقة < 20 نفذ الظل > وإلا نفذ المسارات
        val parts = expression.split(">").map { it.trim() }.filter { it.isNotEmpty() }
        val result = mutableListOf<String>()
        for (part in parts) {
            when {
                part.startsWith("إذا الطاقة <") -> {
                    val threshold = part.removePrefix("إذا الطاقة <").substringBefore(" ").trim().toIntOrNull() ?: 20
                    if (batteryPct < threshold) result += part.substringAfter("نفذ").trim()
                }
                part.startsWith("وإلا") -> {
                    if (result.isEmpty()) result += part.removePrefix("وإلا").substringAfter("نفذ").trim()
                }
                else -> result += part
            }
        }
        if (result.isEmpty() && !isOnline) result += "offline_core_fallback"
        return result
    }

    fun recordSequence(sequenceKey: String): String? {
        val next = (historyCounts[sequenceKey] ?: 0) + 1
        historyCounts[sequenceKey] = next
        return if (next >= 3) "اقترح اختصاراً للسلسلة: $sequenceKey" else null
    }

    fun selectRoute(batteryPct: Int, networkQualityPct: Int): String = when {
        batteryPct < 20 || networkQualityPct < 25 -> "LOCAL_COMPRESSED"
        networkQualityPct < 60 -> "HYBRID_CACHED"
        else -> "CLOUD_FULL"
    }

    fun saveSnapshot(id: String, note: String, steps: List<String>, nowMs: Long) {
        if (snapshots.size >= 20) snapshots.removeFirst()
        snapshots.addLast(MacroSnapshot(id, nowMs, note, steps))
    }

    fun rollbackLast(): MacroSnapshot? =
        if (snapshots.isNotEmpty()) snapshots.removeLast() else null

    fun sensorTriggerAction(
        doubleShake: Boolean,
        faceDown: Boolean,
        speedKmh: Float
    ): String? = when {
        faceDown -> "SILENT_WAVE"
        doubleShake -> "STEALTH_GHOST"
        speedKmh > 45f -> "FIELD_MODE"
        else -> null
    }

    fun buildPulsePacket(sender: String, payloadType: String, raw: String, nowMs: Long): PulsePacket =
        PulsePacket(
            senderId = sender,
            payloadType = payloadType,
            encodedData = raw.reversed().encodeToByteArray().joinToString("") { "%02x".format(it) },
            createdAtMs = nowMs
        )
}
