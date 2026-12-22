package com.ibrahim.jax

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

object JaxLiveBridge {
    private const val PREFS_NAME = "jax_live_prefs"
    private const val KEY_BLACKBOX = "last_blackbox_sms"
    private const val KEY_SPATIAL = "spatial_nodes_raw"

    fun readBatteryPct(context: Context): Int {
        return runCatching {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level >= 0 && scale > 0) (level * 100) / scale else 100
        }.getOrDefault(100)
    }

    fun persistBlackBox(context: Context, report: BlackBoxReport) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BLACKBOX, report.smsDraft)
            .apply()
    }

    fun loadLastBlackBoxSms(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_BLACKBOX, "") ?: ""
    }

    fun saveSpatialNote(context: Context, id: String, label: String, lat: Double, lon: Double) {
        val node = SpatialMemoryNode(id = id, label = label, lat = lat, lon = lon)
        JaxEnginesSuite.addSpatialNode(node)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prev = prefs.getString(KEY_SPATIAL, "") ?: ""
        val entry = "$id|$label|$lat|$lon"
        val updated = (prev.split("\n").filter { it.isNotBlank() && !it.startsWith("$id|") } + entry)
            .takeLast(50)
            .joinToString("\n")
        prefs.edit().putString(KEY_SPATIAL, updated).apply()
    }

    fun restoreSpatialNotes(context: Context) {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SPATIAL, "") ?: return
        raw.split("\n").filter { it.isNotBlank() }.forEach { line ->
            val parts = line.split("|")
            if (parts.size >= 4) {
                val lat = parts[2].toDoubleOrNull() ?: return@forEach
                val lon = parts[3].toDoubleOrNull() ?: return@forEach
                JaxEnginesSuite.addSpatialNode(
                    SpatialMemoryNode(id = parts[0], label = parts[1], lat = lat, lon = lon)
                )
            }
        }
    }

    fun dispatchCommand(
        context: Context,
        rawInput: String,
        batteryPct: Int,
        lat: Double,
        lon: Double,
        isOnline: Boolean
    ): String? {
        val trimmed = rawInput.trim()
        val lower = trimmed.lowercase()
        if (
            lower.contains("بلوتوث") ||
            lower.contains("bluetooth")
        ) {
            val wantOff = lower.contains("اطف") || lower.contains("ايقاف") || lower.contains("إيقاف") || lower.contains("off") || lower.contains("disable")
            return try {
                val intent = if (wantOff) {
                    android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
                } else {
                    android.content.Intent(android.bluetooth.BluetoothAdapter.ACTION_REQUEST_ENABLE)
                }
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                if (wantOff) "تم فتح إعدادات البلوتوث لإيقافه." else "تم طلب تفعيل البلوتوث عبر النظام."
            } catch (_: SecurityException) {
                val fallback = android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
                "تم فتح إعدادات البلوتوث (يرجى منح إذن BLUETOOTH_CONNECT)."
            } catch (e: Exception) {
                "تعذر التحكم بالبلوتوث: ${e.message ?: "خطأ غير معروف"}"
            }
        }
        return when {
            trimmed.startsWith("ماكرو:") -> {
                val expr = trimmed.removePrefix("ماكرو:").trim()
                val steps = JaxMacroEngine.evaluateConditionalMacro(expr, batteryPct, isOnline)
                JaxMacroEngine.saveSnapshot("snap_${System.currentTimeMillis()}", expr, steps, System.currentTimeMillis())
                "تنفيذ الماكرو: ${steps.joinToString(" -> ")}"
            }
            trimmed == "تراجع:" -> {
                val prev = JaxMacroEngine.rollbackLast()
                if (prev != null) "تم التراجع عن: ${prev.note}" else "لا توجد لقطة محفوظة للتراجع"
            }
            trimmed.startsWith("سيناريو:") -> {
                val topic = trimmed.removePrefix("سيناريو:").trim()
                JaxHyperCoreSuite.simulateRipples(topic)
                    .joinToString("\n") { "• ${it.pathName}: ${it.h24} | ${it.d30} | خطر: ${it.pointOfNoReturn}" }
            }
            trimmed.startsWith("نقد:") -> {
                val idea = trimmed.removePrefix("نقد:").trim()
                JaxHyperCoreSuite.devilsAdvocate(idea)
                    .joinToString("\n") { "• ${it.first}: ${it.second}" }
            }
            trimmed.startsWith("ربط:") -> {
                val parts = trimmed.removePrefix("ربط:").split(" و ", ",", "×").map { it.trim() }.filter { it.isNotEmpty() }
                val a = parts.getOrElse(0) { "الزراعة" }
                val b = parts.getOrElse(1) { "الأنظمة" }
                JaxHyperCoreSuite.synthesizeIdea(a, b)
            }
            trimmed.startsWith("فحص:") -> {
                val m = JaxEnginesSuite.fieldSandboxMetrics(
                    altitudeM = 1850.0,
                    tempC = 18.0,
                    humidityPct = 55.0,
                    windKmh = 10.0
                )
                "ندى ${"%.1f".format(m["dewPointC"] ?: 0.0)}°C | رؤية ${"%.1f".format(m["visibilityKm"] ?: 0.0)} كم | بطارية ${(m["batteryEfficiencyPct"] ?: 100.0).toInt()}%"
            }
            trimmed == "صندوق:" -> {
                val box = JaxEnginesSuite.createBlackBox(batteryPct, lat, lon, listOf(trimmed))
                persistBlackBox(context, box)
                box.smsDraft
            }
            else -> null
        }
    }
}
