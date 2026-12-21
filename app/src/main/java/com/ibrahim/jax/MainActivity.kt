package com.ibrahim.jax

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.os.CountDownTimer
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
    var modelName by remember { mutableStateOf(prefs.getString("model", "google/gemini-2.0-flash-001") ?: "google/gemini-2.0-flash-001") }
    var speechRate by remember { mutableStateOf(prefs.getFloat("speech_rate", 1.0f)) }
    var showSettings by remember { mutableStateOf(false) }
    var isVoiceEnabled by remember { mutableStateOf(false) }
    var isListening by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("جاهز للاستقبال") }
    var inputText by remember { mutableStateOf("") }
    var testResult by remember { mutableStateOf("") }
    var timerText by remember { mutableStateOf("") }
    var activeTimer by remember { mutableStateOf<CountDownTimer?>(null) }

    val tasks = remember { mutableStateListOf<String>().apply { addAll(loadTasks(prefs)) } }

    val messages = remember {
        mutableStateListOf(
            ChatMsg("أهلاً بك يا إبراهيم! أنا جاكس (النسخة الكاملة). أملك ذاكرة محادثة، مهام محلية، مؤقت، حاسبة، قراءة الحافظة، وأوامر الهاتف مع OpenRouter.", false)
        )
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
                Manifest.permission.READ_CONTACTS
            )
        )
    }

    fun reply(text: String) {
        messages.add(ChatMsg(text, false))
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
        inputText = ""

        val norm = normalizeArabic(q)

        // أوامر المؤقت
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

        // أوامر الحافظة + الذكاء الاصطناعي
        if (norm.contains("المنسوخ") || norm.contains("الحافظه")) {
            val clip = readClipboard(context)
            if (clip.isBlank()) {
                reply("الحافظة فارغة حالياً.")
                return
            }
            if (norm.contains("اقرا")) {
                reply("النص المنسوخ:\n$clip")
                return
            }
            if (apiKey.isBlank()) {
                reply("النص المنسوخ:\n$clip\n\n(أضف مفتاح OpenRouter في الإعدادات لتلخيصه أو ترجمته.)")
                return
            }
            val actionPrompt = if (norm.contains("ترجم")) {
                "ترجم النص التالي إلى العربية بشكل واضح ودقيق:\n$clip"
            } else {
                "لخّص النص التالي باختصار شديد في نقاط:\n$clip"
            }
            statusText = "جاري المعالجة..."
            scope.launch {
                val ai = askOpenRouter(apiKey, modelName, messages.takeLast(6), actionPrompt)
                statusText = "جاهز للاستقبال"
                reply(ai)
            }
            return
        }

        // أوامر المهام المحلية
        val taskRes = handleTaskCommand(norm, q, tasks, prefs)
        if (taskRes != null) {
            reply(taskRes)
            return
        }

        // أوامر الحاسبة الفورية
        val calcRes = tryCalculate(norm, q)
        if (calcRes != null) {
            reply(calcRes)
            return
        }

        // باقي الأوامر المحلية
        val localResult = runLocalCommand(context, norm, q)
        if (localResult != null) {
            reply(localResult)
            return
        }

        // إرسال للذكاء الاصطناعي مع ذاكرة آخر 10 رسائل
        if (apiKey.isBlank()) {
            reply("لم أفهم هذا الأمر محلياً. لتفعيل الذكاء الاصطناعي والذاكرة، افتح الإعدادات (⚙) وضع مفتاح OpenRouter API.")
            return
        }

        statusText = "جاري التفكير..."
        val historySnapshot = messages.takeLast(10).toList()
        scope.launch {
            val aiReply = askOpenRouter(apiKey, modelName, historySnapshot, q)
            statusText = "جاهز للاستقبال"
            reply(aiReply)
        }
    }

    // مسار احتياطي لنافذة الصوت الرسمية من أندرويد
    val fallbackVoiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()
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
                isListening = false
                statusText = "جاهز للاستقبال"
                val msg = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "لم ألتقط كلاماً واضحاً (رمز 7). جرّب زر الصوت الاحتياطي (🎙) بجانب الميكروفون."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "انتهى وقت الاستماع دون صوت."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "يرجى منح إذن الميكروفون للتطبيق."
                    else -> "تعذر التعرف على الصوت (رمز: $error)."
                }
                messages.add(ChatMsg(msg, false))
            }
            override fun onResults(results: Bundle?) {
                isListening = false
                statusText = "جاهز للاستقبال"
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spoken = matches?.firstOrNull()
                if (!spoken.isNullOrBlank()) handleCommand(spoken)
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
        speechRecognizer.setRecognitionListener(listener)
        onDispose {
            speechRecognizer.destroy()
            activeTimer?.cancel()
        }
    }

    fun startListening() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            return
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

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF0B0F14)).padding(12.dp)) {
        // الشريط العلوي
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
                    messages.add(ChatMsg("تم بدء محادثة جديدة يا إبراهيم.", false))
                }.padding(6.dp))
                Text("📤", fontSize = 18.sp, modifier = Modifier.clickable {
                    shareChat(context, messages)
                }.padding(6.dp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (timerText.isNotEmpty()) {
                        Text(timerText, color = Color(0xFFFFC107), fontSize = 13.sp, modifier = Modifier.padding(end = 8.dp))
                    }
                    Text("JAX - جاكس", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                }
                Text(statusText, color = Color(0xFF00E676), fontSize = 12.sp)
            }
        }

        // الدائرة التفاعلية
        Box(
            modifier = Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF151C24)).clickable {
                if (isListening) { speechRecognizer.stopListening(); isListening = false } else startListening()
            },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier.size(if (isListening) 50.dp else 38.dp).clip(CircleShape)
                    .background(if (isListening) Color(0xFFFF5252) else Color(0xFF00E676))
            )
        }

        Spacer(Modifier.height(8.dp))

        // قائمة المحادثة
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
                        Spacer(Modifier.height(2.dp))
                        Text(msg.time, color = Color(0x99FFFFFF), fontSize = 10.sp, modifier = Modifier.align(Alignment.End))
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // شريط الاختصارات السريعة
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "مهامي" to "اعرض المهام",
                "الساعة" to "كم الساعة",
                "البطارية" to "كم البطارية",
                "فلاش تشغيل" to "شغل الفلاش",
                "فلاش إطفاء" to "اطفئ الفلاش",
                "لخّص المنسوخ" to "لخص المنسوخ",
                "الأوامر" to "كم تمتلك اوامر"
            ).forEach { (label, cmd) ->
                AssistChip(
                    onClick = { handleCommand(cmd) },
                    label = { Text(label, color = Color.White, fontSize = 12.sp) }
                )
            }
        }

        // شريط الإدخال
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { if (isListening) { speechRecognizer.stopListening(); isListening = false } else startListening() },
                colors = ButtonDefaults.buttonColors(containerColor = if (isListening) Color(0xFFFF5252) else Color(0xFF1E293B)),
                modifier = Modifier.size(44.dp),
                contentPadding = PaddingValues(0.dp)
            ) { Text("🎤", fontSize = 16.sp) }

            Spacer(Modifier.width(4.dp))

            Button(
                onClick = {
                    val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث إلى جاكس...")
                    }
                    try { fallbackVoiceLauncher.launch(i) } catch (_: Exception) {
                        reply("لا يوجد محرك تعرف صوتي مثبت على الهاتف.")
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF263238)),
                modifier = Modifier.size(44.dp),
                contentPadding = PaddingValues(0.dp)
            ) { Text("🎙", fontSize = 15.sp) }

            Spacer(Modifier.width(6.dp))

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("اكتب أمرك لجاكس...", color = Color.Gray, fontSize = 13.sp) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF00E676),
                    unfocusedBorderColor = Color(0xFF334155)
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
            title = { Text("إعدادات JAX وOpenRouter", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("OpenRouter API Key") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = modelName,
                        onValueChange = { modelName = it },
                        label = { Text("اسم الموديل") },
                        singleLine = true
                    )
                    Text("اختيار سريع للموديل:", color = Color.LightGray, fontSize = 12.sp)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "google/gemini-2.0-flash-001" to "Gemini Flash",
                            "meta-llama/llama-3.3-70b-instruct" to "Llama 70B",
                            "deepseek/deepseek-chat" to "DeepSeek"
                        ).forEach { (id, title) ->
                            AssistChip(onClick = { modelName = id }, label = { Text(title, fontSize = 11.sp) })
                        }
                    }
                    Text("سرعة القراءة الصوتية: ${"%.1f".format(speechRate)}x", color = Color.LightGray, fontSize = 12.sp)
                    Slider(value = speechRate, onValueChange = { speechRate = it }, valueRange = 0.7f..1.5f)
                    Button(
                        onClick = {
                            testResult = "جاري الفحص..."
                            scope.launch {
                                testResult = testOpenRouterKey(apiKey.trim(), modelName.trim())
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("فحص المفتاح والاتصال") }
                    if (testResult.isNotEmpty()) {
                        Text(testResult, color = if (testResult.startsWith("✅")) Color(0xFF00E676) else Color(0xFFFF8A80), fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cleanKey = apiKey.trim()
                    val cleanModel = modelName.trim().ifEmpty { "google/gemini-2.0-flash-001" }
                    apiKey = cleanKey
                    modelName = cleanModel
                    prefs.edit()
                        .putString("api_key", cleanKey)
                        .putString("model", cleanModel)
                        .putFloat("speech_rate", speechRate)
                        .apply()
                    messages.add(ChatMsg("تم حفظ الإعدادات. المفتاح: (${cleanKey.take(10)}...) | الموديل: $cleanModel", false))
                    showSettings = false
                }) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = { showSettings = false }) { Text("إلغاء") }
            }
        )
    }
}

