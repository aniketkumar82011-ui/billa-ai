package com.billa.ai.automation

import android.media.AudioManager
import android.provider.Settings
import android.view.KeyEvent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class LocalCommandResult {
    data class Executed(val outcome: ActionOutcome) : LocalCommandResult()
    data class NeedsConfirmation(
        val title: String,
        val message: String,
        val action: () -> ActionOutcome
    ) : LocalCommandResult()
    data object NotHandled : LocalCommandResult()
}

object CommandRouter {
    fun tryRoute(
        rawInput: String,
        phone: PhoneControlManager,
        onQuickAddMemory: ((String) -> Unit)? = null,
        onQuickAddTask: ((String) -> Unit)? = null,
        onFlashlightStateChanged: ((Boolean) -> Unit)? = null
    ): LocalCommandResult {
        val original = rawInput.trim()
        val text = original.lowercase()

        // Warm Hindi/English/Hinglish greetings & small talk (works offline!)
        if (text.contains("हेलो बिल्ला") || text.contains("hello billa") || text.contains("hi billa") || text.contains("नमस्ते बिल्ला")) {
            return LocalCommandResult.Executed(ActionOutcome(true, "हेलो बिल्ला! बताइए, आज क्या करना है?"))
        }
        if (text.contains("कैसे हो") || text.contains("kaise ho") || text.contains("how are you")) {
            return LocalCommandResult.Executed(ActionOutcome(true, "मैं बिल्कुल बढ़िया हूँ दोस्त! बताइए, आज आपके लिए क्या करूँ?"))
        }
        if (text.contains("तुम्हारा नाम") || text.contains("what is your name") || text.contains("who are you") || text.contains("कौन हो")) {
            return LocalCommandResult.Executed(ActionOutcome(true, "मेरा नाम BILLA है — आपका पर्सनल BILLA-स्टाइल असिस्टेंट!"))
        }
        if (text.contains("क्या कर सकते हो") || text.contains("what can you do") || text.contains("help") || text.contains("मदद")) {
            return LocalCommandResult.Executed(
                ActionOutcome(
                    true,
                    "मैं ये सब तुरंत कर सकता हूँ:\n• ऐप्स खोलना (YouTube, Instagram, Gmail, Chrome, WhatsApp, Camera, Maps)\n• टॉर्च चालू/बंद, वॉल्यूम, बैटरी स्तर, टाइम/तारीख, अलार्म और टाइमर\n• कैलकुलेटर, यूनिट कन्वर्टर, लाइव मौसम, नोट्स, टास्क और मेमोरी\n• यूट्यूब/इंस्टाग्राम/इमेज/वीडियो स्टूडियो और Gemini AI चैट (API key जुड़ने के बाद)"
                )
            )
        }
        if (text in listOf("धन्यवाद", "शुक्रिया", "thanks", "thank you", "shukriya")) {
            return LocalCommandResult.Executed(ActionOutcome(true, "आपका स्वागत है दोस्त! जब भी ज़रूरत हो, बस बोलिए।"))
        }
        if (text.contains("good morning") || text.contains("सुप्रभात")) {
            return LocalCommandResult.Executed(ActionOutcome(true, "सुप्रभात दोस्त! आपका दिन शानदार हो। बताइए, आज का प्लान क्या है?"))
        }
        if (text.contains("good night") || text.contains("शुभ रात्रि")) {
            return LocalCommandResult.Executed(ActionOutcome(true, "शुभ रात्रि दोस्त! अच्छा आराम करें, कल मिलते हैं।"))
        }

        // Live Time & Date (offline!)
        if (text.contains("टाइम") || text.contains("समय") || text.contains("what time") || text.contains("time kya")) {
            val now = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            return LocalCommandResult.Executed(ActionOutcome(true, "अभी समय हुआ है $now।", "Time: $now"))
        }
        if (text.contains("तारीख") || text.contains("date") || text.contains("आज कौन सा दिन")) {
            val today = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale("hi", "IN")).format(Date())
            return LocalCommandResult.Executed(ActionOutcome(true, "आज है $today।", "Date"))
        }

