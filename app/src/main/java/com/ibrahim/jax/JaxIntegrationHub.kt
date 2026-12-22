package com.ibrahim.jax

import android.content.Context
import android.content.SharedPreferences
import java.io.File

object JaxIntegrationHub {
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

        JaxSentinel.tryHandle(context, projectDir, prefs, loc, norm, raw, tasks, ledgerNet)?.let { return it }
        JaxOmniLayer.tryHandle(prefs, loc, norm, raw, tasks, notes, diary, seasons, ledgerNet, lastWeather)?.let { return it }
        JaxScienceEngine.tryHandle(context, prefs, loc, norm, raw, tasks.size, ledgerNet)?.let { return it }
        return null
    }
}
