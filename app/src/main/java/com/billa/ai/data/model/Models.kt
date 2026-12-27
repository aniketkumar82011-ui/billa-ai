package com.billa.ai.data.model

import java.util.UUID

enum class AssistantLanguage(val code: String, val label: String, val speechLocale: String) {
    HINDI("hi-IN", "हिंदी", "hi-IN"),
    ENGLISH("en-IN", "English", "en-IN"),
    HINGLISH("hinglish", "Hinglish", "en-IN")
}

enum class OrbState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: String, // "user" or "assistant"
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val actionTaken: String? = null,
    val isError: Boolean = false,
    val setupRequired: Boolean = false,
    val sources: List<GroundingSource> = emptyList()
)

data class GroundingSource(
    val title: String,
    val url: String
)

data class ConversationSummary(
    val id: String,
    val title: String,
    val lastMessagePreview: String = "",
    val messageCount: Int = 0,
    val updatedAt: String = ""
)

data class MemoryItem(
    val id: String = UUID.randomUUID().toString(),
    val content: String,
    val category: String = "fact", // preference, project, fact, instruction, reminder
    val importance: Int = 3,
    val source: String = "user",
    val updatedAt: String = ""
)

data class TaskItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String = "",
    val completed: Boolean = false,
    val priority: String = "medium",
    val dueAt: String = ""
)

data class NoteItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val content: String,
    val pinned: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

data class AppSettings(
    val userName: String = "Aniket",
    val language: AssistantLanguage = AssistantLanguage.HINDI,
    val voiceOutputEnabled: Boolean = true,
    val continuousMode: Boolean = false,
    val memoryEnabled: Boolean = true,
    val useWebSearch: Boolean = false,
    val speechRate: Float = 1.0f,
    val backendBaseUrl: String = ""
)

data class PendingConfirmation(
    val title: String,
    val message: String,
    val confirmLabel: String = "Confirm",
    val onConfirm: () -> Unit
)

data class BackendCapabilities(
    val geminiChat: Boolean = false,
    val geminiSearch: Boolean = false,
    val imageGeneration: Boolean = false,
    val videoPromptStudio: Boolean = false,
    val firebaseAuth: Boolean = false,
    val firestoreMemory: Boolean = false,
    val weatherLive: Boolean = false,
    val youtubeOEmbed: Boolean = false,
    val newsLive: Boolean = false,
    val calculator: Boolean = false,
    val unitConverter: Boolean = false
)

data class BackendStatus(
    val online: Boolean = false,
    val version: String = "",
    val firestoreDatabaseId: String = "",
    val textModel: String = "",
    val imageModel: String = "",
    val videoModel: String = "",
    val capabilities: BackendCapabilities = BackendCapabilities(),
    val errorMessage: String? = null
)

data class WeatherCurrent(
    val temperatureC: Double = 0.0,
    val feelsLikeC: Double = 0.0,
    val humidityPercent: Int = 0,
    val windSpeedKmh: Double = 0.0,
    val conditionEn: String = "",
    val conditionHi: String = ""
)

data class WeatherDay(
    val date: String = "",
    val maxC: Double = 0.0,
    val minC: Double = 0.0,
    val rainChancePercent: Int = 0,
    val conditionEn: String = "",
    val conditionHi: String = ""
)

data class WeatherData(
    val location: String = "",
    val source: String = "",
    val current: WeatherCurrent = WeatherCurrent(),
    val daily: List<WeatherDay> = emptyList()
)

data class YouTubeMetadata(
    val valid: Boolean = false,
    val videoId: String = "",
    val canonicalUrl: String = "",
    val accessible: Boolean = false,
    val title: String = "",
    val authorName: String = "",
    val thumbnailUrl: String = "",
    val transcriptAvailable: Boolean = false,
    val note: String = "",
    val error: String = ""
)

data class ChatResponse(
    val reply: String,
    val conversationId: String? = null,
    val interactionId: String? = null,
    val model: String = "",
    val sources: List<GroundingSource> = emptyList()
)

data class ImageGenResponse(
    val imageBase64: String,
    val mimeType: String,
    val caption: String,
    val model: String
)

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Error(
        val code: String,
        val message: String,
        val httpStatus: Int = 0,
        val setupRequired: Boolean = false
    ) : ApiResult<Nothing>()
}
