# Keep Gson model fields
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.billa.ai.data.model.** { *; }

# Keep OkHttp / Retrofit
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# Keep AccessibilityService & NotificationListener
-keep public class com.billa.ai.automation.** { *; }