        // Battery & Device Info
        if (text.contains("बैटरी") || text.contains("battery")) {
            return LocalCommandResult.Executed(phone.getBatteryStatus())
        }
        if (text.contains("device info") || text.contains("फ़ोन मॉडल") || text.contains("phone model")) {
            return LocalCommandResult.Executed(phone.getDeviceInfo())
        }

        // Flashlight / Torch control
        if (text.contains("टॉर्च") || text.contains("torch") || text.contains("flashlight") || text.contains("फ्लैश")) {
            val turnOff = text.contains("बंद") || text.contains("off") || text.contains("close")
            val out = phone.toggleFlashlight(!turnOff)
            if (out.succeeded) onFlashlightStateChanged?.invoke(!turnOff)
            return LocalCommandResult.Executed(out)
        }

        // Quick Voice Memory & Task capture
        val rememberPrefixes = listOf("याद रखो ", "remember ", "memory save ")
        for (p in rememberPrefixes) {
            if (text.startsWith(p) && original.length > p.length + 2) {
                val content = original.substring(p.length).trim()
                if (onQuickAddMemory != null) {
                    onQuickAddMemory(content)
                    return LocalCommandResult.Executed(ActionOutcome(true, "ठीक है, मैंने याद रख लिया: \"$content\"", "Saved Memory"))
                }
            }
        }
        val taskPrefixes = listOf("टास्क जोड़ो ", "add task ", "todo ")
        for (p in taskPrefixes) {
            if (text.startsWith(p) && original.length > p.length + 2) {
                val taskTitle = original.substring(p.length).trim()
                if (onQuickAddTask != null) {
                    onQuickAddTask(taskTitle)
                    return LocalCommandResult.Executed(ActionOutcome(true, "टास्क लिस्ट में जोड़ दिया: \"$taskTitle\"", "Added Task"))
                }
            }
        }

