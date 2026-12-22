package com.ibrahim.jax

import java.security.MessageDigest

data class RippleForecast(
    val pathName: String,
    val h24: String,
    val d30: String,
    val y1: String,
    val pointOfNoReturn: String
)

data class BiasAudit(
    val hasConflict: Boolean,
    val warning: String,
    val missingAngle: String
)

data class TimeCapsule(
    val title: String,
    val unlockEpochMs: Long,
    val sha256Digest: String,
    val cipherPayload: String
)

object JaxHyperCoreSuite {
    fun simulateRipples(topic: String): List<RippleForecast> = listOf(
        RippleForecast("محافظ", "$topic: حماية رأس المال", "تراكم بطيء", "استقرار منخفض المخاطر", "تأخر التحديث التقني"),
        RippleForecast("متوازن", "$topic: اختبار تدريجي", "توسع منضبط", "نمو مستدام", "تشتت الموارد بين مسارات متعددة"),
        RippleForecast("اندفاعي", "$topic: تنفيذ فوري", "قفزة أو انتكاسة سريعة", "تحول جذري", "استنزاف الاحتياطي قبل التحقق")
    )

    fun detectCognitiveBias(currentGoal: String, priorGoals: List<String>): BiasAudit {
        val conflict = priorGoals.any { it.contains("تأجيل") || it.contains("حذر") } &&
            (currentGoal.contains("فوري") || currentGoal.contains("مخاطرة"))
        return BiasAudit(
            hasConflict = conflict,
            warning = if (conflict) "تنبيه: تعارض محتمل مع أهدافك السابقة" else "لا يوجد تعارض واضح",
            missingAngle = "تحقق من تكلفة الصيانة والرجوع للخلف قبل التنفيذ"
        )
    }

    fun reverseEngineerPlan(targetGoal: String): List<String> = listOf(
        "المرحلة 3 (الهدف): $targetGoal",
        "المرحلة 2 (التحقق): اختبار ميداني وتقييم المخاطر",
        "المرحلة 1 (التجهيز): جمع الموارد والاعتمادات",
        "المرحلة 0 (الآن): تحديد أول خطوة قابلة للقياس"
    )

    fun devilsAdvocate(idea: String): List<Pair<String, String>> = listOf(
        "فشل الاعتمادية" to "تعطل المصدر الأساسي لـ $idea -> جهّز مساراً بديلاً أوفلاين",
        "فشل التكلفة" to "تجاوز الوقت أو الطاقة -> ضع سقفاً صارماً للإيقاف",
        "فشل التبني" to "تعقيد الاستخدام -> بسّط الواجهة لأقل خطوات",
        "فشل البيانات" to "مدخلات ناقصة -> أضف فحص تحقق مسبق",
        "فشل التوقيت" to "تأخر التنفيذ -> قسّمها إلى دفعات صغيرة"
    )

    fun synthesizeIdea(domainA: String, domainB: String): String =
        "توليف ($domainA × $domainB): نقل آلية المراقبة الدورية من $domainA لبناء نظام إنذار مبكر في $domainB."

    fun certaintyGauge(hasLocalData: Boolean, sampleSize: Int): Pair<Int, String> {
        val score = ((if (hasLocalData) 55 else 25) + (sampleSize * 5).coerceAtMost(40)).coerceIn(0, 99)
        val label = if (score >= 70) "حقيقة مدعومة بالبيانات" else "استنتاج احتمالي"
        return score to label
    }

    fun negotiationBrief(counterpartyGoal: String): List<String> = listOf(
        "ابدأ بتثبيت الحد الأدنى غير القابل للتفاوض",
        "اربط أي تنازل بمقابل زمني أو مادي واضح",
        "اختبر رد الطرف المقابل تجاه: $counterpartyGoal"
    )

    fun sealCapsule(title: String, unlockEpochMs: Long, secret: String, content: String): TimeCapsule {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$secret:$content".toByteArray())
            .joinToString("") { "%02x".format(it) }
        val obf = content.mapIndexed { i, c ->
            (c.code xor ((secret.getOrElse(i % secret.length) { 'J' }.code) and 0x1F)).toChar()
        }.joinToString("")
        return TimeCapsule(title, unlockEpochMs, digest, obf)
    }
}
