package com.ibrahim.jax

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.*

data class ChatMsg(val text: String, val isUser: Boolean, val time: String = nowTime())

private fun nowTime(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF0B0F14),
                    surface = Color(0xFF151C24),
                    primary = Color(0xFF00E676),
                    secondary = Color(0xFF1E88E5)
                )
            ) {
                JaxApp(
                    speakFn = { msg, rate -> speak(msg, rate) },
                    stopSpeakFn = { tts?.stop() }
                )
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = tts?.setLanguage(Locale("ar"))
            isTtsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    private fun speak(text: String, rate: Float) {
        if (isTtsReady) {
            tts?.setSpeechRate(rate)
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jax_tts")
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

@Composable
fun JaxApp(speakFn: (String, Float) -> Unit, stopSpeakFn: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("jax_prefs", Context.MODE_PRIVATE) }

    var apiKey by remember { mutableStateOf(prefs.getString("api_key", "") ?: "") }
    var geminiKey by remember { mutableStateOf(prefs.getString("gemini_key", "") ?: "") }
    var modelName by remember { mutableStateOf(prefs.getString("model", "openrouter/free") ?: "openrouter/free") }
    var speechRate by remember { mutableStateOf(prefs.getFloat("speech_rate", 1.0f)) }

    var showSettings by remember { mutableStateOf(false) }
    var isVoiceEnabled by remember { mutableStateOf(false) }
    var isListening by remember { mutableStateOf(false) }
    var isThinking by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("جاهز للاستقبال") }
    var inputText by remember { mutableStateOf("") }
    var testResult by remember { mutableStateOf("") }
    var timerText by remember { mutableStateOf("") }
    var activeTimer by remember { mutableStateOf<CountDownTimer?>(null) }

    val tasks = remember { mutableStateListOf<String>().apply { addAll(loadStringList(prefs, "tasks_json")) } }
    val notes = remember { mutableStateListOf<String>().apply { addAll(loadStringList(prefs, "notes_json")) } }
    val messages = remember {
        mutableStateListOf<ChatMsg>().apply {
            val saved = loadMessages(prefs)
            if (saved.isNotEmpty()) addAll(saved)
            else add(ChatMsg("أهلاً بك يا إبراهيم! أنا جاكس (النسخة الكاملة). أملك ذاكرة دائمة، مزوداً احتياطياً Gemini، واتساب والاتصال، المهام والملاحظات، فاحص الجهاز، ومحول القصبة.", false))
        }
    }
    val listState = rememberLazyListState()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    LaunchedEffect(Unit) {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.CAMERA,
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.CALL_PHONE
            )
        )
    }

    fun reply(text: String) {
        messages.add(ChatMsg(text, false))
        saveMessages(prefs, messages)
        if (isVoiceEnabled) speakFn(text, speechRate)
    }

    fun startCountdown(seconds: Long, label: String) {
        activeTimer?.cancel()
        activeTimer = object : CountDownTimer(seconds * 1000L, 1000L) {
            override fun onTick(ms: Long) {
                val s = ms / 1000
                timerText = "⏳ %02d:%02d".format(s / 60, s % 60)
            }
            override fun onFinish() {
                timerText = ""
                reply("⏰ انتهى المؤقت: $label")
            }
        }.start()
    }

    fun handleCommand(raw: String) {
        val q = raw.trim()
        if (q.isEmpty()) return
        messages.add(ChatMsg(q, true))
        saveMessages(prefs, messages)
        inputText = ""

        val norm = normalizeArabic(q)

        // بحث داخل المحادثة
        if (norm.startsWith("ابحث في المحادثه عن ")) {
            val term = q.substringAfter("عن ").trim()
            val hits = messages.filter { it.text.contains(term, ignoreCase = true) }.takeLast(5)
            reply(if (hits.isEmpty()) "لا توجد نتائج لـ: $term" else "نتائج المحادثة:\n" + hits.joinToString("\n---\n") { "[${it.time}] ${it.text.take(120)}" })
            return
        }

        // الروتينات الذكية
        if (norm == "صباح الخير") {
            val timeStr = SimpleDateFormat("hh:mm a", Locale("ar")).format(Date())
            val dateStr = SimpleDateFormat("EEEE dd/MM/yyyy", Locale("ar")).format(Date())
            val pct = getBatteryInfo(context).first
            val taskSummary = if (tasks.isEmpty()) "لا توجد مهام اليوم." else "مهامك (${tasks.size}): " + tasks.take(3).joinToString("، ")
            reply("صباح الخير يا إبراهيم! ☀️\nالساعة $timeStr — $dateStr\nالبطارية: $pct%\n$taskSummary")
            return
        }
        if (norm == "وضع النوم") {
            val flashMsg = setFlashlight(context, false)
            val audioMsg = setAudioMode(context, AudioManager.RINGER_MODE_SILENT, "الوضع الصامت")
            reply("🌙 تم تفعيل وضع النوم:\n• $flashMsg\n• $audioMsg")
            return
        }

        // تحويل القصبة / المساحات
        val areaRes = tryConvertArea(norm, q)
        if (areaRes != null) { reply(areaRes); return }

        // المؤقت
        if (norm.contains("عدّاد") || norm.contains("عداد") || norm.contains("مؤقت")) {
            val num = Regex("\\d+").find(q)?.value?.toLongOrNull()
            if (num != null && num > 0) {
                val isSec = norm.contains("ثانيه") || norm.contains("ثواني")
                val secs = if (isSec) num else num * 60
                startCountdown(secs, if (isSec) "$num ثانية" else "$num دقيقة")
                reply("تم تشغيل المؤقت لمدة ${if (isSec) "$num ثانية" else "$num دقيقة"}.")
                return
            }
        }

        // الحافظة + الذكاء الاصطناعي
        if (norm.contains("المنسوخ") || norm.contains("الحافظه")) {
            val clip = readClipboard(context)
            if (clip.isBlank()) { reply("الحافظة فارغة حالياً."); return }
            if (norm.contains("اقرا")) { reply("النص المنسوخ:\n$clip"); return }
            if (apiKey.isBlank() && geminiKey.isBlank()) {
                reply("النص المنسوخ:\n$clip\n\n(أضف مفتاح OpenRouter أو Gemini في الإعدادات لتلخيصه.)")
                return
            }
            val prompt = if (norm.contains("ترجم")) "ترجم النص التالي إلى العربية بدقة:\n$clip" else "لخّص النص التالي باختصار في نقاط:\n$clip"
            isThinking = true; statusText = "جاري المعالجة..."
            scope.launch {
                val ai = askAiWithFallback(apiKey, geminiKey, modelName, messages.takeLast(6), prompt)
                isThinking = false; statusText = "جاهز للاستقبال"
                reply(ai)
            }
            return
        }

        // الملاحظات الطويلة
        val noteRes = handleNoteCommand(norm, q, notes, prefs)
        if (noteRes != null) { reply(noteRes); return }

        // المهام المحلية
        val taskRes = handleTaskCommand(norm, q, tasks, prefs)
        if (taskRes != null) { reply(taskRes); return }

        // الحاسبة
        val calcRes = tryCalculate(q)
        if (calcRes != null) { reply(calcRes); return }

        // واتساب والاتصال
        val commRes = handleCommCommand(context, norm, q)
        if (commRes != null) { reply(commRes); return }

        // الأوامر المحلية والنظام
        val localResult = runLocalCommand(context, norm, q)
        if (localResult != null) { reply(localResult); return }

        // الذكاء الاصطناعي مع ذاكرة ومزود احتياطي
        if (apiKey.isBlank() && geminiKey.isBlank()) {
            reply("لم أفهم هذا الأمر محلياً. أضف مفتاح OpenRouter أو Gemini من الإعدادات (⚙) لتفعيل المحادثة الذكية.")
            return
        }

        isThinking = true; statusText = "جاري التفكير..."
        val historySnapshot = messages.takeLast(10).toList()
        scope.launch {
            val aiReply = askAiWithFallback(apiKey, geminiKey, modelName, historySnapshot, q)
            isThinking = false; statusText = "جاهز للاستقبال"
            reply(aiReply)
        }
    }

    val fallbackVoiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) handleCommand(spoken)
        }
    }

    val speechRecognizer = remember { SpeechRecognizer.createSpeechRecognizer(context) }
    DisposableEffect(Unit) {
        val listener = object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { statusText = "تحدث الآن..." }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { statusText = "جاري التحليل..." }
            override fun onError(error: Int) {
                isListening = false; statusText = "جاهز للاستقبال"
                val msg = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "لم ألتقط كلاماً واضحاً (رمز 7). جرّب زر الصوت الاحتياطي (🎙)."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "انتهى وقت الاستماع دون صوت."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "يرجى منح إذن الميكروفون."
                    else -> "تعذر التعرف على الصوت (رمز: $error)."
                }
                messages.add(ChatMsg(msg, false))
            }
            override fun onResults(results: Bundle?) {
                isListening = false; statusText = "جاهز للاستقبال"
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!spoken.isNullOrBlank()) handleCommand(spoken)
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
        speechRecognizer.setRecognitionListener(listener)
        onDispose { speechRecognizer.destroy(); activeTimer?.cancel() }
    }

    fun startListening() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO)); return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)
        }
        isListening = true
        speechRecognizer.startListening(intent)
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    val orbColor = when {
        isListening -> Color(0xFFFF5252)
        isThinking -> Color(0xFF29B6F6)
        timerText.isNotEmpty() -> Color(0xFFFFC107)
        else -> Color(0xFF00E676)
    }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF0B0F14)).padding(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("⚙", fontSize = 22.sp, modifier = Modifier.clickable { testResult = ""; showSettings = true }.padding(6.dp))
                Text(if (isVoiceEnabled) "🔊" else "🔇", fontSize = 20.sp, modifier = Modifier.clickable {
                    isVoiceEnabled = !isVoiceEnabled
                    if (!isVoiceEnabled) stopSpeakFn()
                }.padding(6.dp))
                Text("🗑️", fontSize = 18.sp, modifier = Modifier.clickable {
                    messages.clear()
                    prefs.edit().remove("chat_json").apply()
                    messages.add(ChatMsg("تم بدء محادثة جديدة يا إبراهيم.", false))
                }.padding(6.dp))
                Text("📤", fontSize = 18.sp, modifier = Modifier.clickable { shareChat(context, messages) }.padding(6.dp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (timerText.isNotEmpty()) {
                        Text(timerText, color = Color(0xFFFFC107), fontSize = 13.sp, modifier = Modifier.padding(end = 8.dp))
                    }
                    Text("JAX Ultra", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                }
                Text(statusText, color = orbColor, fontSize = 12.sp)
            }
        }

        Box(
            modifier = Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF151C24)).clickable {
                if (isListening) { speechRecognizer.stopListening(); isListening = false } else startListening()
            },
            contentAlignment = Alignment.Center
        ) {
            Box(modifier = Modifier.size(if (isListening || isThinking) 48.dp else 36.dp).clip(CircleShape).background(orbColor))
        }

        Spacer(Modifier.height(8.dp))

        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth()) {
            items(messages) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 295.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (msg.isUser) Color(0xFF1E88E5) else Color(0xFF1C2530))
                            .padding(10.dp)
                    ) {
                        Text(msg.text, color = Color.White, fontSize = 14.sp, lineHeight = 20.sp)
                        Text(msg.time, color = Color(0x99FFFFFF), fontSize = 10.sp, modifier = Modifier.align(Alignment.End))
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "صباح الخير" to "صباح الخير",
                "حالة الجهاز" to "حالة الجهاز",
                "مهامي" to "اعرض المهام",
                "ملاحظاتي" to "اعرض ملاحظاتي",
                "فلاش تشغيل" to "شغل الفلاش",
                "فلاش إطفاء" to "اطفئ الفلاش",
                "لخّص المنسوخ" to "لخص المنسوخ"
            ).forEach { (label, cmd) ->
                AssistChip(onClick = { handleCommand(cmd) }, label = { Text(label, color = Color.White, fontSize = 12.sp) })
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { if (isListening) { speechRecognizer.stopListening(); isListening = false } else startListening() },
                colors = ButtonDefaults.buttonColors(containerColor = if (isListening) Color(0xFFFF5252) else Color(0xFF1E293B)),
                modifier = Modifier.size(44.dp), contentPadding = PaddingValues(0.dp)
            ) { Text("🎤", fontSize = 16.sp) }

            Spacer(Modifier.width(4.dp))

            Button(
                onClick = {
                    val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث إلى جاكس...")
                    }
                    try { fallbackVoiceLauncher.launch(i) } catch (_: Exception) { reply("لا يوجد محرك صوتي مثبت.") }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF263238)),
                modifier = Modifier.size(44.dp), contentPadding = PaddingValues(0.dp)
            ) { Text("🎙", fontSize = 15.sp) }

            Spacer(Modifier.width(6.dp))

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("اكتب أمرك لجاكس...", color = Color.Gray, fontSize = 13.sp) },
                modifier = Modifier.weight(1f), singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF00E676), unfocusedBorderColor = Color(0xFF334155)
                )
            )

            Spacer(Modifier.width(6.dp))

            Button(
                onClick = { handleCommand(inputText) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676)),
                modifier = Modifier.height(44.dp)
            ) { Text("إرسال", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = Color(0xFF151C24),
            title = { Text("إعدادات JAX Ultra", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = apiKey, onValueChange = { apiKey = it },
                        label = { Text("OpenRouter API Key") },
                        visualTransformation = PasswordVisualTransformation(), singleLine = true
                    )
                    OutlinedTextField(
                        value = geminiKey, onValueChange = { geminiKey = it },
                        label = { Text("Gemini API Key (احتياطي)") },
                        visualTransformation = PasswordVisualTransformation(), singleLine = true
                    )
                    OutlinedTextField(
                        value = modelName, onValueChange = { modelName = it },
                        label = { Text("موديل OpenRouter") }, singleLine = true
                    )
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "openrouter/free" to "Auto Free",
                            "google/gemini-2.0-flash-001" to "Gemini Flash",
                            "meta-llama/llama-3.3-70b-instruct" to "Llama 70B"
                        ).forEach { (id, title) ->
                            AssistChip(onClick = { modelName = id }, label = { Text(title, fontSize = 11.sp) })
                        }
                    }
                    Text("سرعة النطق: ${"%.1f".format(speechRate)}x", color = Color.LightGray, fontSize = 12.sp)
                    Slider(value = speechRate, onValueChange = { speechRate = it }, valueRange = 0.7f..1.5f)
                    Button(
                        onClick = {
                            testResult = "جاري الفحص..."
                            scope.launch { testResult = testOpenRouterKey(apiKey.trim(), modelName.trim()) }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("فحص OpenRouter") }
                    if (testResult.isNotEmpty()) {
                        Text(testResult, color = if (testResult.startsWith("✅")) Color(0xFF00E676) else Color(0xFFFF8A80), fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val ck = apiKey.trim(); val gk = geminiKey.trim()
                    val cm = modelName.trim().ifEmpty { "openrouter/free" }
                    apiKey = ck; geminiKey = gk; modelName = cm
                    prefs.edit()
                        .putString("api_key", ck).putString("gemini_key", gk)
                        .putString("model", cm).putFloat("speech_rate", speechRate).apply()
                    reply("تم حفظ الإعدادات. OpenRouter: ${if (ck.isBlank()) "غير مضاف" else ck.take(10) + "..."} | Gemini احتياطي: ${if (gk.isBlank()) "غير مضاف" else "مفعّل"}")
                    showSettings = false
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showSettings = false }) { Text("إلغاء") } }
        )
    }
}

