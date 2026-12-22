package com.ibrahim.jax

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

data class JaxLocationState(
    val lat: Double = 15.4697,
    val lon: Double = 43.5448,
    val label: String = "المحويت (افتراضي)",
    val isLive: Boolean = false
)

object JaxScienceEngine {

    private var lastStabilityScore = 100
    private var sensorListener: SensorEventListener? = null
    private var locationListener: LocationListener? = null

    fun startLiveLocation(context: Context, onUpdate: (JaxLocationState) -> Unit) {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) {
            onUpdate(JaxLocationState(label = "يلزم إذن الموقع"))
            return
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val last = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .mapNotNull { try { lm.getLastKnownLocation(it) } catch (_: Exception) { null } }
            .maxByOrNull { it.time }
        if (last != null) {
            onUpdate(JaxLocationState(last.latitude, last.longitude, "حي (${"%.3f".format(last.latitude)}, ${"%.3f".format(last.longitude)})", true))
        }
        val listener = object : LocationListener {
            override fun onLocationChanged(loc: Location) {
                onUpdate(JaxLocationState(loc.latitude, loc.longitude, "حي (${"%.3f".format(loc.latitude)}, ${"%.3f".format(loc.longitude)})", true))
            }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        locationListener = listener
        try {
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 60_000L, 100f, listener)
            }
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 60_000L, 100f, listener)
            }
        } catch (_: Exception) { }
    }

    fun stopLiveLocation(context: Context) {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        locationListener?.let { try { lm.removeUpdates(it) } catch (_: Exception) { } }
    }

    suspend fun fetchWeatherForLocation(loc: JaxLocationState): String = withContext(Dispatchers.IO) {
        try {
            val urlStr = "https://api.open-meteo.com/v1/forecast?latitude=${loc.lat}&longitude=${loc.lon}&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m&timezone=auto"
            val text = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000; readTimeout = 12_000
            }.inputStream.bufferedReader().use { it.readText() }
            val c = JSONObject(text).getJSONObject("current")
            val temp = c.optDouble("temperature_2m", Double.NaN)
            val hum = c.optInt("relative_humidity_2m", -1)
            val wind = c.optDouble("wind_speed_10m", Double.NaN)
            val cond = when (c.optInt("weather_code", -1)) {
                0 -> "صافية"; 1, 2 -> "غائم جزئياً"; 3 -> "غائم كلياً"; 45, 48 -> "ضباب/شبورة"
                in 51..67 -> "أمطار خفيفة/متوسطة"; in 71..77 -> "برودة شديدة"; in 80..99 -> "زخات/رعدية"; else -> "متقلب"
            }
            val safety = JaxProLab.microClimateSafety(temp, hum, wind)
            "📍 الموقع: ${loc.label}\n• الحرارة: ${"%.1f".format(temp)}°C | الرطوبة: $hum%\n• الرياح: ${"%.1f".format(wind)} كم/س | الحالة: $cond\n$safety"
        } catch (_: Exception) { "تعذر جلب الطقس للموقع الحالي." }
    }

    fun sampleAmbientNoiseDb(context: Context): String {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return "يلزم إذن الميكروفون لقياس الضوضاء."
        }
        return try {
            val rate = 8000
            val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val rec = AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf)
            val buf = ShortArray(minBuf)
            rec.startRecording()
            val read = rec.read(buf, 0, buf.size)
            rec.stop()
            rec.release()
            if (read <= 0) return "تعذر قراءة الميكروفون."
            var sum = 0.0
            for (i in 0 until read) sum += buf[i] * buf[i]
            val rms = sqrt(sum / read).coerceAtLeast(1.0)
            val db = (20.0 * log10(rms / 32768.0) + 90.0).coerceIn(10.0, 110.0)
            val state = when {
                db < 38 -> "هادئ جداً (مناسب للتركيز/النوم)"
                db < 60 -> "متوسط وطبيعي"
                else -> "مرتفع / ضوضاء واضحة"
            }
            "🎙️ طيف الضوضاء: ${"%.1f".format(db)} dB — $state"
        } catch (_: Exception) { "تعذر قياس الصوت حالياً." }
    }

    fun startStabilitySensor(context: Context) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val mag = sqrt((e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]).toDouble())
                val delta = abs(mag - SensorManager.GRAVITY_EARTH)
                lastStabilityScore = (100 - (delta * 18)).toInt().coerceIn(5, 100)
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sensorListener = listener
        sm.registerListener(listener, acc, SensorManager.SENSOR_DELAY_NORMAL)
    }

    fun stopStabilitySensor(context: Context) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        sensorListener?.let { sm.unregisterListener(it) }
    }

    fun getStabilityReport(): String {
        val lbl = when {
            lastStabilityScore >= 88 -> "ثابت جداً (سطح مستقر)"
            lastStabilityScore >= 60 -> "حركة خفيفة (في اليد)"
            else -> "اهتزاز/حركة واضحة"
        }
        return "📐 مقياس الثبات: $lastStabilityScore/100 — $lbl"
    }

    fun getCircadianFlux(): String {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (h) {
            in 5..8 -> "🌅 إيقاع الصباح ($h:00): ضوء طبيعي عالٍ — وقت ممتاز للتركيز والقرارات الكبيرة."
            in 9..16 -> "☀️ إيقاع النهار ($h:00): ذروة النشاط — حافظ على شرب الماء وراحة 20 ثانية للعين."
            in 17..20 -> "🌇 إيقاع الغروب ($h:00): خفّف سطوع الشاشة وتجنّب المناقشات الحادة."
            else -> "🌙 إيقاع الليل ($h:00): استخدم الوضع الداكن وقلّل الضوء الأزرق لحماية نومك."
        }
    }

    fun bayesianUpdate(prefs: SharedPreferences, topic: String): String {
        val clean = topic.trim()
        val key = "bayes_prior"
        val prev = prefs.getFloat(key, 0.55f).toDouble()
        val positive = listOf("مؤكد", "جاهز", "ثابت", "متاح", "ناجح", "مجرب", "واضح").count { clean.contains(it) }
        val negative = listOf("خطر", "تأخر", "شك", "صعب", "مشكلة", "غالي", "عطل").count { clean.contains(it) }
        val likelihood = (0.5 + (positive - negative) * 0.14).coerceIn(0.15, 0.90)
        val posterior = ((prev * likelihood) / ((prev * likelihood) + ((1 - prev) * (1 - likelihood)))).coerceIn(0.05, 0.95)
        prefs.edit().putFloat(key, posterior.toFloat()).apply()
        return "🧮 الاستدلال الاحتمالي:\n• التقدير السابق: ${(prev * 100).toInt()}%\n• بعد المعطى الجديد: ${(posterior * 100).toInt()}%\n• التوصية: ${if (posterior >= 0.65) "المسار مرجّح إيجابياً" else if (posterior <= 0.35) "المخاطرة مرتفعة — راجع البدائل" else "متعادل — اجمع معلومة إضافية"}"
    }

    fun detectCognitiveBias(text: String): String {
        val c = text.trim()
        val biases = mutableListOf<String>()
        if (listOf("دفعت كثير", "خسرت", "ما اقدر اوقف", "أصلاً صرفت").any { c.contains(it) }) {
            biases.add("مغالطة التكلفة الغارقة (الاستمرار فقط لأنك صرفت سابقاً)")
        }
        if (listOf("الكل يقول", "أكيد", "دايماً", "مستحيل").any { c.contains(it) }) {
            biases.add("تعميم مفرط / يقين زائد")
        }
        if (listOf("لازم اليوم", "آخر فرصة", "بسرعة قبل").any { c.contains(it) }) {
            biases.add("انحياز الاستعجال والندرة")
        }
        return if (biases.isEmpty()) "🧠 كاشف الانحياز: صياغتك متزنة نسبياً ولا يظهر انحياز واضح."
        else "🧠 كاشف الانحياز رصد:\n" + biases.joinToString("\n• ", prefix = "• ")
    }

    fun tryPhysicsConvert(raw: String): String? {
        val n = Regex("\\d+(?:\\.\\d+)?").find(raw)?.value?.toDoubleOrNull() ?: return null
        return when {
            raw.contains("بار") && raw.contains("psi") -> "$n بار = ${"%.2f".format(n * 14.5038)} PSI"
            raw.contains("واط") && raw.contains("حصان") -> "$n واط = ${"%.4f".format(n / 745.7)} حصان"
            raw.contains("لتر") && raw.contains("جالون") -> "$n لتر = ${"%.2f".format(n * 0.264172)} جالون"
            else -> null
        }
    }

    fun exportBlackBox(prefs: SharedPreferences, loc: JaxLocationState, tasksCount: Int, ledgerNet: Double): String {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        return JSONObject()
            .put("app", "JAX Ultra")
            .put("timestamp", time)
            .put("location", loc.label)
            .put("lat", loc.lat)
            .put("lon", loc.lon)
            .put("stability_score", lastStabilityScore)
            .put("tasks_open", tasksCount)
            .put("ledger_net", ledgerNet)
            .put("last_failure", prefs.getString("last_failure", "none"))
            .toString(2)
    }

    fun tryHandle(
        context: Context,
        prefs: SharedPreferences,
        loc: JaxLocationState,
        norm: String,
        raw: String,
        tasksCount: Int,
        ledgerNet: Double
    ): String? = when {
        norm.contains("موقعي") || norm.contains("اين انا") -> "📍 موقعك الحالي: ${loc.label}\n(${"%.4f".format(loc.lat)}, ${"%.4f".format(loc.lon)})"
        norm.contains("ضوضاء") || norm.contains("هدوء المكان") -> sampleAmbientNoiseDb(context)
        norm.contains("ثبات الجهاز") || norm.contains("الاهتزاز") -> getStabilityReport()
        norm.contains("راحه العين") || norm.contains("الايقاع") -> getCircadianFlux()
        norm.startsWith("احتمال:") -> bayesianUpdate(prefs, raw.substringAfter(":"))
        norm.startsWith("انحياز:") -> detectCognitiveBias(raw.substringAfter(":"))
        norm.contains("الصندوق الاسود") || norm.contains("تشخيص json") -> exportBlackBox(prefs, loc, tasksCount, ledgerNet)
        else -> tryPhysicsConvert(norm)
    }
}