private fun normalizeArabic(input: String): String {
    return input.lowercase(Locale.ROOT)
        .replace("[أإآ]".toRegex(), "ا")
        .replace("ة", "ه")
        .replace("ى", "ي")
        .replace("\\s+".toRegex(), " ")
        .trim()
}

private fun loadTasks(prefs: android.content.SharedPreferences): List<String> {
    val raw = prefs.getString("tasks_json", "[]") ?: "[]"
    return try {
        val arr = JSONArray(raw)
        List(arr.length()) { arr.getString(it) }
    } catch (_: Exception) { emptyList() }
}

private fun saveTasks(prefs: android.content.SharedPreferences, tasks: List<String>) {
    val arr = JSONArray()
    tasks.forEach { arr.put(it) }
    prefs.edit().putString("tasks_json", arr.toString()).apply()
}

private fun handleTaskCommand(norm: String, raw: String, tasks: MutableList<String>, prefs: android.content.SharedPreferences): String? {
    return when {
        norm.startsWith("اضف مهمه") || norm.startsWith("مهمه:") || norm.startsWith("مهمه ") -> {
            val text = raw.substringAfter(":", raw.substringAfter("مهمة", raw.substringAfter("مهمه"))).trim()
            if (text.isEmpty()) "اكتب نص المهمة مثلاً: أضف مهمة: مراجعة الكود"
            else {
                tasks.add(text)
                saveTasks(prefs, tasks)
                "تمت إضافة المهمة رقم ${tasks.size}: $text"
            }
        }
        norm.contains("اعرض المهام") || norm == "مهامي" || norm.contains("المهام") && !norm.contains("امسح") && !norm.contains("احذف") -> {
            if (tasks.isEmpty()) "لا توجد مهام محفوظة حالياً."
            else "مهامك الحالية:\n" + tasks.mapIndexed { i, t -> "${i + 1}. $t" }.joinToString("\n")
        }
        norm.contains("امسح المهام") || norm.contains("احذف كل المهام") -> {
            tasks.clear()
            saveTasks(prefs, tasks)
            "تم مسح جميع المهام."
        }
        norm.startsWith("احذف مهمه") -> {
            val idx = Regex("\\d+").find(raw)?.value?.toIntOrNull()
            if (idx == null || idx !in 1..tasks.size) "حدد رقم مهمة صحيح مثلاً: احذف مهمة 1"
            else {
                val removed = tasks.removeAt(idx - 1)
                saveTasks(prefs, tasks)
                "تم حذف المهمة: $removed"
            }
        }
        else -> null
    }
}