private fun normalizeArabic(input: String): String = input.lowercase(Locale.ROOT)
    .replace("[أإآ]".toRegex(), "ا").replace("ة", "ه").replace("ى", "ي")
    .replace("\\s+".toRegex(), " ").trim()

private fun loadStringList(prefs: android.content.SharedPreferences, key: String): List<String> = try {
    val arr = JSONArray(prefs.getString(key, "[]") ?: "[]")
    List(arr.length()) { arr.getString(it) }
} catch (_: Exception) { emptyList() }

private fun saveStringList(prefs: android.content.SharedPreferences, key: String, items: List<String>) {
    val arr = JSONArray().apply { items.forEach { put(it) } }
    prefs.edit().putString(key, arr.toString()).apply()
}

private fun saveMessages(prefs: android.content.SharedPreferences, msgs: List<ChatMsg>) {
    val arr = JSONArray().apply {
        msgs.takeLast(60).forEach { m ->
            put(JSONObject().put("t", m.text).put("u", m.isUser).put("time", m.time))
        }
    }
    prefs.edit().putString("chat_json", arr.toString()).apply()
}

private fun loadMessages(prefs: android.content.SharedPreferences): List<ChatMsg> = try {
    val arr = JSONArray(prefs.getString("chat_json", "[]") ?: "[]")
    List(arr.length()) { i ->
        val o = arr.getJSONObject(i)
        ChatMsg(o.getString("t"), o.getBoolean("u"), o.optString("time", nowTime()))
    }
} catch (_: Exception) { emptyList() }

