package com.billa.ai.automation

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent

data class ActionOutcome(
    val succeeded: Boolean,
    val message: String,
    val actionLabel: String? = null
)

class PhoneControlManager(private val context: Context) {

    fun openApp(packageName: String, friendlyName: String, fallbackUrl: String? = null): ActionOutcome {
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                ActionOutcome(true, "बिल्कुल, $friendlyName खोल रहा हूँ।", "Opened $friendlyName")
            } else if (!fallbackUrl.isNullOrBlank()) {
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(webIntent)
                ActionOutcome(true, "$friendlyName ऐप इंस्टॉल नहीं है, इसलिए ब्राउज़र में खोल दिया।", "Opened $friendlyName (Web)")
            } else {
                ActionOutcome(false, "$friendlyName इस फ़ोन में इंस्टॉल नहीं मिला।")
            }
        } catch (e: Exception) {
            ActionOutcome(false, "$friendlyName खोलने में समस्या आई: ${e.message}")
        }
    }

    fun openYouTube(): ActionOutcome =
        openApp("com.google.android.youtube", "YouTube", "https://m.youtube.com")

    fun searchYouTube(query: String): ActionOutcome {
        return try {
            val clean = query.trim()
            val intent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra("query", clean)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                ActionOutcome(true, "YouTube पर \"$clean\" खोज रहा हूँ।", "YouTube Search")
            } else {
                openChrome("https://m.youtube.com/results?search_query=${Uri.encode(clean)}")
            }
        } catch (_: Exception) {
            openChrome("https://m.youtube.com/results?search_query=${Uri.encode(query.trim())}")
        }
    }

    fun openInstagram(): ActionOutcome =
        openApp("com.instagram.android", "Instagram", "https://www.instagram.com")

    fun openGmail(): ActionOutcome =
        openApp("com.google.android.gm", "Gmail", "https://mail.google.com")

    fun openChrome(url: String? = null): ActionOutcome {
        return if (!url.isNullOrBlank()) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                ActionOutcome(true, "ब्राउज़र में खोल दिया है।", "Opened Browser")
            } catch (e: Exception) {
                ActionOutcome(false, "URL नहीं खुल पाया: ${e.message}")
            }
        } else {
            openApp("com.android.chrome", "Chrome", "https://www.google.com")
        }
    }

    fun searchGoogle(query: String): ActionOutcome =
        openChrome("https://www.google.com/search?q=${Uri.encode(query.trim())}")

    fun openWhatsApp(): ActionOutcome =
        openApp("com.whatsapp", "WhatsApp")

    fun openCamera(): ActionOutcome {
        return try {
            val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionOutcome(true, "कैमरा खोल रहा हूँ।", "Opened Camera")
        } catch (e: Exception) {
            ActionOutcome(false, "कैमरा नहीं खुल पाया: ${e.message}")
        }
    }

    fun openMaps(query: String? = null): ActionOutcome {
        return try {
            val uri = if (!query.isNullOrBlank()) {
                Uri.parse("geo:0,0?q=${Uri.encode(query.trim())}")
            } else {
                Uri.parse("geo:0,0")
            }
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val msg = if (!query.isNullOrBlank()) "Maps में \"${query.trim()}\" खोज रहा हूँ।" else "Google Maps खोल रहा हूँ।"
            ActionOutcome(true, msg, "Opened Maps")
        } catch (_: Exception) {
            openChrome("https://maps.google.com/?q=${Uri.encode(query.orEmpty())}")
        }
    }

    fun openDialer(number: String): ActionOutcome {
        return try {
            val clean = number.filter { it.isDigit() || it == '+' }
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionOutcome(true, "डायलर में $clean खोल दिया है। कॉल करने के लिए खुद पुष्टि करें।", "Opened Dialer")
        } catch (e: Exception) {
            ActionOutcome(false, "डायलर नहीं खुल पाया: ${e.message}")
        }
    }

    fun toggleFlashlight(enable: Boolean): ActionOutcome {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return ActionOutcome(false, "इस डिवाइस पर फ्लैशलाइट उपलब्ध नहीं है।")
            cm.setTorchMode(cameraId, enable)
            ActionOutcome(
                true,
                if (enable) "टॉर्च चालू कर दी है।" else "टॉर्च बंद कर दी है।",
                if (enable) "Flashlight ON" else "Flashlight OFF"
            )
        } catch (e: Exception) {
            ActionOutcome(false, "टॉर्च कंट्रोल में समस्या आई: ${e.message}")
        }
    }

    fun getBatteryStatus(): ActionOutcome {
        return try {
            val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
            if (pct >= 0) {
                val stateHi = if (charging) "और चार्ज हो रही है" else "चार्ज पर नहीं है"
                ActionOutcome(true, "फ़ोन की बैटरी अभी $pct% है $stateHi।", "Battery $pct%")
            } else {
                ActionOutcome(false, "बैटरी स्तर नहीं पढ़ा जा सका।")
            }
        } catch (e: Exception) {
            ActionOutcome(false, "बैटरी जानकारी लेने में समस्या: ${e.message}")
        }
    }

    fun getDeviceInfo(): ActionOutcome {
        val info = "डिवाइस: ${Build.MANUFACTURER} ${Build.MODEL}\nAndroid वर्ज़न: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\nऐप: BILLA.2"
        return ActionOutcome(true, info, "Device Info")
    }

    fun openSettings(action: String = Settings.ACTION_SETTINGS, label: String = "Settings"): ActionOutcome {
        return try {
            val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
            ActionOutcome(true, "$label खोल रहा हूँ।", "Opened $label")
        } catch (e: Exception) {
            ActionOutcome(false, "$label नहीं खुल पाया: ${e.message}")
        }
    }

    fun adjustVolume(direction: Int): ActionOutcome {
        return try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                direction,
                AudioManager.FLAG_SHOW_UI
            )
            val word = when (direction) {
                AudioManager.ADJUST_RAISE -> "बढ़ा"
                AudioManager.ADJUST_LOWER -> "कम कर"
                AudioManager.ADJUST_MUTE -> "म्यूट कर"
                else -> "अपडेट कर"
            }
            ActionOutcome(true, "मीडिया वॉल्यूम $word दिया गया है।", "Adjusted Volume")
        } catch (e: Exception) {
            ActionOutcome(false, "वॉल्यूम बदलने में समस्या आई: ${e.message}")
        }
    }

    fun controlMedia(keyCode: Int, label: String): ActionOutcome {
        return try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val down = KeyEvent(KeyEvent.ACTION_DOWN, keyCode)
            val up = KeyEvent(KeyEvent.ACTION_UP, keyCode)
            audioManager.dispatchMediaKeyEvent(down)
            audioManager.dispatchMediaKeyEvent(up)
            ActionOutcome(true, "मीडिया कमांड ($label) भेज दी गई है।", "Media: $label")
        } catch (e: Exception) {
            ActionOutcome(false, "मीडिया कंट्रोल में समस्या आई: ${e.message}")
        }
    }

    fun setAlarm(hour: Int, minute: Int, message: String = "BILLA Alarm"): ActionOutcome {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
                putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
                putExtra(AlarmClock.EXTRA_MESSAGE, message)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val formatted = "%02d:%02d".format(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
            ActionOutcome(true, "$formatted का अलार्म सेट करने के लिए घड़ी खोल दी है।", "Alarm $formatted")
        } catch (e: Exception) {
            ActionOutcome(false, "अलार्म ऐप नहीं खुल पाया: ${e.message}")
        }
    }

    fun setTimer(seconds: Int, message: String = "BILLA Timer"): ActionOutcome {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(1))
                putExtra(AlarmClock.EXTRA_MESSAGE, message)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val mins = seconds / 60
            val label = if (mins > 0) "$mins मिनट" else "$seconds सेकंड"
            ActionOutcome(true, "$label का टाइमर खोल दिया है।", "Timer $label")
        } catch (e: Exception) {
            ActionOutcome(false, "टाइमर ऐप नहीं खुल पाया: ${e.message}")
        }
    }

    fun composeEmail(to: String, subject: String, body: String): ActionOutcome {
        return try {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:")
                if (to.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(to))
                if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
                if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionOutcome(true, "ईमेल ड्राफ़्ट खोल दिया है। भेजने से पहले एक बार चेक कर लें।", "Email Draft")
        } catch (e: Exception) {
            ActionOutcome(false, "ईमेल ऐप उपलब्ध नहीं है: ${e.message}")
        }
    }

    fun composeSms(number: String, body: String): ActionOutcome {
        return try {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("smsto:${Uri.encode(number)}")
                putExtra("sms_body", body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionOutcome(true, "मैसेज ड्राफ़्ट खोल दिया है। कृपया खुद पुष्टि करके भेजें।", "SMS Draft")
        } catch (e: Exception) {
            ActionOutcome(false, "मैसेज ऐप उपलब्ध नहीं है: ${e.message}")
        }
    }

    fun scrollScreen(down: Boolean): ActionOutcome {
        val svc = BillaAccessibilityService.instance
            ?: return ActionOutcome(
                false,
                "स्क्रीन स्क्रॉल करने के लिए कृपया Settings में जाकर 'BILLA Assistant Control' Accessibility Service चालू करें।"
            )
        val ok = if (down) svc.scrollDown() else svc.scrollUp()
        return if (ok) {
            ActionOutcome(true, if (down) "नीचे स्क्रॉल कर दिया।" else "ऊपर स्क्रॉल कर दिया।", "Scrolled")
        } else {
            ActionOutcome(false, "स्क्रीन स्क्रॉल नहीं हो सकी।")
        }
    }

    fun openAccessibilitySettings(): ActionOutcome =
        openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS, "Accessibility Settings")

    fun openNotificationListenerSettings(): ActionOutcome =
        openSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, "Notification Access")
}