private fun tryCalculate(norm: String, raw: String): String? {
    val expr = raw.replace("احسب", "").replace("كم", "").replace("×", "*").replace("÷", "/").trim()
    val m = Regex("^(-?\\d+(?:\\.\\d+)?)\\s*([+\\-*/])\\s*(-?\\d+(?:\\.\\d+)?)$").matchEntire(expr) ?: return null
    val a = m.groupValues[1].toDouble()
    val op = m.groupValues[2]
    val b = m.groupValues[3].toDouble()
    val res = when (op) {
        "+" -> a + b
        "-" -> a - b
        "*" -> a * b
        "/" -> if (b != 0.0) a / b else return "لا يمكن القسمة على صفر."
        else -> return null
    }
    val formatted = if (res % 1.0 == 0.0) res.toLong().toString() else "%.4f".format(res).trimEnd("0").trimEnd(".")
    return "الناتج: $formatted"
}

private fun readClipboard(context: Context): String {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val item = cm.primaryClip?.getItemAt(0) ?: return ""
    return item.coerceToText(context)?.toString()?.trim() ?: ""
}

private fun shareChat(context: Context, messages: List<ChatMsg>) {
    val text = messages.joinToString("\n\n") { (if (it.isUser) "إبراهيم" else "جاكس") + " (${it.time}):\n${it.text}" }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, "مشاركة سجل المحادثة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun runLocalCommand(context: Context, norm: String, raw: String): String? {
    return when {
        norm in listOf("هلو", "مرحبا", "اهلا", "السلام عليكم", "صباح الخير", "مساء الخير") ->
            "أهلاً بك يا إبراهيم! كيف أساعدك؟"

        norm.contains("كم تمتلك اوامر") || norm.contains("اوامرك") || norm.contains("المساعده") ->
            "أوامري المحلية:\n• افتح واتساب / فيسبوك / تيليجرام / يوتيوب / الكاميرا / الاعدادات\n• شغل الفلاش / اطفئ الفلاش\n• كم الساعة / كم التاريخ / كم البطارية / كم لدي ارقام\n• أضف مهمة: ... / اعرض المهام / احذف مهمة 1\n• مؤقت 5 دقائق / عداد 30 ثانية\n• لخص المنسوخ / ترجم المنسوخ / اقرا المنسوخ\n• احسب 125 * 4\n• اضبط منبه 7 30 / ابحث عن ...\nومع ربط OpenRouter أتذكر آخر 10 رسائل وأجيبك على أي سؤال."

        norm.contains("الساعه") || norm.contains("الوقت") ->
            "الساعة الآن: " + SimpleDateFormat("hh:mm a", Locale("ar")).format(Date())

        norm.contains("التاريخ") || norm.contains("اليوم") ->
            "تاريخ اليوم: " + SimpleDateFormat("EEEE dd/MM/yyyy", Locale("ar")).format(Date())

        norm.contains("البطاريه") || norm.contains("الشحن") -> {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            "نسبة البطارية الحالية: $pct%"
        }

        norm.contains("شغل الفلاش") || norm.contains("افتح الفلاش") || norm.contains("ولع الفلاش") ->
            setFlashlight(context, true)

        norm.contains("اطفئ الفلاش") || norm.contains("اغلق الفلاش") || norm.contains("طفي الفلاش") ->
            setFlashlight(context, false)

        norm.contains("ارقام") || norm.contains("جهات الاتصال") ->
            countContacts(context)

        norm.contains("افتح واتساب") -> openApp(context, "com.whatsapp", "واتساب")
        norm.contains("افتح فيسبوك") -> openApp(context, "com.facebook.katana", "فيسبوك")
        norm.contains("افتح تيليجرام") -> openApp(context, "org.telegram.messenger", "تيليجرام")
        norm.contains("افتح يوتيوب") -> openApp(context, "com.google.android.youtube", "يوتيوب")
        norm.contains("افتح الكاميرا") -> {
            context.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "تم فتح الكاميرا."
        }
        norm.contains("افتح الاعدادات") -> {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "تم فتح الإعدادات."
        }

        norm.startsWith("ابحث عن ") -> {
            val query = raw.substringAfter("عن ").trim()
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query)))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "جاري البحث عن: $query"
        }

        norm.contains("منبه") -> {
            val nums = Regex("\\d+").findAll(raw).map { it.value.toInt() }.toList()
            if (nums.isNotEmpty()) {
                val h = nums[0].coerceIn(0, 23)
                val m = if (nums.size > 1) nums[1].coerceIn(0, 59) else 0
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, h)
                    putExtra(AlarmClock.EXTRA_MINUTES, m)
                    putExtra(AlarmClock.EXTRA_MESSAGE, "منبه جاكس")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                "تم ضبط المنبه الساعة $h:${"%02d".format(m)}"
            } else "حدد الوقت مثلاً: اضبط منبه 7 30"
        }

        else -> null
    }
}

