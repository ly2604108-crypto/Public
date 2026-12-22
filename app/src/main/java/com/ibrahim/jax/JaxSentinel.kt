package com.ibrahim.jax

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.BatteryManager
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object JaxSentinel {

    private fun stamp(): String = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date())

    // 1) رادار الندى والضريب المرتبط بالموجة الصامتة
    fun frostDewRadar(
        prefs: SharedPreferences,
        loc: JaxLocationState,
        tasks: List<String>,
        ledgerNet: Double,
        tempC: Double?,
        humidityPct: Int?,
        windKmh: Double?
    ): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val risk = when {
            tempC != null && tempC <= 4.0 -> "مرتفع جداً (احتمال صقيع/ضريب)"
            humidityPct != null && humidityPct >= 85 && (tempC == null || tempC <= 12.0) -> "متوسط إلى مرتفع (ندى/ضباب كثيف)"
            windKmh != null && windKmh >= 30.0 -> "رياح نشطة قد تزيد البرودة"
            else -> "منخفض حالياً"
        }
        val windowNote = if (hour in 2..7) "نافذة الفجر الحساسة نشطة." else "خارج نافذة الفجر."
        val snap = "رادار الضريب: $risk | $windowNote | T=${tempC ?: -1.0}C H=${humidityPct ?: -1}%"
        JaxOmniLayer.saveSilentWave(prefs, loc, tasks, ledgerNet, snap)
        return "❄️ $snap\n• تم تحديث حزمة الموجة الصامتة تلقائياً."
    }

    // 2) مؤشر الضغط الطاقي للهاتف
    fun batteryPressure(context: Context): String {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (scale > 0 && level >= 0) (level * 100) / scale else -1
        val tempC = ((intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0)
        val advice = when {
            pct in 0..15 -> "حرج: أوقف المهام الخلفية وفعّل وضع التوفير."
            tempC >= 42.0 -> "حرارة مرتفعة: أرح الجهاز وأوقف الضغط المستمر."
            else -> "مستقر."
        }
        return "🔋 طاقة النظام: ${pct}% | الحرارة: ${"%.1f".format(tempC)}°C — $advice"
    }

    // 3) كاشف التناقض بين القول والذاكرة
    fun contradictionCheck(prefs: SharedPreferences, plan: String, tasksCount: Int, ledgerNet: Double): String {
        val clean = plan.trim()
        if (clean.isBlank()) return "اكتب الخطة بعد النقطتين: فحص تناقض: ..."
        val lastFail = prefs.getString("last_failure", "none") ?: "none"
        val warnings = mutableListOf<String>()
        if (tasksCount >= 8 && listOf("جديد", "إضافي", "توسع", "مشاريع").any { clean.contains(it) }) {
            warnings.add("لديك $tasksCount مهام مفتوحة؛ إضافة مسار جديد قد يشتت التنفيذ.")
        }
        if (ledgerNet < 0 && listOf("شراء", "استثمار", "ترقية", "صرف").any { clean.contains(it) }) {
            warnings.add("الصافي الحالي سالب (${"%.2f".format(ledgerNet)})؛ راجع السيولة قبل الصرف.")
        }
        if (lastFail != "none" && clean.contains("فوري")) {
            warnings.add("سجل الصندوق الأسود يذكر خطأً سابقاً ($lastFail)؛ فضّل اختباراً مرحلياً.")
        }
        return if (warnings.isEmpty()) "🧭 فحص التناقض: الخطة متسقة مع حالتك الحالية."
        else "🧭 فحص التناقض رصد:\n• " + warnings.joinToString("\n• ")
    }

    // 4) محرك الأثر المتأخر (Lag Simulator)
    fun lagTracker(prefs: SharedPreferences, tasksCount: Int, ledgerNet: Double): String {
        val prevJson = prefs.getString("lag_snapshot", null)
        val nowStamp = stamp()
        val current = JSONObject()
            .put("at", nowStamp)
            .put("tasks", tasksCount)
            .put("net", ledgerNet)
        prefs.edit().putString("lag_snapshot", current.toString()).apply()

        if (prevJson == null) return "⏳ تم تسجيل نقطة الأساس للأثر المتأخر ($nowStamp)."
        return try {
            val prev = JSONObject(prevJson)
            val dTasks = tasksCount - prev.optInt("tasks", tasksCount)
            val dNet = ledgerNet - prev.optDouble("net", ledgerNet)
            "⏳ الأثر المتأخر (منذ ${prev.optString("at")} → $nowStamp):\n• تغيّر المهام: ${if (dTasks >= 0) "+$dTasks" else "$dTasks"}\n• تغيّر الصافي: ${"%.2f".format(dNet)}"
        } catch (_: Exception) {
            "⏳ تعذر مقارنة لقطة الأثر السابقة."
        }
    }

    // 5) سلسلة الأوامر الميدانية (ضوضاء + ثبات + موقع + موجة صامتة)
    fun fieldPipeline(
        context: Context,
        prefs: SharedPreferences,
        loc: JaxLocationState,
        tasks: List<String>,
        ledgerNet: Double
    ): String {
        val noise = JaxScienceEngine.sampleAmbientNoiseDb(context)
        val stability = JaxScienceEngine.getStabilityReport()
        val wave = JaxOmniLayer.saveSilentWave(prefs, loc, tasks, ledgerNet, "$noise | $stability")
        return buildString {
            appendLine("⚡ السلسلة الميدانية (${stamp()}):")
            appendLine("• الموقع: ${loc.label}")
            appendLine("• $noise")
            appendLine("• $stability")
            append("• $wave")
        }
    }

    // 6) فاحص سلامة ما قبل الرفع
    fun prePushAudit(projectDir: File): String {
        val gitignore = File(projectDir, ".gitignore")
        val hasKeyIgnored = gitignore.exists() && gitignore.readText().contains("release-key.jks")
        val rootEntries = projectDir.listFiles()?.map { it.name }.orEmpty()
        val oddFiles = rootEntries.filter { it == "=" || it == "{" || it.startsWith("\\") }
        return buildString {
            appendLine("🛡️ فاحص ما قبل الرفع:")
            appendLine("• release-key.jks محمي في .gitignore: ${if (hasKeyIgnored) "نعم" else "لا"}")
            append("• ملفات شاذة في الجذر: ${if (oddFiles.isEmpty()) "لا يوجد" else oddFiles.joinToString(", ")}")
        }
    }

    // 7) سجل النسخة الذهبية (Rollback Snapshot)
    fun saveGoldenSnapshot(prefs: SharedPreferences, note: String): String {
        val clean = note.trim().ifEmpty { "JAX Ultra Stable" }
        val payload = JSONObject().put("at", stamp()).put("note", clean).toString()
        prefs.edit().putString("golden_snapshot", payload).apply()
        return "🏅 تم حفظ النسخة الذهبية: $clean (${stamp()})"
    }

    fun readGoldenSnapshot(prefs: SharedPreferences): String {
        val raw = prefs.getString("golden_snapshot", null) ?: return "لا توجد نسخة ذهبية محفوظة بعد."
        return try {
            val o = JSONObject(raw)
            "🏅 النسخة الذهبية (${o.optString("at")}): ${o.optString("note")}"
        } catch (_: Exception) { "تعذر قراءة النسخة الذهبية." }
    }

    fun tryHandle(
        context: Context,
        projectDir: File,
        prefs: SharedPreferences,
        loc: JaxLocationState,
        norm: String,
        raw: String,
        tasks: List<String>,
        ledgerNet: Double
    ): String? = when {
        norm.contains("رادار الضريب") || norm.contains("رادار الندى") ->
            frostDewRadar(prefs, loc, tasks, ledgerNet, null, null, null)
        norm.contains("طاقه النظام") || norm.contains("الضغط الطاقي") ->
            batteryPressure(context)
        norm.startsWith("فحص تناقض:") ->
            contradictionCheck(prefs, raw.substringAfter(":"), tasks.size, ledgerNet)
        norm.contains("اثر متاخر") || norm.contains("الأثر المتأخر") ->
            lagTracker(prefs, tasks.size, ledgerNet)
        norm.contains("سلسله ميدانيه") || norm.contains("السلسلة الميدانية") ->
            fieldPipeline(context, prefs, loc, tasks, ledgerNet)
        norm.contains("فحص الرفع") || norm.contains("فحص السلامه") ->
            prePushAudit(projectDir)
        norm.startsWith("نسخه ذهبيه:") || norm.startsWith("نسخة ذهبية:") ->
            saveGoldenSnapshot(prefs, raw.substringAfter(":"))
        norm.contains("اقرا الذهبيه") || norm.contains("النسخة الذهبية") ->
            readGoldenSnapshot(prefs)
        else -> null
    }
}
