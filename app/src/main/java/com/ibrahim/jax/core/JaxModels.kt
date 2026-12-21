package com.ibrahim.jax.core

enum class JaxState(val labelAr: String) {
    IDLE("جاهز للاستقبال"),
    LISTENING("أستمع إليك..."),
    THINKING("جاري التحليل..."),
    SEARCHING("جاري البحث..."),
    EXECUTING("جاري التنفيذ..."),
    SPEAKING("يتحدث الآن"),
    ERROR("حدث خطأ")
}

data class ChatMessage(
    val id: Long = System.currentTimeMillis(),
    val fromUser: Boolean,
    val text: String,
    val requiresConfirmation: Boolean = false,
    val pendingCommand: String? = null
)

data class ActionLogEntry(
    val timestamp: Long = System.currentTimeMillis(),
    val command: String,
    val result: String,
    val success: Boolean
)

data class JaxSettings(
    val speechRate: Float = 1.0f,
    val autoSpeak: Boolean = true,
    val floatingEnabled: Boolean = false,
    val wakeWordPlaceholderEnabled: Boolean = false
)

interface JaxAiProvider {
    suspend fun generateReply(prompt: String, contextMemory: List<String>): String
}
