package com.ibrahim.jax.memory

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class JaxMemoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("jax_memory", Context.MODE_PRIVATE)
    val shortTermContext = mutableListOf<String>()

    fun remember(key: String, value: String) {
        val all = getAllLongTerm().toMutableMap()
        all[key.trim()] = value.trim()
        saveLongTerm(all)
    }

    fun forget(key: String): Boolean {
        val all = getAllLongTerm().toMutableMap()
        val removed = all.remove(key.trim()) != null
        if (removed) saveLongTerm(all)
        return removed
    }

    fun getAllLongTerm(): Map<String, String> {
        val raw = prefs.getString("long_term", "{}") ?: "{}"
        val json = JSONObject(raw)
        val map = linkedMapOf<String, String>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            map[k] = json.optString(k)
        }
        return map
    }

    fun addTask(task: String) {
        val arr = JSONArray(prefs.getString("tasks", "[]") ?: "[]")
        arr.put(task.trim())
        prefs.edit().putString("tasks", arr.toString()).apply()
    }

    fun getTasks(): List<String> {
        val arr = JSONArray(prefs.getString("tasks", "[]") ?: "[]")
        return List(arr.length()) { arr.optString(it) }
    }

    fun clearAll() {
        shortTermContext.clear()
        prefs.edit().clear().apply()
    }

    private fun saveLongTerm(map: Map<String, String>) {
        val json = JSONObject()
        map.forEach { (k, v) -> json.put(k, v) }
        prefs.edit().putString("long_term", json.toString()).apply()
    }
}