private fun handleTaskCommand(norm: String, raw: String, tasks: MutableList<String>, prefs: android.content.SharedPreferences): String? = when {
    norm.startsWith("اضف مهمه") || norm.startsWith("مهمه:") || norm.startsWith("مهمه ") -> {
        val t = raw.substringAfter(":", raw.substringAfter("مهمة", raw.substringAfter("مهمه"))).trim()
        if (t.isEmpty()) "اكتب المهمة: أضف مهمة: ري القات" else { tasks.add(t); saveStringList(prefs, "tasks_json", tasks); "تمت إضافة المهمة ${tasks.size}: $t" }
    }
    norm == "مهامي" || norm.contains("اعرض المهام") -> if (tasks.isEmpty()) "لا توجد مهام." else "مهامك:\n" + tasks.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
    norm.contains("امسح المهام") -> { tasks.clear(); saveStringList(prefs, "tasks_json", tasks); "تم مسح المهام." }
    norm.startsWith("احذف مهمه") -> {
        val idx = Regex("\\d+").find(raw)?.value?.toIntOrNull()
        if (idx == null || idx !in 1..tasks.size) "حدد رقم مهمة صحيح." else { val r = tasks.removeAt(idx - 1); saveStringList(prefs, "tasks_json", tasks); "تم حذف: $r" }
    }
    else -> null
}

