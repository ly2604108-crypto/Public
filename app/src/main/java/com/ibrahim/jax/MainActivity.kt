package com.ibrahim.jax
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.selection.SelectionContainer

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
data class LedgerEntry(val type: String, val amount: Double, val note: String, val time: String = nowTime())

private const val MAHWEET_LAT = 15.4697
private const val MAHWEET_LON = 43.5448

private val religiousTipsOffline = listOf(
    "ابدأ يومك بذكر الله ونية صالحة؛ فإصلاح النية يحوّل السعي والعمل إلى عبادة.",
    "حافظ على ورد ثابت ولو قصيراً بعد الصلاة، واستغفر في أوقات الفتور.",
    "الكلمة الطيبة في البيت والمجتمع صدقة، وضبط النفس عند الغضب يحفظ المودة."
)

private val worldlyTipsOffline = listOf(
    "قسّم يومك إلى أولوية واحدة لا تؤجّل ومهام خفيفة؛ الاستمرارية تهزم الاندفاع.",
    "احفظ نسخة من أرقامك وملاحظاتك، ولا تبنِ قراراً مالياً على انفعال لحظي.",
    "الراحة المجدولة والنوم الكافي جزء من الإنتاجية وليسا ترفاً."
)

private fun nowTime(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

private fun extractJaxCodeBlock(text: String): String? {
    val start = text.indexOf("```")
    if (start == -1) return null
    val bodyStart = text.indexOf('\n', start)
    if (bodyStart == -1) return null
    val end = text.indexOf("```", bodyStart + 1)
    if (end == -1) return null
    return text.substring(bodyStart + 1, end).trim().ifEmpty { null }
}

private fun copyJaxText(context: android.content.Context, text: String, label: String = "JAX") {
    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
    android.widget.Toast.makeText(context, "تم النسخ", android.widget.Toast.LENGTH_SHORT).show()
}

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        JaxLiveBridge.restoreSpatialNotes(this)
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF090D12),
                    surface = Color(0xFF131B26),
                    primary = Color(0xFF00D4A6),
                    secondary = Color(0xFF38BDF8)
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
                val hudVisible = remember { mutableStateOf(true) }
                val hudState = remember {
                    JaxHudState(
                        arLat = 15.469,
                        arLon = 44.247,
                        envCondition = "steady"
                    )
                }
                if (hudVisible.value) {
                    val cal = java.util.Calendar.getInstance()
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {

                        TextButton(onClick = { showHudSuite = !showHudSuite }) {

                            Text(if (showHudSuite) "إخفاء اللوحة" else "إظهار اللوحة", color = Color(0xFF00D4A6))

                        }

                    }

                    if (showHudSuite) {

                        JaxHudSuitePanel(
                        state = hudState,
                        hourOfDay = cal.get(java.util.Calendar.HOUR_OF_DAY),
                        speedKmh = 0f,
                        batteryPct = getBatteryInfo(context).first,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )

                    }
                }
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("jax_prefs", Context.MODE_PRIVATE) }

    var apiKey by remember { mutableStateOf(prefs.getString("api_key", "") ?: "") }
    var geminiKey by remember { mutableStateOf(prefs.getString("gemini_key", "") ?: "") }
    var customEndpoint by remember { mutableStateOf(prefs.getString("custom_endpoint", "") ?: "") }
    var modelName by remember { mutableStateOf(prefs.getString("model", "openrouter/free") ?: "openrouter/free") }
    var speechRate by remember { mutableStateOf(prefs.getFloat("speech_rate", 1.0f)) }
    var lastFailure by remember { mutableStateOf(prefs.getString("last_failure", "لا توجد أخطاء مسجلة") ?: "لا توجد أخطاء مسجلة") }

    var showSettings by remember { mutableStateOf(false) }
    var showShortcuts by remember { mutableStateOf(false) }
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
    val diary = remember { mutableStateListOf<String>().apply { addAll(loadStringList(prefs, "diary_json")) } }
    val seasons = remember { mutableStateListOf<String>().apply { addAll(loadStringList(prefs, "seasons_json")) } }
    val ledger = remember { mutableStateListOf<LedgerEntry>().apply { addAll(loadLedger(prefs)) } }

    val messages = remember {
        mutableStateListOf<ChatMsg>().apply {
            val saved = loadMessages(prefs)
            if (saved.isNotEmpty()) addAll(saved)
            else add(ChatMsg("JAX Ultra ready. Tap ⚡ for weather, community, seasons, ledger, and power saver.", false))
        }
    }
    val listState = rememberLazyListState()
    var showHudSuite by remember { mutableStateOf(true) }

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

    fun recordFailure(reason: String) {
        lastFailure = "[${nowTime()}] $reason"
        prefs.edit().putString("last_failure", lastFailure).apply()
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

    fun runAiWithUi(prompt: String, historySlice: List<ChatMsg> = messages.takeLast(8)) {
        isThinking = true
        statusText = "جاري التفكير..."
        scope.launch {
            val res = askAiWithFallback(
                openRouterKey = apiKey,
                geminiKey = geminiKey,
                customEndpoint = customEndpoint,
                model = modelName,
                history = historySlice,
                prompt = prompt,
                onFailure = { recordFailure(it) }
            )
            isThinking = false
            statusText = "جاهز للاستقبال"
            reply(res)
        }
    }

    fun handleCommand(raw: String) {
        val q = raw.trim()
        if (q.isEmpty()) return
        messages.add(ChatMsg(q, true))
        saveMessages(prefs, messages)
        inputText = ""

        val norm = normalizeArabic(q)
        val bridgedReply = JaxLiveBridge.dispatchCommand(
            context = context,
            rawInput = q,
            batteryPct = getBatteryInfo(context).first,
            lat = 15.469,
            lon = 44.247,
            isOnline = true
        )
        if (bridgedReply != null) {
            reply(bridgedReply)
            return
        }
        val hasAi = apiKey.isNotBlank() || geminiKey.isNotBlank() || customEndpoint.isNotBlank()

        if (norm.contains("استقرار اليوم") || norm.contains("جاهزيه اليوم")) {
            val (pct, charging) = getBatteryInfo(context)
            val status = when {
                pct < 20 && !charging -> "حرج (اشحن الهاتف)"
                tasks.size > 5 -> "مزدحم (ركّز على أولوية واحدة)"
                else -> "مستقر ومناسب للعمل"
            }
            reply("🧭 مؤشر الاستقرار اليومي: $status\n• البطارية: $pct% (${if (charging) "يشحن" else "غير موصول"})\n• المهام المفتوحة: ${tasks.size}\n• المواسم المسجلة: ${seasons.size}")
            return
        }

        if (norm.contains("توفير طاقه") || norm.contains("وضع الطوارئ")) {
            val f = setFlashlight(context, false)
            val a = setAudioMode(context, AudioManager.RINGER_MODE_SILENT, "الصامت")
            val pct = getBatteryInfo(context).first
            reply("🔋 تم تفعيل توفير الطاقة:\n• $f\n• $a\n• البطارية الحالية: $pct%")
            return
        }

        if (norm.contains("تقرير شامل") || norm.contains("تقرير اسبوعي")) {
            val balance = ledger.sumOf { if (it.type == "دخل") it.amount else -it.amount }
            reply(
                buildString {
                    appendLine("📋 التقرير المدمج لـ JAX Ultra:")
                    appendLine("• المهام: ${tasks.size} | الملاحظات: ${notes.size} | اليوميات: ${diary.size}")
                    appendLine("• مواسم/ريّ: ${seasons.size}")
                    appendLine("• صافي الحسابات: ${"%.2f".format(balance)}")
                    if (seasons.isNotEmpty()) appendLine("• آخر موسم: ${seasons.last()}")
                    if (diary.isNotEmpty()) append("• آخر يومية: ${diary.last()}")
                }
            )
            return
        }

        if (norm.startsWith("موسم:") || norm.startsWith("ري:") || norm.startsWith("جحز:")) {
            val item = q.substringAfter(":").trim()
            if (item.isBlank()) { reply("مثال: موسم: جحز القات في المدرج الشمالي"); return }
            val stamp = SimpleDateFormat("dd/MM", Locale.getDefault()).format(Date())
            seasons.add("[$stamp] $item")
            saveStringList(prefs, "seasons_json", seasons)
            reply("🌱 تم تسجيل الموعد الزراعي: $item")
            return
        }
        if (norm == "مواسمي" || norm.contains("اعرض المواسم")) {
            reply(if (seasons.isEmpty()) "لا توجد مواسم أو مواعيد ريّ مسجلة." else "🌱 مواسمك:\n" + seasons.takeLast(10).mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n"))
            return
        }

        if (norm.startsWith("دخل ") || norm.startsWith("مصروف ")) {
            val isIncome = norm.startsWith("دخل ")
            val rest = q.substringAfter(" ").trim()
            val num = Regex("\\d+(?:\\.\\d+)?").find(rest)?.value?.toDoubleOrNull()
            if (num == null) { reply("مثال: مصروف 500 سماد أو دخل 2000 بيع"); return }
            val note = rest.replace(Regex("\\d+(?:\\.\\d+)?"), "").trim().ifEmpty { if (isIncome) "دخل" else "مصروف" }
            ledger.add(LedgerEntry(if (isIncome) "دخل" else "مصروف", num, note))
            saveLedger(prefs, ledger)
            val net = ledger.sumOf { if (it.type == "دخل") it.amount else -it.amount }
            reply("💰 تم تسجيل ${if (isIncome) "دخل" else "مصروف"}: $num ($note)\nالصافي الحالي: ${"%.2f".format(net)}")
            return
        }
        if (norm == "حساباتي" || norm.contains("اعرض الحسابات")) {
            if (ledger.isEmpty()) { reply("لا توجد قيود مالية بعد."); return }
            val net = ledger.sumOf { if (it.type == "دخل") it.amount else -it.amount }
            reply("💰 سجل الحسابات (آخر 8):\n" + ledger.takeLast(8).joinToString("\n") { "• [${it.time}] ${it.type}: ${it.amount} — ${it.note}" } + "\nالصافي: ${"%.2f".format(net)}")
            return
        }

        if (norm.contains("اقرا اخر رد") || norm.contains("اعد القراءه")) {
            val lastBot = messages.lastOrNull { !it.isUser }?.text
            if (lastBot.isNullOrBlank()) reply("لا يوجد رد سابق لقراءته.")
            else { isVoiceEnabled = true; speakFn(lastBot, speechRate); reply("🔊 جاري قراءة آخر رد.") }
            return
        }

        if (norm.startsWith("ابحث في المحادثه عن ")) {
            val term = q.substringAfter("عن ").trim()
            val hits = messages.filter { it.text.contains(term, ignoreCase = true) }.takeLast(5)
            reply(if (hits.isEmpty()) "لا توجد نتائج لـ: $term" else "نتائج:\n" + hits.joinToString("\n---\n") { "[${it.time}] ${it.text.take(120)}" })
            return
        }

        if (norm == "صباح الخير") {
            val timeStr = SimpleDateFormat("hh:mm a", Locale("ar")).format(Date())
            val dateStr = SimpleDateFormat("EEEE dd/MM/yyyy", Locale("ar")).format(Date())
            val pct = getBatteryInfo(context).first
            val tSum = if (tasks.isEmpty()) "لا توجد مهام اليوم." else "مهامك (${tasks.size}): " + tasks.take(3).joinToString("، ")
            reply("صباح الخير يا إبراهيم! ☀️\nالساعة $timeStr — $dateStr\nالبطارية: $pct%\n$tSum")
            return
        }
        if (norm == "وضع النوم") {
            reply("🌙 وضع النوم:\n• ${setFlashlight(context, false)}\n• ${setAudioMode(context, AudioManager.RINGER_MODE_SILENT, "الصامت")}")
            return
        }

        if (norm.contains("الطقس") || norm.contains("الاجواء") || norm.contains("حاله الجو")) {
            isThinking = true; statusText = "جاري جلب الطقس..."
            scope.launch {
                val report = fetchMahweetWeather()
                isThinking = false; statusText = "جاهز للاستقبال"
                reply(report)
            }
            return
        }
        if (norm.startsWith("يومياتي:")) {
            val entry = q.substringAfter(":").trim()
            if (entry.isBlank()) { reply("مثال: يومياتي: تفقدت المزرعة."); return }
            val stamp = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date())
            diary.add("[$stamp] $entry")
            saveStringList(prefs, "diary_json", diary)
            reply("تم حفظها في يومياتك.")
            return
        }
        if (norm == "اعرض يومياتي" || norm == "يومياتي") {
            reply(if (diary.isEmpty()) "لا توجد يوميات بعد." else "آخر يومياتك:\n" + diary.takeLast(7).joinToString("\n• ", prefix = "• "))
            return
        }
        if (norm.contains("نصيحه دينيه")) { reply("🕌 نصيحة دينية:\n${religiousTipsOffline.random()}"); return }
        if (norm.contains("نصيحه دنيويه")) { reply("🧭 نصيحة دنيوية:\n${worldlyTipsOffline.random()}"); return }
        if (norm.contains("توازن اليوم")) { reply("⚖️ توازن اليوم:\n• دينياً: ${religiousTipsOffline.random()}\n• دنيوياً: ${worldlyTipsOffline.random()}"); return }

        val clip = readClipboard(context)
        val ledgerNetNow = ledger.sumOf { if (it.type == "دخل") it.amount else -it.amount }
        JaxProLab.tryHandle(context, prefs, norm, q, clip, tasks, notes, diary, seasons, ledgerNetNow, ledger.size)?.let { reply(it); return }
        if (norm.startsWith("افحص المنسوخ")) {
            if (clip.isBlank()) { reply("الحافظة فارغة."); return }
            val offline = analyzeCommunityOffline(clip)
            if (!hasAi) reply(offline) else runAiWithUi("$offline\n\nأكمل الفحص في 3 نقاط قصيرة ورد هادئ:\n$clip")
            return
        }
        if (norm.startsWith("اختبر رايي:") || norm.startsWith("اختبر رأيي:")) {
            val topic = q.substringAfter(":").trim()
            if (topic.isBlank()) { reply("مثال: اختبر رأيي: صندوق تعاون."); return }
            if (!hasAi) reply("• مؤيد: يعزز التكافل.\n• معترض: يحتاج شفافية.\n• خطوة أولى: تجربة مصغّرة.")
            else runAiWithUi("حلّل الفكرة من 3 زوايا (مؤيد، معترض، حكيم) ثم اكتب صياغة توفيقية: $topic")
            return
        }
        if (norm.contains("مؤشر الهدوء")) {
            reply(analyzeCommunityOffline(if (clip.isNotBlank()) clip else q))
            return
        }
        if (norm.startsWith("صغ رساله:") || norm.startsWith("صغ رسالة:")) {
            val sit = q.substringAfter(":").trim()
            if (sit.isBlank()) { reply("مثال: صغ رسالة: دعوة صلح."); return }
            if (!hasAi) reply("• رسمي: نأمل لقاءً ودياً.\n• ودّي: القلوب تتصافى.\n• مختصر: وش رأيكم نجلس؟")
            else runAiWithUi("صغ 3 رسائل (رسمية، ودّية شعبية، مختصرة لواتساب): $sit")
            return
        }

        tryConvertArea(norm, q)?.let { reply(it); return }
        if (norm.contains("عدّاد") || norm.contains("عداد") || norm.contains("مؤقت")) {
            val num = Regex("\\d+").find(q)?.value?.toLongOrNull()
            if (num != null && num > 0) {
                val isSec = norm.contains("ثانيه") || norm.contains("ثواني")
                startCountdown(if (isSec) num else num * 60, if (isSec) "$num ثانية" else "$num دقيقة")
                reply("تم تشغيل المؤقت."); return
            }
        }
        handleNoteCommand(norm, q, notes, prefs)?.let { reply(it); return }
        handleTaskCommand(norm, q, tasks, prefs)?.let { reply(it); return }
        tryCalculate(q)?.let { reply(it); return }
        handleCommCommand(context, norm, q)?.let { reply(it); return }
        runLocalCommand(context, norm, q)?.let { reply(it); return }

        if (!hasAi) {
            reply("لم أفهم هذا الأمر محلياً. أضف مفتاح OpenRouter أو Gemini من الإعدادات (⚙).")
            return
        }
        runAiWithUi(q, messages.takeLast(10).toList())
    }

    val fallbackVoiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { if (it.isNotBlank()) handleCommand(it) }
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
                messages.add(ChatMsg("تعذر التعرف على الصوت (رمز: $error). جرّب زر 🎙.", false))
            }
            override fun onResults(results: Bundle?) {
                isListening = false; statusText = "جاهز للاستقبال"
                results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { if (it.isNotBlank()) handleCommand(it) }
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
        }
        isListening = true; speechRecognizer.startListening(intent)
    }

    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1) }

    val orbColor = when {
        isListening -> Color(0xFFFF5252)
        isThinking -> Color(0xFF29B6F6)
        timerText.isNotEmpty() -> Color(0xFFFFC107)
        else -> Color(0xFF00D4A6)
    }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF090D12)).navigationBarsPadding().imePadding().padding(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("⚡", fontSize = 22.sp, modifier = Modifier.clickable { showShortcuts = true }.padding(6.dp))
                Text("⚙", fontSize = 21.sp, modifier = Modifier.clickable { testResult = ""; showSettings = true }.padding(6.dp))
                Text(if (isVoiceEnabled) "🔊" else "🔇", fontSize = 20.sp, modifier = Modifier.clickable {
                    isVoiceEnabled = !isVoiceEnabled; if (!isVoiceEnabled) stopSpeakFn()
                }.padding(6.dp))
                Text("🗑️", fontSize = 18.sp, modifier = Modifier.clickable {
                    messages.clear(); prefs.edit().remove("chat_json").apply()
                    messages.add(ChatMsg("تم بدء محادثة جديدة يا إبراهيم.", false))
                }.padding(6.dp))
                Text("📤", fontSize = 18.sp, modifier = Modifier.clickable { shareChat(context, messages) }.padding(6.dp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (timerText.isNotEmpty()) Text(timerText, color = Color(0xFFFFC107), fontSize = 13.sp, modifier = Modifier.padding(end = 8.dp))
                    Text("JAX Ultra", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                }
                Text(statusText, color = orbColor, fontSize = 12.sp)
            }
        }

        Box(
            modifier = Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF131B26)).clickable {
                if (isListening) { speechRecognizer.stopListening(); isListening = false } else startListening()
            },
            contentAlignment = Alignment.Center
        ) {
            Box(modifier = Modifier.size(if (isListening || isThinking) 46.dp else 34.dp).clip(CircleShape).background(orbColor))
        }

        Spacer(Modifier.height(8.dp))

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    SelectionContainer {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            items(messages) { msg ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start) {
                    Column(
                        modifier = Modifier.widthIn(max = 295.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (msg.isUser) Color(0xFF38BDF8) else Color(0xFF1C2530)).padding(10.dp)
                    ) {
                        Text(msg.text, color = Color.White, fontSize = 14.sp, lineHeight = 20.sp)
                        Text(msg.time, color = Color(0x99FFFFFF), fontSize = 10.sp, modifier = Modifier.align(Alignment.End))
                    }
                }
            
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Text(
                                text = "نسخ",
                                fontSize = 11.sp,
                                color = Color(0xFF00D4A6),
                                modifier = Modifier.clickable { copyJaxText(context, msg.text) }
                            )
                            val codeBlock = extractJaxCodeBlock(msg.text)
                            if (codeBlock != null) {
                                Text(
                                    text = "نسخ الكود",
                                    fontSize = 11.sp,
                                    color = Color(0xFF38BDF8),
                                    modifier = Modifier.clickable { copyJaxText(context, codeBlock, "JAX_CODE") }
                                )
                            }
                        }
                    }
        }
        }
                    }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AssistChip(
                            onClick = { testResult = ""; showSettings = true },
                            label = { Text("الإعدادات", fontSize = 12.sp) }
                        )
                        AssistChip(
                            onClick = {
                                isVoiceEnabled = !isVoiceEnabled
                                if (!isVoiceEnabled) stopSpeakFn()
                            },
                            label = { Text(if (isVoiceEnabled) "صوت ✓" else "صوت ✕", fontSize = 12.sp) }
                        )
                        AssistChip(onClick = { showShortcuts = true }, label = { Text("⚡ الاختصارات", color = Color(0xFF00D4A6), fontSize = 12.sp) })
            AssistChip(onClick = { handleCommand("الطقس") }, label = { Text("🌤️ المحويت", color = Color.White, fontSize = 12.sp) })
            AssistChip(onClick = { handleCommand("اقرا اخر رد") }, label = { Text("🔊 قراءة", color = Color.White, fontSize = 12.sp) })
        }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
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
                    }
                    try { fallbackVoiceLauncher.launch(i) } catch (_: Exception) { reply("لا يوجد محرك صوتي.") }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF263238)),
                modifier = Modifier.size(44.dp), contentPadding = PaddingValues(0.dp)
            ) { Text("🎙", fontSize = 15.sp) }

            Spacer(Modifier.width(6.dp))

            OutlinedTextField(
                value = inputText, onValueChange = { inputText = it },
                placeholder = { Text("اكتب أمرك لجاكس...", color = Color.Gray, fontSize = 13.sp) },
                modifier = Modifier.weight(1f), singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF00D4A6), unfocusedBorderColor = Color(0xFF334155)
                )
            )

            Spacer(Modifier.width(6.dp))

            Button(
                onClick = { handleCommand(inputText) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00D4A6)),
                modifier = Modifier.height(44.dp)
            ) { Text("إرسال", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
        }
    }

    if (showShortcuts) {
            JaxAppGridShortcutsDialog(
                onDismiss = { showShortcuts = false },
                onSelectCommand = { cmd ->
                    showShortcuts = false
                    val res = jaxTryLaunchApp(context, cmd)
                    if (res != null) {
                        android.widget.Toast.makeText(context, res, android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }

        if (showSettings) {

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = Color(0xFF131B26),
            title = { Text("إعدادات JAX Ultra", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("OpenRouter API Key") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    OutlinedTextField(value = geminiKey, onValueChange = { geminiKey = it }, label = { Text("Gemini API Key (احتياطي)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    OutlinedTextField(value = customEndpoint, onValueChange = { customEndpoint = it }, label = { Text("رابط بوابة مخصص (اختياري)") }, singleLine = true)
                    OutlinedTextField(value = modelName, onValueChange = { modelName = it }, label = { Text("موديل OpenRouter") }, singleLine = true)
                    Text("آخر سبب فشل: $lastFailure", color = Color(0xFFFF8A80), fontSize = 11.sp)
                    Text("سرعة النطق: ${"%.1f".format(speechRate)}x", color = Color.LightGray, fontSize = 12.sp)
                    Slider(value = speechRate, onValueChange = { speechRate = it }, valueRange = 0.7f..1.5f)
                    Button(onClick = {
                        testResult = "جاري الفحص..."
                        scope.launch { testResult = testOpenRouterKey(apiKey.trim(), modelName.trim()) }
                    }, modifier = Modifier.fillMaxWidth()) { Text("فحص OpenRouter") }
                    if (testResult.isNotEmpty()) Text(testResult, color = if (testResult.startsWith("✅")) Color(0xFF00D4A6) else Color(0xFFFF8A80), fontSize = 12.sp)
                }
            },
            confirmButton = {
                Button(onClick = {
                    apiKey = apiKey.trim(); geminiKey = geminiKey.trim(); customEndpoint = customEndpoint.trim()
                    modelName = modelName.trim().ifEmpty { "openrouter/free" }
                    prefs.edit().putString("api_key", apiKey).putString("gemini_key", geminiKey)
                        .putString("custom_endpoint", customEndpoint).putString("model", modelName)
                        .putFloat("speech_rate", speechRate).apply()
                    reply("تم حفظ إعدادات JAX Ultra.")
                    showSettings = false
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showSettings = false }) { Text("إلغاء") } }
        )
    }
}

        

}
private fun normalizeArabic(input: String): String = input.lowercase(Locale.ROOT)
    .replace("[أإآ]".toRegex(), "ا").replace("ة", "ه").replace("ى", "ي").replace("\\s+".toRegex(), " ").trim()

private fun loadStringList(prefs: android.content.SharedPreferences, key: String): List<String> = try {
    val arr = JSONArray(prefs.getString(key, "[]") ?: "[]")
    List(arr.length()) { arr.getString(it) }
} catch (_: Exception) { emptyList() }

private fun saveStringList(prefs: android.content.SharedPreferences, key: String, items: List<String>) {
    prefs.edit().putString(key, JSONArray().apply { items.forEach { put(it) } }.toString()).apply()
}

private fun saveLedger(prefs: android.content.SharedPreferences, items: List<LedgerEntry>) {
    val arr = JSONArray().apply {
        items.takeLast(120).forEach { e ->
            put(JSONObject().put("type", e.type).put("amount", e.amount).put("note", e.note).put("time", e.time))
        }
    }
    prefs.edit().putString("ledger_json", arr.toString()).apply()
}

private fun loadLedger(prefs: android.content.SharedPreferences): List<LedgerEntry> = try {
    val arr = JSONArray(prefs.getString("ledger_json", "[]") ?: "[]")
    List(arr.length()) { i ->
        val o = arr.getJSONObject(i)
        LedgerEntry(o.getString("type"), o.getDouble("amount"), o.getString("note"), o.optString("time", nowTime()))
    }
} catch (_: Exception) { emptyList() }

private fun saveMessages(prefs: android.content.SharedPreferences, msgs: List<ChatMsg>) {
    val arr = JSONArray().apply { msgs.takeLast(60).forEach { put(JSONObject().put("t", it.text).put("u", it.isUser).put("time", it.time)) } }
    prefs.edit().putString("chat_json", arr.toString()).apply()
}

private fun loadMessages(prefs: android.content.SharedPreferences): List<ChatMsg> = try {
    val arr = JSONArray(prefs.getString("chat_json", "[]") ?: "[]")
    List(arr.length()) { i -> val o = arr.getJSONObject(i); ChatMsg(o.getString("t"), o.getBoolean("u"), o.optString("time", nowTime())) }
} catch (_: Exception) { emptyList() }

private fun analyzeCommunityOffline(text: String): String {
    val clean = text.trim()
    val hasUrl = clean.contains("http://", true) || clean.contains("https://", true)
    val hasNumbers = Regex("\\d+").containsMatchIn(clean)
    val urgentHits = listOf("عاجل", "خطير", "انشر", "فورا", "مؤامرة", "فضيحة", "احذر", "كذب").count { clean.contains(it) }
    val calmHits = listOf("مبادرة", "صلح", "تعاون", "حل", "اقتراح", "شكر", "مصلحة").count { clean.contains(it) }
    val score = (75 - urgentHits * 15 + calmHits * 10).coerceIn(5, 100)
    val risk = when { urgentHits >= 2 -> "مرتفع"; urgentHits == 1 -> "متوسط"; else -> "منخفض" }
    return "🛰️ تحليل مجتمعي فوري:\n• مؤشر الهدوء: $score/100\n• التوتر: $risk\n• رابط/مصدر: ${if (hasUrl) "نعم" else "لا"}\n• أرقام: ${if (hasNumbers) "موجودة" else "لا"}"
}

private suspend fun fetchMahweetWeather(): String = withContext(Dispatchers.IO) {
    try {
        val urlStr = "https://api.open-meteo.com/v1/forecast?latitude=$MAHWEET_LAT&longitude=$MAHWEET_LON&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m&timezone=Asia%2FAden"
        val text = (URL(urlStr).openConnection() as HttpURLConnection).apply { connectTimeout = 10000; readTimeout = 12000 }.inputStream.bufferedReader().use { it.readText() }
        val c = JSONObject(text).getJSONObject("current")
        val temp = c.optDouble("temperature_2m", Double.NaN)
        val hum = c.optInt("relative_humidity_2m", -1)
        val wind = c.optDouble("wind_speed_10m", Double.NaN)
        val cond = when (c.optInt("weather_code", -1)) {
            0 -> "صافية"; 1, 2 -> "غائم جزئياً"; 3 -> "غائم كلياً"; 45, 48 -> "ضباب/شبورة"
            in 51..67 -> "أمطار خفيفة/متوسطة"; in 71..77 -> "برودة شديدة"; in 80..99 -> "زخات/رعدية"; else -> "متقلب"
        }
        val cold = if (!temp.isNaN() && temp <= 12.0) "\n⚠️ تنبيه مرتفعات: انتبه للندى والضريب." else ""
        "🌤️ أجواء المحويت:\n• الحرارة: ${"%.1f".format(temp)}°C\n• الرطوبة: $hum%\n• الرياح: ${"%.1f".format(wind)} كم/س\n• الحالة: $cond$cold"
    } catch (_: Exception) { "تعذر جلب الطقس حالياً." }
}

private fun handleTaskCommand(norm: String, raw: String, tasks: MutableList<String>, prefs: android.content.SharedPreferences): String? = when {
    norm.startsWith("اضف مهمه") || norm.startsWith("مهمه:") -> {
        val t = raw.substringAfter(":", raw.substringAfter("مهمة", raw.substringAfter("مهمه"))).trim()
        if (t.isBlank()) "اكتب المهمة." else { tasks.add(t); saveStringList(prefs, "tasks_json", tasks); "تمت إضافة المهمة ${tasks.size}: $t" }
    }
    norm == "مهامي" || norm.contains("اعرض المهام") -> if (tasks.isEmpty()) "لا توجد مهام." else "مهامك:\n" + tasks.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
    norm.contains("امسح المهام") -> { tasks.clear(); saveStringList(prefs, "tasks_json", tasks); "تم مسح المهام." }
    norm.startsWith("احذف مهمه") -> {
        val idx = Regex("\\d+").find(raw)?.value?.toIntOrNull()
        if (idx == null || idx !in 1..tasks.size) "رقم غير صحيح." else { val r = tasks.removeAt(idx - 1); saveStringList(prefs, "tasks_json", tasks); "تم حذف: $r" }
    }
    else -> null
}

private fun handleNoteCommand(norm: String, raw: String, notes: MutableList<String>, prefs: android.content.SharedPreferences): String? = when {
    norm.startsWith("احفظ ملاحظه") || norm.startsWith("ملاحظه:") -> {
        val t = raw.substringAfter(":", raw.substringAfter("ملاحظة", raw.substringAfter("ملاحظه"))).trim()
        if (t.isBlank()) "اكتب الملاحظة." else { notes.add(t); saveStringList(prefs, "notes_json", notes); "تم حفظ الملاحظة ${notes.size}." }
    }
    norm == "ملاحظاتي" || norm.contains("اعرض ملاحظاتي") -> if (notes.isEmpty()) "لا توجد ملاحظات." else "ملاحظاتك:\n" + notes.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
    else -> null
}

private fun tryConvertArea(norm: String, raw: String): String? {
    if (!norm.contains("قصبه") && !norm.contains("لبنه")) return null
    val num = Regex("\\d+(?:\\.\\d+)?").find(raw)?.value?.toDoubleOrNull() ?: return null
    return if (norm.contains("الى متر")) "%.2f قصبة = %.2f م²".format(num, num * 64.0) else "%.2f م² = %.2f قصبة".format(num, num / 64.0)
}

private fun tryCalculate(raw: String): String? {
    val expr = raw.replace("احسب", "").replace("كم", "").replace("×", "*").replace("÷", "/").trim()
    val m = Regex("^(-?\\d+(?:\\.\\d+)?)\\s*([+\\-*/])\\s*(-?\\d+(?:\\.\\d+)?)$").matchEntire(expr) ?: return null
    val a = m.groupValues[1].toDouble(); val b = m.groupValues[3].toDouble()
    val res = when (m.groupValues[2]) { "+" -> a + b; "-" -> a - b; "*" -> a * b; "/" -> if (b != 0.0) a / b else return "قسمة على صفر."; else -> return null }
    return "الناتج: " + (if (res % 1.0 == 0.0) res.toLong().toString() else res.toBigDecimal().stripTrailingZeros().toPlainString())
}

private fun handleCommCommand(context: Context, norm: String, raw: String): String? {
    if ((norm.contains("واتساب") || norm.contains("whatsapp"))) {
        val body = raw.substringAfter(":", "").trim()
        val namePart = norm.substringAfter("راسل ").substringBefore(" على واتساب").trim()
        val phone = findContactPhone(context, namePart) ?: Regex("\\+?\\d{7,15}").find(raw)?.value ?: return "لم أجد رقماً لـ \"$namePart\"."
        val url = "https://wa.me/${phone.replace("[^\\d]".toRegex(), "")}" + if (body.isNotEmpty()) "?text=" + URLEncoder.encode(body, "UTF-8") else ""
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "تم فتح واتساب."
    }
    if (norm.startsWith("اتصل ب") || norm.startsWith("اتصل ")) {
        val target = norm.removePrefix("اتصل ب").removePrefix("اتصل").trim()
        val phone = findContactPhone(context, target) ?: Regex("\\+?\\d{6,15}").find(raw)?.value ?: return "لم أجد جهة اتصال."
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "تم تجهيز الاتصال."
    }
    return null
}

private fun findContactPhone(context: Context, query: String): String? {
    if (query.isBlank() || ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
    return try {
        val cur = context.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER), "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?", arrayOf("%$query%"), null)
        val num = if (cur != null && cur.moveToFirst()) cur.getString(1) else null; cur?.close(); num
    } catch (_: Exception) { null }
}

private fun getBatteryInfo(context: Context): Pair<Int, Boolean> {
    val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val lvl = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1; val sc = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val st = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    return (if (lvl >= 0 && sc > 0) (lvl * 100) / sc else 0) to (st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL)
}

private fun getDeviceHealth(context: Context): String {
    val (pct, ch) = getBatteryInfo(context)
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
    val freeGb = StatFs(Environment.getDataDirectory().path).availableBytes / (1024.0 * 1024.0 * 1024.0)
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val net = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
    val netLbl = when { net == null -> "غير متصل"; net.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"; net.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "بيانات"; else -> "متصل" }
    return "📊 حالة الجهاز:\n• البطارية: $pct% (${if (ch) "يشحن" else "غير موصول"})\n• الذاكرة المتاحة: ${mi.availMem / (1024 * 1024)} MB\n• التخزين الحر: ${"%.1f".format(freeGb)} GB\n• الشبكة: $netLbl"
}

private fun setAudioMode(context: Context, mode: Int, label: String): String = try { (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode = mode; "تم تفعيل $label." } catch (_: Exception) { "تعذر تغيير الصوت." }
private fun readClipboard(context: Context): String = (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim() ?: ""
private fun shareChat(context: Context, msgs: List<ChatMsg>) {
    val txt = msgs.joinToString("\n\n") { (if (it.isUser) "إبراهيم" else "جاكس") + " (${it.time}):\n${it.text}" }
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, txt) }, "مشاركة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun runLocalCommand(context: Context, norm: String, raw: String): String? = when {
    norm in listOf("هلو", "مرحبا", "اهلا", "السلام عليكم") -> "أهلاً بك يا إبراهيم!"
    norm.contains("حاله الجهاز") || norm.contains("فحص الجهاز") -> getDeviceHealth(context)
    norm.contains("وضع صامت") -> setAudioMode(context, AudioManager.RINGER_MODE_SILENT, "الصامت")
    norm.contains("وضع عادي") -> setAudioMode(context, AudioManager.RINGER_MODE_NORMAL, "العادي")
    norm.contains("الساعه") -> "الساعة: " + SimpleDateFormat("hh:mm a", Locale("ar")).format(Date())
    norm.contains("التاريخ") -> "التاريخ: " + SimpleDateFormat("EEEE dd/MM/yyyy", Locale("ar")).format(Date())
    norm.contains("البطاريه") -> "البطارية: ${getBatteryInfo(context).first}%"
    norm.contains("شغل الفلاش") -> setFlashlight(context, true)
    norm.contains("اطفئ الفلاش") -> setFlashlight(context, false)
    norm.contains("افتح واتساب") -> openApp(context, "com.whatsapp", "واتساب")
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
            context.startActivity(Intent(AlarmClock.ACTION_SET_ALARM).apply { putExtra(AlarmClock.EXTRA_HOUR, h); putExtra(AlarmClock.EXTRA_MINUTES, m); addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
            "تم ضبط المنبه $h:${"%02d".format(m)}"
        } else "حدد الوقت."
    }
    else -> null
}

private fun openApp(context: Context, pkg: String, label: String): String {
    val i = context.packageManager.getLaunchIntentForPackage(pkg) ?: return "$label غير مثبت."
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); context.startActivity(i); return "تم فتح $label."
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
            requestMethod = "POST"; setRequestProperty("Authorization", "Bearer $apiKey"); setRequestProperty("Content-Type", "application/json")
                    if (endpoint.contains("openrouter.ai")) {
                        setRequestProperty("HTTP-Referer", "https://github.com/ly2604108-crypto/Public")
                        setRequestProperty("X-Title", "JAX Ultra Android")
                    }
            connectTimeout = 10000; readTimeout = 15000; doOutput = true
        }
        val body = JSONObject().put("model", model.ifBlank { "openrouter/free" }).put("max_tokens", 8).put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "hi")))
        OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
        when (conn.responseCode) { in 200..299 -> "✅ يعمل."; 401 -> "❌ 401"; 402 -> "❌ 402"; 404 -> "❌ 404"; 429 -> "❌ 429"; else -> "❌ ${conn.responseCode}" }
    } catch (e: Exception) { "❌ ${e.localizedMessage}" }
}

