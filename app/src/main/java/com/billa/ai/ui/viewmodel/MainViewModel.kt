package com.billa.ai.ui.viewmodel

import android.app.Application
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.billa.ai.automation.BillaAccessibilityService
import com.billa.ai.automation.BillaNotificationService
import com.billa.ai.automation.CommandRouter
import com.billa.ai.automation.LocalCommandResult
import com.billa.ai.automation.PhoneControlManager
import com.billa.ai.data.firebase.FirebaseRepository
import com.billa.ai.data.local.LocalStore
import com.billa.ai.data.model.*
import com.billa.ai.data.network.ApiClient
import com.billa.ai.voice.VoiceAssistantManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val localStore = LocalStore(context)
    private val firebaseRepo = FirebaseRepository()
    val phoneControl = PhoneControlManager(context)

    private val apiClient = ApiClient(
        baseUrl = localStore.loadSettings().backendBaseUrl,
        idTokenProvider = { firebaseRepo.getIdToken() }
    )

    private val _settings = MutableStateFlow(localStore.loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _messages = MutableStateFlow(
        localStore.loadMessages().ifEmpty {
            listOf(
                ChatMessage(
                    role = "assistant",
                    text = "नमस्ते बिल्ला! मैं BILLA हूँ। बताइए, आज क्या करना है? आप हिंदी, इंग्लिश या हिंग्लिश में बोलकर या लिखकर बात कर सकते हैं।"
                )
            )
        }
    )
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _conversations = MutableStateFlow<List<ConversationSummary>>(emptyList())
    val conversations: StateFlow<List<ConversationSummary>> = _conversations.asStateFlow()

    private val _memories = MutableStateFlow(localStore.loadMemories())
    val memories: StateFlow<List<MemoryItem>> = _memories.asStateFlow()

    private val _tasks = MutableStateFlow(localStore.loadTasks())
    val tasks: StateFlow<List<TaskItem>> = _tasks.asStateFlow()

    private val _notes = MutableStateFlow(localStore.loadNotes())
    val notes: StateFlow<List<NoteItem>> = _notes.asStateFlow()

    private val _backendStatus = MutableStateFlow(BackendStatus())
    val backendStatus: StateFlow<BackendStatus> = _backendStatus.asStateFlow()

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    // Studio & Tools states
    private val _youtubeMeta = MutableStateFlow<YouTubeMetadata?>(null)
    val youtubeMeta: StateFlow<YouTubeMetadata?> = _youtubeMeta.asStateFlow()

    private val _youtubeResult = MutableStateFlow("")
    val youtubeResult: StateFlow<String> = _youtubeResult.asStateFlow()

    private val _instagramResult = MutableStateFlow("")
    val instagramResult: StateFlow<String> = _instagramResult.asStateFlow()

    private val _videoStudioResult = MutableStateFlow("")
    val videoStudioResult: StateFlow<String> = _videoStudioResult.asStateFlow()

    private val _generatedBitmap = MutableStateFlow<Bitmap?>(null)
    val generatedBitmap: StateFlow<Bitmap?> = _generatedBitmap.asStateFlow()

    private val _generatedImageCaption = MutableStateFlow("")
    val generatedImageCaption: StateFlow<String> = _generatedImageCaption.asStateFlow()

    private val _studioLoading = MutableStateFlow(false)
    val studioLoading: StateFlow<Boolean> = _studioLoading.asStateFlow()

    private val _weatherData = MutableStateFlow<WeatherData?>(null)
    val weatherData: StateFlow<WeatherData?> = _weatherData.asStateFlow()

    private val _toolOutput = MutableStateFlow("")
    val toolOutput: StateFlow<String> = _toolOutput.asStateFlow()

    private val _toolLoading = MutableStateFlow(false)
    val toolLoading: StateFlow<Boolean> = _toolLoading.asStateFlow()

    private val _flashlightOn = MutableStateFlow(false)
    val flashlightOn: StateFlow<Boolean> = _flashlightOn.asStateFlow()

    fun toggleFlashlight() {
        val target = !_flashlightOn.value
        val out = phoneControl.toggleFlashlight(target)
        if (out.succeeded) _flashlightOn.value = target
        _statusBanner.value = out.message
    }

    private var currentConversationId: String? = null
    private var lastInteractionId: String? = null

    val voiceManager: VoiceAssistantManager = VoiceAssistantManager(
        context = context,
        onFinalTranscript = { transcript -> sendMessage(transcript) },
        onSpeakingFinished = {
            if (_settings.value.continuousMode) {
                viewModelScope.launch {
                    voiceManager.startListening(_settings.value.language.speechLocale)
                }
            }
        },
        onError = { msg -> _statusBanner.value = msg }
    )

    init {
        voiceManager.updateLanguage(_settings.value.language.speechLocale)
        voiceManager.updateSpeechRate(_settings.value.speechRate)
        viewModelScope.launch {
            firebaseRepo.ensureSignedInAnonymously()
            refreshBackendStatus()
            syncMemories()
            loadConversations()
            fetchWeather("New Delhi")
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun dismissConfirmation() {
        _pendingConfirmation.value = null
    }

    fun refreshBackendStatus() {
        viewModelScope.launch {
            _backendStatus.value = apiClient.getStatus()
        }
    }

    fun toggleListening() {
        if (voiceManager.isListening.value) {
            voiceManager.stopListening()
        } else {
            voiceManager.startListening(_settings.value.language.speechLocale)
        }
    }

    fun stopSpeaking() {
        voiceManager.stopSpeaking()
    }

    fun sendMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isBlank()) return

        appendMessage(ChatMessage(role = "user", text = text))

        // 1. Check local Android phone automation commands & offline BILLA brain first
        when (val local = CommandRouter.tryRoute(
            rawInput = text,
            phone = phoneControl,
            onQuickAddMemory = { content -> addMemory(content, "fact") },
            onQuickAddTask = { title -> addTask(title) },
            onFlashlightStateChanged = { enabled -> _flashlightOn.value = enabled }
        )) {
            is LocalCommandResult.Executed -> {
                val reply = local.outcome.message
                appendMessage(
                    ChatMessage(
                        role = "assistant",
                        text = reply,
                        actionTaken = local.outcome.actionLabel,
                        isError = !local.outcome.succeeded
                    )
                )
                if (_settings.value.voiceOutputEnabled) {
                    voiceManager.speak(reply)
                }
                return
            }
            is LocalCommandResult.NeedsConfirmation -> {
                _pendingConfirmation.value = PendingConfirmation(
                    title = local.title,
                    message = local.message,
                    confirmLabel = "हाँ, आगे बढ़ें",
                    onConfirm = {
                        val out = local.action()
                        appendMessage(
                            ChatMessage(
                                role = "assistant",
                                text = out.message,
                                actionTaken = out.actionLabel,
                                isError = !out.succeeded
                            )
                        )
                    }
                )
                return
            }
            LocalCommandResult.NotHandled -> Unit
        }

        // 2. Call secure Gemini backend
        _isThinking.value = true
        viewModelScope.launch {
            val res = apiClient.chat(
                message = text,
                language = _settings.value.language,
                conversationId = currentConversationId,
                previousInteractionId = lastInteractionId,
                useSearch = _settings.value.useWebSearch
            )
            _isThinking.value = false
            when (res) {
                is ApiResult.Success -> {
                    val data = res.data
                    currentConversationId = data.conversationId ?: currentConversationId
                    lastInteractionId = data.interactionId ?: lastInteractionId
                    appendMessage(
                        ChatMessage(
                            role = "assistant",
                            text = data.reply,
                            sources = data.sources
                        )
                    )
                    if (_settings.value.voiceOutputEnabled) {
                        voiceManager.speak(data.reply)
                    }
                    loadConversations()
                }
                is ApiResult.Error -> {
                    val friendly = when {
                        res.setupRequired ->
                            "बैकएंड सर्वर ऑनलाइन है, लेकिन अभी GEMINI_API_KEY सेट नहीं है।\n\nफोन कंट्रोल (YouTube/Instagram/Gmail/Chrome/वॉल्यूम/अलार्म), लाइव मौसम, कैलकुलेटर, यूनिट कन्वर्टर, मेमोरी, नोट्स और टास्क अभी भी पूरी तरह काम कर रहे हैं। लाइव Gemini चैट और इमेज जनरेशन चालू करने के लिए बैकएंड में GEMINI_API_KEY जोड़ें।"
                        res.code == "UNAUTHENTICATED" || res.code == "INVALID_TOKEN" ->
                            firebaseRepo.lastAuthError
                                ?: "Firebase Sign-In पूरा नहीं हुआ। Firebase Console में Authentication → Sign-in method → Anonymous चालू करें, फिर फिर से प्रयास करें।"
                        else -> res.message
                    }
                    appendMessage(
                        ChatMessage(
                            role = "assistant",
                            text = friendly,
                            isError = true,
                            setupRequired = res.setupRequired
                        )
                    )
                }
            }
        }
    }

    private fun appendMessage(msg: ChatMessage) {
        val updated = _messages.value + msg
        _messages.value = updated
        localStore.saveMessages(updated)
    }

    fun startNewConversation() {
        currentConversationId = null
        lastInteractionId = null
        localStore.clearConversation()
        _messages.value = listOf(
            ChatMessage(
                role = "assistant",
                text = "नई बातचीत शुरू हो गई है। बताइए अनिकेत, मैं क्या मदद करूँ?"
            )
        )
    }

    fun loadConversations() {
        viewModelScope.launch {
            when (val res = apiClient.fetchConversations()) {
                is ApiResult.Success -> _conversations.value = res.data
                is ApiResult.Error -> Unit
            }
        }
    }

    // --- Settings ---
    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        localStore.saveSettings(next)
        voiceManager.updateLanguage(next.language.speechLocale)
        voiceManager.updateSpeechRate(next.speechRate)
        if (next.backendBaseUrl.startsWith("https://")) {
            apiClient.updateBaseUrl(next.backendBaseUrl)
            refreshBackendStatus()
        }
    }

    fun isAccessibilityEnabled(): Boolean = BillaAccessibilityService.isConnected
    fun isNotificationAccessEnabled(): Boolean = BillaNotificationService.isConnected.value
    fun isFirebaseSignedIn(): Boolean = firebaseRepo.isSignedIn
    fun firebaseAuthDetail(): String =
        if (firebaseRepo.isSignedIn) "Signed In" else (firebaseRepo.lastAuthError ?: "Enable Anonymous Sign-In")

    // --- Memories ---
    fun syncMemories() {
        viewModelScope.launch {
            when (val res = apiClient.fetchMemories()) {
                is ApiResult.Success -> {
                    _memories.value = res.data
                    localStore.saveMemories(res.data)
                }
                is ApiResult.Error -> Unit
            }
        }
    }

    fun addMemory(content: String, category: String = "fact") {
        val trimmed = content.trim()
        if (trimmed.isBlank()) return
        val secretRegex = Regex("(password|api[\\s_-]?key|secret|otp|cvv|AIza)", RegexOption.IGNORE_CASE)
        if (secretRegex.containsMatchIn(trimmed)) {
            _statusBanner.value = "सुरक्षा के लिए पासवर्ड, OTP या API Key मेमोरी में सेव नहीं किए जा सकते।"
            return
        }
        viewModelScope.launch {
            when (val res = apiClient.saveMemory(trimmed, category, 3)) {
                is ApiResult.Success -> {
                    val updated = listOf(res.data) + _memories.value
                    _memories.value = updated
                    localStore.saveMemories(updated)
                    _statusBanner.value = "मेमोरी क्लाउड में सुरक्षित सेव हो गई।"
                }
                is ApiResult.Error -> {
                    val localItem = MemoryItem(content = trimmed, category = category, source = "local")
                    val updated = listOf(localItem) + _memories.value
                    _memories.value = updated
                    localStore.saveMemories(updated)
                    _statusBanner.value = "मेमोरी लोकल डिवाइस पर सेव हो गई।"
                }
            }
        }
    }

    fun deleteMemory(id: String) {
        val updated = _memories.value.filterNot { it.id == id }
        _memories.value = updated
        localStore.saveMemories(updated)
        viewModelScope.launch {
            apiClient.deleteMemory(id)
        }
    }

    // --- Tasks & Notes ---
    fun addTask(title: String, priority: String = "medium") {
        if (title.isBlank()) return
        val next = listOf(TaskItem(title = title.trim(), priority = priority)) + _tasks.value
        _tasks.value = next
        localStore.saveTasks(next)
    }

    fun toggleTask(id: String) {
        val next = _tasks.value.map { if (it.id == id) it.copy(completed = !it.completed) else it }
        _tasks.value = next
        localStore.saveTasks(next)
    }

    fun deleteTask(id: String) {
        val next = _tasks.value.filterNot { it.id == id }
        _tasks.value = next
        localStore.saveTasks(next)
    }

    fun addNote(title: String, content: String) {
        if (title.isBlank() && content.isBlank()) return
        val next = listOf(
            NoteItem(title = title.trim().ifBlank { "Untitled Note" }, content = content.trim())
        ) + _notes.value
        _notes.value = next
        localStore.saveNotes(next)
    }

    fun deleteNote(id: String) {
        val next = _notes.value.filterNot { it.id == id }
        _notes.value = next
        localStore.saveNotes(next)
    }

    // --- YouTube Studio ---
    fun loadYouTubeMetadata(url: String) {
        _studioLoading.value = true
        viewModelScope.launch {
            when (val res = apiClient.fetchYouTubeMetadata(url)) {
                is ApiResult.Success -> _youtubeMeta.value = res.data
                is ApiResult.Error -> _youtubeResult.value = res.message
            }
            _studioLoading.value = false
        }
    }

    fun analyzeYouTube(url: String, transcript: String, topic: String, task: String) {
        _studioLoading.value = true
        viewModelScope.launch {
            if (url.isNotBlank()) {
                val metaRes = apiClient.fetchYouTubeMetadata(url)
                if (metaRes is ApiResult.Success) _youtubeMeta.value = metaRes.data
            }
            when (val res = apiClient.analyzeYouTube(url, transcript, topic, task, _settings.value.language)) {
                is ApiResult.Success -> _youtubeResult.value = res.data
                is ApiResult.Error -> _youtubeResult.value = res.message
            }
            _studioLoading.value = false
        }
    }

    // --- Instagram Studio ---
    fun generateInstagram(topic: String, type: String, tone: String) {
        _studioLoading.value = true
        viewModelScope.launch {
            when (val res = apiClient.generateInstagram(topic, type, tone, _settings.value.language)) {
                is ApiResult.Success -> _instagramResult.value = res.data
                is ApiResult.Error -> _instagramResult.value = res.message
            }
            _studioLoading.value = false
        }
    }

    // --- AI Image Studio ---
    fun generateImage(prompt: String, style: String, aspectRatio: String) {
        _studioLoading.value = true
        _generatedImageCaption.value = ""
        viewModelScope.launch {
            when (val res = apiClient.generateImage(prompt, style, aspectRatio)) {
                is ApiResult.Success -> {
                    val bytes = Base64.decode(res.data.imageBase64, Base64.DEFAULT)
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    _generatedBitmap.value = bmp
                    _generatedImageCaption.value = res.data.caption.ifBlank { "Model: ${res.data.model}" }
                }
                is ApiResult.Error -> {
                    _generatedImageCaption.value = res.message
                }
            }
            _studioLoading.value = false
        }
    }

    fun saveGeneratedImageToGallery(): Boolean {
        val bmp = _generatedBitmap.value ?: return false
        return try {
            val filename = "BILLA_${System.currentTimeMillis()}.png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/BILLA")
                }
            }
            val uri: Uri? = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                _statusBanner.value = "इमेज गैलरी (Pictures/BILLA) में सेव हो गई।"
                true
            } else false
        } catch (e: Exception) {
            _statusBanner.value = "इमेज सेव नहीं हो सकी: ${e.message}"
            false
        }
    }

    fun shareGeneratedImage() {
        val bmp = _generatedBitmap.value ?: return
        try {
            val dir = File(context.cacheDir, "images").apply { mkdirs() }
            val file = File(dir, "billa_ai_share.png")
            FileOutputStream(file).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Share BILLA Image").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            _statusBanner.value = "इमेज शेयर नहीं हो सकी: ${e.message}"
        }
    }

    // --- AI Video Studio ---
    fun generateVideoBlueprint(idea: String, mode: String, durationSeconds: Int) {
        _studioLoading.value = true
        viewModelScope.launch {
            when (val res = apiClient.generateVideoBlueprint(idea, mode, durationSeconds, _settings.value.language)) {
                is ApiResult.Success -> _videoStudioResult.value = res.data
                is ApiResult.Error -> _videoStudioResult.value = res.message
            }
            _studioLoading.value = false
        }
    }

    // --- Tools ---
    fun fetchWeather(city: String) {
        _toolLoading.value = true
        viewModelScope.launch {
            when (val res = apiClient.getWeather(city)) {
                is ApiResult.Success -> _weatherData.value = res.data
                is ApiResult.Error -> _statusBanner.value = res.message
            }
            _toolLoading.value = false
        }
    }

    fun runCalculator(expr: String) {
        _toolLoading.value = true
        viewModelScope.launch {
            when (val res = apiClient.calculate(expr)) {
                is ApiResult.Success -> _toolOutput.value = "$expr = ${res.data}"
                is ApiResult.Error -> _toolOutput.value = res.message
            }
            _toolLoading.value = false
        }
    }

    fun runUnitConversion(valueStr: String, from: String, to: String) {
        val v = valueStr.toDoubleOrNull()
        if (v == null) {
            _toolOutput.value = "कृपया सही संख्या दर्ज करें।"
            return
        }
        _toolLoading.value = true
        viewModelScope.launch {
            when (val res = apiClient.convertUnit(v, from, to)) {
                is ApiResult.Success -> _toolOutput.value = "$v $from = ${res.data} $to"
                is ApiResult.Error -> _toolOutput.value = res.message
            }
            _toolLoading.value = false
        }
    }

    fun runEmailAssist(task: String, content: String, targetLang: AssistantLanguage) {
        _toolLoading.value = true
        viewModelScope.launch {
            when (val res = apiClient.emailAssist(task, content, targetLang)) {
                is ApiResult.Success -> _toolOutput.value = res.data
                is ApiResult.Error -> _toolOutput.value = res.message
            }
            _toolLoading.value = false
        }
    }

    fun fetchNewsSummary(topic: String) {
        _toolLoading.value = true
        viewModelScope.launch {
            when (val res = apiClient.fetchNews(topic, _settings.value.language)) {
                is ApiResult.Success -> _toolOutput.value = res.data
                is ApiResult.Error -> _toolOutput.value = res.message
            }
            _toolLoading.value = false
        }
    }

    override fun onCleared() {
        voiceManager.release()
        super.onCleared()
    }
}