private fun handleNoteCommand(norm: String, raw: String, notes: MutableList<String>, prefs: android.content.SharedPreferences): String? = when {
    norm.startsWith("احفظ ملاحظه") || norm.startsWith("ملاحظه:") -> {
        val t = raw.substringAfter(":", raw.substringAfter("ملاحظة", raw.substringAfter("ملاحظه"))).trim()
        if (t.isEmpty()) "اكتب الملاحظة بعد النقطتين." else { notes.add(t); saveStringList(prefs, "notes_json", notes); "تم حفظ الملاحظة رقم ${notes.size}." }
    }
    norm == "ملاحظاتي" || norm.contains("اعرض ملاحظاتي") -> if (notes.isEmpty()) "لا توجد ملاحظات." else "ملاحظاتك:\n" + notes.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
    norm.startsWith("ابحث في ملاحظاتي عن ") -> {
        val q = raw.substringAfter("عن ").trim()
        val f = notes.filter { it.contains(q, true) }
        if (f.isEmpty()) "لا توجد ملاحظات مطابقة لـ: $q" else f.joinToString("\n• ", prefix = "• ")
    }
    else -> null
}

private fun tryConvertArea(norm: String, raw: String): String? {
    if (!norm.contains("قصبه") && !norm.contains("لبنه")) return null
    val num = Regex("\\d+(?:\\.\\d+)?").find(raw)?.value?.toDoubleOrNull() ?: return null
    return if (norm.contains("الى متر") || norm.contains("للمتر")) {
        "%.2f قصبة = %.2f متر مربع".format(num, num * 64.0)
    } else if (norm.contains("من متر") || norm.contains("قصبه")) {
        "%.2f متر مربع = %.2f قصبة (لبنة كبيرة)".format(num, num / 64.0)
    } else null
}