private suspend fun askAiWithFallback(
    openRouterKey: String, geminiKey: String, customEndpoint: String, model: String,
    history: List<ChatMsg>, prompt: String, onFailure: (String) -> Unit
): String = withContext(Dispatchers.IO) {
    if (openRouterKey.isNotBlank()) {
        val res = callOpenCompatible("https://openrouter.ai/api/v1/chat/completions", openRouterKey, model, history, prompt)
        if (!res.startsWith("__ERR__")) return@withContext res
        onFailure("OpenRouter ${res.removePrefix("__ERR__")}")
    }
    if (customEndpoint.isNotBlank()) {
        val res = callOpenCompatible(customEndpoint, openRouterKey.ifBlank { geminiKey }, model, history, prompt)
        if (!res.startsWith("__ERR__")) return@withContext res
        onFailure("Custom ${res.removePrefix("__ERR__")}")
    }
    if (geminiKey.isNotBlank()) {
        val g = callGeminiDirect(geminiKey, prompt)
        if (!g.startsWith("__ERR__")) return@withContext g
        onFailure("Gemini ${g.removePrefix("__ERR__")}")
    }
    "تعذر الحصول على رد من المزودين؛ راجع آخر سبب فشل في الإعدادات (⚙)."
}

private fun callOpenCompatible(endpoint: String, key: String, model: String, history: List<ChatMsg>, prompt: String): String = try {
    val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; setRequestProperty("Authorization", "Bearer ${key.trim()}"); setRequestProperty("Content-Type", "application/json")
        connectTimeout = 15000; readTimeout = 30000; doOutput = true
    }
    val msgs = JSONArray().apply {
        put(JSONObject().put("role", "system").put("content", "أنت جاكس، مساعد ذكي لإبراهيم. أجب بالعربية بإيجاز."))
        history.takeLast(8).forEach { put(JSONObject().put("role", if (it.isUser) "user" else "assistant").put("content", it.text)) }
        if (history.lastOrNull()?.text != prompt) put(JSONObject().put("role", "user").put("content", prompt))
    }
    val body = JSONObject().put("model", model.trim().ifEmpty { "openrouter/free" }).put("messages", msgs)
    OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
    val code = conn.responseCode
    val resp = BufferedReader(InputStreamReader(if (code in 200..299) conn.inputStream else conn.errorStream)).use { it.readText() }
    if (code !in 200..299) "__ERR__$code"
    else JSONObject(resp).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim()
} catch (_: Exception) { "__ERR__NET" }

