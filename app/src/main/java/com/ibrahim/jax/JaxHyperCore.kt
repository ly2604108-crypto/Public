package com.ibrahim.jax

import android.content.SharedPreferences
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object JaxHyperCore {

    private fun stamp(): String =
        SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date())

    // 1) مصفوفة الحالات المتوازية (3 مسارات لأي قرار)
    fun parallelTimelines(topic: String): String {
        val clean = topic.trim().ifEmpty { "هدف عام" }
        return buildString {
            appendLine("🌌 مصفوفة المسارات: $clean")
            appendLine("• المسار A (محافظ): خطوات صغيرة، تحقق بعد كل مرحلة، أقل مخاطرة.")
            appendLine("• المسار B (متوازن): نموذج أولي سريع + مراجعة واحدة قبل التوسع.")
            append("• المسار C (اندفاعي): تنفيذ مباشر بأقل قيود، يحتاج خطة تراجع فورية.")
        }
    }

    // 2) محلل النوايا والضجيج
    fun intentDecomposer(text: String): String {
        val clean = text.trim()
        if (clean.isEmpty()) return "اكتب النص بعد: تحليل: ..."
        val tokens = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
        val urgency = if (tokens.any { it in listOf("عاجل", "فوري", "الان", "الآن", "حالا") }) "مرتفعة" else "قياسية"
        return buildString {
            appendLine("🧠 تفكيك النية:")
            appendLine("• الجوهر: ${clean.take(90)}")
            appendLine("• الأولوية: $urgency | الكثافة: ${tokens.size} كلمات")
            append("• الخطوة التالية: حوّل الجوهر إلى مخرج قابل للاختبار خلال 15 دقيقة.")
        }
    }

    // 3) بصمة الجلسة والقرار
    fun sessionFingerprint(prefs: SharedPreferences, seed: String): String {
        val clean = seed.trim().ifEmpty { "HYPER-SEED" }
        var hash: Long = 0L
        for (i in 0 until clean.length) {
            val code: Long = clean[i].code.toLong()
            hash = ((hash * 31L) + code) and 0x7FFFFFFFL
        }
        val hex = java.lang.Long.toHexString(hash).uppercase(Locale.US).padStart(8, '0')
        prefs.edit().putString("hyper_last_fp", "$hex@${stamp()}").apply()
        return "🧬 بصمة الجلسة: JAX-$hex (${stamp()})"
    }

    // 4) رادار الترابط المعرفي
    fun conceptBridge(raw: String): String {
        val parts = raw.split(Regex("\\+|/| ثم | و ")).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size < 2) return "اكتب عنصرين للربط مثل: ربط: واجهة HUD + ذاكرة محلية"
        return "🔗 جسر مفاهيمي: [${parts.first()}] ← واجهة تحكم وقياس ← [${parts.last()}]"
    }

    // 5) مؤشر الجاهزية
    fun readinessIndex(prefs: SharedPreferences, tasksCount: Int): String {
        val hasWave = prefs.getString("silent_wave_json", null) != null
        val hasGolden = prefs.getString("golden_snapshot", null) != null
        val score = 50 + (if (hasWave) 15 else 0) + (if (hasGolden) 15 else 0) + (if (tasksCount < 10) 20 else 5)
        return "⚡ مؤشر الجاهزية: ${score.coerceIn(0, 100)}% | مهام=$tasksCount | موجة=${if (hasWave) "ON" else "OFF"} | ذهبية=${if (hasGolden) "ON" else "OFF"}"
    }

    // 6) مترجم الماكرو المتسلسل
    fun macroPipeline(chainText: String): List<String> =
        chainText.split(">").map { it.trim() }.filter { it.isNotEmpty() }.take(5)

    fun tryHandle(
        prefs: SharedPreferences,
        norm: String,
        raw: String,
        tasksCount: Int
    ): String? = when {
        norm.startsWith("سيناريو:") -> parallelTimelines(raw.substringAfter(":"))
        norm.startsWith("تحليل:") -> intentDecomposer(raw.substringAfter(":"))
        norm.startsWith("بصمه:") || norm.startsWith("بصمة:") -> sessionFingerprint(prefs, raw.substringAfter(":"))
        norm.startsWith("ربط:") -> conceptBridge(raw.substringAfter(":"))
        norm.contains("جاهزيه") || norm.contains("جاهزية") -> readinessIndex(prefs, tasksCount)
        else -> null
    }
}
