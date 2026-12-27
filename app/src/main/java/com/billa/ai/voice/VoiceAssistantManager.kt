package com.billa.ai.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

class VoiceAssistantManager(
    private val context: Context,
    private val onFinalTranscript: (String) -> Unit,
    private val onSpeakingFinished: () -> Unit,
    private val onError: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var activeLocale: String = "hi-IN"
    private var speechRate: Float = 1.0f
    private var retriedAfterDisconnect = false

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    init {
        initTts()
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                ttsReady = (status == TextToSpeech.SUCCESS)
                if (ttsReady) {
                    applyTtsLocale(activeLocale)
                    tts?.setSpeechRate(speechRate)
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                        }

                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                            onSpeakingFinished()
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                        }
                    })
                }
            }
        } catch (_: Exception) {
            ttsReady = false
        }
    }

    fun updateLanguage(localeTag: String) {
        activeLocale = localeTag
        if (ttsReady) applyTtsLocale(localeTag)
    }

    fun updateSpeechRate(rate: Float) {
        speechRate = rate.coerceIn(0.6f, 1.8f)
        tts?.setSpeechRate(speechRate)
    }

    private fun applyTtsLocale(localeTag: String) {
        val target = Locale.forLanguageTag(localeTag)
        val res = tts?.setLanguage(target)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            val fallback = if (localeTag.startsWith("hi")) Locale("hi", "IN") else Locale("en", "IN")
            val fRes = tts?.setLanguage(fallback)
            if (fRes == TextToSpeech.LANG_MISSING_DATA || fRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale.US)
            }
        }
    }

    fun isSpeechRecognitionAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(localeTag: String = activeLocale, isRetry: Boolean = false) {
        if (!isSpeechRecognitionAvailable()) {
            onError("इस फ़ोन पर Android Speech Recognition उपलब्ध नहीं है।")
            return
        }
        stopSpeaking()
        activeLocale = localeTag
        if (!isRetry) retriedAfterDisconnect = false

        mainHandler.post {
            try {
                if (isRetry || speechRecognizer == null) {
                    destroyRecognizer()
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext).apply {
                        setRecognitionListener(createListener())
                    }
                }
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                }
                speechRecognizer?.startListening(intent)
            } catch (e: Exception) {
                _isListening.value = false
                destroyRecognizer()
                onError("माइक्रोफ़ोन शुरू नहीं हो पाया: ${e.message}")
            }
        }
    }

    private fun createListener(): RecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _isListening.value = true
            _partialText.value = ""
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            _audioLevel.value = norm
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            _audioLevel.value = 0f
        }

        override fun onError(error: Int) {
            _isListening.value = false
            _audioLevel.value = 0f
            _partialText.value = ""

            // Auto-recover once on Android 12+ ERROR_SERVER_DISCONNECTED (11)
            if (error == 11 && !retriedAfterDisconnect) {
                retriedAfterDisconnect = true
                destroyRecognizer()
                mainHandler.postDelayed({ startListening(activeLocale, isRetry = true) }, 450L)
                return
            }

            if (error == 11) {
                destroyRecognizer()
            }

            val message = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "माइक्रोफ़ोन ऑडियो त्रुटि।"
                SpeechRecognizer.ERROR_NO_MATCH -> "आवाज़ समझ नहीं आई, फिर से बोलें।"
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "कोई आवाज़ नहीं सुनी।"
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "वॉइस के लिए इंटरनेट समस्या।"
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "कृपया माइक्रोफ़ोन की अनुमति दें।"
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "स्पीच सेवा व्यस्त है, एक क्षण बाद प्रयास करें।"
                10 -> "बहुत अधिक वॉइस प्रयास हुए, कृपया थोड़ी देर रुकें।"
                11 -> "Google स्पीच सेवा डिस्कनेक्ट हो गई। कृपया माइक फिर से टैप करें।"
                12 -> "यह भाषा इस फ़ोन में समर्थित नहीं है।"
                13 -> "चयनित भाषा का स्पीच डेटा उपलब्ध नहीं है। English या Google Voice पैक चेक करें।"
                else -> "वॉइस त्रुटि (code $error)।"
            }
            if (error != SpeechRecognizer.ERROR_CLIENT) {
                onError(message)
            }
        }

        override fun onResults(results: Bundle?) {
            _isListening.value = false
            _audioLevel.value = 0f
            retriedAfterDisconnect = false
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = matches?.firstOrNull()?.trim().orEmpty()
            _partialText.value = ""
            if (text.isNotBlank()) {
                onFinalTranscript(text)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            _partialText.value = matches?.firstOrNull().orEmpty()
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {}
            _isListening.value = false
            _audioLevel.value = 0f
        }
    }

    fun speak(rawText: String) {
        if (!ttsReady || rawText.isBlank()) return
        val clean = rawText
            .replace(Regex("[*#`~_>]+"), " ")
            .replace(Regex("https?://\\S+"), "लिंक")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(1500)
        if (clean.isBlank()) return

        applyTtsLocale(activeLocale)
        tts?.setSpeechRate(speechRate)
        val utteranceId = UUID.randomUUID().toString()
        _isSpeaking.value = true
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun stopSpeaking() {
        try {
            tts?.stop()
        } catch (_: Exception) {}
        _isSpeaking.value = false
    }

    private fun destroyRecognizer() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null
    }

    fun release() {
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {}
        tts = null
        ttsReady = false
    }
}