private fun tryCalculate(raw: String): String? {
    val expr = raw.replace("احسب", "").replace("كم", "").replace("×", "*").replace("÷", "/").trim()
    val m = Regex("^(-?\\d+(?:\\.\\d+)?)\\s*([+\\-*/])\\s*(-?\\d+(?:\\.\\d+)?)$").matchEntire(expr) ?: return null
    val a = m.groupValues[1].toDouble(); val b = m.groupValues[3].toDouble()
    val res = when (m.groupValues[2]) {
        "+" -> a + b; "-" -> a - b; "*" -> a * b
        "/" -> if (b != 0.0) a / b else return "لا يمكن القسمة على صفر."
        else -> return null
    }
    return "الناتج: " + (if (res % 1.0 == 0.0) res.toLong().toString() else "%.4f".format(res).trimEnd(0).trimEnd(.))
}

private fun handleCommCommand(context: Context, norm: String, raw: String): String? {
    if (norm.contains("واتساب")) {
        val body = raw.substringAfter(":", "").trim()
        val namePart = norm.substringAfter("راسل ").substringBefore(" على واتساب").trim()
        val phone = findContactPhone(context, namePart) ?: Regex("\\+?\\d{7,15}").find(raw)?.value
        return if (phone != null) {
            val clean = phone.replace("[^\\d]".toRegex(), "")
            val url = "https://wa.me/$clean" + if (body.isNotEmpty()) "?text=" + URLEncoder.encode(body, "UTF-8") else ""
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "تم فتح واتساب لـ $phone."
        } else "لم أجد رقماً لـ \"$namePart\" في جهات الاتصال."
    }
    if (norm.startsWith("اتصل ب") || norm.startsWith("اتصل ")) {
        val target = norm.removePrefix("اتصل ب").removePrefix("اتصل").trim()
        val phone = findContactPhone(context, target) ?: Regex("\\+?\\d{6,15}").find(raw)?.value
        return if (phone != null) {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "تم تجهيز الاتصال بـ $phone."
        } else "لم أجد جهة اتصال باسم \"$target\"."
    }
    return null
}

