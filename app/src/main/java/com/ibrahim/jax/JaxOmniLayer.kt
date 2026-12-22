package com.ibrahim.jax

import android.content.SharedPreferences
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object JaxOmniLayer {
    private fun stamp(): String = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date())

    fun temporalDrift(
        prefs: SharedPreferences,
        tasksCount: Int,
        notesCount: Int,
        diaryCount: Int,
        seasonsCount: Int,
        ledgerNet: Double
    ): String {
        val baseTasks = prefs.getInt("drift_base_tasks", tasksCount)
        val baseNet = prefs.getFloat("drift_base_net", ledgerNet.toFloat()).toDouble()
        val taskDelta = tasksCount - baseTasks
        val netDelta = ledgerNet - baseNet
        prefs.edit()
            .putInt("drift_base_tasks", (baseTasks + tasksCount) / 2)
            .putFloat("drift_base_net", ((baseNet + ledgerNet) / 2.0).toFloat())
            .apply()
        val alerts = mutableListOf<String>()
        if (taskDelta >= 4) alerts.add("tasks +$taskDelta")
        if (netDelta <= -500.0) alerts.add("net ${"%.1f".format(netDelta)}")
        if (seasonsCount > 0 && diaryCount == 0) alerts.add("diary empty")
        if (notesCount > 40) alerts.add("notes $notesCount")
        return if (alerts.isEmpty()) "Drift OK (seasons=$seasonsCount, tasks=$tasksCount)"
        else "Drift alert: " + alerts.joinToString(" | ")
    }

    fun redTeamChallenge(idea: String): String {
        val clean = idea.trim()
        if (clean.isEmpty()) return "Empty idea"
        return "Red-Team [$clean]: 1) Opportunity cost 2) Timing/context 3) Fallback plan"
    }

    fun locationContextPack(loc: JaxLocationState, tasksCount: Int, ledgerNet: Double): String {
        val zone = if (loc.lat in 15.1..15.8 && loc.lon in 43.1..44.0) "Al-Mahwit" else loc.label
        return "Zone=$zone | tasks=$tasksCount | net=${"%.2f".format(ledgerNet)}"
    }

    fun synthesizeLivingMemory(
        tasks: List<String>,
        notes: List<String>,
        diary: List<String>,
        seasons: List<String>,
        prefs: SharedPreferences
    ): String {
        val hRaw = prefs.getString("heritage_json", "[]") ?: "[]"
        val hCount = hRaw.count { it == '{' }
        return "Memory (${stamp()}): S=${seasons.size} D=${diary.size} T=${tasks.size} N=${notes.size} H=$hCount"
    }

    fun previewActionGate(actionText: String): String {
        val clean = actionText.trim()
        if (clean.isEmpty()) return "Empty action"
        val high = listOf("call", "whatsapp", "share", "send", "delete").any { clean.lowercase().contains(it) }
        return "Gate [$clean]: risk=${if (high) "HIGH" else "LOW"}"
    }

    fun saveSilentWave(
        prefs: SharedPreferences,
        loc: JaxLocationState,
        tasks: List<String>,
        ledgerNet: Double,
        lastWeather: String
    ): String {
        val payload = JSONObject()
            .put("saved_at", stamp())
            .put("location", loc.label)
            .put("ledger_net", ledgerNet)
            .put("top_tasks", tasks.take(3).joinToString(" | "))
            .put("weather_snap", lastWeather.take(160))
            .toString()
        prefs.edit().putString("silent_wave_json", payload).apply()
        return "Silent wave saved (${stamp()})"
    }

    fun readSilentWave(prefs: SharedPreferences): String {
        val raw = prefs.getString("silent_wave_json", null) ?: return "No silent wave"
        return try {
            val o = JSONObject(raw)
            "Wave (${o.optString("saved_at")}): ${o.optString("location")} | net=${o.optDouble("ledger_net", 0.0)}"
        } catch (_: Exception) { "Wave read error" }
    }

    fun conceptToTree(text: String): String {
        val parts = text.split(Regex("[,،.\\n;؛]+")).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return "Empty tree"
        val root = parts.first()
        val branches = parts.drop(1).take(5)
        return buildString {
            appendLine("Root: $root")
            branches.forEachIndexed { i, b -> appendLine("  - B${i + 1}: $b") }
        }
    }

    fun tryHandle(
        prefs: SharedPreferences,
        loc: JaxLocationState,
        norm: String,
        raw: String,
        tasks: List<String>,
        notes: List<String>,
        diary: List<String>,
        seasons: List<String>,
        ledgerNet: Double,
        lastWeather: String
    ): String? = when {
        norm.contains("ظل زمني") || norm.contains("انحراف السلوك") ->
            temporalDrift(prefs, tasks.size, notes.size, diary.size, seasons.size, ledgerNet)
        norm.startsWith("ضد الفكره:") || norm.startsWith("ضد الفكرة:") ->
            redTeamChallenge(raw.substringAfter(":"))
        norm.contains("سياق المكان") || norm.contains("بصمه المكان") ->
            locationContextPack(loc, tasks.size, ledgerNet)
        norm.contains("احاطه الذاكره") || norm.contains("الذاكره الحيه") ->
            synthesizeLivingMemory(tasks, notes, diary, seasons, prefs)
        norm.startsWith("معاينه:") || norm.startsWith("معاينة:") ->
            previewActionGate(raw.substringAfter(":"))
        norm.contains("موجة صامتة") || norm.contains("احفظ الموجه") ->
            saveSilentWave(prefs, loc, tasks, ledgerNet, lastWeather)
        norm.contains("اقرا الموجه") || norm.contains("الموجه الصامته") ->
            readSilentWave(prefs)
        norm.startsWith("خريطه:") || norm.startsWith("خريطة:") ->
            conceptToTree(raw.substringAfter(":"))
        else -> null
    }
}