private fun openApp(context: Context, pkg: String, label: String): String {
    val intent = context.packageManager.getLaunchIntentForPackage(pkg)
    return if (intent != null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        "تم فتح تطبيق $label."
    } else "تطبيق $label غير مثبت على هاتفك."
}

private fun setFlashlight(context: Context, on: Boolean): String {
    return try {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull() ?: return "لا توجد كاميرا/فلاش في الجهاز."
        cm.setTorchMode(id, on)
        if (on) "تم تشغيل الفلاش." else "تم إطفاء الفلاش."
    } catch (e: Exception) {
        "تعذر التحكم بالفلاش: ${e.localizedMessage}"
    }
}

private fun countContacts(context: Context): String {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
        return "يرجى منح إذن جهات الاتصال أولاً."
    }
    return try {
        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone._ID), null, null, null
        )
        val count = cursor?.count ?: 0
        cursor?.close()
        "لديك تقريباً $count رقم هاتف محفوظ."
    } catch (_: Exception) { "تعذر قراءة جهات الاتصال." }
}

private suspend fun testOpenRouterKey(apiKey: String, model: String): String = withContext(Dispatchers.IO) {
    if (apiKey.isBlank()) return@withContext "❌ المفتاح فارغ."
    try {
        val url = URL("https://openrouter.ai/api/v1/chat/completions")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("HTTP-Referer", "https://github.com/ly2604108-crypto/Public")
            setRequestProperty("X-Title", "JAX-Android")
            setRequestProperty("Content-Type", "application/json")
            connectTimeout = 10000
            readTimeout = 15000
            doOutput = true
        }
        val body = JSONObject().apply {
            put("model", model.ifBlank { "google/gemini-2.0-flash-001" })
            put("max_tokens", 10)
            put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "مرحبا")))
        }
        OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
        val code = conn.responseCode
        when (code) {
            in 200..299 -> "✅ المفتاح والموديل يعملان بنجاح!"
            401 -> "❌ خطأ 401: المفتاح غير صالح أو منتهي."
            402 -> "❌ خطأ 402: رصيد الحساب غير كافٍ لهذا الموديل."
            404 -> "❌ خطأ 404: اسم الموديل غير صحيح."
            else -> "❌ خطأ من الخادم: $code"
        }
    } catch (e: Exception) {
        "❌ تعذر الاتصال بالإنترنت: ${e.localizedMessage}"
    }
}