private fun findContactPhone(context: Context, query: String): String? {
    if (query.isBlank() || ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
    return try {
        val cur = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?", arrayOf("%$query%"), null
        )
        val num = if (cur != null && cur.moveToFirst()) cur.getString(1) else null
        cur?.close(); num
    } catch (_: Exception) { null }
}

private fun getBatteryInfo(context: Context): Pair<Int, Boolean> {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
    return pct to charging
}

private fun getDeviceHealth(context: Context): String {
    val (pct, charging) = getBatteryInfo(context)
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
    val freeRamMb = mi.availMem / (1024 * 1024)
    val stat = StatFs(Environment.getDataDirectory().path)
    val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val net = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
    val netType = when {
        net == null -> "غير متصل"
        net.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        net.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "بيانات الجوال"
        else -> "متصل"
    }
    return "📊 حالة الجهاز:\n• البطارية: $pct% (${if (charging) "يشحن" else "غير موصول"})\n• الذاكرة المتاحة: $freeRamMb MB\n• التخزين الحر: ${"%.1f".format(freeGb)} GB\n• الشبكة: $netType"
}

private fun setAudioMode(context: Context, mode: Int, label: String): String = try {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    am.ringerMode = mode
    "تم تفعيل $label."
} catch (_: Exception) { "تعذر تغيير وضع الصوت." }

private fun readClipboard(context: Context): String {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    return cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim() ?: ""
}