        // Instant inline safe math calculation (e.g. "25 * 4", "हिसाब करो 100+50")
        val mathCandidate = original
            .replace(Regex("^(हिसाब करो|calculate|calc)\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
        if (mathCandidate.matches(Regex("^[0-9+\\-*/().%^\\s]{3,60}$")) && mathCandidate.any { it in "+-*/^%" }) {
            val res = evalSimpleMath(mathCandidate)
            if (res != null) {
                return LocalCommandResult.Executed(ActionOutcome(true, "$mathCandidate = $res", "Calculated"))
            }
        }

        // YouTube search or open
        if (text.contains("youtube") || text.contains("यूट्यूब")) {
            val searchIdx = when {
                text.contains("पर ") -> text.indexOf("पर ") + 3
                text.contains("search ") -> text.indexOf("search ") + 7
                else -> -1
            }
            if (searchIdx > 0 && original.length > searchIdx + 2 && (text.contains("खोज") || text.contains("search") || text.contains("चला"))) {
                val q = original.substring(searchIdx)
                    .replace(Regex("(खोजो|चलाओ|search|play|lagao)$", RegexOption.IGNORE_CASE), "")
                    .trim()
                if (q.isNotBlank()) return LocalCommandResult.Executed(phone.searchYouTube(q))
            }
            if (text.contains("खोल") || text.contains("open") || text.contains("chalu") || text.contains("launch")) {
                return LocalCommandResult.Executed(phone.openYouTube())
            }
        }

        // Google Search
        if (text.startsWith("google ") || text.startsWith("गूगल पर खोजो ") || text.startsWith("search ")) {
            val q = original.replace(Regex("^(google|गूगल पर खोजो|search)\\s+", RegexOption.IGNORE_CASE), "").trim()
            if (q.isNotBlank()) return LocalCommandResult.Executed(phone.searchGoogle(q))
        }

        // Apps & Shortcuts
        if (text.contains("instagram") || text.contains("इंस्टाग्राम")) {
            if (text.contains("खोल") || text.contains("open") || text.contains("launch")) {
                return LocalCommandResult.Executed(phone.openInstagram())
            }
        }
        if (text.contains("gmail") || text.contains("जीमेल")) {
            if (text.contains("खोल") || text.contains("open") || text.contains("launch")) {
                return LocalCommandResult.Executed(phone.openGmail())
            }
        }
        if (text.contains("chrome") || text.contains("क्रोम") || text.contains("browser")) {
            if (text.contains("खोल") || text.contains("open") || text.contains("launch")) {
                return LocalCommandResult.Executed(phone.openChrome())
            }
        }
        if (text.contains("whatsapp") || text.contains("व्हाट्सएप")) {
            if (text.contains("खोल") || text.contains("open") || text.contains("launch")) {
                return LocalCommandResult.Executed(phone.openWhatsApp())
            }
        }
        if (text.contains("camera") || text.contains("कैमरा")) {
            if (text.contains("खोल") || text.contains("open") || text.contains("चालू")) {
                return LocalCommandResult.Executed(phone.openCamera())
            }
        }
        if (text.contains("maps") || text.contains("मैप") || text.contains("रास्ता")) {
            val q = original.replace(Regex(".*(maps|मैप|रास्ता|navigate to)\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("(खोलो|दिखाओ|open)$", RegexOption.IGNORE_CASE), "").trim()
            return LocalCommandResult.Executed(phone.openMaps(q.takeIf { it.isNotBlank() }))
        }
        if (text.contains("wifi") || text.contains("वाईफाई") || text.contains("wi-fi")) {
            return LocalCommandResult.Executed(phone.openSettings(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi Settings"))
        }
        if (text.contains("bluetooth") || text.contains("ब्लूटूथ")) {
            return LocalCommandResult.Executed(phone.openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth Settings"))
        }
        if ((text.contains("settings") || text.contains("सेटिंग")) && (text.contains("खोल") || text.contains("open"))) {
            return LocalCommandResult.Executed(phone.openSettings())
        }

        // Dialer shortcut (always opens dialer safely — never auto-calls!)
        if (text.contains("call ") || text.contains("कॉल करो")) {
            val num = Regex("\\+?\\d{5,15}").find(original)?.value
            if (num != null) {
                return LocalCommandResult.Executed(phone.openDialer(num))
            }
        }

        // Volume controls
        if (text.contains("volume") || text.contains("वॉल्यूम") || text.contains("आवाज़")) {
            when {
                text.contains("बढ़ा") || text.contains("up") || text.contains("increase") || text.contains("तेज़") ->
                    return LocalCommandResult.Executed(phone.adjustVolume(AudioManager.ADJUST_RAISE))
                text.contains("कम") || text.contains("down") || text.contains("decrease") || text.contains("धीमी") ->
                    return LocalCommandResult.Executed(phone.adjustVolume(AudioManager.ADJUST_LOWER))
                text.contains("म्यूट") || text.contains("mute") || text.contains("silent") ->
                    return LocalCommandResult.Executed(phone.adjustVolume(AudioManager.ADJUST_MUTE))
            }
        }

        // Media playback
        if (text.contains("pause music") || text.contains("गाना रोको") || text.contains("play pause")) {
            return LocalCommandResult.Executed(phone.controlMedia(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Play/Pause"))
        }
        if (text.contains("next song") || text.contains("अगला गाना")) {
            return LocalCommandResult.Executed(phone.controlMedia(KeyEvent.KEYCODE_MEDIA_NEXT, "Next"))
        }
        if (text.contains("previous song") || text.contains("पिछला गाना")) {
            return LocalCommandResult.Executed(phone.controlMedia(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Previous"))
        }

        // Accessibility-powered screen scroll
        if (text.contains("scroll down") || text.contains("नीचे स्क्रॉल")) {
            return LocalCommandResult.Executed(phone.scrollScreen(down = true))
        }
        if (text.contains("scroll up") || text.contains("ऊपर स्क्रॉल")) {
            return LocalCommandResult.Executed(phone.scrollScreen(down = false))
        }

        // Alarm detection: e.g. "alarm 7:30" or "7:30 का अलार्म लगाओ"
        if (text.contains("alarm") || text.contains("अलार्म")) {
            val timeMatch = Regex("(\\d{1,2})[:.](\\d{2})").find(text)
            if (timeMatch != null) {
                val h = timeMatch.groupValues[1].toIntOrNull() ?: 7
                val m = timeMatch.groupValues[2].toIntOrNull() ?: 0
                val isPm = text.contains("pm") || text.contains("शाम") || text.contains("रात")
                val hour24 = if (isPm && h < 12) h + 12 else h
                return LocalCommandResult.Executed(phone.setAlarm(hour24, m))
            }
        }

        // Timer detection: e.g. "5 मिनट का टाइमर" or "timer 30 seconds"
        if (text.contains("timer") || text.contains("टाइमर")) {
            val num = Regex("(\\d{1,4})").find(text)?.groupValues?.get(1)?.toIntOrNull()
            if (num != null) {
                val isSeconds = text.contains("second") || text.contains("सेकंड") || text.contains("sec")
                return LocalCommandResult.Executed(phone.setTimer(if (isSeconds) num else num * 60))
            }
        }

        // Read recent notifications (only if authorized)
        if (text.contains("notification") || text.contains("नोटिफिकेशन")) {
            val connected = BillaNotificationService.isConnected.value
            if (!connected) {
                return LocalCommandResult.Executed(
                    ActionOutcome(
                        false,
                        "नोटिफिकेशन पढ़ने के लिए कृपया Settings में जाकर 'BILLA Notification Reader' की अनुमति दें।"
                    )
                )
            }
            val list = BillaNotificationService.recentNotifications.value
            if (list.isEmpty()) {
                return LocalCommandResult.Executed(ActionOutcome(true, "अभी कोई सक्रिय नोटिफिकेशन नहीं है।"))
            }
            val summary = list.take(5).joinToString("\n") { "• ${it.title}: ${it.text}" }
            return LocalCommandResult.Executed(ActionOutcome(true, "हाल के नोटिफिकेशन:\n$summary", "Read Notifications"))
        }

        // Email / SMS composition always asks confirmation before opening draft!
        if (text.contains("send email") || text.contains("ईमेल भेजो")) {
            return LocalCommandResult.NeedsConfirmation(
                title = "ईमेल ड्राफ़्ट की पुष्टि करें",
                message = "BILLA सीधे ईमेल नहीं भेजता। क्या आप ईमेल ऐप में ड्राफ़्ट खोलना चाहते हैं ताकि आप चेक करके भेज सकें?",
                action = { phone.composeEmail("", "", "") }
            )
        }

        return LocalCommandResult.NotHandled
    }

    // Safe recursive-descent math parser (zero eval)
    private fun evalSimpleMath(raw: String): String? {
        val s = raw.replace(" ", "")
        var pos = 0
        fun peek(): Char? = if (pos < s.length) s[pos] else null
        fun take(): Char = s[pos++]

        lateinit var parseExpr: () -> Double
        lateinit var parseTerm: () -> Double
        lateinit var parsePow: () -> Double
        lateinit var parseUnary: () -> Double
        lateinit var parsePrimary: () -> Double

        parseExpr = {
            var v = parseTerm()
            while (peek() == '+' || peek() == '-') {
                val op = take(); val r = parseTerm()
                v = if (op == '+') v + r else v - r
            }
            v
        }
        parseTerm = {
            var v = parsePow()
            while (peek() == '*' || peek() == '/' || peek() == '%') {
                val op = take(); val r = parsePow()
                if ((op == '/' || op == '%') && r == 0.0) throw ArithmeticException()
                v = when (op) { '*' -> v * r; '/' -> v / r; else -> v % r }
            }
            v
        }
        parsePow = {
            val b = parseUnary()
            if (peek() == '^') { take(); Math.pow(b, parsePow()) } else b
        }
        parseUnary = {
            when (peek()) { '+' -> { take(); parseUnary() }; '-' -> { take(); -parseUnary() }; else -> parsePrimary() }
        }
        parsePrimary = {
            if (peek() == '(') {
                take(); val v = parseExpr()
                if (peek() != ')') throw IllegalArgumentException()
                take(); v
            } else {
                val start = pos
                while (peek()?.let { it.isDigit() || it == '.' } == true) take()
                s.substring(start, pos).toDouble()
            }
        }
        return try {
            val result = parseExpr()
            if (pos != s.length || !result.isFinite()) return null
            if (result % 1.0 == 0.0 && Math.abs(result) < 1e15) result.toLong().toString()
            else "%.4f".format(Locale.US, result).trimEnd('0').trimEnd('.')
        } catch (_: Exception) {
            null
        }
    }
}