private suspend fun askOpenRouter(
    apiKey: String,
    model: String,
    history: List<ChatMsg>,
    prompt: String
): String = withContext(Dispatchers.IO) {
    try {
        val url = URL("https://openrouter.ai/api/v1/chat/completions")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
            setRequestProperty("HTTP-Referer", "https://github.com/ly2604108-crypto/Public")
            setRequestProperty("X-Title", "JAX-Android")
            setRequestProperty("Content-Type", "application/json")
            connectTimeout = 15000
            readTimeout = 30000
            doOutput = true
        }
        val msgs = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", "أنت جاكس، مساعد ذكي لإبراهيم. أجب باللغة العربية بوضوح وإيجاز عملي."))
            history.takeLast(8).forEach { m ->
                put(JSONObject().put("role", if (m.isUser) "user" else "assistant").put("content", m.text))
            }
            if (history.lastOrNull()?.text != prompt) {
                put(JSONObject().put("role", "user").put("content", prompt))
            }
        }
        val body = JSONObject().apply {
            put("model", model.trim().ifEmpty { "google/gemini-2.0-flash-001" })
            put("messages", msgs)
        }
        OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val resp = BufferedReader(InputStreamReader(stream)).use { it.readText() }
        if (code !in 200..299) {
            return@withContext when (code) {
                401 -> "خطأ 401: تحقق من مفتاح OpenRouter API."
                402 -> "خطأ 402: رصيد حسابك في OpenRouter غير كافٍ لهذا الموديل."
                404 -> "خطأ 404: الموديل غير موجود، اختر موديلاً آخر من الإعدادات."
                else -> "خطأ من مزود الذكاء الاصطناعي ($code)."
            }
        }
        val json = JSONObject(resp)
        json.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim()
    } catch (_: Exception) {
        "تعذر الاتصال بالإنترنت أو بخادم OpenRouter."
    }
}
