package com.ibrahim.jax

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DraftPost(val text: String, val unlockAtMillis: Long, val time: String)

object JaxProLab {

    private fun stamp(): String = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date())

    // 1) محاكي العواقب (أوفلاين + قالب للذكاء الاصطناعي)
    fun simulateDecisionOffline(topic: String): String {
        val clean = topic.trim()
        val isMoney = listOf("شراء", "بيع", "دفع", "قرض", "سلف", "سعر", "مصروف").any { clean.contains(it) }
        val isFarm = listOf("قات", "ري", "سقي", "جحز", "خروش", "سماد", "رش", "مزرعة").any { clean.contains(it) }
        return buildString {
            appendLine("🔮 محاكي العواقب لـ: \"$clean\"")
            appendLine("• خلال 24 ساعة: ${if (isMoney) "تأكد من السيولة وعدم الانجرار لضغط اللحظة." else if (isFarm) "راقب الحرارة والرطوبة قبل التنفيذ." else "تهدئة رد الفعل وتدوين الهدف بدقة."}")
            appendLine("• خلال 7 أيام: راقب الأثر الأولي ${if (isMoney) "على صافي حساباتك" else if (isFarm) "على نمو الأوراق وتوازن التربة" else "على علاقتك بالطرف الآخر"}.")
            appendLine("• خلال 30 يوماً: قارن النتيجة الفعلية بتوقعك اليوم لتطوير قراراتك القادمة.")
            append("⚠️ أخطر ثغرة محتملة: الاستعجال قبل التحقق من البديل الأقل كلفة.")
        }
    }

    // 2) درع النبرة للرسائل الحساسة
    fun analyzeToneShield(text: String): String {
        val c = text.trim()
        if (c.isBlank()) return "ضع الرسالة بعد النقطتين: درع النبرة: ..."
        val tensionWords = listOf("دائما", "أبدا", "لازم", "فورا", "غلط", "خطأ", "تقصير", "انت", "أنت", "ليه", "ليش")
        val warmWords = listOf("لو سمحت", "شكراً", "شكرا", "جزاك", "نقدّر", "نقدر", "ممكن", "اتفقنا")
        val tHits = tensionWords.count { c.contains(it) }
        val wHits = warmWords.count { c.contains(it) }
        val tone = when {
            tHits >= 3 -> "حادة / فيها عتاب أو ضغط واضح"
            tHits in 1..2 -> "جادة وتميل للمعاتبة"
            wHits >= 1 -> "هادئة وودّية"
            else -> "محايدة"
        }
        val advice = when {
            tHits >= 2 -> "استبدل صيغة اللوم بـ: \"لاحظت... وأقترح نحلها بهدوء\"."
            else -> "النبرة متزنة ومناسبة للإرسال."
        }
        return "🛡️ درع النبرة:\n• القراءة: $tone\n• إشارات التوتر: $tHits | إشارات الود: $wHits\n• النصيحة: $advice"
    }

    // 3) رادار التناقضات في الذاكرة المحلية
    fun auditMemory(
        tasks: List<String>,
        notes: List<String>,
        diary: List<String>,
        seasons: List<String>,
        ledgerNet: Double,
        ledgerCount: Int
    ): String {
        val issues = mutableListOf<String>()
        val dupTasks = tasks.groupBy { it.trim().lowercase(Locale.ROOT) }.filter { it.value.size > 1 }.keys
        if (dupTasks.isNotEmpty()) issues.add("مهام مكررة: ${dupTasks.take(3).joinToString("، ")}")
        if (tasks.size >= 7) issues.add("تكدّس مهام (${tasks.size})؛ يُفضّل حذف أو تأجيل ما لا يلزم اليوم.")
        if (ledgerCount > 0 && ledgerNet < 0) issues.add("صافي الحسابات سالب (${"%.2f".format(ledgerNet)})؛ راجع المصروفات.")
        if (seasons.isNotEmpty() && diary.isEmpty()) issues.add("لديك مواسم مسجلة لكن لا توجد يوميات توثّق نتيجتها.")
        if (notes.size > 25) issues.add("عدد الملاحظات كبير (${notes.size})؛ راجعها ونظّف القديم.")

        return if (issues.isEmpty()) {
            "✅ رادار التناقضات: ذاكرتك متناسقة حالياً ولا توجد تعارضات واضحة."
        } else {
            "🕵️ رادار التناقضات وجد ${issues.size} تنبيه:\n" + issues.joinToString("\n• ", prefix = "• ")
        }
    }

    // 4) درجة الأمان الليلي لمدينة المحويت (الندى والضريب)
    fun microClimateSafety(tempC: Double, humidity: Int, windKmh: Double): String {
        if (tempC.isNaN()) return "لا توجد قراءة حرارة كافية حالياً."
        var risk = 0
        if (tempC <= 12.0) risk += 35
        if (tempC <= 8.0) risk += 35
        if (humidity >= 75) risk += 20
        if (windKmh <= 6.0) risk += 10
        val safety = (100 - risk).coerceIn(5, 100)
        val label = when {
            safety >= 75 -> "آمن غالباً"
            safety >= 45 -> "حذر (راقب الندى ليلاً)"
            else -> "خطر ضريب/برودة مرتفع"
        }
        return "🌡️ أمان ليلي للمرتفعات (المحويت): $safety/100 ($label)"
    }

    // 5) صندوق المسودات المؤجّل (Focus & Silence Vault)
    fun saveDeferredDraft(prefs: SharedPreferences, text: String, minutes: Long = 30L): String {
        val clean = text.trim()
        if (clean.isBlank()) return "اكتب النص بعد النقطتين: أجل: ..."
        val arr = try { JSONArray(prefs.getString("deferred_json", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        val unlockAt = System.currentTimeMillis() + minutes * 60_000L
        arr.put(JSONObject().put("text", clean).put("unlock", unlockAt).put("time", stamp()))
        prefs.edit().putString("deferred_json", arr.toString()).apply()
        return "⏳ تم تأجيل المسودة لمدة $minutes دقيقة حتى تهدأ الفكرة وتراجعها."
    }

    fun listDeferredDrafts(prefs: SharedPreferences): String {
        val arr = try { JSONArray(prefs.getString("deferred_json", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        if (arr.length() == 0) return "صندوق المسودات المؤجّلة فارغ."
        val now = System.currentTimeMillis()
        val lines = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val remMin = ((o.getLong("unlock") - now) / 60_000L).coerceAtLeast(0L)
            val st = if (remMin == 0L) "جاهزة للمراجعة" else "متبقٍ $remMin د"
            "${i + 1}. [$st] ${o.getString("text").take(80)}"
        }
        return "⏳ المسودات المؤجّلة:\n" + lines.joinToString("\n")
    }

    // 6) مختبر الموروث والكلمات
    fun addHeritage(prefs: SharedPreferences, text: String): String {
        val clean = text.trim()
        if (clean.isBlank()) return "مثال: موروث: المثل أو البيت أو المصطلح."
        val arr = try { JSONArray(prefs.getString("heritage_json", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        arr.put("[${stamp()}] $clean")
        prefs.edit().putString("heritage_json", arr.toString()).apply()
        return "📜 تم حفظه في مختبر الموروث (الإجمالي: ${arr.length()})."
    }

    fun listHeritage(prefs: SharedPreferences): String {
        val arr = try { JSONArray(prefs.getString("heritage_json", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        if (arr.length() == 0) return "مختبر الموروث فارغ حالياً."
        val start = (arr.length() - 8).coerceAtLeast(0)
        return "📜 آخر المحفوظات:\n" + (start until arr.length()).joinToString("\n• ", prefix = "• ") { arr.getString(it) }
    }

    // 7) مؤشر الوفاء بالوعد الشخصي
    fun commitmentScore(tasksCount: Int, doneCount: Int): String {
        val total = (tasksCount + doneCount).coerceAtLeast(1)
        val pct = (doneCount * 100) / total
        val msg = when {
            tasksCount == 0 -> "ممتاز! جدولك نظيف."
            pct >= 70 -> "التزامك عالٍ؛ استمر على هذا النسق."
            else -> "ركّز على إنهاء مهمة واحدة صغيرة الآن لرفع المؤشر."
        }
        return "🎯 مؤشر الوفاء بالوعد: $pct% (مهام منجزة: $doneCount | متبقية: $tasksCount)\n$msg"
    }

    // 8) مشاركة آمنة كمنشور إلى فيسبوك / إنستغرام / واتساب
    fun shareAsPost(context: Context, text: String): String {
        val clean = text.trim()
        if (clean.isBlank()) return "لا يوجد نص جاهز للنشر."
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, clean)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(
            Intent.createChooser(intent, "مشاركة المنشور (فيسبوك / إنستغرام)").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return "📤 تم فتح نافذة المشاركة بالمنشور الجاهز لمراجعته ونشره بأمان."
    }

    // الموجه الموحّد لأوامر المختبر المتقدم
    fun tryHandle(
        context: Context,
        prefs: SharedPreferences,
        norm: String,
        raw: String,
        clip: String,
        tasks: List<String>,
        notes: List<String>,
        diary: List<String>,
        seasons: List<String>,
        ledgerNet: Double,
        ledgerCount: Int
    ): String? {
        return when {
            norm.startsWith("محاكي:") -> simulateDecisionOffline(raw.substringAfter(":"))
            norm.startsWith("درع النبره:") || norm.startsWith("درع النبرة:") -> analyzeToneShield(raw.substringAfter(":"))
            norm.contains("فحص التناقضات") || norm.contains("رادار التناقضات") ->
                auditMemory(tasks, notes, diary, seasons, ledgerNet, ledgerCount)
            norm.startsWith("اجل:") || norm.startsWith("أجل:") ->
                saveDeferredDraft(prefs, raw.substringAfter(":"))
            norm.contains("اعرض المؤجل") || norm.contains("المسودات المؤجله") ->
                listDeferredDrafts(prefs)
            norm.startsWith("موروث:") -> addHeritage(prefs, raw.substringAfter(":"))
            norm.contains("اعرض الموروث") || norm == "موروثي" -> listHeritage(prefs)
            norm.contains("مؤشر الوفاء") || norm == "وفائي" -> {
                val done = prefs.getInt("tasks_done_count", 0)
                commitmentScore(tasks.size, done)
            }
            norm.startsWith("انشر:") -> shareAsPost(context, raw.substringAfter(":"))
            norm.contains("انشر المنسوخ") -> {
                if (clip.isBlank()) "الحافظة فارغة؛ انسخ المنشور أولاً." else shareAsPost(context, clip)
            }
            else -> null
        }
    }
}
