package com.ibrahim.jax.actions

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.Settings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DeviceActions(private val context: Context) {

    fun openAppByName(name: String): Pair<Boolean, String> {
        val pm = context.packageManager
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launchIntent, 0)
        val query = name.trim().lowercase(Locale.ROOT)
        val match = apps.firstOrNull {
            it.loadLabel(pm).toString().lowercase(Locale.ROOT).contains(query) ||
                it.activityInfo.packageName.lowercase(Locale.ROOT).contains(query)
        } ?: return false to "لم أجد تطبيقاً باسم \"$name\"."

        val intent = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            ?: return false to "تعذّر فتح التطبيق \"$name\"."
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return true to "تم فتح تطبيق ${match.loadLabel(pm)}."
    }

    fun getBatteryStatus(): String {
        val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
        return if (pct >= 0) "مستوى البطارية الحالي هو $pct%." else "تعذّر قراءة مستوى البطارية."
    }

    fun getCurrentTimeAndDate(): String {
        val fmt = SimpleDateFormat("EEEE، d MMMM yyyy - hh:mm a", Locale("ar"))
        return "الوقت الآن: ${fmt.format(Date())}."
    }

    fun setAlarm(hour: Int, minute: Int, message: String): Pair<Boolean, String> {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true to "تم فتح المنبه لضبطه على $hour:${minute.toString().padStart(2, '0')}."
        } catch (e: Exception) {
            false to "تعذّر ضبط المنبه: ${e.message}"
        }
    }

    fun openSettings(action: String = Settings.ACTION_SETTINGS): Pair<Boolean, String> {
        return try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true to "تم فتح صفحة الإعدادات المطلوبة."
        } catch (e: Exception) {
            false to "تعذّر فتح الإعدادات: ${e.message}"
        }
    }

    fun webSearch(query: String): Pair<Boolean, String> {
        return try {
            val url = "https://www.google.com/search?q=" + Uri.encode(query)
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true to "تم فتح البحث عن: $query"
        } catch (e: Exception) {
            false to "تعذّر فتح المتصفح للبحث."
        }
    }
}
