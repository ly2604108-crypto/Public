package com.ibrahim.jax

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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

data class ChatMsg(val text: String, val isUser: Boolean)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                background = Color(0xFF0B0F14),
                surface = Color(0xFF151C24),
                primary = Color(0xFF00E676),
                secondary = Color(0xFF1E88E5)
            )) {
                JaxApp(speakFn = { msg -> speak(msg) })
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = tts?.setLanguage(Locale("ar"))
            isTtsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    private fun speak(text: String) {
        if (isTtsReady) {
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
fun JaxApp(speakFn: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("jax_prefs", Context.MODE_PRIVATE) }

    var apiKey by remember { mutableStateOf(prefs.getString("api_key", "") ?: "") }
    var modelName by remember { mutableStateOf(prefs.getString("model", "google/gemini-2.0-flash-001") ?: "google/gemini-2.0-flash-001") }
    var showSettings by remember { mutableStateOf(false) }
    var isVoiceEnabled by remember { mutableStateOf(false) }
    var isListening by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("جاهز للاستقبال") }
    var inputText by remember { mutableStateOf("") }

    val messages = remember {
        mutableStateListOf(
            ChatMsg("أهلاً بك يا إبراهيم! أنا جاكس جاهز. اكتب أمرك أو اضغط الميكروفون، ويمكنك ربط مفتاح OpenRouter من أيقونة الإعدادات في الأعلى.", false)
        )
    }
    val listState = rememberLazyListState()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    LaunchedEffect(Unit) {
        permissionLauncher.launch(arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.READ_CONTACTS
        ))
    }

    fun reply(text: String) {
        messages.add(ChatMsg(text, false))
        if (isVoiceEnabled) speakFn(text)
    }

    fun handleCommand(raw: String) {
        val q = raw.trim()
        if (q.isEmpty()) return
        messages.add(ChatMsg(q, true))
        inputText = ""

        val norm = normalizeArabic(q)
        val localResult = runLocalCommand(context, norm, q)
        if (localResult != null) {
            reply(localResult)
            return
        }

        if (apiKey.isBlank()) {
            reply("لم أفهم هذا الأمر محلياً. لكي أجيبك على كل الأسئلة والمحادثات، افتح الإعدادات (⚙) وضع مفتاح OpenRouter API الخاص بك.")
            return
        }

        statusText = "جاري التفكير..."
        scope.launch {
            val aiReply = askOpenRouter(apiKey, modelName, q)
            statusText = "جاهز للاستقبال"
            reply(aiReply)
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
                    SpeechRecognizer.ERROR_NO_MATCH -> "لم ألتقط كلاماً واضحاً، حاول التحدث بصوت أعلى وأقرب للميكروفون."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "انتهى وقت الاستماع دون صوت."
                    SpeechRecognizer.ERROR_AUDIO -> "مشكلة في تسجيل الصوت."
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
        onDispose { speechRecognizer.destroy() }
    }

    fun startListening() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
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
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("⚙", fontSize = 24.sp, modifier = Modifier.clickable { showSettings = true }.padding(8.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isVoiceEnabled) "🔊" else "🔇", fontSize = 20.sp, modifier = Modifier.clickable { isVoiceEnabled = !isVoiceEnabled }.padding(8.dp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("JAX - جاكس", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text(statusText, color = Color(0xFF00E676), fontSize = 12.sp)
            }
        }

        // الدائرة الوسطى التفاعلية
        Box(
            modifier = Modifier.fillMaxWidth().height(90.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF151C24)).clickable {
                if (isListening) { speechRecognizer.stopListening(); isListening = false } else startListening()
            },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier.size(if (isListening) 60.dp else 46.dp).clip(CircleShape)
                    .background(if (isListening) Color(0xFFFF5252) else Color(0xFF00E676))
            )
        }

        Spacer(Modifier.height(10.dp))

        // قائمة المحادثة
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth()) {
            items(messages) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 290.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (msg.isUser) Color(0xFF1E88E5) else Color(0xFF1C2530))
                            .padding(12.dp)
                    ) {
                        Text(msg.text, color = Color.White, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // شريط الإدخال
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { if (isListening) { speechRecognizer.stopListening(); isListening = false } else startListening() },
                colors = ButtonDefaults.buttonColors(containerColor = if (isListening) Color(0xFFFF5252) else Color(0xFF1E293B)),
                modifier = Modifier.size(48.dp),
                contentPadding = PaddingValues(0.dp)
            ) { Text("🎤", fontSize = 18.sp) }

            Spacer(Modifier.width(6.dp))

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("اكتب أمرك لجاكس...", color = Color.Gray) },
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
                modifier = Modifier.height(48.dp)
            ) { Text("إرسال", color = Color.Black, fontWeight = FontWeight.Bold) }
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = Color(0xFF151C24),
            title = { Text("إعدادات الذكاء الاصطناعي (OpenRouter)", color = Color.White) },
            text = {
                Column {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("OpenRouter API Key") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = modelName,
                        onValueChange = { modelName = it },
                        label = { Text("اسم الموديل") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cleanKey = apiKey.trim()
                    val cleanModel = modelName.trim().ifEmpty { "google/gemini-2.0-flash-001" }
                    apiKey = cleanKey
                    modelName = cleanModel
                    prefs.edit().putString("api_key", cleanKey).putString("model", cleanModel).apply()
                    messages.add(ChatMsg("تم حفظ المفتاح (${cleanKey.take(10)}...) والموديل: $cleanModel", false))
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

private fun runLocalCommand(context: Context, norm: String, raw: String): String? {
    return when {
        norm in listOf("هلو", "مرحبا", "اهلا", "السلام عليكم", "صباح الخير", "مساء الخير") ->
            "أهلاً بك يا إبراهيم! كيف أساعدك؟"

        norm.contains("كم تمتلك اوامر") || norm.contains("اوامرك") || norm.contains("المساعده") ->
            "أوامري المحلية:\n• افتح واتساب / فيسبوك / تيليجرام / يوتيوب / الكاميرا / الاعدادات\n• شغل الفلاش / اطفئ الفلاش\n• كم الساعة / كم التاريخ\n• كم البطارية\n• كم لدي ارقام\n• اضبط منبه 7 30\n• ابحث عن ...\nومع ربط OpenRouter أجيبك على أي سؤال."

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
            } else {
                "حدد الوقت مثلاً: اضبط منبه 7 30"
            }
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
    } else {
        "تطبيق $label غير مثبت على هاتفك."
    }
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
    } catch (e: Exception) {
        "تعذر قراءة جهات الاتصال."
    }
}

private suspend fun askOpenRouter(apiKey: String, model: String, prompt: String): String = withContext(Dispatchers.IO) {
    try {
        val url = URL("https://openrouter.ai/api/v1/chat/completions")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
            setRequestProperty("HTTP-Referer", "https://github.com/ly2604108-crypto/Public")
            setRequestProperty("X-Title", "JAX-Android")
            setRequestProperty("Content-Type", "application/json")
            connectTimeout = 15000
            readTimeout = 25000
            doOutput = true
        }
        val body = JSONObject().apply {
            put("model", model)
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", "أنت جاكس، مساعد صوتي ذكي لإبراهيم. أجب باللغة العربية باختصار ووضوح."))
                put(JSONObject().put("role", "user").put("content", prompt))
            })
        }
        OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val resp = BufferedReader(InputStreamReader(stream)).use { it.readText() }
        if (code !in 200..299) return@withContext "خطأ من مزود الذكاء الاصطناعي ($code): تحقق من مفتاح API."
        val json = JSONObject(resp)
        json.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim()
    } catch (e: Exception) {
        "تعذر الاتصال بالإنترنت أو بخادم الذكاء الاصطناعي."
    }
}
