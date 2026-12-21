package com.ibrahim.jax.engine

import com.ibrahim.jax.actions.DeviceActions
import com.ibrahim.jax.core.ActionLogEntry
import com.ibrahim.jax.core.JaxAiProvider
import com.ibrahim.jax.memory.JaxMemoryStore

class JaxActionEngine(
    private val device: DeviceActions,
    private val memory: JaxMemoryStore,
    private val aiProvider: JaxAiProvider? = null
) {
    val actionLogs = mutableListOf<ActionLogEntry>()

    private val sensitiveKeywords = listOf("احذف", "حذف", "امسح", "أرسل", "ارسال", "تحويل", "شراء")

    fun needsConfirmation(command: String): Boolean {
        val c = command.trim()
        return sensitiveKeywords.any { c.contains(it) } && !c.startsWith("تأكيد:")
    }

    suspend fun process(rawCommand: String): Pair<String, Boolean> {
        val cmd = rawCommand.removePrefix("تأكيد:").trim()
        memory.shortTermContext.add("المستخدم: $cmd")

        val (reply, ok) = when {
            cmd.startsWith("افتح ") -> {
                val target = cmd.removePrefix("افتح ").trim()
                if (target.contains("الإعدادات") || target.contains("الاعدادات")) {
                    val res = device.openSettings()
                    res.second to res.first
                } else {
                    val res = device.openAppByName(target)
                    res.second to res.first
                }
            }
            cmd.contains("البطارية") || cmd.contains("الشحن") -> {
                device.getBatteryStatus() to true
            }
            cmd.contains("كم الساعة") || cmd.contains("الوقت") || cmd.contains("التاريخ") -> {
                device.getCurrentTimeAndDate() to true
            }
            cmd.startsWith("تذكر ") -> {
                val info = cmd.removePrefix("تذكر ").trim()
                memory.remember("معلومة_${System.currentTimeMillis() % 10000}", info)
                "تم حفظ المعلومة في الذاكرة طويلة المدى: \"$info\"." to true
            }
            cmd.contains("الذاكرة") || cmd.contains("ماذا حفظت") -> {
                val all = memory.getAllLongTerm()
                if (all.isEmpty()) "الذاكرة طويلة المدى فارغة حالياً." to true
                else "المحفوظات الحالية:\n" + all.values.joinToString("\n- ", prefix = "- ") to true
            }
            cmd.startsWith("ابحث عن ") -> {
                val q = cmd.removePrefix("ابحث عن ").trim()
                val res = device.webSearch(q)
                res.second to res.first
            }
            cmd.startsWith("أضف مهمة ") || cmd.startsWith("اضف مهمة ") -> {
                val t = cmd.removePrefix("أضف مهمة ").removePrefix("اضف مهمة ").trim()
                memory.addTask(t)
                "تمت إضافة المهمة: \"$t\"." to true
            }
            cmd.contains("المهام") || cmd.contains("مهامي") -> {
                val tasks = memory.getTasks()
                if (tasks.isEmpty()) "لا توجد مهام مسجلة حالياً." to true
                else "مهامك:\n" + tasks.joinToString("\n- ", prefix = "- ") to true
            }
            cmd.contains("منبه") -> {
                val nums = Regex("\\d{1,2}").findAll(cmd).map { it.value.toInt() }.toList()
                val h = nums.getOrNull(0)?.coerceIn(0, 23) ?: 7
                val m = nums.getOrNull(1)?.coerceIn(0, 59) ?: 0
                val res = device.setAlarm(h, m, "منبه جاكس")
                res.second to res.first
            }
            else -> {
                if (aiProvider != null) {
                    val out = aiProvider.generateReply(cmd, memory.shortTermContext)
                    out to true
                } else {
                    "فهمت طلبك (\"$cmd\"). أنا الآن أعمل بالوضع المحلي بدون مزود ذكاء اصطناعي خارجي مربوط؛ يمكنك إعطائي أوامر مثل: «افتح واتساب»، «كم البطارية»، «كم الساعة»، «تذكر ...»، «أضف مهمة ...»، «ابحث عن ...»، أو «اضبط منبه 7 30»." to true
                }
            }
        }

        actionLogs.add(0, ActionLogEntry(command = cmd, result = reply, success = ok))
        memory.shortTermContext.add("جاكس: $reply")
        return reply to ok
    }
}
