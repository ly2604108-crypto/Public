package com.ibrahim.jax

import android.content.Context
import android.content.SharedPreferences
import java.io.File

object JaxIntegrationHub {
    fun telemetryBanner(context: Context, prefs: SharedPreferences, loc: JaxLocationState): String {
        val battery = JaxSentinel.batteryPressure(context).substringAfter("طاقة النظام:").take(28)
        val waveSaved = prefs.getString("silent_wave_json", null) != null
        val waveTag = if (waveSaved) "WAVE:OK" else "WAVE:--"
        return "${loc.label} • $waveTag •${battery.trim()}"
    }

    fun routeCommand(
        context: Context,
        projectDir: File,
        prefs: SharedPreferences,
        loc: JaxLocationState,
        rawInput: String,
        tasks: List<String> = emptyList(),
        notes: List<String> = emptyList(),
        diary: List<String> = emptyList(),
        seasons: List<String> = emptyList(),
        ledgerNet: Double = 0.0,
        lastWeather: String = ""
    ): String? {
        val raw = rawInput.trim()
        val norm = raw.lowercase()

        if (norm.startsWith("ماكرو:")) {
            val steps = JaxHyperCore.macroPipeline(raw.substringAfter(":"))
            if (steps.isNotEmpty()) {
                val outputs = steps.mapNotNull { step ->
                    val sNorm = step.lowercase()
                    val reply = JaxHyperCore.tryHandle(prefs, sNorm, step, tasks.size)
                        ?: JaxSentinel.tryHandle(context, projectDir, prefs, loc, sNorm, step, tasks, ledgerNet)
                        ?: JaxOmniLayer.tryHandle(prefs, loc, sNorm, step, tasks, notes, diary, seasons, ledgerNet, lastWeather)
                        ?: JaxScienceEngine.tryHandle(context, prefs, loc, sNorm, step, tasks.size, ledgerNet)
                    reply?.let { "• $step → $it" }
                }
                if (outputs.isNotEmpty()) return outputs.joinToString("\n")
            }
        }

        JaxHyperCore.tryHandle(prefs, norm, raw, tasks.size)?.let { return it }
        JaxSentinel.tryHandle(context, projectDir, prefs, loc, norm, raw, tasks, ledgerNet)?.let { return it }
        JaxOmniLayer.tryHandle(prefs, loc, norm, raw, tasks, notes, diary, seasons, ledgerNet, lastWeather)?.let { return it }
        JaxScienceEngine.tryHandle(context, prefs, loc, norm, raw, tasks.size, ledgerNet)?.let { return it }
        return null
    }
}