private fun shareChat(context: Context, messages: List<ChatMsg>) {
    val text = messages.joinToString("\n\n") { (if (it.isUser) "إبراهيم" else "جاكس") + " (${it.time}):\n${it.text}" }
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text)
    }, "مشاركة المحادثة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun runLocalCommand(context: Context, norm: String, raw: String): String? = when {
    norm in listOf("هلو", "مرحبا", "اهلا", "السلام عليكم") -> "أهلاً بك يا إبراهيم! كيف أساعدك؟"
    norm.contains("حاله الجهاز") || norm.contains("فحص الجهاز") -> getDeviceHealth(context)
    norm.contains("وضع صامت") -> setAudioMode(context, AudioManager.RINGER_MODE_SILENT, "الوضع الصامت")
    norm.contains("وضع عادي") -> setAudioMode(context, AudioManager.RINGER_MODE_NORMAL, "الوضع العادي")
    norm.contains("ارفع الصوت") -> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(AudioManager.STREAM_RING, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
        "تم رفع مستوى الصوت."
    }
    norm.contains("كم تمتلك اوامر") || norm.contains("اوامرك") ->
        "أوامري: صباح الخير، وضع النوم، حالة الجهاز، واتساب/اتصال بالاسم، مهامي، ملاحظاتي، مؤقت، حاسبة، تحويل القصبة، الفلاش، البطارية، الساعة، المنبه، فتح التطبيقات، والبحث."
    norm.contains("الساعه") || norm.contains("الوقت") -> "الساعة الآن: " + SimpleDateFormat("hh:mm a", Locale("ar")).format(Date())
    norm.contains("التاريخ") || norm.contains("اليوم") -> "تاريخ اليوم: " + SimpleDateFormat("EEEE dd/MM/yyyy", Locale("ar")).format(Date())
    norm.contains("البطاريه") -> "البطارية: ${getBatteryInfo(context).first}%"
    norm.contains("شغل الفلاش") || norm.contains("ولع الفلاش") -> setFlashlight(context, true)
    norm.contains("اطفئ الفلاش") || norm.contains("طفي الفلاش") -> setFlashlight(context, false)
    norm.contains("افتح واتساب") -> openApp(context, "com.whatsapp", "واتساب")
    norm.contains("افتح فيسبوك") -> openApp(context, "com.facebook.katana", "فيسبوك")
    norm.contains("افتح تيليجرام") -> openApp(context, "org.telegram.messenger", "تيليجرام")
    norm.contains("افتح يوتيوب") -> openApp(context, "com.google.android.youtube", "يوتيوب")
    norm.contains("افتح الكاميرا") -> { context.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); "تم فتح الكاميرا." }
    norm.contains("افتح الاعدادات") -> { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); "تم فتح الإعدادات." }
    norm.startsWith("ابحث عن ") -> {
        val q = raw.substringAfter("عن ").trim()
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        "جاري البحث عن: $q"
    }
    norm.contains("منبه") -> {
        val nums = Regex("\\d+").findAll(raw).map { it.value.toInt() }.toList()
        if (nums.isNotEmpty()) {
            val h = nums[0].coerceIn(0, 23); val m = if (nums.size > 1) nums[1].coerceIn(0, 59) else 0
            context.startActivity(Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, h); putExtra(AlarmClock.EXTRA_MINUTES, m); putExtra(AlarmClock.EXTRA_MESSAGE, "منبه جاكس")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            "تم ضبط المنبه الساعة $h:${"%02d".format(m)}"
        } else "حدد الوقت: اضبط منبه 7 30"
    }
    else -> null
}

private fun openApp(context: Context, pkg: String, label: String): String {
    val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return "تطبيق $label غير مثبت."
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); context.startActivity(intent); return "تم فتح $label."
}

private fun setFlashlight(context: Context, on: Boolean): String = try {
    val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    val id = cm.cameraIdList.firstOrNull() ?: return "لا يوجد فلاش."
    cm.setTorchMode(id, on); if (on) "تم تشغيل الفلاش." else "تم إطفاء الفلاش."
} catch (e: Exception) { "تعذر التحكم بالفلاش: ${e.localizedMessage}" }

private suspend fun testOpenRouterKey(apiKey: String, model: String): String = withContext(Dispatchers.IO) {
    if (apiKey.isBlank()) return@withContext "❌ مفتاح OpenRouter فارغ."
    try {
        val conn = (URL("https://openrouter.ai/api/v1/chat/completions").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("HTTP-Referer", "https://github.com/ly2604108-crypto/Public")
            setRequestProperty("X-Title", "JAX-Android")
            setRequestProperty("Content-Type", "application/json")
            connectTimeout = 10000; readTimeout = 15000; doOutput = true
        }
        val body = JSONObject().put("model", model.ifBlank { "openrouter/free" }).put("max_tokens", 8)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "hi")))
        OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
        when (conn.responseCode) {
            in 200..299 -> "✅ المفتاح والموديل يعملان."
            401 -> "❌ 401: المفتاح غير صالح."
            402 -> "❌ 402: الرصيد غير كافٍ."
            404 -> "❌ 404: الموديل غير موجود."
            429 -> "❌ 429: ضغط/حد طلبات مؤقت على الموديل."
            else -> "❌ خطأ ${conn.responseCode}"
        }
    } catch (e: Exception) { "❌ تعذر الاتصال: ${e.localizedMessage}" }
}

