package com.billa.ai.data.network

import com.billa.ai.BuildConfig
import com.billa.ai.data.model.*
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class ApiClient(
    private var baseUrl: String = BuildConfig.BACKEND_BASE_URL,
    private val idTokenProvider: suspend () -> String?
) {
    private val gson = Gson()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    fun updateBaseUrl(newUrl: String) {
        val trimmed = newUrl.trim().trimEnd('/')
        if (trimmed.startsWith("https://")) {
            baseUrl = trimmed
        }
    }

    private fun buildUrl(path: String): String = "${baseUrl.trimEnd('/')}$path"

    private suspend fun executeJson(
        method: String,
        path: String,
        body: JsonObject? = null,
        requireAuth: Boolean = false
    ): ApiResult<JsonObject> = withContext(Dispatchers.IO) {
        try {
            val builder = Request.Builder().url(buildUrl(path))
            if (requireAuth) {
                val token = idTokenProvider()
                if (token != null) {
                    builder.addHeader("Authorization", "Bearer $token")
                }
            }
            val requestBody = body?.toString()?.toRequestBody(jsonMedia)
            when (method) {
                "GET" -> builder.get()
                "POST" -> builder.post(requestBody ?: "{}".toRequestBody(jsonMedia))
                "DELETE" -> builder.delete(requestBody)
                else -> builder.method(method, requestBody)
            }

            client.newCall(builder.build()).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = try {
                    if (raw.isNotBlank()) gson.fromJson(raw, JsonObject::class.java) else JsonObject()
                } catch (_: Exception) {
                    JsonObject()
                }

                if (!response.isSuccessful) {
                    val code = json.get("error")?.asString ?: "HTTP_${response.code}"
                    val msg = json.get("message")?.asString
                        ?: "Server returned HTTP ${response.code}"
                    val setupReq = json.get("setupRequired")?.asBoolean ?: false
                    return@withContext ApiResult.Error(code, msg, response.code, setupReq)
                }
                ApiResult.Success(json)
            }
        } catch (e: IOException) {
            ApiResult.Error(
                code = "NETWORK_ERROR",
                message = "इंटरनेट या बैकएंड सर्वर से कनेक्ट नहीं हो पाया: ${e.message ?: "Offline"}"
            )
        } catch (e: Exception) {
            ApiResult.Error(
                code = "CLIENT_ERROR",
                message = e.message ?: "Unexpected client error"
            )
        }
    }

    suspend fun getStatus(): BackendStatus {
        return when (val res = executeJson("GET", "/api/status")) {
            is ApiResult.Success -> {
                val json = res.data
                val cap = json.getAsJsonObject("capabilities") ?: JsonObject()
                val models = json.getAsJsonObject("models") ?: JsonObject()
                BackendStatus(
                    online = true,
                    version = json.get("version")?.asString.orEmpty(),
                    firestoreDatabaseId = json.get("firestoreDatabaseId")?.asString.orEmpty(),
                    textModel = models.get("text")?.asString.orEmpty(),
                    imageModel = models.get("image")?.asString.orEmpty(),
                    videoModel = models.get("video")?.asString.orEmpty(),
                    capabilities = BackendCapabilities(
                        geminiChat = cap.get("geminiChat")?.asBoolean ?: false,
                        geminiSearch = cap.get("geminiSearch")?.asBoolean ?: false,
                        imageGeneration = cap.get("imageGeneration")?.asBoolean ?: false,
                        videoPromptStudio = cap.get("videoPromptStudio")?.asBoolean ?: false,
                        firebaseAuth = cap.get("firebaseAuth")?.asBoolean ?: false,
                        firestoreMemory = cap.get("firestoreMemory")?.asBoolean ?: false,
                        weatherLive = cap.get("weatherLive")?.asBoolean ?: false,
                        youtubeOEmbed = cap.get("youtubeOEmbed")?.asBoolean ?: false,
                        newsLive = cap.get("newsLive")?.asBoolean ?: false,
                        calculator = cap.get("calculator")?.asBoolean ?: false,
                        unitConverter = cap.get("unitConverter")?.asBoolean ?: false
                    )
                )
            }
            is ApiResult.Error -> BackendStatus(online = false, errorMessage = res.message)
        }
    }

    suspend fun chat(
        message: String,
        language: AssistantLanguage,
        conversationId: String? = null,
        previousInteractionId: String? = null,
        useSearch: Boolean = false
    ): ApiResult<ChatResponse> {
        val body = JsonObject().apply {
            addProperty("message", message)
            addProperty("language", language.code)
            addProperty("useSearch", useSearch)
            if (!conversationId.isNullOrBlank()) addProperty("conversationId", conversationId)
            if (!previousInteractionId.isNullOrBlank()) {
                addProperty("previousInteractionId", previousInteractionId)
            }
        }
        return when (val res = executeJson("POST", "/api/chat", body, requireAuth = true)) {
            is ApiResult.Success -> {
                val json = res.data
                val sources = mutableListOf<GroundingSource>()
                json.getAsJsonArray("sources")?.forEach { el ->
                    val o = el.asJsonObject
                    sources.add(
                        GroundingSource(
                            title = o.get("title")?.asString.orEmpty(),
                            url = o.get("url")?.asString.orEmpty()
                        )
                    )
                }
                ApiResult.Success(
                    ChatResponse(
                        reply = json.get("reply")?.asString.orEmpty(),
                        conversationId = json.get("conversationId")?.takeIf { !it.isJsonNull }?.asString,
                        interactionId = json.get("interactionId")?.takeIf { !it.isJsonNull }?.asString,
                        model = json.get("model")?.asString.orEmpty(),
                        sources = sources
                    )
                )
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun getWeather(city: String): ApiResult<WeatherData> {
        val q = URLEncoder.encode(city.trim(), "UTF-8")
        return when (val res = executeJson("GET", "/api/weather?city=$q")) {
            is ApiResult.Success -> {
                val json = res.data
                val cur = json.getAsJsonObject("current") ?: JsonObject()
                val dailyList = mutableListOf<WeatherDay>()
                json.getAsJsonArray("daily")?.forEach { el ->
                    val d = el.asJsonObject
                    dailyList.add(
                        WeatherDay(
                            date = d.get("date")?.asString.orEmpty(),
                            maxC = d.get("maxC")?.takeIf { !it.isJsonNull }?.asDouble ?: 0.0,
                            minC = d.get("minC")?.takeIf { !it.isJsonNull }?.asDouble ?: 0.0,
                            rainChancePercent = d.get("rainChancePercent")?.takeIf { !it.isJsonNull }?.asInt ?: 0,
                            conditionEn = d.get("conditionEn")?.asString.orEmpty(),
                            conditionHi = d.get("conditionHi")?.asString.orEmpty()
                        )
                    )
                }
                ApiResult.Success(
                    WeatherData(
                        location = json.get("location")?.asString.orEmpty(),
                        source = json.get("source")?.asString.orEmpty(),
                        current = WeatherCurrent(
                            temperatureC = cur.get("temperatureC")?.asDouble ?: 0.0,
                            feelsLikeC = cur.get("feelsLikeC")?.asDouble ?: 0.0,
                            humidityPercent = cur.get("humidityPercent")?.asInt ?: 0,
                            windSpeedKmh = cur.get("windSpeedKmh")?.asDouble ?: 0.0,
                            conditionEn = cur.get("conditionEn")?.asString.orEmpty(),
                            conditionHi = cur.get("conditionHi")?.asString.orEmpty()
                        ),
                        daily = dailyList
                    )
                )
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun calculate(expression: String): ApiResult<Double> {
        val body = JsonObject().apply { addProperty("expression", expression) }
        return when (val res = executeJson("POST", "/api/tools/calculate", body)) {
            is ApiResult.Success -> ApiResult.Success(res.data.get("result")?.asDouble ?: 0.0)
            is ApiResult.Error -> res
        }
    }

    suspend fun convertUnit(value: Double, from: String, to: String): ApiResult<Double> {
        val body = JsonObject().apply {
            addProperty("value", value)
            addProperty("from", from)
            addProperty("to", to)
        }
        return when (val res = executeJson("POST", "/api/tools/convert", body)) {
            is ApiResult.Success -> ApiResult.Success(res.data.get("result")?.asDouble ?: 0.0)
            is ApiResult.Error -> res
        }
    }

    suspend fun fetchYouTubeMetadata(url: String): ApiResult<YouTubeMetadata> {
        val q = URLEncoder.encode(url.trim(), "UTF-8")
        return when (val res = executeJson("GET", "/api/youtube/metadata?url=$q")) {
            is ApiResult.Success -> {
                val j = res.data
                ApiResult.Success(
                    YouTubeMetadata(
                        valid = j.get("valid")?.asBoolean ?: false,
                        videoId = j.get("videoId")?.asString.orEmpty(),
                        canonicalUrl = j.get("canonicalUrl")?.asString.orEmpty(),
                        accessible = j.get("accessible")?.asBoolean ?: false,
                        title = j.get("title")?.asString.orEmpty(),
                        authorName = j.get("authorName")?.asString.orEmpty(),
                        thumbnailUrl = j.get("thumbnailUrl")?.asString.orEmpty(),
                        transcriptAvailable = j.get("transcriptAvailable")?.asBoolean ?: false,
                        note = j.get("note")?.asString.orEmpty(),
                        error = j.get("error")?.asString.orEmpty()
                    )
                )
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun analyzeYouTube(
        url: String,
        transcript: String,
        topic: String,
        task: String,
        language: AssistantLanguage
    ): ApiResult<String> {
        val body = JsonObject().apply {
            if (url.isNotBlank()) addProperty("url", url)
            if (transcript.isNotBlank()) addProperty("transcript", transcript)
            if (topic.isNotBlank()) addProperty("topic", topic)
            addProperty("task", task)
            addProperty("language", language.code)
        }
        return when (val res = executeJson("POST", "/api/youtube/analyze", body, requireAuth = true)) {
            is ApiResult.Success -> ApiResult.Success(res.data.get("analysis")?.asString.orEmpty())
            is ApiResult.Error -> res
        }
    }

    suspend fun generateInstagram(
        topic: String,
        type: String,
        tone: String,
        language: AssistantLanguage
    ): ApiResult<String> {
        val body = JsonObject().apply {
            addProperty("topic", topic)
            addProperty("type", type)
            addProperty("tone", tone)
            addProperty("language", language.code)
        }
        return when (val res = executeJson("POST", "/api/instagram/generate", body, requireAuth = true)) {
            is ApiResult.Success -> ApiResult.Success(res.data.get("output")?.asString.orEmpty())
            is ApiResult.Error -> res
        }
    }

    suspend fun generateImage(
        prompt: String,
        style: String,
        aspectRatio: String
    ): ApiResult<ImageGenResponse> {
        val body = JsonObject().apply {
            addProperty("prompt", prompt)
            addProperty("style", style)
            addProperty("aspectRatio", aspectRatio)
        }
        return when (val res = executeJson("POST", "/api/image/generate", body, requireAuth = true)) {
            is ApiResult.Success -> {
                val j = res.data
                ApiResult.Success(
                    ImageGenResponse(
                        imageBase64 = j.get("imageBase64")?.asString.orEmpty(),
                        mimeType = j.get("mimeType")?.asString ?: "image/png",
                        caption = j.get("caption")?.asString.orEmpty(),
                        model = j.get("model")?.asString.orEmpty()
                    )
                )
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun generateVideoBlueprint(
        idea: String,
        mode: String,
        durationSeconds: Int,
        language: AssistantLanguage
    ): ApiResult<String> {
        val body = JsonObject().apply {
            addProperty("idea", idea)
            addProperty("mode", mode)
            addProperty("durationSeconds", durationSeconds)
            addProperty("language", language.code)
        }
        return when (val res = executeJson("POST", "/api/video/studio", body, requireAuth = true)) {
            is ApiResult.Success -> {
                val bp = res.data.get("blueprint")?.asString.orEmpty()
                val note = res.data.get("externalVideoApiNote")?.asString.orEmpty()
                ApiResult.Success(if (note.isNotBlank()) "$bp\n\n---\nℹ️ $note" else bp)
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun emailAssist(
        task: String,
        content: String,
        targetLanguage: AssistantLanguage
    ): ApiResult<String> {
        val body = JsonObject().apply {
            addProperty("task", task)
            addProperty("content", content)
            addProperty("targetLanguage", targetLanguage.code)
        }
        return when (val res = executeJson("POST", "/api/email/assist", body, requireAuth = true)) {
            is ApiResult.Success -> ApiResult.Success(res.data.get("output")?.asString.orEmpty())
            is ApiResult.Error -> res
        }
    }

    suspend fun fetchNews(topic: String, language: AssistantLanguage): ApiResult<String> {
        val q = URLEncoder.encode(topic.trim(), "UTF-8")
        return when (val res = executeJson("GET", "/api/news?topic=$q&language=${language.code}", requireAuth = true)) {
            is ApiResult.Success -> {
                val summary = res.data.get("summary")?.asString
                if (!summary.isNullOrBlank()) {
                    ApiResult.Success(summary)
                } else {
                    val articles: JsonArray = res.data.getAsJsonArray("articles") ?: JsonArray()
                    val formatted = buildString {
                        articles.forEachIndexed { idx, el ->
                            val o = el.asJsonObject
                            append("${idx + 1}. ${o.get("title")?.asString.orEmpty()}\n")
                            o.get("source")?.asString?.let { append("   Source: $it\n") }
                        }
                    }.ifBlank { "No articles found." }
                    ApiResult.Success(formatted)
                }
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun fetchMemories(): ApiResult<List<MemoryItem>> {
        return when (val res = executeJson("GET", "/api/memories", requireAuth = true)) {
            is ApiResult.Success -> {
                val list = mutableListOf<MemoryItem>()
                res.data.getAsJsonArray("memories")?.forEach { el ->
                    val o = el.asJsonObject
                    list.add(
                        MemoryItem(
                            id = o.get("id")?.asString.orEmpty(),
                            content = o.get("content")?.asString.orEmpty(),
                            category = o.get("category")?.asString ?: "fact",
                            importance = o.get("importance")?.asInt ?: 3,
                            updatedAt = o.get("updatedAt")?.asString.orEmpty()
                        )
                    )
                }
                ApiResult.Success(list)
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun saveMemory(content: String, category: String, importance: Int): ApiResult<MemoryItem> {
        val body = JsonObject().apply {
            addProperty("content", content)
            addProperty("category", category)
            addProperty("importance", importance)
        }
        return when (val res = executeJson("POST", "/api/memories", body, requireAuth = true)) {
            is ApiResult.Success -> {
                val o = res.data
                ApiResult.Success(
                    MemoryItem(
                        id = o.get("id")?.asString.orEmpty(),
                        content = o.get("content")?.asString.orEmpty(),
                        category = o.get("category")?.asString ?: category,
                        importance = o.get("importance")?.asInt ?: importance,
                        updatedAt = o.get("updatedAt")?.asString.orEmpty()
                    )
                )
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun deleteMemory(id: String): ApiResult<Boolean> {
        return when (val res = executeJson("DELETE", "/api/memories/$id", requireAuth = true)) {
            is ApiResult.Success -> ApiResult.Success(true)
            is ApiResult.Error -> res
        }
    }

    suspend fun fetchConversations(): ApiResult<List<ConversationSummary>> {
        return when (val res = executeJson("GET", "/api/conversations", requireAuth = true)) {
            is ApiResult.Success -> {
                val list = mutableListOf<ConversationSummary>()
                res.data.getAsJsonArray("conversations")?.forEach { el ->
                    val o = el.asJsonObject
                    list.add(
                        ConversationSummary(
                            id = o.get("id")?.asString.orEmpty(),
                            title = o.get("title")?.asString.orEmpty(),
                            lastMessagePreview = o.get("lastMessagePreview")?.asString.orEmpty(),
                            messageCount = o.get("messageCount")?.asInt ?: 0,
                            updatedAt = o.get("updatedAt")?.asString.orEmpty()
                        )
                    )
                }
                ApiResult.Success(list)
            }
            is ApiResult.Error -> res
        }
    }
}
