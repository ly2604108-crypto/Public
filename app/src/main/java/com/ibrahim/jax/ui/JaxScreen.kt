package com.ibrahim.jax.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ibrahim.jax.core.ActionLogEntry
import com.ibrahim.jax.core.ChatMessage
import com.ibrahim.jax.core.JaxState

@Composable
fun JaxScreen(
    state: JaxState,
    messages: List<ChatMessage>,
    logs: List<ActionLogEntry>,
    onSendCommand: (String) -> Unit,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit,
    onConfirmCommand: (String) -> Unit,
    onOpenAccessibilitySettings: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    var showLogs by remember { mutableStateOf(false) }

    val stateColor = when (state) {
        JaxState.IDLE -> Color(0xFF00C853)
        JaxState.LISTENING -> Color(0xFF2979FF)
        JaxState.THINKING, JaxState.SEARCHING -> Color(0xFFFFB300)
        JaxState.EXECUTING -> Color(0xFFAA00FF)
        JaxState.SPEAKING -> Color(0xFF00B0FF)
        JaxState.ERROR -> Color(0xFFFF1744)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E1117))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("JAX - جاكس", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(state.labelAr, color = stateColor, fontSize = 13.sp)
            }
            Row {
                IconButton(onClick = { showLogs = !showLogs }) {
                    Text(if (showLogs) "الدردشة" else "السجل", color = Color(0xFF8AB4F8), fontSize = 12.sp)
                }
                IconButton(onClick = onOpenAccessibilitySettings) {
                    Icon(Icons.Default.Settings, contentDescription = "الإعدادات", tint = Color.White)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // مؤشر شخصية جاكس (نقطة ربط جاهزة لنموذج 3D لاحقاً)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF161B22)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(stateColor.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(stateColor)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (showLogs) {
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(logs) { log ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Text("الأمر: ${log.command}", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(log.result, color = if (log.success) Color(0xFF9CCC65) else Color(0xFFFF8A80), fontSize = 13.sp)
                        }
                    }
                }
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(messages) { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            color = if (msg.fromUser) Color(0xFF1F6FEB) else Color(0xFF21262D),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(msg.text, color = Color.White)
                                if (msg.requiresConfirmation && msg.pendingCommand != null) {
                                    Spacer(Modifier.height(6.dp))
                                    Button(onClick = { onConfirmCommand(msg.pendingCommand) }) {
                                        Text("تأكيد التنفيذ")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onStopVoice) {
                Icon(Icons.Default.VolumeOff, contentDescription = "إيقاف الصوت", tint = Color(0xFFFF8A80))
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("اكتب أمرك لجاكس...", color = Color.Gray) },
                singleLine = true
            )
            IconButton(onClick = {
                if (input.isNotBlank()) {
                    onSendCommand(input.trim())
                    input = ""
                }
            }) {
                Icon(Icons.Default.Send, contentDescription = "إرسال", tint = Color(0xFF58A6FF))
            }
            IconButton(onClick = onStartVoice) {
                Icon(Icons.Default.Mic, contentDescription = "تحدث", tint = stateColor)
            }
        }
    }
}