private suspend fun askAiWithFallback(openRouterKey: String, geminiKey: String, model: String, history: List<ChatMsg>, prompt: String): String = withContext(Dispatchers.IO) {
    if (openRouterKey.isNotBlank()) {
        val res = callOpenRouter(openRouterKey, model, history, prompt)
        if (!res.startsWith("__ERR__")) return@withContext res
        if (geminiKey.isNotBlank()) {
            val gRes = callGeminiDirect(geminiKey, prompt)
            return@withContext "$gRes\n\n(تم التحويل تلقائياً إلى Gemini الاحتياطي بسبب ${res.removePrefix("__ERR__")})"
        }
        return@withContext formatAiError(res.removePrefix("__ERR__"))
    }
    if (geminiKey.isNotBlank()) return@withContext callGeminiDirect(geminiKey, prompt)
    "لم يتم ضبط أي مفتاح ذكاء اصطناعي."
}

private fun formatAiError(codeStr: String): String = when (codeStr.trim()) {
    "401" -> "خطأ 401: تحقق من مفتاح OpenRouter."
    "402" -> "خطأ 402: الرصيد غير كافٍ لهذا الموديل؛ جرّب openrouter/free أو أضف مفتاح Gemini الاحتياطي."
    "404" -> "خطأ 404: اسم الموديل غير متاح؛ بدّله من الإعدادات."
    "429" -> "خطأ 429: تم تجاوز حد الطلبات المؤقت على الموديل؛ انتظر قليلاً أو أضف مفتاح Gemini الاحتياطي."
    else -> "خطأ من مزود الذكاء الاصطناعي ($codeStr)."
}

private fun callOpenRouter(apiKey: String, model: String, history: List<ChatMsg>, prompt: String): String = try {
    val conn = (URL("https://openrouter.ai/api/v1/chat/completions").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
        setRequestProperty("HTTP-Referer", "https://github.com/ly2604108-crypto/Public")
        setRequestProperty("X-Title", "JAX-Android")
        setRequestProperty("Content-Type", "application/json")
        connectTimeout = 15000; readTimeout = 30000; doOutput = true
    }
    val msgs = JSONArray().apply {
        put(JSONObject().put("role", "system").put("content", "أنت جاكس، مساعد ذكي لإبراهيم. أجب بالعربية بوضوح وإيجاز."))
        history.takeLast(8).forEach { put(JSONObject().put("role", if (it.isUser) "user" else "assistant").put("content", it.text)) }
        if (history.lastOrNull()?.text != prompt) put(JSONObject().put("role", "user").put("content", prompt))
    }
    val body = JSONObject().put("model", model.trim().ifEmpty { "openrouter/free" }).put("messages", msgs)
    OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
    val code = conn.responseCode
    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
    val resp = BufferedReader(InputStreamReader(stream)).use { it.readText() }
    if (code !in 200..299) "__ERR__$code"
    else JSONObject(resp).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim()
} catch (_: Exception) { "__ERR__NET" }

private fun callGeminiDirect(apiKey: String, prompt: String): String = try {
    val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=${apiKey.trim()}")
    val conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; setRequestProperty("Content-Type", "application/json")
        connectTimeout = 15000; readTimeout = 30000; doOutput = true
    }
    val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
    OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
    val code = conn.responseCode
    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
    val resp = BufferedReader(InputStreamReader(stream)).use { it.readText() }
    if (code !in 200..299) "تعذر الاتصال بـ Gemini الاحتياطي ($code)."
    else JSONObject(resp).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text").trim()
} catch (_: Exception) { "تعذر الاتصال بـ Gemini الاحتياطي." }