private fun callGeminiDirect(apiKey: String, prompt: String): String {
    return try {
        val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=${apiKey.trim()}").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            connectTimeout = 15000
            readTimeout = 30000
            doOutput = true
        }
        val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
        OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
        val code = conn.responseCode
        val resp = BufferedReader(InputStreamReader(if (code in 200..299) conn.inputStream else conn.errorStream)).use { it.readText() }
        if (code !in 200..299) {
            "__ERR__$code"
        } else {
            JSONObject(resp)
                .getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .optString("text", "")
                .trim()
        }
    } catch (_: Exception) {
        "__ERR__NET"
    }
}

private fun jaxTryLaunchApp(c: android.content.Context, raw: String): String? {
    val t = raw.trim().lowercase()
    if (!t.startsWith("افتح ") && !t.startsWith("شغل ") && !t.startsWith("open ")) return null
    val q = t.removePrefix("افتح ").removePrefix("شغل ").removePrefix("open ").replace("تطبيق", "").trim()
    val pkgs = when {
        "واتساب" in q || "whatsapp" in q -> listOf("com.whatsapp", "com.whatsapp.w4b")
        "فيسبوك" in q || "facebook" in q -> listOf("com.facebook.katana", "com.facebook.lite")
        "يوتيوب" in q || "youtube" in q -> listOf("com.google.android.youtube")
        "تليجرام" in q || "telegram" in q -> listOf("org.telegram.messenger", "org.telegram.messenger.web")
        "انستقرام" in q || "instagram" in q -> listOf("com.instagram.android")
        "تيك توك" in q || "tiktok" in q -> listOf("com.zhiliaoapp.musically")
        else -> emptyList()
    }
    if (pkgs.isEmpty()) return null
    for (pkg in pkgs) {
        val i = c.packageManager.getLaunchIntentForPackage(pkg)
        if (i != null) {
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            c.startActivity(i)
            return "تم فتح $q"
        }
    }
    return "التطبيق ($q) غير مثبت على الجهاز."

}
