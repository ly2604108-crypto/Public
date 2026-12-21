package com.ibrahim.jax

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import com.ibrahim.jax.actions.DeviceActions
import com.ibrahim.jax.core.ChatMessage
import com.ibrahim.jax.core.JaxState
import com.ibrahim.jax.engine.JaxActionEngine
import com.ibrahim.jax.memory.JaxMemoryStore
import com.ibrahim.jax.ui.JaxScreen
import com.ibrahim.jax.voice.JaxVoiceManager
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var voice: JaxVoiceManager
    private lateinit var memory: JaxMemoryStore
    private lateinit var engine: JaxActionEngine

    private val requestMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestMic.launch(Manifest.permission.RECORD_AUDIO)

        memory = JaxMemoryStore(this)
        voice = JaxVoiceManager(this)
        engine = JaxActionEngine(DeviceActions(this), memory, aiProvider = null)

        setContent {
            var state by remember { mutableStateOf(JaxState.IDLE) }
            val messages = remember {
                mutableStateListOf(
                    ChatMessage(fromUser = false, text = "أهلاً بك يا إبراهيم! أنا جاكس جاهز. اكتب أو اضغط الميكروفون وأعطني أمرك.")
                )
            }
            var logsVersion by remember { mutableIntStateOf(0) }

            fun runCommand(text: String) {
                messages.add(ChatMessage(fromUser = true, text = text))
                if (engine.needsConfirmation(text)) {
                    messages.add(
                        ChatMessage(
                            fromUser = false,
                            text = "هذا الأمر حساس ويحتاج موافقتك قبل التنفيذ: \"$text\"",
                            requiresConfirmation = true,
                            pendingCommand = "تأكيد:$text"
                        )
                    )
                    state = JaxState.IDLE
                    return
                }
                state = JaxState.EXECUTING
                lifecycleScope.launch {
                    val (reply, ok) = engine.process(text)
                    messages.add(ChatMessage(fromUser = false, text = reply))
                    logsVersion++
                    state = if (ok) JaxState.SPEAKING else JaxState.ERROR
                    voice.speak(reply)
                    state = JaxState.IDLE
                }
            }

            key(logsVersion) {
                JaxScreen(
                    state = state,
                    messages = messages,
                    logs = engine.actionLogs.toList(),
                    onSendCommand = { runCommand(it) },
                    onStartVoice = {
                        state = JaxState.LISTENING
                        voice.startListening(
                            onResult = { runCommand(it) },
                            onError = {
                                messages.add(ChatMessage(fromUser = false, text = it))
                                state = JaxState.ERROR
                            }
                        )
                    },
                    onStopVoice = {
                        voice.stopSpeaking()
                        state = JaxState.IDLE
                    },
                    onConfirmCommand = { cmd -> runCommand(cmd) },
                    onOpenAccessibilitySettings = {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        voice.release()
    }
}
